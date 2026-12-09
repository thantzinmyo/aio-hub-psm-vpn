plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.aiohub.psm.vpn"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.aiohub.psm.vpn"
        minSdk = 26
        targetSdk = 34
        versionCode = 29
        versionName = "1.4.3"

        // Only 64-bit + 32-bit ARM and x86_64: the sing-box core AAR ships these ABIs.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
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
        debug {
            isMinifyEnabled = false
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
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // HTTP + JSON for the AIO HUB PSM Backend API (redeem / status / servers).
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")

    // Play Integrity (best-effort, optional at runtime — see Security.kt).
    implementation("com.google.android.play:integrity:1.4.0")

    // ---- VPN core (sing-box: VMess / VLESS / Trojan / Shadowsocks /
    // Hysteria2 / TUIC / WireGuard) -------------------------------------
    // libbox.aar v1.14.8, built from source (SagerNet/sing-box tag
    // v1.14.8, gomobile bind -target android -androidapi 24
    // -javapkg=io.nekohasekai -libname=box ./experimental/libbox).
    // It is NOT on Maven Central, so it is a local AAR.
    // Its Java API (v1.14.8) is Libbox / CommandServer /
    // CommandServerHandler / PlatformInterface — see vpn/SingBoxCore.kt.
    implementation(files("libs/libbox.aar"))

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Unit tests (JVM only — ServerCategoriesTest, no Android runtime).
    testImplementation("junit:junit:4.13.2")
}
