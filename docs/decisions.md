# Implementation decisions

## Toolchain and packaging

- Kotlin, Jetpack Compose, Android Gradle Plugin 8.13.2, Gradle 8.13, JDK 17, compile SDK 36, minimum SDK 26, Android NDK 27.2.12479018 and CMake 3.22.1.
- Oboe 1.11.2 through its Google Maven Prefab package, requested for AAudio/OpenSL ES fallback behavior. ARM64 and x86_64 are packaged; ARM64 is the tablet target.
- Stable application ID: `cloud.gettothe.djfx`. The owner-selected display name is BeatFlux; changing it does not change the package or signing identity. Phase 2 is version `0.2.0` / versionCode `2`.
- Compose uses a pinned stable BOM and the Kotlin Compose compiler plugin. The Gradle distribution SHA-256 is pinned in the Wrapper properties; GitHub Actions validates Wrapper files and uses pinned action commit SHAs.

## Audio choices

- The first hardware proof requests 48 kHz, two-channel float streams in shared mode. UCA202 advertises up to 48 kHz; actual Android negotiation remains a physical-device check.
- A fixed SPSC ring isolates input and output callback timing. Underflow produces silence; overflow drops input and is counted. No device ID or model identifier is hard-coded.
- FX is a one-pole high/low-pass or stereo echo with bounded feedback and a wet/dry control. The dry sample bus remains separate. These are original starter algorithms and do not imitate Pioneer code or presets.
- Sample decode runs off the real-time thread with Android MediaCodec and resamples to 48 kHz. A 10-second per-pad limit bounds memory for this milestone. Audio is selected locally through SAF and never bundled or uploaded.
- The native callback has eight fixed voice slots. It mixes multiple pads and steals the oldest voice when necessary.

## Deliberate limitations

- No live automatic BPM/beat phase, quantized capture, beat repeat, advanced three-band isolator or MIDI yet. Quantized pad playback is available against manually entered BPM.
- There is no waveform editor, preview/cue output, beat-stretched loop or loop crossfade editor.
- Signed releases use the owner's configured encrypted GitHub Actions key; no key material is stored in this repository.
- The paired stream must negotiate exactly 48 kHz stereo float. A later change may add explicit device-rate conversion after real UCA202 measurements.
- Android's hardware route, USB charging while hosting, measured latency, thermal behavior and long-run stability remain unverified until the user performs the hardware plan.

## Milestone 2 sampler decisions

- Keep one shared 16-slot bank model behind both performance pages. Layout paging only selects visible slots, and bank changes update sample slots without cutting voices that already hold a previous sample buffer.
- Limit the initial version to eight stored banks and 10 seconds per decoded sample. This bounds offline import, decoder memory and the 8-voice native pool without requiring bundled media.
- Store downloaded/imported bank audio under app-private storage after full archive and media validation. Original files selected through SAF remain user-owned and are never deleted when an assignment or bank is cleared.
- Use a versioned ZIP with a small properties manifest and a flat, explicit sample path allow-list. Reject unknown entries, duplicates, oversized payloads, missing samples and unsupported versions before a new bank is added.
- Quantization uses manually entered BPM and a next-grid schedule. Automatic phase tracking, beat stretching and crossfaded loop points remain unavailable.
- Pad-level edits apply to later triggers; already-playing voices keep a snapshot of their gain, trim, fade, choke and bus settings. This avoids changing callback-owned state in place.
- Pad progress is published as fixed atomic snapshots and sampled by Kotlin at 10 Hz; no callback JNI call, lock or allocation is added.
- The approved BeatFlux visual identity now appears in the application label and performance header. The separate light theme, settings picker, production launcher artwork and animated splash remain later UI work and do not gate sampler audio behavior.

## Local sample transfer decision

- The owner requested a simple Mac/PC-to-tablet transfer path. Add an opt-in HTTP page started from Sampler, bound to the tablet's Wi-Fi IPv4 address, with a cryptographically random 128-bit URL path, no discovery and no outgoing requests.
- Bound each upload to 8 MiB, each session to 16 files and 15 minutes. Stop the listener when the activity leaves the foreground. On Android 10+, store audio in the public Music/BeatFlux media collection; older Android versions use the app-specific Music folder to avoid broad storage permission.
- This is browser drag/drop rather than a mounted Finder/Explorer share. App users still choose uploaded audio through the existing pad LOAD AUDIO picker. The stable app target is API 35; before targeting API 37, add the current Android local-network permission flow.

## Phase 3 show and sampler additions

- Break/release DSP is a separate fixed-storage stage on the live-input path before sample mixing. Its delay, history and loop rings are constructed with the engine; the Oboe callback only reads/writes those buffers and bounded control values. Sample pads stay on their independent dry/FX bus.
- Stutter, roll and reverse roll use a bounded capture window, with tempo-derived sizes limited to the preallocated loop buffer. Echo out, brake and backspin use the delay/history rings and a short crossfade back to live input. These controls have not been physically auditioned on the target route.
- Pad pitch is limited to ±12 semitones and uses a fixed ratio table in native code; reverse is captured when a voice starts. Gain/trim packing was rebalanced to leave bits for those fields while retaining practical gain and trim resolution.
- Slices share one native `SampleBuffer` across pad slots and differ by trim range. URI decode and waveform peak-envelope generation stay on the IO dispatcher. No PCM copy or allocation is added to the callback.
- Scene and preset metadata is stored in app-private SharedPreferences. A scene snapshots one bank's 16 pad assignments/settings and FX/BPM/levels; route profiles store input/output labels and USB flags because Android device IDs can change. Recall does not start the audio route.
- Route profiles match the full displayed label plus USB classification. Missing matches surface a warning and leave route selection to the user.

