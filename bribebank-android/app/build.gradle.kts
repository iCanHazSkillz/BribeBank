plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.screenshot)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.baselineprofile)
}

// app/google-services.json is git-ignored and optional: without it the build only warns, and
// the app runs with push and crash reporting off.
googleServices {
    missingGoogleServicesStrategy = com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy.WARN
}

/*
 * Version: `-Pbribebank.version=2.0.1` (CI passes the tag); the code follows from it unless
 * `-Pbribebank.versionCode=` says otherwise. Release candidates count up to the release, so
 * each upload to Play has a higher code: 2.0.0-rc1 -> 2000001, 2.0.0-rc2 -> 2000002,
 * 2.0.0 -> 2000099, 2.0.1 -> 2000199.
 */
val appVersion: String = providers.gradleProperty("bribebank.version").getOrElse("2.0.0")
val appVersionCode: Int = providers.gradleProperty("bribebank.versionCode").orNull?.toInt() ?: run {
    val (major, minor, patch) = appVersion.substringBefore('-').split('.').map { it.toInt() }
    val candidate = Regex("""-rc(\d+)$""").find(appVersion)?.groupValues?.get(1)?.toInt()
    require(candidate == null || candidate in 1..98) { "release candidates run from rc1 to rc98" }
    major * 1_000_000 + minor * 10_000 + patch * 100 + (candidate ?: 99)
}

/*
 * Release signing with the Play upload key. Nothing about it is in the repo: the values come
 * from environment variables (CI secrets) or Gradle properties in ~/.gradle/gradle.properties.
 * Without them the release build is unsigned (fine for checking that it builds).
 */
fun signingValue(name: String): String? =
    providers.environmentVariable(name).orNull ?: providers.gradleProperty(name).orNull
val uploadKeystore = signingValue("BRIBEBANK_UPLOAD_KEYSTORE")?.let(::file)?.takeIf { it.exists() }

/*
 * Firebase is set up from app/google-services.json when it's there. The google-services plugin
 * turns it into resources (Crashlytics needs those); its values also become BuildConfig fields
 * per variant, which the app checks to know whether push is on (the debug build has its own
 * package name, so the file needs a client for both).
 */
val firebaseClients: Map<String, Map<String, String>> = run {
    val file = file("google-services.json")
    if (!file.exists()) return@run emptyMap()
    @Suppress("UNCHECKED_CAST")
    val json = groovy.json.JsonSlurper().parse(file) as Map<String, Any?>
    val project = json["project_info"] as Map<String, Any?>
    (json["client"] as List<Map<String, Any?>>).associate { client ->
        val info = client["client_info"] as Map<String, Any?>
        val pkg = (info["android_client_info"] as Map<String, Any?>)["package_name"] as String
        val key = ((client["api_key"] as List<Map<String, Any?>>).first())["current_key"] as String
        pkg to mapOf(
            "FIREBASE_APP_ID" to info["mobilesdk_app_id"] as String,
            "FIREBASE_API_KEY" to key,
            "FIREBASE_PROJECT_ID" to project["project_id"] as String,
            "FIREBASE_SENDER_ID" to project["project_number"] as String,
        )
    }
}
val firebaseReleaseConfigured: Boolean = "com.homeflixlab.bribebank" in firebaseClients

android {
    namespace = "com.homeflixlab.bribebank"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.homeflixlab.bribebank"
        minSdk = 31
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersion

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (uploadKeystore != null) {
            create("upload") {
                storeFile = uploadKeystore
                storePassword = signingValue("BRIBEBANK_UPLOAD_KEYSTORE_PASSWORD")
                keyAlias = signingValue("BRIBEBANK_UPLOAD_KEY_ALIAS")
                keyPassword = signingValue("BRIBEBANK_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // Crash reports only come from release builds.
            manifestPlaceholders["crashlyticsCollection"] = "false"
        }
        release {
            signingConfig = signingConfigs.findByName("upload")
            manifestPlaceholders["crashlyticsCollection"] = "true"
            // The R8 mapping goes to Crashlytics so release stack traces are readable; only
            // possible when Firebase is configured for the release package.
            configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
                mappingFileUploadEnabled = firebaseReleaseConfigured
            }
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    // Compose preview screenshot tests (src/screenshotTest): ./gradlew validateDebugScreenshotTest
    experimentalProperties["android.experimental.enableScreenshotTest"] = true

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents {
    onVariants { variant ->
        val values = firebaseClients[variant.applicationId.get()].orEmpty()
        listOf("FIREBASE_APP_ID", "FIREBASE_API_KEY", "FIREBASE_PROJECT_ID", "FIREBASE_SENDER_ID").forEach { name ->
            variant.buildConfigFields?.put(
                name,
                com.android.build.api.variant.BuildConfigField("String", "\"${values[name].orEmpty()}\"", "from google-services.json"),
            )
        }
    }
}

dependencies {
    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.androidx.compose.ui.tooling)

    // AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.datastore.preferences)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)

    // Navigation 3
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)

    // DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    // Kotlin
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Network
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.okhttp.sse)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Push (FCM), background work and home-screen widgets
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.crashlytics)
    implementation(libs.play.app.update.ktx)
    // Baseline profile (startup and main screens precompiled): ./gradlew :app:generateBaselineProfile
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // Unit tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.okhttp.mockwebserver)

    // Instrumented tests
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
