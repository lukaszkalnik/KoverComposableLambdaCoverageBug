# Lambdas inside methods excluded by `annotatedBy` reappear in the report when a test loads the class

> Filed as https://github.com/Kotlin/kotlinx-kover/issues/847 (title: this heading, body: everything below this note).

## Describe the bug

With `filters { excludes { annotatedBy("*Composable*") } }`, Kotlin lambdas compiled as `private static final Foo$lambda$…` methods (the default `-Xlambdas=indy`) inside an excluded `@Composable` function show up in the report as uncovered, but only:

- if a test **loads the class** during the test run (any test, it doesn't need to call the composable; a Robolectric test which renders it behaves the same), and
- for the lambda's lines which **don't share a line number** with its excluded outer function, e.g. the body lines of a multi-line `Modifier.graphicsLayer { … }`.

A class which no test loads is reported correctly: all of these lambdas are excluded. This happens even for lambda methods which carry the excluded annotation themselves, e.g. a `@Composable` content lambda `Foo$lambda$0(…, Composer, int)` passed to a non-inline composable.

## Expected behavior

The lambdas of an excluded method are excluded whether or not a test loaded the class, as they are for an unloaded class.

## Reproducer

Project: https://github.com/lukaszkalnik/KoverComposableLambdaCoverageBug — `tools/run.sh base -PloadComposables` shows the leak, `tools/run.sh workaround -PloadComposables -PlambdasClass -PexcludeSingletons` the workaround. Each run lists the methods of the XML report in `results/<label>.txt`; the README lists all switches.

Android library, AGP 9.5.3 (built-in Kotlin), Kotlin 2.5.0, Compose BOM 2026.12.00, Gradle 9.9.4, JDK 21, Kover 0.9.11 (IntelliJ engine 1.0.765). With all engine classes at 1.0.777, the latest release, the result is the same. Kover ships the engine inside `kover-jvm-agent`, which also sits on the buildscript classpath, so that check needs a copy of this jar with the 1.0.777 classes; see the reproducer's README.

```kotlin
kover {
    reports {
        filters {
            excludes {
                annotatedBy("*Composable*")
            }
        }
    }
}
```

```kotlin
val LocalFlag = compositionLocalOf { false }

@Composable
fun MlGraphicsLayer(a: Float) {
    Box(
        modifier = Modifier.graphicsLayer {
            alpha = a
            scaleX = a
        },
    )
}

@Composable
fun GraphicsLayerLambda(a: Float) {
    Box(
        modifier = Modifier.graphicsLayer { alpha = a },
    )
}
```

A unit test which only loads the class (`requireNotNull(LocalFlag)`), then `./gradlew koverXmlReportDebug`.

## Actual behavior

Without the test loading the class, neither lambda is in the report. With it, `reportDebug.xml` contains:

```xml
<method name="MlGraphicsLayer$lambda$0$0" desc="(FLandroidx/compose/ui/graphics/GraphicsLayerScope;)Lkotlin/Unit;">
<counter type="INSTRUCTION" missed="2" covered="0"/>
<counter type="BRANCH" missed="0" covered="0"/>
<counter type="LINE" missed="2" covered="0"/>
</method>
```

`GraphicsLayerLambda$lambda$0$0`, whose only line is shared with `GraphicsLayerLambda`, stays excluded. The same holds for `onSizeChanged { }`, `offset { }`, `drawWithContent { }`, callback lambdas and `@Composable` content lambdas which capture a value. A lambda in non-UI code (`compositionLocalOf { false }`, `viewModelScope.launch { }`) is reported correctly in all cases.

## Cause (from reading the 1.0.765 sources)

1. Kover's test-time agent receives class excludes only. `kover-jvm-agent`'s `IntellijIntegration.createIntellijArgs` never adds a `-excludeAnnotations` block, so the `.ic` file holds the lambda methods with their lines.
2. At report time, `Aggregator.getProjectData` first analyses the class files with the annotation filters. There, `KotlinLocalFunctionInsideIgnoredMethodFilter` is a `MethodFilter`, so `InstrumentationVisitor.shouldInstrumentMethod` skips the lambda method completely. Its lines are not created, and also not recorded as ignored lines (only lines visited inside an ignore section, i.e. the body of the annotated method itself, go to `ProjectContext.addIgnoredLines`). Because the method filters run before the filter chain, this also applies to a lambda method annotated `@Composable` itself: `AnnotationIgnoredMethodFilter` never sees it.
3. Then the `.ic` data is merged: `context.dropIgnoredLines(data)` removes only the outer method's lines, and `ClassData.mergeLines` creates every remaining line which the filtered structure lacks, with the lambda's method signature. The lambda-only lines are back.

A lambda compiled as a class (`-Xlambdas=class`) is not affected: `FilteredMethodStorage.isOuterClassRegistered` excludes the whole class, and `Aggregator.mergeHits` skips `.ic` data of classes missing from the filtered structure.

Possible fixes: let method filters register the skipped method's lines as ignored (or let `mergeLines` skip lines unknown to the filtered structure of a class analysed with filters), and/or pass annotation excludes from the report filters to the test-time agent.

The first fix belongs to the IntelliJ coverage engine, whose GitHub repository (JetBrains/intellij-coverage) doesn't take issues. I reported that part in YouTrack as [IDEA-397382](https://youtrack.jetbrains.com/issue/IDEA-397382/Reporter-lines-of-Kotlin-local-functions-inside-an-annotation-excluded-method-come-back-when-agent-data-is-merged).

## Workaround

`-Xlambdas=class` plus `classes("*.ComposableSingletons\$*")` in the excludes. The class exclude is needed because with class lambdas, the getters `ComposableSingletons$FooKt.getLambda$…` (one line each, not annotated) appear in the report. This changes the bytecode of the whole module, though.

## Environment

- Kover Gradle plugin 0.9.11 (latest release on 2026-12-17), IntelliJ coverage 1.0.765
- AGP 9.5.3, Kotlin 2.5.0, Compose compiler plugin 2.5.0, Compose BOM 2026.12.00
- Gradle 9.9.4, JDK 21 (Azul), macOS
