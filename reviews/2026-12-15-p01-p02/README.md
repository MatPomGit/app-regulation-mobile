# ARC-ADHD: P01/P02 engineering evidence v1.1.1

Record date: 2026-12-15. Source: three owner-supplied schema-1 JSON reports, reproduced field-for-field from the chat (formatting normalized). Synthetic responses; no participant data, images, identifiers or raw camera frames. Related: [PR #17](https://github.com/MatPomGit/app-regulation-mobile/pull/17), [#7](https://github.com/MatPomGit/app-regulation-mobile/issues/7), [#11](https://github.com/MatPomGit/app-regulation-mobile/issues/11).

## Provenance

- [AB](p02-ab.json): camera OFF then ON; [BA](p02-ba.json): ON then OFF; [P01 standalone](p01.json): OFF only.
- Build label: `0.1.0-dev-facial`; source SHA of installed APK: UNAVAILABLE (not supplied). Repository baseline for this record: `97e372ca8a856be3bb7a13c5d56b8931933a7b9d`; PR #17 source HEAD: `2225fa107336f8a7476166834a0228901281788a`. Neither is an attestation of the installed binary.
- Owner-reported conditions (2026-12-15): all five runs on the same phone; artificial lighting; camera directed at a stationary object in ON runs; no other heavily loading applications reported. These are operator declarations, not instrumented measurements. Camera resolution 640x480 in both ON runs.
- Device model, Android version, display refresh rate, exact illumination level and measured background load: UNAVAILABLE. No personal device identifiers inferred from chat metadata.
- Scenario: `rule_b_alternating_synthetic_overlap_1500_500_v1`. Five 30 s runs; 12 synthetic trials per run; 1,500 ms response window; nominal 2,000 ms cadence.

## Results

| Metric | AB OFF | AB ON | BA OFF | BA ON |
|---|---:|---:|---:|---:|
| FrameMetrics samples | 69 | 24 | 24 | 24 |
| FrameMetrics TOTAL_DURATION P95 (ms) | 13.886403 | 14.447068 | 13.651329 | 14.188749 |
| Absolute programmatic start error P95 (ms) | 39 | 11 | 48 | 16 |
| Third computable update (ms) | 19532 | 19512 | 19542 | 19514 |
| Actual close (ms) | 30004 | 30001 | 30005 | 30001 |
| Valid closed trials | 12 | 12 | 12 | 12 |
| FrameMetrics delivery drops | 0 | 0 | 0 | 0 |
| Engineering camera coverage | N/A | 12/12 | N/A | 12/12 |

AB and BA report pair_comparable=true. Observed ON minus OFF P95 differences: AB +0.560665 ms and -28 ms (schedule); BA +0.537420 ms and -32 ms. Unweighted mean of run-level frame P95: OFF 13.768866 ms, ON 14.3179085 ms; difference +0.5490425 ms (+3.99%). Mean run-level schedule P95: OFF 43.5 ms, ON 13.5 ms; difference -30 ms (-68.97%). These are means of quantiles, not pooled quantiles. Across the P02 pairs, all 48 trials closed, 141 FrameMetrics samples total, zero reported notification drops, camera coverage 24/24 eligible trials. Minimum third-update margin: 10,458 ms. Session closure overshoot: 1–5 ms.

## Standalone P01

| Metric | P01 OFF |
|---|---:|
| FrameMetrics samples | 69 |
| FrameMetrics TOTAL_DURATION P95 (ms) | 12.591234 |
| Absolute programmatic start error P95 (ms) | 33 |
| Third computable update (ms) | 19527 |
| Margin before horizon (ms) | 10473 |
| Actual close (ms) | 30000 |
| Valid closed trials | 12/12 |
| FrameMetrics delivery drops | 0 |
| Inter-trial gaps (ms) | 499–502 |
| Response windows (ms) | 1500–1504 |

PASS: all 12 trials closed, five computable updates, third update strictly before horizon, reported scheduling P95 agrees with nearest-rank recomputation. FAIL: one of 11 inter-trial gaps is 499 ms (zero-based trials 4→5). Retained unchanged; strict nominal minimum is 500 ms. The report's pair_comparable=false and null deltas are expected for a single OFF run; not a failed comparison. The standalone run is excluded from paired P02 summaries. Across all three reports: 60/60 trials, 210 FrameMetrics samples, zero reported notification drops, 5/5 third updates before the horizon, 6/55 gaps below 500 ms (all 499 ms). Device model, OS, display refresh rate and installed build SHA remain unconfirmed.

## Checks and interpretation

- PASS (data consistency): both orders, 12 trials/run, chronological trace, 1,500 ms minimum response window, nearest-rank P95 start deviation, third update from third non-null update timestamp, coverage counts, pair differences.
- FAIL (strict nominal 500 ms inter-trial gap): 5/44 P02 recorded gaps below 500 ms: AB ON, zero-based trial 0→1: 499 ms; AB ON, zero-based trial 9→10: 499 ms; AB ON, zero-based trial 10→11: 499 ms; BA ON, zero-based trial 2→3: 499 ms; BA ON, zero-based trial 6→7: 499 ms. Retained unchanged; possible timer granularity or scheduling effect, not verified. The app's comparability flag does not test this condition.
- PASS (observed P01 fixture condition): third update strictly before 30 s in 5/5 runs (including standalone P01).
- PASS (observed P02 comparability/completeness): two reported comparable pairs with no delivery drops and 24/24 eligible ON trials technically usable. No general performance threshold is defined.
- UNAVAILABLE: installed source SHA, device model, OS, refresh rate and instrumented environmental/load measurements; raw frame-duration samples, so frame P95 cannot be independently recomputed.
- NOT_RUN: independent device rerun, formal device qualification, thermal/battery/physical onset validation, face or gaze validity, participant validation and release qualification.

The frame metric describes rendered window frames, not camera processing time or continuous FPS. Zero delivery drops does not establish zero rendering or camera frame drops. The low number and unequal counts of window-frame samples constrain comparisons. Camera coverage means at least one frame passing the simple luminance check per eligible closed trial, not validated face features. Two pairs support descriptive engineering observations only; no significance, causality or generalization. No participant activation, release, deployment or protocol freeze. Issues #7 and #11 remain open for broader work.

## Change control

Scope: four evidence files only; no app, workflow or contract changes. R0 evidence documentation; rollback by reverting the evidence commits. Validation performed on reconstructed JSON values before commit; repository CI and independent review are separate from these checks.
