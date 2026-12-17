pluginManagement {
    val koverVersion = providers.gradleProperty("koverVersion").orNull ?: "0.9.11"
    resolutionStrategy { eachPlugin { if (requested.id.id == "org.jetbrains.kotlinx.kover") useVersion(koverVersion) } }
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "kover-compose-repro"
include(":lib")
