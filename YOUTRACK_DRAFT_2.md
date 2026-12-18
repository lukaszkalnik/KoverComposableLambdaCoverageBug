# Coverage: lambdas of a method with a mangled name are not excluded together with the annotation-excluded method

> Filed as https://youtrack.jetbrains.com/issue/IDEA-397392 (summary: this heading, description: everything below this note).

**Project:** IDEA · **Subsystem:** Java. Code Coverage · Related to IDEA-397382 (a different cause and fix) · Kover issues: [Kotlin/kotlinx-kover#848](https://github.com/Kotlin/kotlinx-kover/issues/848) (this case), [Kotlin/kotlinx-kover#847](https://github.com/Kotlin/kotlinx-kover/issues/847)

**Affected engine versions:** intellij-coverage 1.0.765 (through Kover 0.9.11) and 1.0.777, the latest release, with all engine classes of the agent and the reporter at that version (`results/engine777-full-*.xml`).

## Problem

A Kotlin function with an inline class parameter is compiled with a mangled name, e.g. `MangledLambdas-8Feqmps`, and its lambdas as `MangledLambdas_8Feqmps$lambda$0$0`, with `_` instead of `-`. When the function is excluded by annotation (`excludeAnnotations`), its lambdas are not excluded with it, and the function itself shows up in the report:

- lines only a lambda has are reported, e.g. the body of a multi-line `Modifier.graphicsLayer { }`;
- a line a lambda shares with the excluded function stays in the report under the excluded function's signature.

This happens whether or not the class was loaded during the test run. For Jetpack Compose, it affects every `@Composable` function with a parameter such as `Dp`, `Offset` or `Color`.

## Reproducer

`lib/src/main/java/repro/MangledLambdas.kt` in https://github.com/lukaszkalnik/KoverComposableLambdaCoverageBug, run through Kover 0.9.11 with `annotatedBy("*Composable*")`:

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

`results/mangled-noload.xml` (no test loads the class) and `results/mangled-load.xml` both contain `MangledLambdas_8Feqmps$lambda$0$0` with lines 21 and 22, and `MangledLambdas-8Feqmps` with line 24.

## Cause (1.0.765 sources)

`KotlinLocalFunctionInsideIgnoredMethodFilter` cuts the lambda's name at each `$` and asks `FilteredMethodStorage.isMethodNameRegistered(className, "MangledLambdas_8Feqmps", …)`, but the excluded method is registered as `MangledLambdas-8Feqmps`. So the lambdas are instrumented like any other method. Their lines are created outside an ignore section, so `InstrumentationData.createLineData` takes a line they share with the excluded method off the ignored lines again; the `LineData` of that line was created first by the excluded method and keeps its signature.

## Expected

The lambdas of an excluded method are excluded with it, also when the method's name is mangled.

## Possible fix

In `KotlinLocalFunctionInsideIgnoredMethodFilter`, also match the prefix against the registered names with `-` replaced by `_`.

## Not verified

Reproduced through Kover only, which passes annotation excludes to the reporter, not to the agent. The agent uses the same filter, so a runner which passes them to the agent is likely affected as well.
