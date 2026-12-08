plugins { kotlin("jvm") version "2.1.21"; kotlin("plugin.serialization") version "2.1.21" }

val R = rootDir.resolve("../../app/src").normalize().path
sourceSets {
    main { kotlin.srcDirs("stubs"); kotlin.srcDir(R + "/main/java"); kotlin.exclude("**/ui/screens/**", "**/ui/theme/**", "**/ui/Components.kt", "**/ui/TchouNav.kt", "**/ui/UsageAlert.kt", "**/ui/ImportSession.kt", "**/MainActivity.kt", "**/TchouApp.kt", "**/PdfImporter.kt") }
    test { kotlin.srcDir(R + "/test/java") }
}
dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2"); testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    testImplementation("junit:junit:4.13.2"); implementation("com.google.zxing:core:3.5.3")
}
