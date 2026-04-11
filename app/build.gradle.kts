plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

android {
    namespace = "com.kishan.trackeasy"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kishan.trackeasy"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {

    /* ---------------- Core Android ---------------- */
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    /* ---------------- Compose ---------------- */
    implementation(platform(libs.androidx.compose.bom))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")

    /* ---------------- WorkManager ---------------- */
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    /* ---------------- Accompanist ---------------- */
    implementation("com.google.accompanist:accompanist-pager:0.28.0")
    implementation("com.google.accompanist:accompanist-pager-indicators:0.28.0")

    /* ---------------- Firebase ---------------- */
//    implementation("com.google.firebase:firebase-functions-ktx")
    /* ---------------- Firebase ---------------- */
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-auth")      // Removed -ktx
    implementation("com.google.firebase:firebase-firestore") // Removed -ktx
    implementation("com.google.firebase:firebase-database")  // Removed -ktx
    implementation("com.google.firebase:firebase-storage")   // Removed -ktx
    implementation("com.google.firebase:firebase-functions") // Fixed & Removed -ktx
    implementation("com.google.firebase:firebase-config")    // Removed -ktx
    implementation("com.google.firebase:firebase-crashlytics") // Removed -ktx
    implementation("com.google.android.gms:play-services-auth:21.2.0")

    /* ---------------- Charts ---------------- */
    implementation("com.patrykandpatrick.vico:compose:1.13.0")
    implementation("com.patrykandpatrick.vico:core:1.13.0")

    /* ---------------- DataStore ---------------- */
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    /* ---------------- Utilities ---------------- */
    implementation("com.googlecode.libphonenumber:libphonenumber:8.13.39")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("io.coil-kt:coil-compose:2.4.0")

    /* ---------------- ML Kit OCR (Multi-Script) ---------------- */
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
    implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    implementation("com.google.mlkit:vision-common:17.3.0")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.0")

    /* ---------------- MediaPipe On-Device LLM ---------------- */
    implementation("com.google.mediapipe:tasks-genai:0.10.33")

    /* ---------------- Coroutines ---------------- */
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")

    /* ---------------- Glance Widgets ---------------- */
    implementation("androidx.glance:glance-appwidget:1.1.0")
    implementation("androidx.glance:glance-material3:1.1.0")
//    implementation(libs.firebase.functions.ktx)

    /* ---------------- Testing ---------------- */
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    /* ---------------- Security & Logging ---------------- */
    implementation("androidx.security:security-crypto-ktx:1.1.0-alpha06")
    implementation("com.jakewharton.timber:timber:5.0.1")

    /* ---------------- Ads (AdMob) ---------------- */
    implementation("com.google.android.gms:play-services-ads:23.6.0")
}
