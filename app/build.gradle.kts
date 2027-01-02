plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Apply google-services only when Firebase config is present so FOSS/CI builds without it still pass.
val googleServicesFile = file("google-services.json")
if (googleServicesFile.isFile) {
    apply(plugin = "com.google.gms.google-services")
    // Skip debug Firebase generation unless id.mushafku.debug is registered in google-services.json.
    if (!googleServicesFile.readText().contains("\"id.mushafku.debug\"")) {
        tasks.matching { it.name == "processDebugGoogleServices" }.configureEach {
            enabled = false
        }
    }
}

val gitCommitCount = runCatching {
    val exec = providers.exec {
        workingDir(rootProject.projectDir)
        commandLine("git", "rev-list", "--count", "HEAD")
        isIgnoreExitValue = true
    }
    if (exec.result.get().exitValue == 0) {
        exec.standardOutput.asBytes.get().toString(Charsets.UTF_8).trim().toIntOrNull()
    } else {
        null
    }
}.getOrNull() ?: 1

val gitShortSha = runCatching {
    val exec = providers.exec {
        workingDir(rootProject.projectDir)
        commandLine("git", "rev-parse", "--short", "HEAD")
        isIgnoreExitValue = true
    }
    if (exec.result.get().exitValue == 0) {
        exec.standardOutput.asBytes.get().toString(Charsets.UTF_8).trim()
            .takeIf { it.matches(Regex("[0-9a-fA-F]{4,40}")) }
    } else {
        null
    }
}.getOrNull()

val baseVersion = "0.8.4"
val resolvedVersionCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull() ?: gitCommitCount
val resolvedVersionName = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: if (gitShortSha != null) "$baseVersion-ci.$gitCommitCount.$gitShortSha" else baseVersion

android {
    namespace = "id.mushafku"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "id.mushafku"
        minSdk = 26
        targetSdk = 37
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
    }

    androidResources {
        localeFilters += listOf("in", "id", "en")
    }

    val releaseKeystorePath = System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
    val releaseKeystorePassword = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    val releaseKeyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
    val releaseKeyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    val releaseKeystoreFile = releaseKeystorePath?.let(::file)?.takeIf { it.isFile }
    val hasReleaseSigning = releaseKeystoreFile != null &&
        releaseKeystorePassword != null &&
        releaseKeyAlias != null &&
        releaseKeyPassword != null
    val allowDebugSigningForRelease = (findProperty("allowDebugSigning") as? String)?.toBoolean() == true

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = when {
                allowDebugSigningForRelease -> signingConfigs.getByName("debug")
                hasReleaseSigning -> signingConfigs.getByName("release")
                else -> null
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/androidx/**/LICENSE.txt",
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")

    val media3Version = "1.11.2"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")

    implementation("com.batoulapps.adhan:adhan2:0.0.7")
    implementation("com.google.android.gms:play-services-base:18.11.1")
    implementation("com.google.firebase:firebase-messaging:26.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
}
