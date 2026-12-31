plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// A tagged release passes its version in, so the tag is the only place the
// version is written down; a local build keeps the defaults below.
val releaseVersionName: String = System.getenv("OSKEL_VERSION_NAME") ?: "0.1.0"
val releaseVersionCode: Int = System.getenv("OSKEL_VERSION_CODE")?.toIntOrNull() ?: 1

// Signing is opt-in: a keystore path in the environment turns it on, and
// nothing else does, so a clone without secrets still builds an unsigned
// release instead of failing.
val releaseKeystore: String? = System.getenv("OSKEL_KEYSTORE_FILE")
val hasReleaseKey: Boolean = releaseKeystore != null && file(releaseKeystore).exists()

android {
    namespace = "org.oskel.playground"
    compileSdk = 35

    defaultConfig {
        applicationId = "org.oskel.playground"
        minSdk = 26
        targetSdk = 35
        versionCode = releaseVersionCode
        versionName = releaseVersionName
        resourceConfigurations += listOf("en", "es")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseKeystore!!)
                storePassword = System.getenv("OSKEL_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("OSKEL_KEY_ALIAS")
                keyPassword = System.getenv("OSKEL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // No shrinking: the app is a thin shell around the engine, the
            // APK is dominated by the WebAssembly module and R8 has nothing
            // to gain from a few kilobytes of Kotlin.
            isMinifyEnabled = false
            isDebuggable = false
            if (hasReleaseKey) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.webkit:webkit:1.12.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
