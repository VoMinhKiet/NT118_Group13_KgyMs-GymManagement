
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

val personalPlanEmulatorTests = providers.gradleProperty("personalPlanEmulatorTests").orNull == "true"
val memberIntegrationEmulatorTests = providers.gradleProperty("memberIntegrationEmulatorTests").orNull == "true"
val memberRemotePhotos = providers.gradleProperty("memberRemotePhotos").map { it.toBooleanStrict() }.orElse(true).get()
val nutritionRemotePhotos = providers.gradleProperty("nutritionRemotePhotos").map { it.toBooleanStrict() }.orElse(memberRemotePhotos).get()
val nutritionIntakeSync = providers.gradleProperty("nutritionIntakeSync").map { it.toBooleanStrict() }.orElse(false).get()
val nutritionCalendarSync = providers.gradleProperty("nutritionCalendarSync").map { it.toBooleanStrict() }.orElse(false).get()
require(!(personalPlanEmulatorTests && memberIntegrationEmulatorTests)) {
    "Select one emulator test build type."
}

android {
    namespace = "com.kgyms.app"

    // Dữ liệu giả dùng chung cho unit test và UI test, không nằm trong app.
    sourceSets {
        getByName("test").kotlin.directories.add("src/sharedTest/java")
        getByName("androidTest").kotlin.directories.add("src/sharedTest/java")
    }

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.kgyms.app"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("boolean", "BOB_CHAT_ENABLED", "true")
        buildConfigField("boolean", "NUTRITION_REMOTE_PHOTOS", nutritionRemotePhotos.toString())
        buildConfigField("boolean", "EXERCISE_REMOTE_PHOTOS", memberRemotePhotos.toString())
        buildConfigField("boolean", "NUTRITION_INTAKE_SYNC", nutritionIntakeSync.toString())
        buildConfigField("boolean", "NUTRITION_CALENDAR_SYNC", nutritionCalendarSync.toString())

        testInstrumentationRunner = if (memberIntegrationEmulatorTests) {
            "com.kgyms.app.integration.MemberEmulatorRunner"
        } else {
            "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    buildTypes {
        create("personalPlanEmulator") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".personalplanemu"
            versionNameSuffix = "-personal-plan-emulator"
            matchingFallbacks += listOf("debug")
            // Gemini is a cloud service and has no local endpoint in these fixtures.
            buildConfigField("boolean", "BOB_CHAT_ENABLED", "false")
            buildConfigField("boolean", "NUTRITION_REMOTE_PHOTOS", "false")
            buildConfigField("boolean", "EXERCISE_REMOTE_PHOTOS", "false")
            buildConfigField("boolean", "NUTRITION_INTAKE_SYNC", "false")
            buildConfigField("boolean", "NUTRITION_CALENDAR_SYNC", "false")
        }
        create("memberIntegrationEmulator") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".memberintegrationemu"
            versionNameSuffix = "-member-integration-emulator"
            matchingFallbacks += listOf("debug")
            buildConfigField("boolean", "BOB_CHAT_ENABLED", "false")
            buildConfigField("boolean", "NUTRITION_REMOTE_PHOTOS", "false")
            buildConfigField("boolean", "EXERCISE_REMOTE_PHOTOS", "false")
            buildConfigField("boolean", "NUTRITION_INTAKE_SYNC", "false")
            buildConfigField("boolean", "NUTRITION_CALENDAR_SYNC", "false")
        }
        release {
            optimization {
                enable = false
            }
        }
    }
    testBuildType = when {
        memberIntegrationEmulatorTests -> "memberIntegrationEmulator"
        personalPlanEmulatorTests -> "personalPlanEmulator"
        else -> "debug"
    }

    // Both emulator build types use the debug App Check provider implementation.
    sourceSets {
        getByName("personalPlanEmulator").kotlin.directories.add("src/debug/java")
        getByName("memberIntegrationEmulator").kotlin.directories.add("src/debug/java")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// The isolated variant supplies demo FirebaseOptions itself; never generate production options for it.
tasks.matching {
    it.name in setOf("processPersonalPlanEmulatorGoogleServices", "processMemberIntegrationEmulatorGoogleServices")
}.configureEach { enabled = false }

dependencies {
    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation("androidx.compose.material:material-icons-core")
    // Gemini AI - Firebase AI Logic
    implementation("com.google.firebase:firebase-ai")

    // Firebase App Check - chỉ dùng để debug
    debugImplementation("com.google.firebase:firebase-appcheck-debug")
    add("personalPlanEmulatorImplementation", "com.google.firebase:firebase-appcheck-debug")
    add("memberIntegrationEmulatorImplementation", "com.google.firebase:firebase-appcheck-debug")
    // Release requests need a production App Check token for Firebase AI Logic.
    implementation("com.google.firebase:firebase-appcheck-playintegrity")

    // Android Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")

    // Android Splash Screen
    implementation("androidx.core:core-splashscreen:1.2.0")

    // Firebase BoM
    implementation(platform(libs.firebase.bom))

    // Firebase Authentication
    implementation(libs.firebase.auth)

    // Firebase Realtime Database
    implementation(libs.firebase.database)

    // Firebase Cloud Messaging: nhận push thanh toán, nhắc hết hạn, tin phòng tập
    implementation(libs.firebase.messaging)

    // Firebase Storage

    // QR: CameraX + ML Kit để quét, ZXing để vẽ mã VietQR
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.zxing.core)

    // Google Sign-In with Credential Manager
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Unit tests
    testImplementation(libs.junit)

    // Android tests
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    // Debug tools
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    add("personalPlanEmulatorImplementation", libs.androidx.compose.ui.test.manifest)
    add("memberIntegrationEmulatorImplementation", libs.androidx.compose.ui.test.manifest)
}
