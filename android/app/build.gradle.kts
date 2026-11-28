plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

android {
    namespace = "app.blackout"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.blackout"
        minSdk = 26 // required by firebase-ai-ondevice
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // The hybrid (on-device) API is a public preview: opt in once for the whole module.
    kotlin { compilerOptions { optIn.add("com.google.firebase.ai.type.PublicPreviewAPI") } }
    // One source of truth for first-aid cards: ../../shared/protocol_cards.json
    sourceSets["main"].assets.directories.add("../../shared")
}

dependencies {
    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation(platform("androidx.compose:compose-bom:2026.05.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Pinned: the hybrid SDK is experimental.
    implementation(platform("com.google.firebase:firebase-bom:35.2.0")) // firebase-ai 18.2.0
    implementation("com.google.firebase:firebase-ai")
    implementation("com.google.firebase:firebase-ai-ondevice:16.0.0-beta08") // not in the BoM yet
    implementation("com.google.firebase:firebase-appcheck-debug")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-config")

    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0") // QR relay scan, no camera code
    implementation("com.google.zxing:core:3.5.3") // draw the SOS QR code

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // real org.json for JVM tests (android.jar only has stubs)
}
