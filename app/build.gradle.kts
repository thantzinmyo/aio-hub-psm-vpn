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
        versionCode = 1
        versionName = "1.5.0-xray-test"

        // The Xray core AAR ships 4 ABIs; the app packages 3 (x86 is
        // dropped at packaging, as before — no x86 phones to serve).
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            // (v1.5.0-xray-test) R8 stays OFF, deliberately. The
            // phone-tested build (vc35/1.4.9) was built d8-only with
            // no R8 and passed both phone checks (uninstall→install→
            // Connect and Clear data→Connect); the v1.5.0 release
            // ships that exact tested configuration. R8 renaming was
            // already exonerated as a crash cause (the proven Connect
            // crash was the missing geo .dat files in filesDir +
            // unregistered JVM), so turning R8 back on now would only
            // reintroduce an untested variable. The fix is the
            // geo-asset copy + go.Seq.setContext (see VpnCore.kt /
            // AioHubApp.kt). This Xray test build keeps R8 off too.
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

    // ---- VPN core (Xray: VMess / VLESS incl. Reality + xhttp /
    // httpupgrade / Trojan / Shadowsocks / SOCKS / HTTP) ------------
    // libv2ray.aar v26.12.2 (2dust/AndroidLibXrayLite, Xray-core
    // v1.260327.1-0.20261109052709-676eaf66f8f0), upstream SHA-256
    // dbee918663f4f84d647de39858a0432af0d0f06de8df52145fe4c60e5fd2d9c2
    // (62,046,820 bytes). Same AAR filename + same Java package
    // (libv2ray) as the old V2Ray AAR v5.56.0 it replaces. The AAR
    // is COMMITTED to app/libs/ SPLIT into three ~22 MB parts
    // (libv2ray.aar.part00/01/02 — GitHub's Git Data API rejects a
    // single 62 MB blob); CI reassembles the parts into
    // libs/libv2ray.aar and verifies its SHA-256 before building
    // (see .github/workflows/build-apk.yml and app/libs/README.txt).
    // NOTE (v1.5.0-xray-test): the Xray classes.jar is used UNPATCHED
    // in this test build — the go.Seq InnerClasses patch
    // (tools/PatchGoSeq.java) that the V2Ray AAR needed is only
    // applied if d8/R8 NPEs on it; see app/libs/README.txt.
    // Its Java API is Libv2ray / CoreController /
    // CoreCallbackHandler — see vpn/VpnCore.kt.
    implementation(files("libs/libv2ray.aar"))

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Unit tests (JVM only — ServerCategoriesTest, no Android runtime).
    testImplementation("junit:junit:4.13.2")
}
