plugins { kotlin("jvm") version "2.1.21"; kotlin("plugin.serialization") version "2.1.21" }

val R = rootDir.resolve("../../app/src").normalize().path
// Kit graphisme (sous-module) : seuls les choix de thème et d'accent (Choix.kt) se compilent hors Android,
// avec les classes factices de stubs/Kit.kt et stubs/KitR.kt. Les autres fichiers du kit sont exclus.
val KIT = rootDir.resolve("../../kit-graphisme-app/kit-compose/src/main/java").normalize().path
sourceSets {
    main { kotlin.srcDirs("stubs"); kotlin.srcDir(R + "/main/java"); kotlin.srcDir(KIT); kotlin.exclude("**/auborddulit/kit/Composants.kt", "**/auborddulit/kit/Couleurs.kt", "**/auborddulit/kit/Icones.kt", "**/auborddulit/kit/Reglages.kt", "**/auborddulit/kit/Theme.kt"); kotlin.exclude("**/ui/screens/**", "**/ui/Components.kt", "**/ui/BandeauHote.kt", "**/ui/TchouNav.kt", "**/ui/UsageAlert.kt", "**/ui/Texts.kt", "**/ui/ImportSession.kt", "**/MainActivity.kt", "**/TchouApp.kt", "**/PdfImporter.kt") }
    test { kotlin.srcDir(R + "/test/java") }
}
dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2"); testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    testImplementation("junit:junit:4.13.2"); implementation("com.google.zxing:core:3.5.3")
}
