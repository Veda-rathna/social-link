plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "io.github.vedarathna.sociallink"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.github.vedarathna.sociallink"
        minSdk = 26
        targetSdk = 37
        versionCode = 15
        versionName = "0.13.0"
        // The test version has its own folder and links for working together with Lifora, see docs/together/FORMAT.md.
        buildConfigField("boolean", "LAB", "false")
        manifestPlaceholders["linkScheme"] = "sociallink"
        // Read once after an update from 0.10, see data/OldAccount.kt. The app has no server of its own any more.
        buildConfigField("String", "OLD_SERVER", "\"https://social-link-multi.vercel.app\"")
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
        // "Social Link Test": stands beside the normal app, with its own data, name and icon. Never published. See docs/together/FORMAT.md.
        create("lab") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            buildConfigField("boolean", "LAB", "true")
            manifestPlaceholders["linkScheme"] = "sociallink-test"
        }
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
        all { it.maxHeapSize = "2g"; it.maxParallelForks = 4 }
    }
}

dependencies {
    // The screens, the data and the sync, the same on every platform.
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.tooling)
    implementation(libs.lifecycle.compose)
    implementation(libs.activity.compose)
    implementation(libs.core)
    implementation(libs.splash)
    implementation(libs.work)
    implementation(libs.datastore)
    implementation(libs.glance)
    implementation(libs.glance.material3)
    implementation(libs.okhttp)
    implementation(libs.play.services.auth)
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
