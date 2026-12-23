// The real build, with the Android SDK (CI, or Android Studio). The cloud-session build is in session/.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "dawa-awaaz"
include(":core", ":app")
