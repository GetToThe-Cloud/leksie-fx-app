# DJ Performance FX

Private, offline-first native Android performance effects processor and 16-pad sampler. The original interface and DSP are project-owned; no Pioneer firmware, samples, branding or visual assets are included.

## Milestones 0–1 status

- Native Kotlin/Compose tablet interface, USB input/output selection, safe stream start/stop, actual input/output meters, manual BPM and tap tempo.
- Native C++17 DSP through Oboe: stereo passthrough, low-pass/high-pass, tempo-division echo, FX bypass, output limiter and independent sampler bus.
- 16 one-shot pads, offline WAV/MP3 decode through Android MediaCodec, mono/stereo, up to 10 seconds per pad, eight simultaneous voices and stop-all.
- Gradle/NDK build, JVM tests, native host DSP tests and private Actions debug APK artifact.
- No emulator, USB, round-trip latency or hardware stress result is claimed here yet.

## Build

Requirements: JDK 17, Android SDK Platform 36, Android NDK `27.2.12479018`, CMake `3.22.1`, and the SDK licenses accepted. The Gradle Wrapper pins Gradle 8.13 and its published SHA-256 checksum.

```powershell
./gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

The debug APK is written under `app/build/outputs/apk/debug/`. CI uploads the development debug APK, a SHA-256 file, build metadata, and test reports in **Actions → Android CI → Artifacts**. The signed v0.1.0 test release is available on [GetToTheCloud](https://www.gettothe.cloud/dj-performance-fx/) or [GitHub Releases](https://github.com/GetToThe-Cloud/leksie-fx-app/releases/tag/v0.1.0). Download the artifact ZIP while signed into GitHub, extract it, transfer the APK to the tablet, then allow installation from that file manager when Android asks. The debug key is ephemeral on GitHub runners; an APK from a later run may require uninstalling the previous debug build and can remove its app-private sample assignments.

## First use

1. Connect the UCA202 to the Tab A9+ with a USB-C OTG adapter/hub and connect the RCA output to a LINE/AUX input on the mixer.
2. Keep the mixer and PA muted or very low. Set the DJ mixer SEND low, start with the app output at its default 25%, then raise levels slowly while checking input/output meters.
3. Use **SAMPLER TEST** first to confirm output and assigned user audio. Use **START LIVE USB** only after selecting the USB input and output and granting audio permission.
4. Import user-owned WAV/MP3 files using **LOAD AUDIO**. Empty pads are selectable before an audio route starts. Replacing an assigned file asks for confirmation.
5. **FX BYPASS** bypasses only the DSP effect and keeps dry audio and samples. **STOP ALL SAMPLES** stops sample voices. **PANIC MUTE** mutes the app's output; it is not a hardware fail-through.

See [audio routing](docs/audio-routing.md), [hardware test plan](docs/hardware-test-plan.md), [architecture](docs/architecture.md), [decisions](docs/decisions.md), [release signing](docs/release-signing.md), and [roadmap](docs/roadmap.md).

## Current limits

- The engine requests 48 kHz stereo float streams and fails safely if Android negotiates another format. Android device listing and route behavior can vary by tablet and USB interface.
- Initial pad playback is one-shot, immediate and dry. No auto BPM/phase detection, quantized capture, hold/loop, FX-to-sample routing, per-pad trim, waveform editor, multiple banks or MIDI yet.
- Imported audio is kept through its local SAF URI grant and decoded again after app restart. Keep source files available. Each pad is limited to 10 seconds.
- USB clock drift is not actively resampled yet. Ring overflow and underflow are counted and shown; long-duration full-duplex stability needs the documented hardware test.
- Bypass and panic mute are software controls. The app cannot pass audio through after Android, USB, power or app failure.
- The app stops audio when it leaves the foreground. Bluetooth routes are excluded because their monitoring latency is unsuitable for live effects.
- A signed v0.1.0 pre-release is available from the [public release page](https://github.com/GetToThe-Cloud/leksie-fx-app/releases/tag/v0.1.0). No physical hardware validation is recorded yet.
