plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
}

// 코디 도우미(Codi Helper) fork settings. All are non-secret build properties (-P...).
// codiCertSha256: SHA-256 of the Codi app signing certificate (64 hex, colons allowed). Empty = connect screen rejects every caller.
val codiCertSha256 =
    (project.findProperty("codiCertSha256") as String?).orEmpty().replace(":", "").trim().uppercase()
require(codiCertSha256.isEmpty() || Regex("[0-9A-F]{64}").matches(codiCertSha256)) {
    "codiCertSha256 must be 64 hex characters (SHA-256 of the Codi app signing certificate)"
}
// codiAllowedHosts: comma separated hosts the reverse-connection URL may point to.
val codiAllowedHosts =
    ((project.findProperty("codiAllowedHosts") as String?) ?: "feel2real.co.kr")
        .split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
require(codiAllowedHosts.isNotEmpty() && codiAllowedHosts.all { Regex("[a-z0-9.-]+").matches(it) }) {
    "codiAllowedHosts must be a comma separated list of host names"
}
val codiKeystorePath: String? = System.getenv("CODI_HELPER_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.mobilerun.portal"
    compileSdk = 34

    defaultConfig {
        // Distinct id so it installs next to upstream Mobilerun Portal. Codi looks for exactly this package.
        applicationId = "kr.co.feel2real.codi.helper"
        minSdk = 26
        targetSdk = 34
        versionCode = (project.findProperty("versionCode") as String).toInt()
        versionName = project.findProperty("versionName") as String

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        setProperty("archivesBaseName", "$applicationId-$versionName")

        val updateFeedUrl =
            (project.findProperty("updateFeedUrl") as String?)
                ?: "" // Codi Helper: self-updater is off (see CodiHelperFeatures.SELF_UPDATE)
        buildConfigField(
            "String",
            "UPDATE_FEED_URL",
            "\"${updateFeedUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )
        buildConfigField("String", "CODI_PACKAGE", "\"kr.co.feel2real.codi\"")
        buildConfigField("String", "CODI_CERT_SHA256", "\"$codiCertSha256\"")
        buildConfigField("String", "CODI_ALLOWED_HOSTS", "\"${codiAllowedHosts.joinToString(",")}\"")
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    androidResources {
        generateLocaleConfig = true
    }

    signingConfigs {
        // Codi Helper release key comes only from CI secrets (CODI_HELPER_KEYSTORE_*), never from the repo.
        if (codiKeystorePath != null) {
            create("release") {
                storeFile = file(codiKeystorePath)
                storePassword = System.getenv("CODI_HELPER_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("CODI_HELPER_KEYSTORE_KEY_ALIAS")
                keyPassword = System.getenv("CODI_HELPER_KEYSTORE_KEY_PASSWORD")
            }
        }
    }

    lint {
        // SMS/location/contacts/phone-state permissions were removed on purpose; the upstream code paths stay but are gated off.
        disable += "MissingPermission"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Without the release key the APK is debug-signed (test install only, not for distribution).
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.java.websocket)
    implementation(libs.webrtc)
    implementation(libs.okhttp)
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.mockk)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
