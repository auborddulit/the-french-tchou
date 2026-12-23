plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// La vraie clé de signature (privée) n'existe que si TCHOU_KEYSTORE_FILE la désigne.
// Version commune à toutes les apps (guide du kit, § 13) : X.Y décidé ici, N = numéro de fabrication.
val numeroFabrication = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

val privateKeystore: File? = System.getenv("TCHOU_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }

android {
    namespace = "io.github.auborddulit.tchou"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.auborddulit.tchou"
        minSdk = 26
        targetSdk = 35
        versionCode = numeroFabrication
        versionName = "0.10.$numeroFabrication"
        // Sans la clé privée, l'appli est une autre appli (« ….tchou.dev ») : un APK signé avec la
        // clé de développement, que tout le monde possède, ne peut pas remplacer la vraie Tchou.
        if (privateKeystore == null) {
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
    }

    signingConfigs {
        // Avec les secrets TCHOU_KEYSTORE_*, la vraie clé (privée). Sinon, la clé de
        // développement, publique, réservée aux essais (voir applicationIdSuffix plus haut).
        create("tchou") {
            if (privateKeystore != null) {
                storeFile = privateKeystore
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

/**
 * Copie `CHANGELOG.md` (racine du dépôt) dans les fichiers embarqués de l'APK : l'écran « Quoi de neuf »
 * lit cette copie, hors connexion. Le journal n'existe ainsi qu'à un seul endroit.
 */
abstract class CopierJournal : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val journal: RegularFileProperty

    @get:OutputDirectory
    abstract val sortie: DirectoryProperty

    @TaskAction
    fun copier() {
        val dossier = sortie.get().asFile
        dossier.listFiles()?.forEach { it.deleteRecursively() }
        journal.get().asFile.copyTo(dossier.resolve("CHANGELOG.md"), overwrite = true)
    }
}

androidComponents {
    onVariants { variant ->
        val copie = tasks.register<CopierJournal>("copierJournal${variant.name.replaceFirstChar { it.uppercase() }}") {
            journal.set(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(copie, CopierJournal::sortie)
    }
}

dependencies {
    // Kit graphisme commun (sous-module kit-graphisme-app/) : thème, couleurs, police Outfit, composants.
    implementation(project(":kit-compose"))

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
