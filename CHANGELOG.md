# Changelog

## Unreleased — Phase 4 hardening

- Add bounded adaptive input/output clock drift correction with fractional stereo ring-buffer reads and visible applied correction diagnostics.
- Harden USB route loss handling during startup and active playback, and serialize poller shutdown before native engine destruction.
- Add accessible level-meter semantics and increase compact controls to 48 dp touch targets.
- Add host tests for ring interpolation, occupancy convergence in both drift directions and correction bounds.
- RX3 and UCA202 routing, physical latency, tablet accessibility and sustained hardware acceptance remain to be tested on the target setup.

## 0.3.0 — Phase 3 DSP preview

- Add a neutral-reconstructing three-band isolator with smoothed −24 to +6 dB band controls.
- Add sample-window beat repeat at 1/1, 1/2, 1/4, 1/8 and 1/16 beat divisions.
- Add live PCM onset snapshots and a Kotlin tempo/phase tracker with confidence, manual override and half/double BPM correction.
- Add phase-aware 1/2/4/8-bar buildup macros with original filtered noise, rising tone and accelerating snare-like roll.
- Add native and Kotlin regression coverage for isolator reconstruction, repeat windows, buildup output, tempo and macro scheduling.
- Break/release FX and editable combo presets remain open Phase 3 work; physical hardware and timing acceptance have not been run.

# Changelog

## 0.2.0 — Phase 2 sampler

- Add the dedicated BeatFlux Sampler page with 4, 8 and 16 pad layouts and paging.
- Add four default, editable banks and offline persistence for bank selection, pad layout, pad settings, sample level and ducking.
- Add pad labels/colors, gain, trim, fades, one-shot/hold/toggle-loop, retrigger, choke, quantization and optional FX routing.
- Add per-pad playback progress, a shared sample output meter, optional music-only ducking and persistent STOP ALL.
- Add version 1 offline sample-bank ZIP import/export with archive and decoded-audio validation.
- Add archive, persistence, screen layout/editor and generated PCM WAV decoder tests.
- Keep `cloud.gettothe.djfx` and the established signing identity for installable updates.

