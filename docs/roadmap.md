# Milestone checklist

## Milestone 0 — bootstrap

- [x] Kotlin/Compose Android application, stable package ID, Gradle Wrapper and native CMake build.
- [x] Oboe JNI engine skeleton, original tablet-first performance interface and tablet Compose preview.
- [x] Initial Kotlin and native tests; GitHub Actions CI and installable debug artifact workflow.
- [ ] First remote CI run green and APK artifact downloaded/verified.

## Milestone 1 — hardware proof of concept

- [x] Android USB input/output enumeration and explicit device selection.
- [x] Shared 48 kHz stereo float Oboe stream request, live passthrough, sample-only test mode, actual meters and stream diagnostics.
- [x] Low/high-pass, tempo-division echo, manual BPM/tap, software FX bypass and safe route stop/error handling.
- [x] SAF user audio import, 16-pad one-shot bank, eight voices, independent sample gain and stop-all.
- [ ] Verify mono/stereo simultaneous UCA202 input/output, mixer routing, USB disconnect and lifecycle on the Tab A9+.
- [ ] Record 30-minute then two-hour physical tests and controlled round-trip latency evidence.

## Milestone 2 — full sampler

- [ ] Multiple editable banks, per-pad label/gain/trim/fades and hold/loop/toggle modes.
- [ ] Choke groups, optional quantization and music-only ducking.
- [ ] Versioned offline bank import/export with archive validation and missing-file handling tests.

## Milestone 3 — DJ performance DSP

- [ ] Stable three-band isolator, beat/phase tracking with confidence, beat repeat and macro scheduling.
- [ ] Original build/break/release FX, editable combo presets and improved performance visualization.

## Milestone 4 — production hardening

- [ ] Adaptive input/output drift correction, extended lifecycle/stress review, accessibility and RX3 routing acceptance.
- [ ] Documented round-trip latency and hardware acceptance on the target setup.
- [ ] Configure a user-owned signing key in encrypted GitHub secrets before any signed private release.
