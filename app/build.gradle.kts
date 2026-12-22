plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "io.github.vedarathna.sociallink"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.github.vedarathna.sociallink"
        minSdk = 26
        targetSdk = 37
        versionCode = 12
        versionName = "0.10.0"
        // The server the app talks to. Override with -PserverUrl=https://example.com
        val server = providers.gradleProperty("serverUrl").orElse("https://social-link-multi.vercel.app").get()
        buildConfigField("String", "SERVER_URL", "\"$server\"")
    }

    // The signing key stays outside the repository: -PkeyFile=/path/key.jks -PkeyPassword=... (alias "sociallink")
    val keyFile = providers.gradleProperty("keyFile").orNull
    val ownKey = keyFile?.let {
        signingConfigs.create("own") {
            storeFile = file(it)
            storePassword = providers.gradleProperty("keyPassword").get()
            keyAlias = "sociallink"
            keyPassword = storePassword
        }
    }

    // -PsmallFile makes a smaller file to install by hand: real phones only, no emulators. Google Play does this by itself.
    if (providers.gradleProperty("smallFile").isPresent) {
        defaultConfig.ndk.abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        packaging.jniLibs.useLegacyPackaging = true
    }

    buildTypes {
        release {
            signingConfig = ownKey
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug { applicationIdSuffix = ".debug" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.maxHeapSize = "3g"; it.maxParallelForks = 3 }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    debugImplementation(libs.compose.tooling)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.adaptive.nav3)
    implementation(libs.lifecycle.compose)
    implementation(libs.activity.compose)
    implementation(libs.core)
    implementation(libs.splash)
    implementation(libs.room.runtime)
    implementation(libs.sqlite.framework)
    ksp(libs.room.compiler)
    implementation(libs.work)
    implementation(libs.datastore)
    implementation(libs.glance)
    implementation(libs.glance.material3)
    implementation(libs.okhttp)
    implementation(libs.mlkit.text)
    implementation(libs.serialization)
    implementation(libs.coroutines)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.coroutines.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
