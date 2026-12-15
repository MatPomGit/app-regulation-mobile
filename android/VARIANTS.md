# Android build variants

The project uses five product flavors mapped one-to-one to five planned MSC-ADHD manuscripts maintained in the ARC-NEURO and ARC-XR research programmes.

- `core` -> Paper 1
- `facial` -> Paper 2
- `bilateral` -> Paper 3
- `embodiedAr` -> Paper 4
- `eeg` -> Paper 5

Feature selection is compile-time and available through `core/StudyVariant.kt`. Companion features are not runtime toggles in the research build.

The application display name is Regulation Mobile; flavor suffixes distinguish the builds. For compatibility, the existing Android application IDs and namespace (`pl.edu.prz.arcadhd`), historical report filename (`adhd-engineering.json`), signing/build environment variables and Google Play service identifiers retain their original names. They are technical interfaces, not application branding. Future APK/AAB filenames, artifact names and release labels use `regulation-mobile` or Regulation Mobile. Scientific manuscript identifiers and historical evidence are unchanged.

Scientific mapping: MSC-ADHD-P01, P02, P03 and P05 in ARC-NEURO; MSC-ADHD-P04 in ARC-XR.
