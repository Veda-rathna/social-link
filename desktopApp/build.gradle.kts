import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.compose.compiler)
    id("org.jetbrains.compose")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.9.0")
}

compose.desktop {
    application {
        mainClass = "io.github.vedarathna.sociallink.desktop.MainKt"
        nativeDistributions {
            val appVersion = "0.11.0"
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "Social Link"
            packageVersion = appVersion
            description = "Remember who to call, and what you talked about"
            vendor = "Social Link"
            val icons = rootProject.layout.projectDirectory.dir("packaging/icons")
            windows {
                iconFile.set(icons.file("windows.ico"))
                menuGroup = "Social Link"
                shortcut = true
                perUserInstall = true
                // Never change this: Windows uses it to replace an older version instead of adding a second one.
                upgradeUuid = "d9a719f1-8f0c-4d43-b305-b1e435260048"
            }
            macOS {
                iconFile.set(icons.file("mac.icns"))
                bundleID = "io.github.vedarathna.sociallink"
                appCategory = "public.app-category.productivity"
                minimumSystemVersion = "12.0"
                // Mac packages may not start with 0, so 0.11.0 becomes 1.11.0 until the app reaches 1.0.
                packageVersion = if (appVersion.startsWith("0.")) "1" + appVersion.drop(1) else appVersion
            }
            linux {
                iconFile.set(icons.file("linux.png"))
                packageName = "social-link"
                menuGroup = "Office"
                appCategory = "Office"
                shortcut = true
            }
        }
    }
}
