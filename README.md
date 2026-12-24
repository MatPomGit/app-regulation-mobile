# Regulation Mobile

Android/Kotlin/Jetpack Compose engineering prototype for regulation training and executive-control tasks. Scientific owner: Mateusz Pomianek. License: Apache-2.0.

The application serves planned MSC-ADHD manuscripts in ARC Neuro and ARC XR (see [variant mapping](android/VARIANTS.md)). Regulation Mobile is the application name; MSC-ADHD identifiers refer to manuscripts, not a separate research programme.

The migrated project is in [android/](android/README.md). Five build flavors: core, facial, bilateral, embodiedAr and eeg. Optional flavor names indicate research scope, not validated sensor functionality. Participant readiness is false. No clinical use, participant recruitment or distribution is authorized by this source migration.

## Build and test

JDK 17, Android SDK 37 and Gradle 9.6.0 are the source project's declared environment.

```bash
cd android
gradle :app:testCoreDebugUnitTest :app:lintCoreDebug
gradle :app:assembleCoreDebug :app:assembleFacialDebug :app:assembleBilateralDebug :app:assembleEmbodiedArDebug :app:assembleEegDebug
```

For the planned owner-only engineering prerelease and Obtainium setup, see [installation](docs/installation.md). No APK release has been published. Physical device validation remains pending. The separate synthetic template event contract is not the Android journal API. See [architecture](ARCHITECTURE.md).
