plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "io.github.auborddulit.tchou"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.auborddulit.tchou"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "0.4.2"
    }

    signingConfigs {
        // Clé de développement, publique, pour que chaque APK compilé par GitHub
        // puisse mettre à jour le précédent. Si les secrets TCHOU_KEYSTORE_* sont
        // définis, la vraie clé (privée) est utilisée à la place.
        create("tchou") {
            val ksFile = System.getenv("TCHOU_KEYSTORE_FILE")
            if (ksFile != null && file(ksFile).exists()) {
                storeFile = file(ksFile)
                storePassword = System.getenv("TCHOU_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TCHOU_KEY_ALIAS")
                keyPassword = System.getenv("TCHOU_KEY_PASSWORD")
            } else {
                storeFile = rootProject.file("keystore/dev.keystore")
                storePassword = "tchoudev"
                keyAlias = "tchou"
                keyPassword = "tchoudev"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("tchou")
        }
        debug {
            signingConfig = signingConfigs.getByName("tchou")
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
    dependenciesInfo {
        // Pas de blob de dépendances chiffré par Google (exigence F-Droid).
        includeInApk = false
        includeInBundle = false
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")

    // Lecture du texte des PDF (Apache 2.0)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // Lecture des codes Aztec / QR (Apache 2.0)
    implementation("com.google.zxing:core:3.5.3")

    testImplementation("junit:junit:4.13.2")
}
