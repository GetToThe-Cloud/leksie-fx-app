# BeatFlux | Performance FX

Public source for an offline-first native Android performance effects processor and 16-pad sampler. BeatFlux is the owner-selected app name. The original interface and DSP are project-owned; no Pioneer firmware or samples are included.

## Milestones 0–1 status

- Native Kotlin/Compose tablet interface, USB input/output selection, safe stream start/stop, actual input/output meters, manual BPM and tap tempo.
- Native C++17 DSP through Oboe: stereo passthrough, low-pass/high-pass, tempo-division echo, FX bypass, output limiter and independent sampler bus.
- 16 one-shot pads, offline WAV/MP3 decode through Android MediaCodec, mono/stereo, up to 10 seconds per pad, eight simultaneous voices and stop-all.
- Gradle/NDK build, JVM tests, native host DSP tests and Actions debug APK artifact.
- Compose UI smoke tests passed on an Android API 35 x86_64 emulator. Physical USB routing, round-trip latency and hardware stress remain unverified.

## Milestone 2 sampler

- Dedicated Sampler page with 4, 8 or 16 visible pads, paging for smaller layouts, four starter banks and locally saved bank selection/layout.
- Editable label/color, gain, trim, fades, one-shot/hold/toggle-loop, retrigger policy, choke group, quantization and optional FX routing.
- Version 1 offline ZIP bank import/export. Archives are validated before installation; included audio is copied into app-private storage.
- Sample-only output mode does not request microphone permission. Samples remain dry by default; optional ducking attenuates the live music bus only.
- Pad playback progress and sample output meter. Samples still require a connected output route to be audible.

## Phase 3 and show workflow

- Beat-phase visualization, editable FX combination presets, live-input break effects and release effects.
- Per-pad waveform preview, trim range, reverse and semitone pitch. Split one loaded sample across 2, 4 or 8 consecutive pads.
- Save and recall scenes with BPM, FX, sample levels, active bank and all pad settings. Save route profiles by device labels; selecting a profile never starts audio automatically.

## Responsive performance UI

- Material 3 dark and light themes with a shared actual-route, stream-rate, meter and BPM/TAP top bar.
- Full FX dashboard with a dial, filter/echo/reverb/noise/spiral/roll controls, three-band EQ, quick pads and release effects.
- Dedicated sampler dashboard with adaptive tablet pad sizing, 4/8/16 layouts, edit/lock and persistent Stop All.
- Compact layouts remain available on phone screens; layout breakpoints, native range limits and hardware checks are documented in [ui-implementation.md](docs/ui-implementation.md).

## Build

Requirements: JDK 17, Android SDK Platform 36, Android NDK `27.2.12479018`, CMake `3.22.1`, and the SDK licenses accepted. The Gradle Wrapper pins Gradle 8.13 and its published SHA-256 checksum.

```powershell
./gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

The debug APK is written under `app/build/outputs/apk/debug/`. CI uploads the development debug APK, a SHA-256 file, build metadata, and test reports in **Actions → Android CI → Artifacts**. The signed v0.5.0 pre-release APK is available on the [public release page](https://github.com/GetToThe-Cloud/leksie-fx-app/releases/tag/v0.5.0). Download a release APK, transfer it to the tablet, then allow installation from that file manager when Android asks. Signed releases use the same application ID and configured stable signing key so a newer release can update an earlier one.

## First use

1. Connect the UCA202 to the Tab A9+ with a USB-C OTG adapter/hub and connect the RCA output to a LINE/AUX input on the mixer.
2. Keep the mixer and PA muted or very low. Set the DJ mixer SEND low, start with the app output at its default 25%, then raise levels slowly while checking input/output meters.
3. Use **START SAMPLER OUTPUT** on the Sampler page (or **SAMPLER TEST** on Full FX) first to confirm output and assigned user audio without opening live input. Use **START LIVE USB** only after selecting the USB input and output and granting audio permission.
4. To transfer from a Mac or PC, open **SAMPLER → TRANSFER**, start the temporary Wi-Fi server, copy its link, and open it in a browser on the same Wi-Fi. Drag audio files onto the page. Then use **SAMPLER → EDIT MODE → EDIT PAD → LOAD AUDIO** to assign an upload. On Android 10 and newer uploads appear under **Music/BeatFlux**. Empty pads are selectable before an audio route starts. Replacing an assigned file asks for confirmation.
5. **FX BYPASS** bypasses only the DSP effect and keeps dry audio and samples. **STOP ALL SAMPLES** stops sample voices. **PANIC MUTE** mutes the app's output; it is not a hardware fail-through.

The transfer page is a local browser uploader, not a network drive mounted in Finder or Explorer. It has no cloud endpoint or discovery service and stops with the app or after 15 minutes. See the [local sample transfer guide](docs/local-sample-transfer.md).

See [sampler guide and archive format](docs/sampler.md), [responsive UI notes](docs/ui-implementation.md), [audio routing](docs/audio-routing.md), [hardware test plan](docs/hardware-test-plan.md), [architecture](docs/architecture.md), [decisions](docs/decisions.md), [release signing](docs/release-signing.md), and [roadmap](docs/roadmap.md).

## Current limits

- The engine requests 48 kHz stereo float streams and fails safely if Android negotiates another format. Android device listing and route behavior can vary by tablet and USB interface.
- Sample files are limited to 10 seconds and decoded into app memory. Bank archives accept up to 8 MiB per sample and 72 MiB total; at most eight banks are stored.
- Loop playback is a basic sample loop. It has no beat-stretching, BPM synchronization or crossfade editor. Quantization schedules a trigger to the next grid using manually entered BPM.
- Per-pad progress refreshes with the 100 ms engine status poll. Pad settings take effect on the next trigger; an already-playing voice keeps its captured settings.
- Original SAF audio is decoded again after app restart. Keep source files available. Audio copied in a bank archive is kept in app-private storage.
- A bounded adaptive input/output clock correction is visible with its ring fill. Its applied ppm is not a hardware clock measurement; ring underflow and overflow and long-duration stability still need the documented hardware test.
- Bypass and panic mute are software controls. The app cannot pass audio through after Android, USB, power or app failure.
- The app stops audio when it leaves the foreground. Bluetooth routes are excluded because their monitoring latency is unsuitable for live effects.
- No physical hardware validation, measured round-trip latency or live-stability result is recorded yet. See the [hardware test plan](docs/hardware-test-plan.md).

