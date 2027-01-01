import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.serialization)
    implementation(libs.coroutines.swing)
    implementation(libs.jna.platform)
    testImplementation(libs.junit)
    testImplementation("org.jetbrains.compose.ui:ui-test-junit4:${libs.versions.composeMultiplatform.get()}") { exclude("com.google.truth") }
    testImplementation(libs.coroutines.test)
}

// The same version as the Android app, see app/build.gradle.kts.
val appVersion = "0.13.0"

// -Plab=true builds the test version that works together with Lifora. It is installed beside the normal program and never touches its data.
// Desktop twin of the build type "lab" in app/build.gradle.kts; the running program reads it in Edition.kt.
val lab = providers.gradleProperty("lab").orNull == "true"
val programName = if (lab) "Social Link Test" else "Social Link"
val programId = "io.github.vedarathna.sociallink" + if (lab) ".test" else ""
val scheme = if (lab) "sociallink-test" else "sociallink"
// The number of the published test version. Count it up for each one, so that its installer replaces the one before.
val labNumber = 2
val installerVersion = if (lab) appVersion.substringBeforeLast('.') + ".$labNumber" else appVersion
val iconFolder = rootProject.layout.projectDirectory.dir(if (lab) "packaging/icons/test" else "packaging/icons")

compose.desktop {
    application {
        mainClass = "io.github.vedarathna.sociallink.desktop.MainKt"
        jvmArgs("-Xmx512m", "-Dsociallink.version=$appVersion" + if (lab) "-test$labNumber" else "", "-Dsociallink.test=$lab")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = programName
            packageVersion = installerVersion
            description = "Remember who to call, and what you talked about"
            vendor = "Social Link"
            modules("java.net.http", "java.logging", "java.datatransfer", "jdk.crypto.ec", "jdk.unsupported")
            windows {
                iconFile.set(iconFolder.file("windows.ico"))
                menuGroup = programName
                shortcut = true
                perUserInstall = true
                // Never change this: Windows uses it to replace an older version instead of adding a second one.
                upgradeUuid = if (lab) "5b1f6c0e-7d1a-4c55-9a52-3f0d2a8e4b17" else "d9a719f1-8f0c-4d43-b305-b1e435260048"
            }
            macOS {
                iconFile.set(iconFolder.file("mac.icns"))
                bundleID = programId
                appCategory = "public.app-category.productivity"
                minimumSystemVersion = "12.0"
                // Mac packages may not start with 0, so 0.13.0 becomes 1.13.0 until the app reaches 1.0.
                packageVersion = if (installerVersion.startsWith("0.")) "1" + installerVersion.drop(1) else installerVersion
                infoPlist {
                    extraKeysRawXml = "<key>CFBundleURLTypes</key><array><dict><key>CFBundleURLName</key><string>$programId</string><key>CFBundleURLSchemes</key><array><string>$scheme</string></array></dict></array>"
                }
            }
            linux {
                iconFile.set(iconFolder.file("linux.png"))
                packageName = if (lab) "social-link-test" else "social-link"
                menuGroup = "Office"
                appCategory = "Office"
                shortcut = true
            }
        }
    }
}

// The window and the tray show the same icon as the installed program.
tasks.processResources { from(iconFolder.file("linux.png")) { rename { "icon.png" } } }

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
    // The test version has a Google project of its own. In the real one it would open the person's real copy.
    val whose = if (lab) "googleTestDesktopClient" else "googleDesktopClient"
    id = providers.gradleProperty(whose + "Id").orElse("")
    secret = providers.gradleProperty(whose + "Secret").orElse("")
    dir = layout.buildDirectory.dir("generated/googleClient")
}
sourceSets.main { resources.srcDir(writeGoogleClient) }

tasks.test {
    // One set of sample data and one picture folder; see ScreenTest.
    systemProperty("pictures", providers.gradleProperty("pictures").getOrElse(layout.buildDirectory.dir("pictures").get().asFile.path))
    systemProperty("shots", providers.gradleProperty("shots").getOrElse(""))
    maxHeapSize = "2g"
}

// Our own menu entry on Linux, so that links and contact files can open in the program. jpackage has no setting for it.
tasks.withType<org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask>().configureEach {
    if (targetFormat == TargetFormat.Deb || targetFormat == TargetFormat.Rpm) {
        val entry = rootProject.layout.projectDirectory.dir("packaging/linux")
        inputs.dir(entry)
        freeArgs.addAll("--resource-dir", entry.asFile.path)
        // Built on Ubuntu, the rpm cannot find out by itself which system libraries it needs. These names work on Fedora and openSUSE.
        if (targetFormat == TargetFormat.Rpm) freeArgs.addAll(
            "--linux-package-deps",
            // Without spaces: the plugin writes these words into a file for jpackage, where a space would end the word.
            listOf("libX11.so.6", "libXext.so.6", "libXi.so.6", "libXrender.so.1", "libXtst.so.6", "libGL.so.1", "libfontconfig.so.1")
                .joinToString(",") { "$it()(64bit)" },
        )
    }
}
