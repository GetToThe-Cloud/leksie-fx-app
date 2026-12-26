# Milestone checklist

## Milestone 0 — bootstrap

- [x] Kotlin/Compose Android application, stable package ID, Gradle Wrapper and native CMake build.
- [x] Oboe JNI engine skeleton, original tablet-first performance interface and tablet Compose preview.
- [x] Initial Kotlin and native tests; GitHub Actions CI and installable debug artifact workflow.
- [x] Remote CI is green and has produced an installable debug APK artifact; the signed release is distributed separately.

## Milestone 1 — hardware proof of concept

- [x] Android USB input/output enumeration and explicit device selection.
- [x] Shared 48 kHz stereo float Oboe stream request, live passthrough, sample-only test mode, actual meters and stream diagnostics.
- [x] Low/high-pass, tempo-division echo, manual BPM/tap, software FX bypass and safe route stop/error handling.
- [x] SAF user audio import, 16-pad one-shot bank, eight voices, independent sample gain and stop-all.
- [ ] Verify mono/stereo simultaneous UCA202 input/output, mixer routing, USB disconnect and lifecycle on the Tab A9+.
- [ ] Record 30-minute then two-hour physical tests and controlled round-trip latency evidence.

## Milestone 2 — full sampler

- [x] Multiple editable banks, per-pad label/gain/trim/fades and hold/loop/toggle modes.
- [x] Choke groups, optional quantization and music-only ducking.
- [x] Versioned offline bank import/export with archive validation and missing-file handling tests.
- [x] Dedicated Sampler page with 4/8/16 pad layouts, paging, progress display and sample-only output mode.
- [x] Compose instrumentation smoke tests on the Android API 35 x86_64 emulator (6 tests passed in [GitHub Actions run 51963615813](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813)).
- [ ] Physical tablet, USB interface and mixer acceptance; follow `hardware-test-plan.md` and report in `test-results.md`.

## Milestone 3 — DJ performance DSP

- [x] Stable three-band isolator, confidence-aware live onset/tempo and beat-phase tracking, beat repeat divisions 1/1 through 1/16, and beat-aware buildup scheduling.
- [x] Original procedural buildup layer with filtered noise, a rising tone and an accelerating snare-like roll; 1/2/4/8-bar macros.
- [x] Break FX (echo, reverb, gate, stutter, roll and reverse roll) plus echo out, vinyl brake and backspin release controls on the live-input path.
- [x] Editable combo FX presets and a beat-phase visualizer.
- [x] Per-pad waveform/trim preview, semitone pitch, reverse and 2/4/8-pad slices backed by shared sample ownership.
- [x] Local scenes restore BPM, FX, bank and pad settings; route profiles resolve by exact current device labels and require explicit Start.
- [ ] Verify phase tracking and macro timing on the Galaxy Tab A9+ and record evidence in `test-results.md`.

## Milestone 4 — production hardening

- [x] Adaptive input/output drift correction with bounded ring occupancy feedback, callback-safe fractional interpolation, lifecycle race hardening and accessibility improvements.
- [ ] RX3 routing acceptance on the target hardware; follow `hardware-test-plan.md` and record results.
- [ ] Documented round-trip latency and full hardware acceptance on the target setup.
- [x] Configure a user-owned signing key in encrypted GitHub repository secrets for signed releases.
