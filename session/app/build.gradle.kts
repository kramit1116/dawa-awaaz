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

// Robolectric reads the app's real manifest and assets. It has no compiled resources here, so the
// two references to them are taken out.
val robolectricConfig = tasks.register("robolectricConfig") {
    val source = rootDir.resolve("../app/src/main/AndroidManifest.xml")
    val assets = rootDir.resolve("../app/src/main/assets")
    val out = layout.buildDirectory.dir("robolectric")
    inputs.file(source)
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile
        val manifest = dir.resolve("AndroidManifest.xml")
        manifest.parentFile.mkdirs()
        manifest.writeText(
            source.readText()
                .replace("<manifest ", "<manifest package=\"dawa.app\" ")
                .replace("\${applicationId}", "dawa.app")
                .replace(Regex("""\s+android:(icon|label)="@[^"]*""""), ""),
        )
        dir.resolve("com/android/tools").mkdirs()
        dir.resolve("com/android/tools/test_config.properties").writeText(
            "android_merged_manifest=${manifest.absolutePath}\nandroid_merged_assets=${assets.absolutePath}\nandroid_custom_package=dawa.app\n",
        )
    }
}

sourceSets.test { resources.srcDir(robolectricConfig) }

tasks.test {
    maxHeapSize = "2g"
    jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED", "--add-opens=java.base/java.lang=ALL-UNNAMED", "--add-opens=java.base/java.util=ALL-UNNAMED")
    systemProperty("results.dir", rootDir.resolve("../results").path)
    systemProperty("shots.dir", layout.buildDirectory.dir("shots").get().asFile.path)
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
