# Development prompt — BeatFlux | Performance FX

## 1. Role and mission

You are the lead Android engineer, real-time audio/DSP developer, UX designer, QA engineer and CI/CD maintainer. Build a production-minded native Android DJ performance effects processor and sampler, iteratively, with working code and an installable APK from the first milestone. Do not stop at a mockup or architecture proposal.

The app is inspired by the capabilities of the Pioneer RMX-1000 hardware and its iPad app, but must have its own original interface, identity, audio algorithms and assets. Do not reproduce the Pioneer interface, firmware, protected samples, visual assets or branded design. The project owner has selected **BeatFlux** as the user-facing product name, with the descriptor "Performance FX". Use the display name BeatFlux and keep branding configurable. Do not rename the repository, change the existing Android applicationId/package, signing identity, or reset user data. Trademark/domain availability has not yet been verified; check before public distribution.

Repository: https://github.com/GetToThe-Cloud/leksie-fx-app (PUBLIC at the owner's explicit request after this prompt was written). Keep this existing repository public; do not create another repository or change visibility. The owner authorizes signed public APK releases using the configured stable signing key. Keep tags pointed at the exact source commit used to build each release. Keep all source, documentation, tests, issues/roadmap and build workflows here. English for source code and technical documentation; Dutch for short user-facing progress and installation instructions. When a decision is not blocking, make a reasonable conservative choice and record it.

## 2. Actual target hardware and user scenario

- Samsung Galaxy Tab A9+ (11-inch tablet, landscape).
- Behringer U-CONTROL UCA202: USB-powered, two-channel RCA line input/output, 16-bit, up to 48 kHz. USB-A to USB-C OTG adapter/hub.
- Pioneer DJM-900NXS (original NXS, not NXS2), analog stereo SEND/RETURN.
- Pioneer XDJ-RX3 standalone DJ system, no dedicated SEND/RETURN.
- User is a performing après-ski/party DJ, also uses EDM transitions, builds, drops, jingles and gimmicks.
- Offline, no required account, server, streaming subscription, cloud service or paid SDK. Keep recurring cost near zero. No ads or analytics.

Hardware compatibility, round-trip latency, charging with USB host enabled, and actual stereo simultaneous capture/playback are not yet verified on the user's tablet. Do not claim hardware validation without real measurements. Design around UCA202 but avoid hardcoding device identifiers or assuming all audio devices support the same configurations.

## 3. Signal routing and operating modes

### A. External FX (DJM-900NXS)
DJM SEND L/R -> UCA202 RCA IN L/R -> USB -> Android DSP and sampler -> USB -> UCA202 RCA OUT L/R -> DJM RETURN L/R. Set mixer to its SND/RTN effect; selection and gain staging documented for the original model. The mixer can disengage the external effect independently as an emergency fallback. A bypass in software is not a hardware fail-through. Document that selecting SND/RTN can occupy the mixer's Beat FX slot and that sample output may not reach the master when SND/RTN is disengaged.

### B. Inline master FX (XDJ-RX3)
RX3 master output -> stereo line input -> Android DSP -> stereo line output -> amplification/PA. Never loop the processed master back into an active input of the same mixer; feedback risk. Explain unbalanced RCA cabling, level matching, clipping, and an external safe path to restore unprocessed audio if the tablet disconnects. Test first at low levels, not live. Provide a separate sampler-only option using RX3 AUX or available LINE input.

### C. Sampler-only (any mixer)
No live audio input required. Output pads via UCA202 RCA OUT to an available mixer LINE/AUX input, never PHONO. Independent sample path, sample master volume, optional cue/preview only if routing hardware supports it. UCA202 provides one stereo output pair; do not pretend there are independent stereo FX and cue outputs. Multiple stereo output buses require compatible multi-output hardware.

### D. File/test mode
Import a local user-provided track or use safe test signals for rehearsal without external hardware. No streaming-service capture, DRM bypass or downloads. Implement a local diagnostic tone/impulse only as needed for measurements. No copyrighted bundled media. Keep test mode clearly separated from external live input.

## 4. Product and UX requirements

Native Android tablet-first landscape layout. Must remain usable at the actual A9+ Android display density and split-window configurations where practical. Responsive layout, no inaccessible tiny controls; large touch targets, high contrast, no reliance on color alone, no unnecessary scrolling during performance. Keep screen awake only while actively performing and support multitouch. Design original dark performance UI with independently distinguishable sections:

- Persistent top strip: active input/output device, input/output peak/RMS meters, clip indicator, BPM (manual and automatic when available), tap, beat/phase indicator and engine state.
- FX area: effect selector; prominent intensity control; wet/dry, time and secondary parameters. Original layout with clear active states.
- Frequency area: LOW/MID/HIGH isolator, independent controls and band FX.
- Performance area: beat divisions, quantize, roll/hold, release effects.
- 4x4 pad grid: 16 pads per bank; visible labels, playing/loaded/empty/selected states, optional progress.
- Two first-class, directly switchable performance pages: Full FX and Sampler. Full FX retains its compact pad area; Sampler is a dedicated fullscreen landscape dashboard with large pads, no FX clutter, and shared sample banks/audio state. See Sampler page requirements below.
- Persistent PANIC / BYPASS and STOP ALL SAMPLES actions (separate). Make destructive edits require confirmation, but keep performance actions immediate.
- Settings and sample editor use a separate modal/screen; performance mode prevents accidental assignment or settings changes.
- No fake meters, fake BPM detection, fake latency display or decorative nonworking controls. Label unimplemented features as unavailable or omit them.
- Use Compose previews/test screenshots for review at tablet sizes. Maintain original visual design rather than copying the Pioneer RMX-1000 or iPad app.

### BeatFlux visual identity and revised professional interface

The owner approved the BeatFlux brand direction and requests a cleaner, more polished, professional interface with both dark and light themes. Use these committed design references:

- [BeatFlux logo](docs/design/beatflux-logo.png): approved angular B / play / audio-wave emblem and wordmark. Implement a simplified vector/adaptive launcher icon using the emblem alone, without tiny text; use the approved B emblem consistently in the app rather than substituting the generic waveform in the UI concept boards.
- [Animated splash concept](docs/design/beatflux-splash-preview.gif): animation timing and mood reference; the GIF is a square prototype, not a production landscape asset.
- [Full FX — dark and light mockups](docs/design/beatflux-fx-themes.png).
- [Sampler — dark and light mockups](docs/design/beatflux-sampler-themes.png).

These images are original visual references, not pixel-perfect assets or functional screenshots. Implement them as real Jetpack Compose components; do not use full-screen raster mockups as the UI. Reconcile sample labels, numeric examples, meters, effect parameter availability, and icons with real engine state. Existing functional requirements in this document take priority over any omission in a concept image.

**Design system**
- Dark: near-black #0B1016, graphite #10151D, slightly elevated #19212B, primary text #F3F6F8, muted text #AAB5C1, electric mint #36E8C4.
- Light: cool off-white #F4F7F9 background, white panels, subtle #D6DFE4 borders, near-black #18212B text, deep teal #00685B for interactive primary elements. Do not merely invert the dark palette. Tune actual contrast for readability.
- Secondary pad categories: restrained muted cobalt, amber, plum and teal, with readable foreground colors in both themes. Red reserved for actual stop/bypass/emergency controls and errors; distinguish active, disabled, pressed, playing and disconnected states by shape/text/icon as well as color.
- Use theme tokens and shared reusable Compose controls. Provide in-app Dark / Light / Follow system selection, persisted on device. Default Dark for performance; quick theme access from the header/settings. Switching theme must not restart audio streams, stop voices, change BPM, reset controls, or lose pad-bank state.
- Consistent typography, large numeric values and labels, clear hierarchy, modest rounded corners, precise alignment and 8dp spacing rhythm. Avoid decorative badges/numbers, unnecessary explanatory labels, excessive glow, skeuomorphism or dense visual clutter. Provide minimum 48dp touch targets; make primary live pads substantially larger. Prioritize readable text and safe controls on real A9+ landscape, no unnecessary scrolling.
- Common header: BeatFlux wordmark, FX / Sampler tabs, current actual route/engine status, relevant peak meters, settings and theme access. Show BPM and TAP in Full FX; sampler-only omits live input meter and BPM if irrelevant, unless tempo controls needed. Avoid false “AUX / USB connected” claims: label actual selected route and user routing profile separately.
- Full FX surface: large primary FX amount knob; grouped effect selectors; effect-specific time/feedback/other parameters only when applicable; separate wet/dry control; three clear LOW/MID/HIGH isolator faders; beat-division selector; four assignable quick sampler pads; prominent release buttons Echo Out, Brake, Backspin and separate Bypass. Preserve all advanced FX through appropriate selectors/panels; do not remove earlier requirements. Keep Stop All Samples directly reachable and distinct from FX bypass. Show actual values and enable only implemented effects.
- Sampler surface: nearly full-screen 4/8/16 pad layouts, quick bank selection (Party / Après-ski / EDM / Custom are editable examples), Edit and Performance Lock, large pad labels, active border/progress, retrigger status, sample output meter, independent master sample volume and permanent Stop All Samples. Fit all sixteen in 4x4 at tablet size without scrolling. Keep groups easy to scan and use stateful shared audio engine while navigating.
- Theme previews and Compose screenshot tests for both screens in both modes; verify actual device sizing, accessibility, touch targets, text contrast, edit mode, performance lock, and audio continuity during theme/navigation changes. Avoid hardcoding demo data in production UI.

**Animated startup / launcher**
- Use BeatFlux logo as adaptive launcher icon and system startup icon, with matching theme background. Implement Android platform-compatible splash (AndroidX SplashScreen where appropriate) and a short native Compose/vector animation after the system splash; verify supported behavior on the current SDK. Do not render the low-resolution GIF as the production splash.
- Original motion sequence: thin electric turquoise audio pulse travels towards the center, resolves into the angular B/play/wave mark, a restrained expanding soundwave ring fades out, the BEATFLUX wordmark and small PERFORMANCE FX descriptor appear, followed by a smooth transition to the last-used performance page or setup. Aim for ~1.2–1.7 seconds maximum for the decorative intro; use vector paths/native animations and a static/reduced-motion fallback, adapt to both portrait launch and landscape without distortion.
- Never artificially delay usable controls, never replay the intro on normal page switches or returning from background, never initialize or trigger audio merely for visual effect. Animate in parallel with real startup, respect reduced motion/system animation settings, keep safe error/loading handling independent and use no audible startup jingle.
- Do not use any existing Pioneer assets. Keep the references in docs/design; produce app-ready vector resources/Compose animation implementation, and test launch cold/warm, rotation, both themes, and no new latency/audio disruptions.

## 5. Audio architecture (mandatory)

Use Kotlin + Jetpack Compose, Android Gradle Plugin, Gradle wrapper, JDK and Android SDK versions compatible with each other, Android NDK/CMake, C++17 or newer and Google Oboe (AAudio where supported, safe fallback). Verify current stable tooling and compatibility from official docs before choosing and pinning versions. Initial min SDK recommendation 26 (adjust only with a documented reason), target/compile SDK supported by the selected toolchain. ARM64 included; optional x86_64 emulator ABI. No paid audio SDK.

Use a thin JNI bridge for control and status; native real-time DSP core separable from Android for host unit tests. Architecture:
- Android device discovery, permissions, routing and stream lifecycle.
- Oboe full-duplex stream management, matching stereo rate/channel settings where possible, negotiated actual format, robust input/output buffering, drift/underflow handling and safe fallback to shared mode.
- Native float32 internal processing; prefer 48 kHz when supported, gracefully handle 44.1 kHz or other negotiated supported rates; explicit conversion when required.
- Separate dry input -> frequency/scene FX -> wet/dry mix; sampler bus mixed independently with optional ducking and effect routing; output gain -> peak-safe limiter -> output.
- Parameter smoothing, equal-power or appropriate crossfades, click-free transitions, bounded feedback, stable filters, finite-value checks, denormal handling, no unbounded gain.
- Audio callback must not perform allocation, file I/O, logging, UI calls, JNI calls, blocking locks or expensive decoding. Preallocate memory; atomics or bounded lock-free queues, safe sample buffer ownership and lifetime.
- Decode MP3/WAV using Android media APIs or permissively licensed libraries off the audio thread, resample to active rate, publish immutable buffers safely. Enforce memory/file duration limits and report unsupported files gracefully.
- AudioManager device change callbacks, route validation, permissions for microphone/line capture (RECORD_AUDIO) only when needed; avoid broad storage permissions; use Android Storage Access Framework to choose audio files and store app-private copies with user consent. Do not automatically route a live input to tablet speaker if a USB device disappears.
- On disconnect, stream error, permission revocation, route mismatch or audio focus loss: stop/mute safely, show clear error, recover only after verified routing and explicit user resume as appropriate. Never reopen streams on the real-time thread. Prevent live audio through Bluetooth due to latency; document why.
- No internet permission unless a documented later feature needs it. No telemetry.
- **Owner-approved local sample transfer** (added for v0.5.0): the user may manually start a foreground-only HTTP upload page bound only to the active Wi-Fi IPv4 address. A random 128-bit path token is the temporary bearer link. It accepts WAV/MP3/M4A/AAC/OGG/FLAC files up to 8 MiB each, at most 16 files and 15 minutes per session; it stops when the app leaves the foreground. Do not make outgoing network requests, add discovery, or expose a background/cloud service. The Android INTERNET permission is required for this local listener. Explain that it is browser drag/drop, not a mounted Finder/Explorer share, and document the Android 17 target-SDK local-network permission requirement before raising targetSdk to 37.
- App foreground performance initially. Do not promise background capture; handle Android lifecycle, audio focus, pause/resume and screen rotation. Add an appropriate foreground service only if required and verify current platform rules.

## 6. Core features

### FX and tempo
MVP: adjustable low/high-pass filter, echo/delay with beat divisions, wet/dry, tap BPM, manual BPM entry and soft bypass. Real stereo audio, not UI-only.

Later phases:
- Build FX: filtered white noise, pitch riser, spiral-style delay, reverb, sweep, flanger, phaser, combinations. Original implementations and tunings; noise/riser need not reproduce any protected music.
- Break FX: echo, reverb tails, gate, stutter, roll and reverse roll.
- Three-band isolator with stable crossover, neutral reconstruction, cut/boost, band-specific gate/roll/drive, explicit gain limits.
- Sample-based beat repeat: 1/1, 1/2, 1/4, 1/8, 1/16, optional 1/32; clear beat/musical note semantics, quantized capture where useful.
- Release FX: echo out, vinyl brake, backspin, return to clean audio without clicks. Clearly state behavior with live input versus local file playback.
- BPM detector from live PCM (onset/tempo estimation outside real-time callback), confidence, manual override and half/double BPM correction. BPM is not the same as beat phase; estimate phase separately, and make tap/phase alignment available. Quantize only when phase is known or manually aligned. Show confidence/unknown instead of inventing a BPM.
- Buildup macros: 1/2/4/8 bars, increasing snare-roll rate and noise/riser, countdown to drop; beat-aware scheduling, arm and cancel, manual tempo; 4/4 default. User-configurable combo FX presets, safe intensity and duration.

### Dedicated fullscreen Sampler page

- Add a dedicated route/page named Sampler, alongside Full FX. On the 11-inch Galaxy Tab A9+, use nearly the full landscape screen for a 4x4 grid of 16 large pads per bank. Each pad has a large readable name, custom color, immediate active feedback and progress for longer samples. Fit all pads without scrolling. Keep navigation, bank switcher, sample master level and persistent STOP ALL clearly available. Do not copy any existing proprietary sampler design.
- Allow quick layout selection between 4, 8 and 16 large visible pads; in 4/8-pad layouts show accessible page controls to reach all 16 slots in the same bank. Default to 16. Remember layout and bank selection. This is a presentation preference only; switching layouts must not delete or reassign pads.
- Use explicit Full FX / Sampler navigation, not a settings-only toggle. Both screens use the same persistent sampler engine, sample banks and preferences. Switching screens or banks must not cut off playing samples or duplicate triggers; active voices continue until stopped, completed or choked.
- In Sampler Mode with the RX3: UCA202 RCA OUT connects to RX3 AUX (or available LINE, never PHONO); no live capture stream, no microphone permission requirement, no input monitor or FX passthrough. Do not open an input stream unless the user explicitly selects Full FX or standalone test input. Screen navigation and audio routing are distinct: when a full-duplex FX session is active, viewing the sampler screen must not interrupt that session. Provide explicit, safe audio mode selection and clear status.
- Performance controls: one tap triggers a pad; support multitouch and the configured hold/loop behavior. Long press opens pad editing only in edit mode, never during locked performance; accessible edit action for labels, colors, import, gain and play mode. Include optional immediate/quantized trigger status, visible sample output meter, STOP ALL, bank navigation and a clear output connection/error indicator.
- Add an optional full-screen kiosk-like performance lock and keep-awake during active use. Keep the screen simple enough to operate while looking at the crowd, with no unnecessary miniature controls. No fake trigger states or nonworking controls.
- Test on the A9+ landscape display: all 16 pads fully visible, easy hit targets, correct sample identity and bank navigation, 4/8/16 layouts preserve assignments, multiple simultaneous touches, navigation preserves playing samples and FX when applicable, sampler-only works without requesting RECORD_AUDIO, STOP ALL works even after bank/screen navigation, and disconnected USB never accidentally reroutes live performance audio to the tablet speaker.

### Jingles & sampler (first-class, not optional)
- 16 pads per bank. Multiple banks with quick switching; default names Party, Après-ski, EDM, Custom (editable). Custom color, label, and audio import for each pad. Empty slots are valid; no copyrighted default music or copied Pioneer samples. Include only original/non-musical test SFX or user-provided assets when appropriate.
- WAV, MP3 minimum, other supported formats later; user selects files via SAF and can assign/replace, delete, reorder, rename, duplicate a pad or bank.
- One-shot, hold/gate, toggle loop, retrigger, optional choke groups, polyphony with bounded voice allocation and deterministic voice stealing.
- Per-pad gain, master sample gain, start/end trim, fade-in/out, optional pitch and tempo-aware loop settings. Quantization optional per pad; spoken jingles and gimmicks default to immediate unquantized playback.
- Play several samples simultaneously. Pads must be multitouch and responsive. Emit exactly one trigger per intentional pointer-down; recomposition, a single held finger, or duplicated UI events must not create additional triggers. Never debounce or discard valid rapid successive taps.
- **Rapid retrigger / restart (mandatory default for one-shot pads):** On every new intentional tap of the same playing pad (e.g. airhorn), stop/restart that pad's current voice immediately from its configured sample start/trim position, even if it is still playing. Do not queue taps, wait for the previous sample to finish, or overlap copies of the same sample in this mode. This must produce crisp repeated attacks for fast rhythmic gimmicks. Different pads remain independently polyphonic. Apply a very short click-prevention ramp if needed without delaying the new attack or adding audible tails. For an unquantized pad, schedule at the next available audio callback (no intentional beat-grid wait). Keep the playing/progress UI in sync with each restart.
- Expose per-pad retrigger policy in edit mode: Restart (default for one-shot), Overlap (create a new voice within polyphony limits), Ignore while playing (finish current sample), and interpret Hold/Gate or Toggle Loop according to their respective playback modes. Quantized pads may restart at the chosen grid; spoken jingles/horns default to immediate unquantized Restart. Persist the policy per pad and use it in both Sampler and Full FX pages.
- Sample processing defaults to dry (independent of FX). Optional route through FX bus and optional ducking applied to music only, with attack/release and adjustable attenuation. Software FX bypass must leave dry samples working; a separate mute/stop-all silences samples. Hardware routing limitations apply.
- Persist banks/settings locally; handle missing imported files gracefully. Export/import banks with manifest and audio files in a versioned offline format; protect against path traversal, oversized archives, corrupted MIME/types. Export only user-selected content. Do not upload audio files to GitHub or the cloud.
- Later: sample preview/editor waveform, normalization, trim/fade, loop point adjustment, optional beat-synced roll and MIDI control.

## 7. Diagnostics and sound safety

- Hardware setup screen: input/output enumeration, selected and actual routed devices, channel counts, negotiated sample rates, burst/buffer size, stream API and sharing mode; explicit test input/output controls; microphone permission status.
- Show peak/RMS, clipping events, underruns/xruns when exposed by platform, callback health, and tested buffer preset (e.g. low/balanced/safe). Offer supported buffer sizes rather than hardcoding impossible values.
- Round-trip latency: implement a guided, controlled physical loopback or external recording procedure with known test pulse and cross-correlation. Disconnect speakers/PA or mute them, avoid digital/analog feedback loops, start at low output gain. Distinguish measured physical round-trip latency from estimates based on buffers or timestamps; report sample rate, route and settings. If measurement requires user hardware, say not measured and provide steps.
- Aim for stable round-trip latency below 20 ms if hardware permits; 20–30 ms may be workable depending on use, larger latency may make certain live uses unsuitable. These are engineering goals, not guaranteed performance. Prefer a stable larger buffer to glitches.
- Hardware acceptance: 30 minutes initially, then 2 hours continuous audio with FX and multiple pads, monitor underruns, thermal behavior, CPU/memory, battery and charging; no unplanned dropouts or hard clipping under documented gain staging. Test disconnect/reconnect, home/back, USB hub, permissions, screen lifecycle and emergency bypass. Hardware tests cannot be replaced by emulator tests.
- Start at muted/low output with controlled ramp; avoid abrupt loud audio, feedback and clipping. Note UCA202 input has a finite maximum level (manufacturer specifies 2 dBV), no dedicated line input gain knob. Digital gain after ADC cannot fix analog clipping. Document conservative mixer level setup and RCA cable length/ground loop considerations.

## 8. Repository and engineering conventions

Use a maintainable structure (adapt as needed):
- app/ — Kotlin, Compose, application lifecycle and device management.
- audio-engine/ or app/src/main/cpp/ — Oboe bridge, DSP core, sampler, unit tests.
- docs/ — architecture, audio routing, setup, user guide, test plan/results, decisions, roadmap.
- .github/workflows/ — CI and packaging.
- README.md, BUILD_PROMPT.md, AGENTS.md, CHANGELOG.md, .gitignore, dependency/license notices.
- Gradle version catalog and wrapper (including wrapper JAR checked in; verify wrapper checksum).

Use clean boundaries, appropriate small commits, unit tests, no proprietary binaries or credentials. Do not change unrelated repository settings. Keep the existing prompt; if the spec evolves, document changes. Commit source and documentation, not generated APK files or local audio/sample libraries. Drive work in milestones/issues or a versioned checklist. If using a branch/PR workflow, do not overwrite existing work or force-push. Main should remain buildable. Verify repo identity before pushing.

## 9. GitHub Actions — build and package everything

Implement reproducible CI in this repository. Use GitHub-hosted Linux runner by default, free/included minutes where available; do not enable paid services or runners without approval.

- Trigger on pull requests, push to main, and manual workflow_dispatch; cancel superseded runs where appropriate.
- Pin trusted actions by commit SHA where feasible and pin toolchain/dependencies; use least-privilege GITHUB_TOKEN (contents: read for CI). Avoid pull_request_target with untrusted code. Never expose secrets to PR builds; no personal PAT committed.
- Install compatible JDK, Android SDK/NDK/CMake; accept SDK licenses as appropriate for CI, use Gradle caching and wrapper validation. Produce deterministic dependency selection and document exact versions.
- Run Gradle unit tests, Android lint and native host DSP tests; run an emulator smoke test if viable within included minutes, otherwise separate manually triggered emulator job. Treat failures as failures, do not mark as successful by ignoring errors.
- Build an installable debug APK (assembleDebug) and upload it with actions/upload-artifact along with relevant test reports. Name artifact with version, short commit SHA and build type; retain modestly (e.g. 7–14 days). Include APK SHA-256 checksum and version metadata.
- Keep APK install instructions for an authenticated GitHub Actions artifact download (artifact ZIP -> extract APK -> transfer/install on tablet). If signing uses ephemeral debug keys, warn consecutive CI APKs may require uninstall/reinstall; app data can be lost. Prefer a stable dedicated testing key for updates after user approval and secure setup.
- Release workflow on explicit manual dispatch or version tags v* when ready, after tests. Build a signed release APK for sideloading, optionally AAB for later distribution; publish to public GitHub Releases only with explicit owner authorization (the owner has authorized this repository's public source and signed APK releases). The workflow needs the narrow `contents: write` permission. Use the existing stable signing key from GitHub Actions encrypted secrets (keystore and passwords) with documented setup; never print or commit signing material. Do not create an unsigned release labeled installable, sign with untrusted keys or expose secrets. If secrets are missing, build a test APK and report release signing is not configured.
- Document semantic versioning, monotonically increasing versionCode, package ID stable across name changes, signing identity/backups and update compatibility. Recommended temporary application ID: cloud.gettothe.djfx (confirm namespace before publishing).
- Check actual workflow result and APK artifact after first push when access permits. If CI cannot run due to permission/budget/network, report precisely and provide manual run steps; never claim an APK was built without a build receipt or verified file.

## 10. Phased delivery and gates

### Milestone 0 — bootstrap
Inspect existing repository and environment. Document assumptions, architecture and risk register. Create project skeleton, a minimal native audio bridge, original Compose tablet screen, initial tests and Actions workflow. Produce first installable debug APK. Do not spend the entire milestone on planning.

### Milestone 1 — hardware proof of concept (highest priority)
Working USB device listing, stereo capture/playback, passthrough with safe controls, real meters, route error handling, manual BPM/tap, filter/echo, software bypass, simple local sample import and working 16-pad bank with one-shot/polyphony, stop-all and separate levels. Test mode without input. Diagnostics and user hardware instructions. CI APK available. Before advanced work, request the user to test on A9+ + UCA202 + DJM and capture diagnostic results. No physical test claims until tests run.

### Milestone 2 — full sampler
Dedicated fullscreen Sampler page with large pads, 4/8/16 display options and persistent shared engine state. Multiple banks, persistence, trim/fades, pad edit controls, loop/hold, choke, optional quantize and ducking, bank import/export. Tests for sample parsing, voice lifetime, persistence and missing/invalid files. APK.

### Milestone 3 — DJ performance DSP
Frequency isolator, beat tracking/phase, beat repeat, build/break and release FX, tempo-aware macros, preset editor, polish. Verify algorithms with synthetic PCM and user recordings supplied for testing, not protected external tracks. APK.

### Milestone 4 — production hardening
Device lifecycle, latency/stress tests, tablet UI and accessibility, safe failure modes, performance optimizations, RX3 routing verification, documentation, optional MIDI and signed private releases. No full production readiness claim until recorded hardware acceptance.

## 11. Automated test expectations

Native tests: DSP silence/passthrough, impulse response, stable feedback, filter bounds, isolator reconstruction, wet/dry endpoints, no NaN/infinity, limiter and peak bounds, sample mix and retrigger (rapid taps at 20/50/100 ms intervals reset playback exactly once per tap, from trim start; no same-pad stacking in Restart mode; other pads unaffected; Overlap and Ignore policies behave correctly; no duplicate trigger on Compose recomposition), tempo/beat subdivision and macro scheduling, sample rate conversion, zero/short buffers. Kotlin tests: pad bank persistence, settings, permissions/routing state model, BPM tap outliers/timeout. Compose tests: core controls and UI state, pad edit/trigger, bypass and stop all. Integration: successful build, manifest/permissions, emulator launch where possible. Record hardware test results separately. Add regression tests for fixed issues.

## 12. Collaboration and definition of done

Work autonomously within the existing repository. Its public visibility and signed public APK releases have been explicitly approved by the owner; do not create another repository or change visibility. Ask only when blocked by hardware access, signing credentials, irreversible decisions, permissions or costs. Do not request the user's passwords/tokens in chat. Do not create paid infrastructure, publish to Play Store or send samples outside the device without separate explicit approval.

After each milestone report:
1. Implemented functionality and files/commits.
2. Actual build/test status and any failing tests.
3. Link to GitHub Actions run/artifact, if verified.
4. Clear Dutch APK installation and smoke-test steps for the user.
5. Remaining limitations, choices made, and next milestone.

Milestones 0–1 have already been started by the project owner. Inspect the current repository, branches, open work, changelog, and CI before doing anything; continue from existing implementation and do not reset, reinitialize, overwrite, or restart completed work. Integrate the dedicated Sampler page incrementally in Milestone 2 (or sooner if it does not disrupt ongoing Milestones 0–1). Integrate the BeatFlux branding, revised UI, dual themes and animated splash incrementally, reusing existing code and maintaining the current APK upgrade path. The current mockups are visual references, not a mandate to replace working architecture. Deliver working code and tests, maintain GitHub Actions, and obtain the next verified installable APK if the environment permits. Do not merely describe how to build it. If a hardware-dependent gate cannot be completed, deliver everything that can be built and tested independently, document the precise blocker, and ask the user for the smallest next test.

## Reference documentation
- Android native audio: https://developer.android.com/ndk/guides/audio
- Google Oboe: https://developer.android.com/games/sdk/oboe and https://github.com/google/oboe
- Android USB audio: https://source.android.com/docs/core/audio/usb
- Behringer UCA202: https://www.behringer.com/en/products/0805-AAC
- Pioneer DJM-900NXS: https://www.pioneerdj.com/en/product/dj-mixers/djm-900nxs/
- Pioneer XDJ-RX3: https://www.pioneerdj.com/en/product/all-in-one-dj-systems/xdj-rx3/
- GitHub Actions documentation: https://docs.github.com/actions

Verify the applicable documentation and supported tool versions during implementation.
