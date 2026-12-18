# Comment on IDEA-397382

> Posted as a comment on https://youtrack.jetbrains.com/issue/IDEA-397382 on 2026-12-18 (text: everything below this note).

A step-by-step trace for one method of the reproducer, from the 1.0.765 sources and the reproducer's bytecode, confirmed with a debugger attached to the Kover report build. The tracer is `tools/jdi/KoverMergeTracer.java` in the reproducer; its output is `results/trace-base.txt` (https://github.com/lukaszkalnik/KoverComposableLambdaCoverageBug/blob/main/results/trace-base.txt).

```kotlin
59  fun MlGraphicsLayer(a: Float) {        // @Composable, excluded via excludeAnnotations
60      Box(
61          modifier = Modifier.graphicsLayer {
62              alpha = a
63              scaleX = a
64          },
65      )
66  }
```

Bytecode: `MlGraphicsLayer` has lines 59, 60, 61, 66 (plus inlined lines); `private static final MlGraphicsLayer$lambda$0$0(F, GraphicsLayerScope)` has lines 62, 63, 64. Line 64 holds only `GETSTATIC Unit.INSTANCE; ARETURN` and is dropped by `ClosingBracesFilter`, both in the agent and in the reporter.

**Agent (no `-excludeAnnotations`):** instruments the lambda method normally. The binary report holds lines 62 and 63 for `repro/MultilineLambdasKt`.

**Reporter, `Aggregator.getProjectData`, analysis with `excludeAnnotations`:**

1. `MlGraphicsLayer`: `AnnotationIgnoredMethodFilter.visitCode` sets the ignore section; `InstrumentationData.createLineData` → `onIgnoredLine` collects 59, 60, 61, 66 (Kotlin class); `InstrumentationVisitor.visitEnd` → `ProjectContext.addIgnoredLines`.
2. `MlGraphicsLayer$lambda$0$0`: `InstrumentationVisitor.shouldInstrumentMethod` asks `KotlinLocalFunctionInsideIgnoredMethodFilter` first. It finds `MlGraphicsLayer` registered as excluded in `FilteredMethodStorage` and returns `true`, so `visitMethod` returns without the enumerator or any line filter. Lines 62 and 63 are not created, and not added to the ignored lines.
3. `context.dropLineMappings(projectData)` nulls 59, 60, 61, 66 in the structure.

**Reporter, merging the binary report:**

4. `context.dropIgnoredLines(data)` nulls 59, 60, 61, 66 in the agent's data; 62 and 63 stay.
5. `mergeHits` finds `repro/MultilineLambdasKt` in the structure and calls `ClassData.merge` → `mergeLines`. For 62 and 63, `myLinesArray[i] == null`, so it creates `new LineData(62/63, "MlGraphicsLayer$lambda$0$0(FL…GraphicsLayerScope;)Lkotlin/Unit;")` and `registerMethodSignature`. The report now has the lambda method with two missed lines.

A one-line lambda doesn't leak because its line is also a line of the outer method and is removed in step 4. A class that wasn't loaded doesn't leak because Kover starts the agent with the unloaded-classes flag off (`CALCULATE_FOR_UNLOADED_CLASSES = false` in kover-jvm-agent), so there's nothing to merge in step 5. A lambda compiled as a class doesn't leak because `mergeHits` skips classes missing from the structure.

The gap: a method skipped by a `MethodFilter` leaves no trace that step 4 or 5 can see. Recording the skipped method's lines as ignored (or letting `mergeLines` skip lines unknown to a structure analysed with filters) would close it, for Kover and any other runner that applies annotation filters only at report time. Kover can't easily pass the filters to the agent instead, because one binary report may feed several report variants with different filters.
