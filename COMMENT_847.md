# Comment on Kotlin/kotlinx-kover#847

> Posted as https://github.com/Kotlin/kotlinx-kover/issues/847#issuecomment-7838909941 on 2026-12-18 (body: everything below this note).

## How the lambda lines get back into the report

Traced in the Kover 0.9.11 and IntelliJ coverage 1.0.765 sources against the reproducer's bytecode, for `MlGraphicsLayer` from the issue (`lib/src/main/java/repro/MultilineLambdas.kt`):

```kotlin
59  fun MlGraphicsLayer(a: Float) {
60      Box(
61          modifier = Modifier.graphicsLayer {
62              alpha = a
63              scaleX = a
64          },
65      )
66  }
```

The compiler puts the lambda body into `private static final MlGraphicsLayer$lambda$0$0(F, GraphicsLayerScope)` with lines 62, 63, 64. The outer `MlGraphicsLayer` has lines 59, 60, 61 and 66 (plus inlined lines). The two methods share no line. Line 64 holds only `GETSTATIC Unit.INSTANCE; ARETURN`, so `ClosingBracesFilter` drops it everywhere; that leaves 62 and 63, the two missed lines in the XML.

**1. Test run.** `IntellijIntegration.createIntellijArgs` (kover-jvm-agent) passes only `-exclude` with the class excludes from `instrumentation { excludedClasses }` to the IntelliJ agent, never `-excludeAnnotations`, although its own doc comment lists that block. Without annotation excludes, the agent instruments `MlGraphicsLayer$lambda$0$0` like any other method, and the binary report holds lines 62 and 63 for `repro/MultilineLambdasKt`.

**2. Report: analysing the classes with the filters.** `Aggregator.getProjectData` first builds the class structure from the class files, now with `excludeAnnotations` from `annotatedBy("*Composable*")`:

- `MlGraphicsLayer` is `@Composable`. `AnnotationIgnoredMethodFilter` opens an ignore section for its body, and every line created there (59, 60, 61, 66) goes to the class's ignored lines (`InstrumentationData.onIgnoredLine`, then `ProjectContext.addIgnoredLines`). That happens for Kotlin classes only.
- `MlGraphicsLayer$lambda$0$0` never gets that far. `KotlinLocalFunctionInsideIgnoredMethodFilter` is a `MethodFilter`, and `InstrumentationVisitor.visitMethod` asks the method filters before any line filter runs. The filter finds the outer method `MlGraphicsLayer` registered as excluded and returns `true`, so the lambda method is skipped completely. Lines 62 and 63 are neither created in the structure nor added to the ignored lines.

So the lambda is excluded by being left out, not by being marked as excluded.

**3. Report: merging the binary report.** For the agent's data, `getProjectData` calls `context.dropIgnoredLines(data)` and then `mergeHits(projectData, data)`:

- `dropIgnoredLines` sets the ignored lines 59, 60, 61 and 66 to `null` in the agent's data. Lines 62 and 63 aren't on that list and stay.
- `mergeHits` skips only classes missing from the structure. `MultilineLambdasKt` is there, so `ClassData.merge` → `mergeLines` runs. For every line of the agent's data that the structure lacks, it creates `new LineData(line, methodSignature)` with the lambda's signature and registers that signature. Lines 62 and 63 are back, with the hits the agent recorded, which are zero in the reproducer.

## Why the other cases behave differently

- **One-line lambda** (`GraphicsLayerLambda`): its only line is also a line of the outer method, so it is on the ignored list and `dropIgnoredLines` removes it before the merge.
- **Class not loaded by any test:** Kover runs the agent with `CALCULATE_FOR_UNLOADED_CLASSES = false`, so the binary report holds nothing for that class and there is nothing to merge.
- **`-Xlambdas=class`:** the lambda is its own class, which the filtered structure doesn't contain (`FilteredMethodStorage.isOuterClassRegistered`), and `mergeHits` skips data of classes missing from the structure.

## Kover, the engine, or both

Both are involved, but the defect is in the engine. Step 3 restores lines that step 2 excluded, whatever recorded the binary report. I reported it there as [IDEA-397382](https://youtrack.jetbrains.com/issue/IDEA-397382). Kover only triggers it, by building reports with annotation filters from data recorded without them.

I don't think passing the report's `annotatedBy` excludes to the agent is a general fix on the Kover side. A binary report can feed several report variants with different filters (`KoverCurrentProjectVariantsConfig.copyVariant`: "useful when you have a single variant with coverage information but want to apply different filters for it"). So the agent can't know which annotations to skip. Fixing the merge in the engine would cover every runner. Until then, the workaround in the issue (`-Xlambdas=class` plus `classes("*.ComposableSingletons\$*")`) avoids the leak.

## Confirmed with a debugger

I attached a JDI tracer ([`tools/jdi/KoverMergeTracer.java`](https://github.com/lukaszkalnik/KoverComposableLambdaCoverageBug/blob/main/tools/jdi/KoverMergeTracer.java)) to `./gradlew --no-daemon -Dorg.gradle.debug=true clean :lib:koverXmlReportDebug --rerun-tasks -PloadComposables`. It logs only what concerns `repro.MultilineLambdasKt`. Full output: [`results/trace-base.txt`](https://github.com/lukaszkalnik/KoverComposableLambdaCoverageBug/blob/main/results/trace-base.txt). Condensed:

```
KotlinLocalFunctionInsideIgnoredMethodFilter.shouldIgnore(MlGraphicsLayer(F…Composer;I)V) returned false
KotlinLocalFunctionInsideIgnoredMethodFilter.shouldIgnore(MlGraphicsLayer$lambda$0$0(F…GraphicsLayerScope;)Lkotlin/Unit;) returned true
ProjectContext.addIgnoredLines(repro.MultilineLambdasKt, [… 56, 59, 60, 61, 66, 69, …])      <- no 62, 63
ProjectContext.dropIgnoredLines(ClassData#27859 = filtered structure)
      lines before: 59, 60, 61, 66 MlGraphicsLayer(…)                                         <- no 62, 63
ProjectContext.dropIgnoredLines(ClassData#27925 = agent data)
      lines before: 59, 60, 61, 66 MlGraphicsLayer(…); 62, 63 MlGraphicsLayer$lambda$0$0(…) hits=0
Aggregator.mergeHits
ClassData#27859.mergeLines(agent data)
      structure before: (nothing in lines 55-70)
      agent data:       62, 63 MlGraphicsLayer$lambda$0$0(…) hits=0
ClassData#27859.mergeLines returned
      structure after:  62, 63 MlGraphicsLayer$lambda$0$0(…) hits=0
```

The XML report of the same run has `MlGraphicsLayer$lambda$0$0` with `LINE missed="2"` (lines 62 and 63).
