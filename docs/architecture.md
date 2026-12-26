# Architecture and real-time boundaries

```text
Compose performance screen
  ├─ AudioManager: device enumeration, selection, permission, focus and lifecycle
  ├─ SampleDecoder (IO dispatcher): SAF URI → MediaCodec PCM → 48 kHz stereo float
  └─ JNI control/status calls
       └─ Oboe streams (shared, low-latency request, 48 kHz, stereo float)
            ├─ input callback → bounded SPSC stereo ring
            └─ output callback → dry input → filter/echo wet mix → music-only duck envelope
                            independent dry/FX sample buses → pad voices → sample level
                            → output level → peak limiter
  └─ fixed atomic pad progress snapshots → 100 ms status poll → Compose feedback
```

The DSP core is independent of Android and has a CMake host test target. The output callback owns filter state, delay buffers and sample voices. Kotlin controls are atomic parameters or bounded commands. Audio file decoding and sample buffer allocation happen off the callback. A non-audio cleanup worker reclaims replaced sample buffers after the callback no longer references them. Up to eight voices are active and the oldest voice is stolen deterministically when full. Bank/page state and pad settings persist locally. Voices retain old sample buffers while a bank switch updates slots, so active playback can finish.

Per-pad gain, trim, fades, hold/toggle-loop, retrigger, choke, quantization and dry/FX routing are captured at trigger time. Sample progress is exposed through fixed atomic snapshots. Dry samples bypass the FX bus by default; optional FX-routed samples use a separate DSP instance. Optional ducking applies to live music only. Bank import validates a versioned offline ZIP and decodes each included sample in app-private staging storage before adding the bank.

The first engine requests matching 48 kHz stereo float streams. It does not silently substitute a mismatched route or send live input to a tablet speaker. If the device rejects that configuration or a stream fails, the app reports the failure and requires an explicit restart. Android route changes are not reopened from an audio callback. Bluetooth routes are filtered out.

The input and output streams use separate Oboe callbacks and a fixed stereo ring. Empty reads emit silence and increment the software ring-underflow counter; full writes drop excess input and increment the software overflow counter. This keeps callbacks bounded and avoids blocking. There is no adaptive sample-rate conversion yet, so the two-hour drift/stress test remains important. These counters do not claim to include every platform xrun.

The app stays in the foreground for performance. Leaving the foreground stops audio. Imported files are selected with the Storage Access Framework; no broad storage permission or internet permission is present. Persistent URI grants and labels are stored locally, and audio is decoded into app memory after launch. A missing URI leaves the pad marked as missing.

## Implemented diagnostics

- Actual Android input/output device names and IDs, channel counts, negotiated sample rates, Oboe API, burst and buffer frame counts.
- Input/output peak and RMS from live callback buffers.
- Software ring underflow/overflow counters.
- No fake latency value. Physical round-trip measurement awaits the external loopback test in `hardware-test-plan.md`.

## Safety boundaries

- Output gain starts at 25% (approximately −12 dB). The native output has a soft peak ceiling below full scale.
- **FX BYPASS** removes the effect mix while retaining dry live audio and samples. **STOP ALL SAMPLES** affects only sample voices. **PANIC MUTE** mutes app output.
- There is no hardware fail-through. Disconnects, power loss or a crash cannot restore raw mixer signal through the UCA202.
- No sample or user audio is uploaded. Test tones are not included in this milestone.

