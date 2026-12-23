plugins { kotlin("jvm") version "2.4.10" }
repositories { maven("https://maven-central.storage-download.googleapis.com/maven2/") }
dependencies {
  compileOnly("org.robolectric:android-all:16-robolectric-13921718-2")
  testImplementation("org.robolectric:android-all:16-robolectric-13921718-2")
  testImplementation("org.robolectric:robolectric:4.18.1") { exclude(group="androidx.test"); exclude(group="androidx.test.espresso"); exclude(group="androidx.test.ext") }
  testImplementation("junit:junit:4.13.2")
}
tasks.test { testLogging { showStandardStreams=true; exceptionFormat=org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
 systemProperty("robolectric.dependency.repo.url","https://maven-central.storage-download.googleapis.com/maven2") }
