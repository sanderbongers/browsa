plugins {
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.android.application)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

// Signed only when all three variables are set, so CI and a fresh clone build an unsigned release.
val releaseKeystoreFile = providers.environmentVariable("BROWSA_KEYSTORE_FILE")
val releaseKeyAlias = providers.environmentVariable("BROWSA_KEY_ALIAS")
val releaseKeystorePassword = providers.environmentVariable("BROWSA_KEYSTORE_PASSWORD")
val hasReleaseSigning =
    releaseKeystoreFile.isPresent && releaseKeyAlias.isPresent && releaseKeystorePassword.isPresent

android {
    namespace = "rs.bonge.browsa"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "rs.bonge.browsa"
        minSdk = 31
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = File(releaseKeystoreFile.get())
                storePassword = releaseKeystorePassword.get()
                keyAlias = releaseKeyAlias.get()
                keyPassword = releaseKeystorePassword.get()
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    testOptions {
        screenshotTests.create("screenshotTest") {
            engineVersion = libs.versions.screenshot.get()
            targetVariants.add("debug")
            dependencies {
                implementation(project.dependencies.platform(libs.androidx.compose.bom))
                implementation(libs.androidx.compose.ui.tooling)
                implementation(libs.screenshot.validation.api)
            }
        }
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        // These compare against the latest upstream releases, so as errors they would fail an unchanged commit once a
        // new version comes out.
        informational += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }
}

ksp {
    // Room writes each database version's schema here, for migrations and their tests.
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.room3.runtime)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.webkit)
    implementation(libs.hilt.android)

    baselineProfile(project(":baselineprofile"))

    ksp(libs.hilt.compiler)
    ksp(libs.androidx.room3.compiler)

    // The JVM build of the bundled SQLite carries native libraries for the host, so Room runs in unit tests.
    testImplementation(libs.androidx.sqlite.bundled.jvm)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    // The empty activity that UI tests show a screen in.
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)

    constraints {
        // Hilt 2.61 reads Kotlin metadata only up to 2.4 (google/dagger#5415).
        ksp(libs.kotlin.metadata.jvm)
    }
}
