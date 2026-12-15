plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val researchKeystorePath = System.getenv("ARC_ADHD_KEYSTORE_PATH")
val researchKeyAlias = System.getenv("ARC_ADHD_KEY_ALIAS")
val researchStorePassword = System.getenv("ARC_ADHD_STORE_PASSWORD")
val researchKeyPassword = System.getenv("ARC_ADHD_KEY_PASSWORD")
val researchSigningAvailable = listOf(
    researchKeystorePath,
    researchKeyAlias,
    researchStorePassword,
    researchKeyPassword,
).all { !it.isNullOrBlank() }

// Capture source provenance from this checkout, not from the device or a mutable version label.
val benchRepoRoot = rootProject.projectDir.parentFile.canonicalFile
fun benchGit(vararg args: String): String? = runCatching {
    val command = providers.exec {
        workingDir(benchRepoRoot)
        commandLine(listOf("git") + args)
        isIgnoreExitValue = true
    }
    if (command.result.get().exitValue == 0) command.standardOutput.asText.get().trim() else null
}.getOrNull()

val benchGitRootMatches = benchGit("rev-parse", "--show-toplevel")
    ?.let { file(it).canonicalFile == benchRepoRoot } == true
val benchGitSha = if (benchGitRootMatches) {
    benchGit("rev-parse", "--verify", "HEAD")?.takeIf { it.matches(Regex("[0-9a-f]{40}|[0-9a-f]{64}")) }.orEmpty()
} else ""
val benchGitState = if (benchGitSha.isEmpty()) "unknown" else {
    when (val status = benchGit("status", "--porcelain", "--untracked-files=normal")) {
        null -> "unknown"
        "" -> "clean"
        else -> "dirty"
    }
}

android {
    namespace = "pl.edu.prz.arcadhd"
    compileSdk = 37

    defaultConfig {
        applicationId = "pl.edu.prz.arcadhd"
        minSdk = 26
        targetSdk = 37
        versionCode = System.getenv("ARC_ADHD_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("ARC_ADHD_VERSION_NAME") ?: "0.1.0-dev"
    }

    signingConfigs {
        if (researchSigningAvailable) {
            create("research") {
                storeFile = file(requireNotNull(researchKeystorePath))
                storePassword = requireNotNull(researchStorePassword)
                keyAlias = requireNotNull(researchKeyAlias)
                keyPassword = requireNotNull(researchKeyPassword)
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        getByName("debug") {
            buildConfigField("String", "BENCH_GIT_SHA", "\"$benchGitSha\"")
            buildConfigField("String", "BENCH_GIT_STATE", "\"$benchGitState\"")
            buildConfigField("boolean", "PARTICIPANT_READY", "false")
        }

        create("researchRelease") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            isDebuggable = false
            isMinifyEnabled = false
            buildConfigField("boolean", "PARTICIPANT_READY", "false")

            if (researchSigningAvailable) {
                signingConfig = signingConfigs.getByName("research")
            }
        }
    }

    flavorDimensions += "study"
    productFlavors {
        create("core") {
            dimension = "study"
            applicationIdSuffix = ".core"
            versionNameSuffix = "-core"
            resValue("string", "app_name", "ARC Regulation Mobile: Podstawowy")
            buildConfigField("String", "PAPER_ID", "\"P1\"")
            buildConfigField("boolean", "FACIAL_GAZE_ENABLED", "false")
            buildConfigField("boolean", "BILATERAL_AUDIO_ENABLED", "false")
            buildConfigField("boolean", "EMBODIED_AR_ENABLED", "false")
            buildConfigField("boolean", "EEG_ENABLED", "false")
        }
        create("facial") {
            dimension = "study"
            applicationIdSuffix = ".facial"
            versionNameSuffix = "-facial"
            resValue("string", "app_name", "ARC Regulation Mobile: Mimika")
            buildConfigField("String", "PAPER_ID", "\"P2\"")
            buildConfigField("boolean", "FACIAL_GAZE_ENABLED", "true")
            buildConfigField("boolean", "BILATERAL_AUDIO_ENABLED", "false")
            buildConfigField("boolean", "EMBODIED_AR_ENABLED", "false")
            buildConfigField("boolean", "EEG_ENABLED", "false")
        }
        create("bilateral") {
            dimension = "study"
            applicationIdSuffix = ".bilateral"
            versionNameSuffix = "-bilateral"
            resValue("string", "app_name", "ARC Regulation Mobile: Dźwięk")
            buildConfigField("String", "PAPER_ID", "\"P3\"")
            buildConfigField("boolean", "FACIAL_GAZE_ENABLED", "false")
            buildConfigField("boolean", "BILATERAL_AUDIO_ENABLED", "true")
            buildConfigField("boolean", "EMBODIED_AR_ENABLED", "false")
            buildConfigField("boolean", "EEG_ENABLED", "false")
        }
        create("embodiedAr") {
            dimension = "study"
            applicationIdSuffix = ".ar"
            versionNameSuffix = "-ar"
            resValue("string", "app_name", "ARC Regulation Mobile: Ruch i AR")
            buildConfigField("String", "PAPER_ID", "\"P4\"")
            buildConfigField("boolean", "FACIAL_GAZE_ENABLED", "false")
            buildConfigField("boolean", "BILATERAL_AUDIO_ENABLED", "false")
            buildConfigField("boolean", "EMBODIED_AR_ENABLED", "true")
            buildConfigField("boolean", "EEG_ENABLED", "false")
        }
        create("eeg") {
            dimension = "study"
            applicationIdSuffix = ".eeg"
            versionNameSuffix = "-eeg"
            resValue("string", "app_name", "ARC Regulation Mobile: EEG")
            buildConfigField("String", "PAPER_ID", "\"P5\"")
            buildConfigField("boolean", "FACIAL_GAZE_ENABLED", "false")
            buildConfigField("boolean", "BILATERAL_AUDIO_ENABLED", "false")
            buildConfigField("boolean", "EMBODIED_AR_ENABLED", "false")
            buildConfigField("boolean", "EEG_ENABLED", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
}

dependencies {
    implementation("org.matpomgit:lib-adapt:0.1.0")
    add("bilateralImplementation", "org.matpomgit:lib-audio-stereo:0.1.0")
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    testImplementation("junit:junit:4.13.2")
    // JVM integration tests only; Android continues to use its built-in SQLite engine.
    testImplementation("org.xerial:sqlite-jdbc:3.54.1.0")
}

