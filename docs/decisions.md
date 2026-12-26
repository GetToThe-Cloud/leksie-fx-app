# Implementation decisions

## Toolchain and packaging

- Kotlin, Jetpack Compose, Android Gradle Plugin 8.13.2, Gradle 8.13, JDK 17, compile SDK 36, minimum SDK 26, Android NDK 27.2.12479018 and CMake 3.22.1.
- Oboe 1.11.2 through its Google Maven Prefab package, requested for AAudio/OpenSL ES fallback behavior. ARM64 and x86_64 are packaged; ARM64 is the tablet target.
- Stable application ID: `cloud.gettothe.djfx`. Display name remains configurable by changing the resource/manifest label. Version starts at `0.1.0` / versionCode `1`.
- Compose uses a pinned stable BOM and the Kotlin Compose compiler plugin. The Gradle distribution SHA-256 is pinned in the Wrapper properties; GitHub Actions validates Wrapper files and uses pinned action commit SHAs.

## Audio choices

- The first hardware proof requests 48 kHz, two-channel float streams in shared mode. UCA202 advertises up to 48 kHz; actual Android negotiation remains a physical-device check.
- A fixed SPSC ring isolates input and output callback timing. Underflow produces silence; overflow drops input and is counted. No device ID or model identifier is hard-coded.
- FX is a one-pole high/low-pass or stereo echo with bounded feedback and a wet/dry control. The dry sample bus remains separate. These are original starter algorithms and do not imitate Pioneer code or presets.
- Sample decode runs off the real-time thread with Android MediaCodec and resamples to 48 kHz. A 10-second per-pad limit bounds memory for this milestone. Audio is selected locally through SAF and never bundled or uploaded.
- The native callback has eight fixed voice slots. It mixes multiple pads and steals the oldest voice when necessary.

## Deliberate limitations

- No live automatic BPM/beat phase, quantization, beat repeat, loops/hold, advanced three-band isolator, bank import/export, MIDI or release signing yet.
- Sample settings beyond the URI and label are not editable yet. No waveform editor or preview/cue output is implied.
- The paired stream must negotiate exactly 48 kHz stereo float. A later change may add explicit device-rate conversion after real UCA202 measurements.
- Android's hardware route, USB charging while hosting, measured latency, thermal behavior and long-run stability remain unverified until the user performs the hardware plan.
