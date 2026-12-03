# Roadmap: ARC Regulation Mobile

Version: 1.0.0 | 2026-12-03 | Engineering prototype, not participant-ready

## Current baseline

One Android codebase under [android/](android/README.md) builds five flavors. The timed Signal Gate uses a monotonic clock and commits completed engineering trials to the private SQLite journal before advancing. The preview does not produce a validated recovery score, participant export, or network upload. See [persistence](android/PERSISTENCE.md) and [security](SECURITY.md).

[Android engineering CI](https://github.com/MatPomGit/app-regulation-mobile/actions/runs/46293574242) passed at `4023becd6dac1ea7c0a5413c25f171266f1c22fb`. This is build and engineering-test evidence, not device qualification. The [dependency record](docs/dependencies.md) documents the pinned Kotlin `lib-adapt` and bilateral-only `lib-audio-stereo` builds. Playback, session control and study scoring stay in the app.

## P0: Qualify the Core and its comparator

| Work | Acceptance evidence |
| --- | --- |
| [Core session and accessibility](https://github.com/MatPomGit/app-regulation-mobile/issues/6) | Deterministic tests cover challenge, pause, strategy, resume, accessible stop and interruption. Missing or unmatched calibration yields an explicit invalid result, not a recovery score. |
| [Device qualification](https://github.com/MatPomGit/app-regulation-mobile/issues/7) | Run the Core flow on physical devices against thresholds set before the run. Record APK revision, OS/device, input timing, frame drops, restart and accessibility results. Keep this separate from CI. |
| [Matched active control](https://github.com/MatPomGit/app-regulation-mobile/issues/10) | Synthetic traces verify matched task timing and that the comparator cannot enter challenge, regulation or recovery paths. Preserve the protocol boundary for [MSC-ADHD-P01](https://github.com/MatPomGit/arc-neuro/tree/main/manuscripts/MSC-ADHD-P01). |
| [Reproducible migration acceptance](https://github.com/MatPomGit/app-regulation-mobile/issues/12) | Record all five debug builds, SQLite regressions and both LIB revisions at the exact tested SHA. Confirm ownership and remaining legacy functions before any retirement decision. |

## P1: Protect the data path and qualify optional modules

- [Offline storage and export](https://github.com/MatPomGit/app-regulation-mobile/issues/8): with synthetic fixtures, verify atomic commit, restart/replay, duplicate handling, retention and export allowlists. The engineering journal is unencrypted; do not enable participant collection or export under this plan.
- [Optional variants](https://github.com/MatPomGit/app-regulation-mobile/issues/11): follow the [flavor-to-manuscript mapping](android/VARIANTS.md). Verify stereo routing and interruption for bilateral audio before treating it as device-qualified. Keep facial, embodied AR and EEG fail-closed when permissions, hardware or timing guarantees are absent. First verify contracts and fixtures, then collect separate physical-device evidence per flavor.
- Evaluate shared `lib-events` or `lib-sync` only if a versioned candidate demonstrably fits the approved export envelope or a concrete multi-device acquisition need. Neither is an adopted dependency or a blocker for Core.

## P2: Prepare an engineering prerelease

For [distribution readiness](https://github.com/MatPomGit/app-regulation-mobile/issues/9), record the tested commit, flavor, artifact and verification steps. Check signing, license and rollback separately. A roadmap merge does not authorize distribution, clinical use, or a participant study.

**Next PR:** close the first verifiable gap in the Core stop/interruption/restart acceptance tests before expanding optional integrations.
