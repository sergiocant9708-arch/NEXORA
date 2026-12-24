plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val signingStorePath = providers.environmentVariable("NEXORA_KEYSTORE_PATH").orNull
val signingStorePassword = providers.environmentVariable("NEXORA_KEYSTORE_PASSWORD").orNull
val signingKeyAlias = providers.environmentVariable("NEXORA_KEY_ALIAS").orNull
val signingKeyPassword = providers.environmentVariable("NEXORA_KEY_PASSWORD").orNull
val hasReleaseSigning = listOf(
    signingStorePath, signingStorePassword, signingKeyAlias, signingKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "com.nexora.wallpaper"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nexora.wallpaper"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.environmentVariable("NEXORA_VERSION_CODE").orNull?.toInt() ?: 19
        versionName = "0.14.0"
    }

    if (hasReleaseSigning) {
        signingConfigs {
            create("stableRelease") {
                storeFile = file(requireNotNull(signingStorePath))
                storePassword = requireNotNull(signingStorePassword)
                keyAlias = requireNotNull(signingKeyAlias)
                keyPassword = requireNotNull(signingKeyPassword)
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("stableRelease")
            }
        }
    }

    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation("androidx.core:core-ktx:1.17.0")
}
