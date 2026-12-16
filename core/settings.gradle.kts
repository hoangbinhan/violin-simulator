// Lets the pure-Kotlin core be built and tested on its own (no Android SDK needed):
//   cd core && gradle test
// When building the whole app from the repo root, this file is ignored.
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
    plugins {
        id("org.jetbrains.kotlin.jvm") version "2.1.0"
    }
}
dependencyResolutionManagement {
    repositories { mavenCentral() }
}
rootProject.name = "core"
