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
        versionCode = 36
        versionName = "1.5.0"

        // Only 64-bit + 32-bit ARM and x86_64: the V2Ray core AAR ships these ABIs.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            // (v1.5.0) R8 stays OFF, deliberately. The phone-tested
            // test build (vc35/1.4.9) was built d8-only with no R8 and
            // passed both phone checks (uninstall→install→Connect and
            // Clear data→Connect); the release ships that exact tested
            // configuration. R8 renaming was already exonerated as a
            // crash cause (the proven Connect crash was the missing
            // geo .dat files in filesDir + unregistered JVM), so
            // turning R8 back on now would only reintroduce an
            // untested variable. The fix is the geo-asset copy +
            // go.Seq.setContext (see VpnCore.kt / AioHubApp.kt).
            isMinifyEnabled = false
            isShrinkResources = false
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

    // ---- VPN core (V2Ray: VMess / VLESS / Trojan / Shadowsocks /
    // Hysteria2 / SOCKS / HTTP) -----------------------------------------
    // libv2ray.aar v5.56.0, downloaded from 2dust/AndroidLibV2rayLite
    // release v5.56.0 (upstream SHA-256 e553ff5a…16600ec4) and patched
    // with tools/PatchGoSeq.java (strips the InnerClasses attribute
    // from go/*.class — the step that made d8/R8 NPE). The patched
    // AAR is COMMITTED to app/libs/ SPLIT into three ~22 MB parts
    // (libv2ray.aar.part00/01/02 — GitHub's Git Data API rejects the
    // single 68,706,751-byte blob); CI reassembles the parts into
    // libs/libv2ray.aar and verifies its SHA-256 before building
    // (see .github/workflows/build-apk.yml and app/libs/README.txt).
    // Its Java API is Libv2ray / CoreController /
    // CoreCallbackHandler — see vpn/VpnCore.kt.
    implementation(files("libs/libv2ray.aar"))

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Unit tests (JVM only — ServerCategoriesTest, no Android runtime).
    testImplementation("junit:junit:4.13.2")
}
