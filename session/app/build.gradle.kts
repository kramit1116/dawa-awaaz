// Compiles the app's own sources against a full Android jar and runs them with Robolectric, so that
// screens can be driven and photographed where there is no Android SDK. CI builds the real app.
plugins { kotlin("jvm") }

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

val androidAll = "org.robolectric:android-all:16-robolectric-13921718-2"

dependencies {
    implementation(project(":core"))
    compileOnly(androidAll)
    testImplementation(androidAll)
    testImplementation("org.robolectric:robolectric:4.18.1") {
        exclude(group = "androidx.test")
        exclude(group = "androidx.test.espresso")
        exclude(group = "androidx.test.ext")
    }
    testImplementation("junit:junit:4.13.2")
}

sourceSets.main { kotlin.srcDir(rootDir.resolve("../app/src/main/kotlin")) }

tasks.test {
    maxHeapSize = "2g"
    jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED", "--add-opens=java.base/java.lang=ALL-UNNAMED", "--add-opens=java.base/java.util=ALL-UNNAMED")
    systemProperty("results.dir", rootDir.resolve("../results").path)
    systemProperty("shots.dir", layout.buildDirectory.dir("shots").get().asFile.path)
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
