# Lambdas of an `annotatedBy`-excluded function with an inline class parameter are reported, and so is the function

> Filed as https://github.com/Kotlin/kotlinx-kover/issues/848 (title: this heading, body: everything below this note).

**This is an engine bug, with nothing to change in Kover:** the fix belongs in the IntelliJ coverage engine, reported as [IDEA-397392](https://youtrack.jetbrains.com/issue/IDEA-397392). For Kover it is only a matter of updating to an engine version with the fix. This issue tracks that, for Kover users who run into it.

## Describe the bug

With `filters { excludes { annotatedBy("*Composable*") } }`, a composable with an inline class parameter, e.g. `Dp`, `Offset` or `Color`, isn't fully excluded. Kotlin compiles it with a mangled name such as `MangledLambdas-8Feqmps` and its lambdas as `MangledLambdas_8Feqmps$lambda$0$0`, with `_` instead of `-`. The report then contains:

- the lines of its lambdas which the composable doesn't share, e.g. the body of a multi-line `Modifier.graphicsLayer { }`;
- the composable itself, with each line it shares with one of these lambdas, e.g. a one-line `drawBehind { }`.

Unlike #847, this happens whether or not a test loads the class.

## Expected behavior

The composable and all of its lambdas are excluded.

## Reproducer

Project: https://github.com/lukaszkalnik/KoverComposableLambdaCoverageBug, file [`MangledLambdas.kt`](https://github.com/lukaszkalnik/KoverComposableLambdaCoverageBug/blob/main/lib/src/main/java/repro/MangledLambdas.kt). `tools/run.sh mangled-noload` runs it without a test loading the class, `tools/run.sh mangled-load -PloadComposables` with one; the reports are in `results/mangled-*.xml`.

```kotlin
@Composable
fun MangledLambdas(size: Dp) {               // compiled as MangledLambdas-8Feqmps
    Box(
        modifier = Modifier
            .graphicsLayer {                 // MangledLambdas_8Feqmps$lambda$0$0
                alpha = 0.5f
                translationX = size.value
            }
            .drawBehind { drawRect(Color.Red) },   // MangledLambdas_8Feqmps$lambda$1$0
    )
}
```

Same versions as #847: Kover 0.9.11 (IntelliJ engine 1.0.765), AGP 9.5.3, Kotlin 2.5.0, Compose BOM 2026.12.00. With all engine classes at 1.0.777, the latest release, the result is the same. Kover ships the engine inside `kover-jvm-agent`, which also sits on the buildscript classpath, so that check needs a copy of this jar with the 1.0.777 classes; see the reproducer's README.

## Actual behavior

Both reports contain:

```xml
<method name="MangledLambdas_8Feqmps$lambda$0$0" desc="(FLandroidx/compose/ui/graphics/GraphicsLayerScope;)Lkotlin/Unit;">
<counter type="LINE" missed="2" covered="0"/>
</method>
<method name="MangledLambdas-8Feqmps" desc="(FLandroidx/compose/runtime/Composer;I)V">
<counter type="LINE" missed="1" covered="0"/>
</method>
```

with lines 21 and 22 (the `graphicsLayer` body) and line 24 (the `drawBehind` line) in `<sourcefile name="MangledLambdas.kt">`.

## Cause

In the engine's `KotlinLocalFunctionInsideIgnoredMethodFilter`, which cuts the lambda's name at each `$` and asks `FilteredMethodStorage.isMethodNameRegistered` whether that prefix is an excluded method: the prefix is `MangledLambdas_8Feqmps`, the excluded method is registered as `MangledLambdas-8Feqmps`. So the lambdas are never skipped, and a line they share with the composable is taken off its ignored lines again. Kover only passes the `annotatedBy` patterns to the engine, which makes this decision on its own, so the fix belongs in the engine: [IDEA-397392](https://youtrack.jetbrains.com/issue/IDEA-397392).

## Workaround

The one from #847 helps here as well: with `-Xlambdas=class` and `classes("*.ComposableSingletons\$*")`, neither the lambdas nor the composable are reported (`results/workaround.xml`). It changes the bytecode of the whole module, though.
