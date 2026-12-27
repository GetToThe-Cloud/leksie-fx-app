# Architecture and real-time boundaries

```text
Compose performance screen
  ├─ AudioManager: device enumeration, selection, permission, focus and lifecycle
  ├─ SampleDecoder (IO dispatcher): SAF URI → MediaCodec PCM → 48 kHz stereo float
  └─ JNI control/status calls
       └─ Oboe streams (shared, low-latency request, 48 kHz, stereo float)
            ├─ input callback → bounded SPSC stereo ring
            └─ output callback → filter/echo → live isolator → beat repeat → buildup → break/release
                            pad voices → dry/FX sum → sample isolator → sample level
                            live-only duck envelope + independent sample filter state
                            → output level → peak limiter
  └─ fixed atomic pad progress snapshots → 100 ms status poll → Compose feedback
```

The DSP core is independent of Android and has a CMake host test target. The output callback owns filter state, delay buffers, break/release history and sample voices. Kotlin controls are atomic parameters or bounded commands. Audio file decoding and sample buffer allocation happen off the callback. A non-audio cleanup worker reclaims replaced sample buffers after the callback no longer references them. Up to eight voices are active and the oldest voice is stolen deterministically when full. Bank/page state and pad settings persist locally. Voices retain old sample buffers while a bank switch updates slots, so active playback can finish.

Per-pad gain, trim, fades, hold/toggle-loop, retrigger, choke, quantization, pitch, reverse and dry/FX routing are captured at trigger time. A 128-bin waveform envelope is generated after decode away from the callback. Multiple pad slots can reference one shared sample buffer; slices use independent trim ranges without copying PCM. Sample progress is exposed through fixed atomic snapshots. Dry samples bypass the FX bus by default; optional FX-routed samples use a separate DSP instance. The three-band EQ uses separate filter state on live input and the combined dry/FX sampler bus, with shared visible band controls. Optional ducking applies to live music only. Bank import validates a versioned offline ZIP and decodes each included sample in app-private staging storage before adding the bank.

Break FX and releases use fixed delay, history and loop arrays created with the native engine. Break effects remain on live input; the three-band isolator also processes the sampler bus through independent filter state. User-editable combo presets and scenes are stored locally. Scenes retain a 16-pad settings snapshot and sample URI references, while route profiles store device labels/USB classification because Android IDs are transient. Route recall only selects matched devices; it never starts a stream.

The first engine requests matching 48 kHz stereo float streams. It does not silently substitute a mismatched route or send live input to a tablet speaker. If the device rejects that configuration or a stream fails, the app reports the failure and requires an explicit restart. Android route changes are not reopened from an audio callback. Bluetooth routes are filtered out.

The input and output streams use separate Oboe callbacks and a fixed stereo ring. Empty reads emit silence and increment the software ring-underflow counter; full writes drop excess input and increment the software overflow counter. This keeps callbacks bounded and avoids blocking. A bounded adaptive input-consumption correction keeps ring fill near its target, but hardware clock offset and long-run stability remain unverified. These counters do not claim to include every platform xrun.

The app stays in the foreground for performance. Leaving the foreground stops audio and the optional sample-transfer listener. Audio is normally selected with the Storage Access Framework; the user may also manually start the local browser uploader. It binds to the active Wi-Fi IPv4 address, uses a temporary random token, writes only user-supplied audio, and never opens an outgoing connection. INTERNET and ACCESS_NETWORK_STATE are declared for this explicitly approved local listener; no broad storage permission is used. Persistent URI grants and labels are stored locally, and audio is decoded into app memory after launch. A missing URI leaves the pad marked as missing.

## Implemented diagnostics

- Actual Android input/output device names and IDs, channel counts, negotiated sample rates, Oboe API, burst and buffer frame counts.
- Input/output peak and RMS from live callback buffers.
- Software ring underflow/overflow counters.
- No fake latency value. Physical round-trip measurement awaits the external loopback test in `hardware-test-plan.md`.

## Safety boundaries

- Output gain starts at 25% (approximately −12 dB). The native output has a soft peak ceiling below full scale.
- **FX BYPASS** removes the effect mix while retaining dry live audio and samples. **STOP ALL SAMPLES** affects only sample voices. **PANIC MUTE** mutes app output.
- There is no hardware fail-through. Disconnects, power loss or a crash cannot restore raw mixer signal through the UCA202.
- User audio is not sent to a cloud or remote endpoint. The optional temporary local server only accepts incoming user-selected files while its session is active. Test tones are not included in this milestone.

## Phase 3 DSP

The live music path runs through the existing filter/echo core, a complementary three-band isolator, a preallocated beat-repeat ring and a procedural buildup generator before sample mixing. A second isolator instance applies the same band controls to the combined dry/FX sampler bus after per-pad FX routing and before sample master gain. Both use cascaded Linkwitz–Riley fourth-order sections at 250 Hz and 2.5 kHz. The low band is low-passed at 250 Hz, the middle band is high-passed at 250 Hz then low-passed at 2.5 kHz, and the high band is high-passed at 2.5 kHz. Neutral settings are regression-tested for flat magnitude across both crossover points. Band gains are clamped to −24…+6 dB and smoothed in the output callback.

Beat repeat owns two preallocated two-second float rings. It records while disabled, freezes the most recent musical window when enabled, and loops 1/1, 1/2, 1/4, 1/8 or 1/16 of a beat. If there is not enough captured history yet, it stays on live audio until the selected window is available. The enable/disable mix is smoothed.

The input callback only computes block RMS, applies an onset threshold with a refractory interval and writes frame numbers to a fixed SPSC event ring. Kotlin drains those events from its 100 ms status poll and performs interval, confidence, half/double-tempo and phase calculations away from the audio callback. Manual BPM remains available; text entry leaves phase unknown, while live TAP aligns phase to the input sample clock.

Buildup macros wait for a known downbeat and run for 1, 2, 4 or 8 bars in 4/4. The native generator precomputes its sine table at construction, then creates filtered noise, a rising tone and an accelerating snare-like roll without allocating in the callback. Its intensity is capped at 0.7 in the controller. Macro progress is driven by the phase estimate polled every 100 ms, so physical start-time accuracy has not been measured.

Break FX provide echo, reverb, gate, stutter, roll and reverse roll on live input. Fixed rings and bounded tempo-derived loop lengths avoid work allocation in the callback. Echo out, vinyl brake and backspin blend through a short ramp and return toward live input. The sample FX path remains separate, and its combined output passes through its own isolator state. Combo presets capture FX parameters. The beat-phase visualizer shows phase only when the tracker marks it known.


## Phase 4 clock drift and lifecycle hardening

Independent USB input and output clocks can differ even when both Oboe streams negotiate 48 kHz. The live input ring now feeds a preallocated stereo linear interpolator on the output callback. A proportional-integral occupancy controller targets 512 queued input frames and adjusts the input-frame step within ±0.5%; its output is smoothed and the current correction and ring fill are visible in diagnostics. At 48 kHz the target is about 10.7 ms of queued source audio, a buffering trade-off rather than a measured end-to-end latency. The reported ppm value is the app's applied correction, not a measured hardware clock offset. Startup transients and underflows remain observable in counters.

The ring remains single-producer/single-consumer. Input owns writes; output owns the fractional read position and publishes the integer consumed position atomically. The callback performs only fixed-array sample reads, interpolation, bounded arithmetic and atomic loads/stores. It does not allocate, lock, perform I/O or call JNI. The host test simulates positive and negative 1500 ppm source offsets and checks occupancy and ratio bounds; that does not establish physical latency or hardware stability.

Route removal now stops a matching active or starting route and never restarts it automatically. Controller shutdown marks the poller closed, stops new JNI polling, waits out an active poll, and then queues native stop/destruction after earlier serialized sample commands. Physical disconnect and repeated lifecycle checks remain in the hardware plan.
