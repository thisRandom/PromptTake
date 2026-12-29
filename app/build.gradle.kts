import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun readConfig(name: String): String? =
    (project.findProperty(name) as? String)?.takeIf { it.isNotBlank() }
        ?: System.getenv(name)?.takeIf { it.isNotBlank() }

val customStoreFilePath = readConfig("SIGN_STORE_FILE")
val customStoreFile = customStoreFilePath?.let { file(it) }?.takeIf { it.exists() }
val customStorePassword = readConfig("SIGN_STORE_PASSWORD")
val customKeyAlias = readConfig("SIGN_KEY_ALIAS")
val customKeyPassword = readConfig("SIGN_KEY_PASSWORD") ?: customStorePassword
val hasCustomSigning = customStoreFile != null &&
    !customStorePassword.isNullOrBlank() &&
    !customKeyAlias.isNullOrBlank() &&
    !customKeyPassword.isNullOrBlank()

val targetAbiList = (project.findProperty("abiFilters") as? String)
    ?.split(",")
    ?.map { it.trim() }
    ?.filter { it.isNotEmpty() }
    ?.takeIf { it.isNotEmpty() }
    ?: listOf("arm64-v8a")

android {
    namespace = "app.prompttake"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.prompttake"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "1.1.0"

        ndk {
            abiFilters += targetAbiList
        }
    }

    signingConfigs {
        if (hasCustomSigning) {
            create("custom") {
                storeFile = customStoreFile
                storePassword = customStorePassword
                keyAlias = customKeyAlias
                keyPassword = customKeyPassword
                val lowerName = customStoreFile!!.name.lowercase()
                if (lowerName.endsWith(".pfx") || lowerName.endsWith(".p12")) {
                    storeType = "PKCS12"
                }
            }
        }
    }

    buildTypes {
        debug {
            if (hasCustomSigning) {
                signingConfig = signingConfigs.getByName("custom")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasCustomSigning) {
                signingConfig = signingConfigs.getByName("custom")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.activity:activity-compose:1.13.1")

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-tooling-preview")

    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.4")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
