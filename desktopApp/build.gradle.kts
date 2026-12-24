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
