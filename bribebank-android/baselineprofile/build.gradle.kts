plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

/*
 * Generates the app's baseline profile on a connected phone:
 *   adb reverse tcp:3040 tcp:3040   (local API from bribebank-android/dev)
 *   ./gradlew :app:generateBaselineProfile \
 *     -Pandroid.testInstrumentationRunnerArguments.bbUser=<kid username> \
 *     -Pandroid.testInstrumentationRunnerArguments.bbPassword=<password>
 * The result lands in app/src/release/generated/baselineProfiles and is committed.
 */
android {
    namespace = "com.homeflixlab.bribebank.baselineprofile"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 35
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
