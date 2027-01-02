plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.holodroned.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.holodroned.app"
        minSdk = 31
        targetSdk = 36
        versionCode = 94
        versionName = "9.4.0"
    }

    signingConfigs {
        getByName("debug") {
            val persistentKeystore = file("${System.getProperty("user.home")}/.android/debug.keystore")
            if (persistentKeystore.exists()) {
                storeFile = persistentKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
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
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        noCompress += listOf("filamat", "ktx", "glb", "gltf", "task")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")

    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.window:window:1.5.1")
    implementation("androidx.datastore:datastore-preferences:1.1.3")

    implementation("com.google.android.filament:filament-android:1.82.0")
    implementation("com.google.android.filament:gltfio-android:1.82.0")
    implementation("com.google.android.filament:filament-utils-android:1.82.0")

    implementation("com.google.mediapipe:tasks-vision:1.5.0")
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
