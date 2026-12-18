# Reporter: lines of Kotlin local functions inside an annotation-excluded method come back when agent data is merged

> Filed as https://youtrack.jetbrains.com/issue/IDEA-397382 (summary: this heading, description: everything below this note), with Affected versions 2026.2.3 (262.10968.63) and 2026.3.2 (263.9005.84).

**Project:** IDEA · **Subsystem:** Java. Code Coverage · Forwarded from https://github.com/Kotlin/kotlinx-kover/issues/847

**Affected engine versions:** intellij-coverage 1.0.765 (through Kover 0.9.11) and 1.0.777, the latest release, with all engine classes of the agent and the reporter at that version (`results/engine777-full-load.xml`). IntelliJ IDEA 2026.3.2 (IU-263.9005.84) bundles the same engine classes as 1.0.777 (`ClassData`, `InstrumentationVisitor` and `KotlinLocalFunctionInsideIgnoredMethodFilter` are byte-identical), but the bug was not tested with the IDE's own coverage runner.

## Problem

When the report is built with annotation excludes (`excludeAnnotations`) from a binary report which the agent recorded **without** them, the lines of Kotlin lambdas / local functions compiled as `private static final Outer$lambda$…` methods inside an excluded method reappear as uncovered. Only lines which the lambda doesn't share with its outer method come back, and only for classes that were loaded during the test run. For classes that weren't loaded, the result is correct.

This is how Kover uses the engine: its test-time agent gets class excludes only, and `annotatedBy(…)` filters are applied when the report is built (`Aggregator`). With `annotatedBy("*Composable*")`, every multi-line lambda inside a Jetpack Compose `@Composable` function is reported as uncovered as soon as any test loads the file's class. That includes lambda methods annotated `@Composable` themselves, e.g. a content lambda passed to a non-inline composable.

## Reproducer

https://github.com/lukaszkalnik/KoverComposableLambdaCoverageBug (Android library; Kover 0.9.11 with engine 1.0.765; the same result with all engine classes at 1.0.777). `tools/run.sh base -PloadComposables` shows the leak; `results/base.txt` lists the leaked methods, e.g.:

```kotlin
@Composable
fun MlGraphicsLayer(a: Float) {
    Box(
        modifier = Modifier.graphicsLayer {
            alpha = a
            scaleX = a
        },
    )
}
```

```xml
<method name="MlGraphicsLayer$lambda$0$0" desc="(FLandroidx/compose/ui/graphics/GraphicsLayerScope;)Lkotlin/Unit;">
<counter type="LINE" missed="2" covered="0"/>
</method>
```

`GraphicsLayerLambda$lambda$0$0` from the same code with the lambda on one line (`Modifier.graphicsLayer { alpha = a }`) stays excluded, because its only line is also a line of the excluded outer method.

## Cause (1.0.765 sources)

1. `Aggregator.getProjectData` analyses the class files with the annotation filters. `KotlinLocalFunctionInsideIgnoredMethodFilter` is a `MethodFilter`, so `InstrumentationVisitor.shouldInstrumentMethod` skips the lambda method completely: its lines are neither created nor recorded as ignored lines. Only lines visited inside an ignore section, i.e. the body of the annotated method itself, reach `ProjectContext.addIgnoredLines`. The method filters run before the filter chain, so this also applies to a lambda method which carries the excluded annotation itself; `AnnotationIgnoredMethodFilter` never sees it.
2. The agent's data is then merged: `context.dropIgnoredLines(data)` removes only the outer method's lines, and `ClassData.mergeLines` creates every remaining line which the filtered structure lacks, with the lambda's method signature.

A lambda compiled as a class (`-Xlambdas=class`) is not affected: `FilteredMethodStorage.isOuterClassRegistered` excludes the whole class, and `Aggregator.mergeHits` skips data of classes missing from the filtered structure.

## Expected

The lambdas of an excluded method are excluded whether or not the class was loaded during the test run.

## Possible fixes

- When a method filter skips a method, register its lines as ignored lines of the class, so that `dropIgnoredLines` removes them from the merged data, or
- let `ClassData.mergeLines` skip lines which the filtered structure of a class analysed with filters doesn't contain.

## Not verified

The bug was reproduced through Kover only, not with the engine's API directly or with IntelliJ IDEA's own coverage runner. The agent itself accepts `-excludeAnnotations` (`CoverageArgs`), so a runner which passes annotation excludes at test time may not be affected.
