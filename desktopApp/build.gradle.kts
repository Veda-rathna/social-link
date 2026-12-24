plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.serialization)
    implementation(libs.coroutines.swing)
    implementation(libs.jna.platform)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}

compose.desktop.application { mainClass = "io.github.vedarathna.sociallink.desktop.MainKt" }

/** Writes how Google knows this program into it, see docs/GOOGLE_DRIVE.md. Without the two properties the file is empty and Google sign-in is off. */
abstract class WriteGoogleClient : DefaultTask() {
    @get:Input abstract val id: Property<String>
    @get:Input abstract val secret: Property<String>
    @get:OutputDirectory abstract val dir: DirectoryProperty
    @TaskAction fun write() {
        val file = dir.file("io/github/vedarathna/sociallink/desktop/google/client.txt").get().asFile
        file.parentFile.mkdirs()
        file.writeText("${id.get().trim()}\n${secret.get().trim()}\n")
    }
}

val writeGoogleClient = tasks.register<WriteGoogleClient>("writeGoogleClient") {
    id = providers.gradleProperty("googleDesktopClientId").orElse("")
    secret = providers.gradleProperty("googleDesktopClientSecret").orElse("")
    dir = layout.buildDirectory.dir("generated/googleClient")
}
sourceSets.main { resources.srcDir(writeGoogleClient) }
