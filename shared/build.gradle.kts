import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }

    android {
        namespace = "io.github.vedarathna.sociallink.shared"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 26
        androidResources { enable = true }
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    jvm("desktop")
    listOf(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "SocialLinkShared"
            isStatic = true
        }
    }

    // jvmCommon = Android and desktop, skiko = desktop and iPhone (both draw pictures with Skia).
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmCommon") { withJvm(); withCompilations { it.target.name == "android" } }
            group("skiko") { withJvm(); group("ios") { withIos() } }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.material3)
            api(libs.cmp.icons)
            api(libs.cmp.resources)
            api(libs.cmp.navigation3)
            api(libs.cmp.adaptive.nav3)
            api(libs.cmp.navigationevent)
            api(libs.cmp.lifecycle)
            api(libs.datetime)
            api(libs.serialization)
            api(libs.coroutines.core)
            api(libs.room.runtime)
            api(libs.datastore.core)
            implementation(libs.okio)
        }
        commonTest.dependencies { implementation(kotlin("test")); implementation(libs.coroutines.test) }
        named("jvmCommonMain").dependencies { implementation(libs.okhttp) }
        named("skikoMain").dependencies { api(libs.sqlite.bundled) }
        androidMain.dependencies { implementation(libs.sqlite.framework); implementation(libs.core); implementation(libs.activity.compose) }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "io.github.vedarathna.sociallink.res"
    generateResClass = always
}

dependencies {
    for (target in listOf("kspAndroid", "kspDesktop", "kspIosArm64", "kspIosSimulatorArm64")) add(target, libs.room.compiler)
}

/** Lets one task at a time link code for the iPhone. Each one needs most of Gradle's memory, and two at once run out of it. */
abstract class OneLinkAtATime : BuildService<BuildServiceParameters.None>
val oneLinkAtATime = gradle.sharedServices.registerIfAbsent("oneLinkAtATime", OneLinkAtATime::class) { maxParallelUsages = 1 }
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink>().configureEach { usesService(oneLinkAtATime) }
