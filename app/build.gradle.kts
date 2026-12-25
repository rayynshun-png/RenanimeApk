plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firebase aktif kalau app/google-services.json sudah ditaruh
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

android {
    namespace = "com.renanime.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.renanime.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 7
        versionName = "1.5.0"
    }

    // kunci tetap, supaya SHA-1 sama di setiap build (dibutuhkan login Google)
    signingConfigs {
        create("renanime") {
            storeFile = file("renanime.keystore")
            storePassword = "renanime123"
            keyAlias = "renanime"
            keyPassword = "renanime123"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("renanime")
        }
        release {
            signingConfig = signingConfigs.getByName("renanime")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // nama file hasil build: renanime.apk
    applicationVariants.all {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName = "renanime.apk"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
}
