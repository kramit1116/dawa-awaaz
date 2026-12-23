plugins { id("com.android.application") }

android {
    namespace = "dawa.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "dawa.awaaz"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        release {
            // Signed with the build machine's debug key, so that the file installs. See README.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        abortOnError = true
        textReport = true
        // Hindi and English are chosen inside the app, from one file, not by the phone's language.
        disable += "SetTextI18n"
    }
}

dependencies {
    implementation(project(":core"))
    // Only for tests on an emulator: the app itself uses nothing but Android and Kotlin.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("junit:junit:4.13.2")
}
