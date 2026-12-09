plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.auralis.music"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.auralis.music"
        minSdk = 24
        targetSdk = 34
        versionCode = 5
        versionName = "1.0.5"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Jamendo API & Secondary Metadata Configuration
        buildConfigField("String", "JAMENDO_BASE_URL", "\"https://api.jamendo.com/v3.0/\"")
        buildConfigField("String", "JAMENDO_CLIENT_ID", "\"3dce8b55\"")
        buildConfigField("String", "ITUNES_BASE_URL", "\"https://itunes.apple.com/\"")
        buildConfigField("String", "VIP_BACKEND_BASE_URL", "\"https://music-apk-two.vercel.app/\"")
        buildConfigField("Boolean", "USE_DUMMY_DATA", "false")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // Android Core & Material Design
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.activity.ktx)

    // Lifecycle & MVVM
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)

    // Coroutines
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Local Storage (Room Database)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Media Playback (Media3 ExoPlayer)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.ui)

    // Image Loading
    implementation(libs.coil)

    // On-device Portrait Background Removal (ML Kit Selfie Segmentation)
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")

    // Networking & Serialization (Jamendo & Metadata API ready)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)

    // Java Desugaring
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")

    // NewPipeExtractor for YouTube stream and metadata extraction
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.5")

    // Unit Testing
    testImplementation(libs.junit)
}
