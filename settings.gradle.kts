pluginManagement {
    val koverVersion = providers.gradleProperty("koverVersion").orNull ?: "0.9.11"
    resolutionStrategy { eachPlugin { if (requested.id.id == "org.jetbrains.kotlinx.kover") useVersion(koverVersion) } }
    repositories {
        if (providers.gradleProperty("localEngine").isPresent) {
            // Maven local, only for a locally built coverage engine and a patched Kover agent (see README)
            mavenLocal {
                content {
                    includeGroup("org.jetbrains.intellij.deps")
                    includeVersion("org.jetbrains.kotlinx", "kover-jvm-agent", "0.9.11-patched")
                }
            }
        }
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories {
        if (providers.gradleProperty("localEngine").isPresent) {
            // Maven local, only for a locally built coverage engine and a patched Kover agent (see README)
            mavenLocal {
                content {
                    includeGroup("org.jetbrains.intellij.deps")
                    includeVersion("org.jetbrains.kotlinx", "kover-jvm-agent", "0.9.11-patched")
                }
            }
        }
        google()
        mavenCentral()
    }
}
// -PlocalEngine: the Kover plugin also has kover-jvm-agent on the buildscript classpath, and its copy of the engine classes
// shadows intellij-coverage-agent there, so the reporter filters with them. Swap it for the patched one too.
if (providers.gradleProperty("localEngine").isPresent) {
    gradle.rootProject {
        buildscript.configurations.named("classpath") {
            resolutionStrategy.eachDependency {
                if (requested.group == "org.jetbrains.kotlinx" && requested.name == "kover-jvm-agent") useVersion("${requested.version}-patched")
            }
        }
    }
}
rootProject.name = "kover-compose-repro"
include(":lib")
