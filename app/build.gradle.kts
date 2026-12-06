plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseStoreFile = providers.environmentVariable("AMAKANO_ANDROID_STORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("AMAKANO_ANDROID_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("AMAKANO_ANDROID_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("AMAKANO_ANDROID_KEY_PASSWORD").orNull
val releaseSigningConfigured = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { !it.isNullOrBlank() }

android {
    namespace = "cn.amakanotwo.qihe"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "cn.amakanotwo.qihe"
        minSdk = 31
        targetSdk = 35
        versionCode = 13
        versionName = "1.2.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (releaseSigningConfigured) {
        signingConfigs {
            create("release") {
                storeFile = file(requireNotNull(releaseStoreFile))
                storePassword = requireNotNull(releaseStorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        debug {
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(files("libs/xms-wearable-lib_1.4_release.aar"))

    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("io.github.neoruaa.glasmio:glasmio-ui:0.1.6")
    implementation("io.github.neoruaa.glasmio:glasmio-scaffold:0.1.6")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

val requireReleaseSigning = tasks.register("requireReleaseSigning") {
    doLast {
        check(releaseSigningConfigured) {
            "Release signing is required. Set AMAKANO_ANDROID_STORE_FILE, " +
                "AMAKANO_ANDROID_STORE_PASSWORD, AMAKANO_ANDROID_KEY_ALIAS, and " +
                "AMAKANO_ANDROID_KEY_PASSWORD."
        }
    }
}

tasks.matching { it.name == "packageRelease" || it.name == "bundleRelease" }.configureEach {
    dependsOn(requireReleaseSigning)
}

// The glass components need Glasmio's icon API classes, but this app renders its own
// navigation vectors and never calls SfIcon. Omit the unused 72 MB SF Symbols asset catalog.
tasks.matching { it.name == "mergeDebugAssets" || it.name == "mergeReleaseAssets" }.configureEach {
    doLast {
        outputs.files.singleFile.resolve("glasmio/sfcompose").deleteRecursively()
    }
}
