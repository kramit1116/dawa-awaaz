// The build that runs in a cloud session and needs no Android SDK. The app's own build is at the root (CI).
pluginManagement {
    repositories { maven("https://maven-central.storage-download.googleapis.com/maven2/") }
    plugins { kotlin("jvm") version "2.4.10" }
}
dependencyResolutionManagement {
    repositories { maven("https://maven-central.storage-download.googleapis.com/maven2/") }
}
rootProject.name = "dawa-session"
include(":core")
project(":core").projectDir = file("../core")
include(":app")
