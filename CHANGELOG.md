# Changelog

## 0.5.4 (pre-release) — Responsive performance UI

- Rework the dark/light palette and shared navigation to match the supplied BeatFlux tablet and phone layouts.
- Add square 4/8/16 sampler grids with phone landscape and tablet portrait/landscape arrangements, plus saved scene shortcuts when configured.
- Add a vertical FX amount fader, a large release control, and an active sample progress footer without inventing track duration.
- Keep the −12 dB to +6 dB EQ range aligned with the current native isolator.
- Bump the Android version to 0.5.4 (versionCode 9).

## 0.5.3 (pre-release) — Sampler EQ, longer samples and responsive pad sizing

- Apply the three-band EQ to both live input and sampler output using independent filter state.
- Raise the sample duration limit from 10 seconds to 2 minutes, with per-sample PCM and aggregate native memory budgets.
- Let 4/8/16 pad tiles use the available landscape height instead of capping them at short fixed heights; use tighter corners and a phone-safe two-column layout.
- Bump the Android version to 0.5.3 (versionCode 8).

## 0.5.2 (pre-release) — Android audio picker compatibility

- Allow audio files whose Android document provider reports a generic MIME type to be selected; the decoder validates selected content.
- Add Android instrumentation coverage for the sample picker MIME filter.
- Bump the Android version to 0.5.2 (versionCode 7).

## 0.5.1 (pre-release) — QR-assisted local transfer

- Display a scannable QR code for the active local upload link, with the full URL and tablet clipboard fallback.
- Bump the Android version to 0.5.1 (versionCode 6).

## 0.5.0 (pre-release) — Local sample transfer and responsive UI

- Add a temporary foreground-only local Wi-Fi upload page for user-owned samples, using a random session URL and documented file/session limits.
- Add a dark/light BeatFlux design system, shared route/meter/BPM top bar and tablet/phone responsive layouts.
- Add the Full FX amount dial, six mode selectors, time/feedback/wet controls, EQ faders, beat divisions, quick pads and release actions.
- Add a dedicated sampler dashboard with bank navigation, 4/8/16 layouts, edit/lock controls, sample level and Stop All.
- Keep advanced FX, saved combinations and beat-phase visualization available in an expandable panel; Stop All remains reachable while on Full FX.
- Add dark/light tablet previews, a phone preview and Compose UI coverage. Physical device layout and audio checks remain open.

## 0.4.0 — Break FX, sampler editing and show tools

- Add live-input echo, reverb, gate, stutter, roll and reverse-roll break effects, plus echo out, vinyl brake and backspin releases.
- Add editable combo presets, beat-phase visualization, saved performance scenes and route profiles that require an explicit Start.
- Add a per-pad waveform preview, trim display, semitone pitch and reverse playback, plus 2/4/8-pad sample slicing with shared native sample ownership.
- Add local codec, native DSP, persistence and Compose coverage for the new features.
- Keep hardware routing, physical latency, accessibility and sustained stability acceptance open for the target tablet and interfaces.

## 0.3.0 — Phase 3 DSP preview

- Add a neutral-reconstructing three-band isolator with smoothed −24 to +6 dB band controls.
- Add sample-window beat repeat at 1/1, 1/2, 1/4, 1/8 and 1/16 beat divisions.
- Add live PCM onset snapshots and a Kotlin tempo/phase tracker with confidence, manual override and half/double BPM correction.
- Add phase-aware 1/2/4/8-bar buildup macros with original filtered noise, rising tone and accelerating snare-like roll.
- Add native and Kotlin regression coverage for isolator reconstruction, repeat windows, buildup output, tempo and macro scheduling.
- Physical hardware and timing acceptance have not been run.

# Changelog

## 0.2.0 — Phase 2 sampler

- Add the dedicated BeatFlux Sampler page with 4, 8 and 16 pad layouts and paging.
- Add four default, editable banks and offline persistence for bank selection, pad layout, pad settings, sample level and ducking.
- Add pad labels/colors, gain, trim, fades, one-shot/hold/toggle-loop, retrigger, choke, quantization and optional FX routing.
- Add per-pad playback progress, a shared sample output meter, optional music-only ducking and persistent STOP ALL.
- Add version 1 offline sample-bank ZIP import/export with archive and decoded-audio validation.
- Add archive, persistence, screen layout/editor and generated PCM WAV decoder tests.
- Keep `cloud.gettothe.djfx` and the established signing identity for installable updates.

