plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val versionNameStr = "3.0.0"
val versionCodeNum = 3

android {
    namespace = "com.netagent.ai"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.netagent.ai"
        minSdk = 26
        targetSdk = 35
        versionCode = versionCodeNum
        versionName = versionNameStr
        vectorDrawables { useSupportLibrary = true }
    }

    // Release signing: use the repo-local keystore when present, otherwise fall back to debug.
    val releaseKs = rootProject.file("keystore/netagent-release.jks")
    signingConfigs {
        if (releaseKs.exists()) {
            create("release") {
                storeFile = releaseKs
                storePassword = "netagent-release-2026"
                keyAlias = "netagent"
                keyPassword = "netagent-release-2026"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseKs.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Core / lifecycle
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.11.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.8.3")

    // Room (persistence for missions / runs / logs)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // DataStore (settings)
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // WorkManager (background continuity)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Networking (requests + Gemini)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Embedded JavaScript engine: the agent-programmer's code runs here
    // (interpreter mode only on Android — no runtime bytecode generation).
    implementation("org.mozilla:rhino:1.7.15")

    // JVM unit tests
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
}
