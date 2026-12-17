buildscript {
    providers.gradleProperty("engineVersion").orNull?.let { engine ->
        configurations.classpath {
            resolutionStrategy.eachDependency {
                if (requested.group == "org.jetbrains.intellij.deps" && requested.name.startsWith("intellij-coverage")) useVersion(engine)
            }
        }
    }
}

plugins {
    id("com.android.library") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.kotlinx.kover") apply false
}
