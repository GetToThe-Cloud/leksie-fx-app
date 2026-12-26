# Galaxy Tab A9+ and UCA202 hardware test plan

No physical acceptance test has been run yet. Start at low level in a quiet rehearsal area. Do not start with the PA or headphones at performance volume.

## 1. Install and identify routes

1. Download the debug APK artifact from the Phase 3 pull request's GitHub Actions run and install it on the Galaxy Tab A9+. The workflow artifact expires after ten days and is an unsigned debug build, not a release APK.
2. Connect the UCA202 through the USB-C OTG adapter/hub. Check whether the tablet can charge at the same time; record hub, charger and cable details.
3. Open the app and confirm that the UCA202 appears independently as input and output. Record the names shown. Grant microphone permission only when prompted for live input.
4. Start **SAMPLER TEST** at low level. Import a short user-owned mono file and a stereo file under ten seconds, trigger several pads, and verify that **STOP ALL SAMPLES** stops them. Confirm one-shot playback is not quantized.
5. Stop, reconnect the UCA202, and verify that the device list updates without automatically resuming audio.

## 2. Live passthrough and effects

1. Connect DJM-900NXS SEND L/R to UCA202 IN L/R and UCA202 OUT L/R to DJM RETURN L/R. Keep the PA muted and the mixer's send/return levels low.
2. Select the UCA202 for both routes. Start **START LIVE USB** and record the displayed sample rates, channels, Oboe API, burst/buffer frames, input/output peak/RMS and ring underflow/overflow counters.
3. Confirm stereo passthrough, then test low-pass, high-pass, echo, wet/dry, FX bypass, sample master and output gain. Check that the input meter responds only to actual input and that sample playback remains available with FX bypassed.
4. Raise gain only enough to confirm the limiter and clipping indicators. Lower the mixer send if the input meter clips; do not compensate for analog clipping in software.
5. Disconnect USB while running at low level. Confirm output mutes/stops, an error is visible and reconnecting does not auto-resume. Test explicit restart, screen off/on, Home/Back, permission revoke/regrant and audio-focus loss.

## 3. Phase 3 DSP acceptance

1. At low input level, confirm the isolator is neutral at 0 dB and that each LOW/MID/HIGH control can cut and boost without audible clicks or sustained clipping.
2. Feed a steady user-owned recording with clear transients. Record detected BPM and confidence, compare against manual BPM, use TAP to align phase, and check that text-entered BPM remains phase-unknown until aligned.
3. Exercise repeat lengths 1/1, 1/2, 1/4, 1/8 and 1/16. Listen for stable loops, verify that enabling before a full capture window leaves the live feed intact, then disable and confirm a smooth return.
4. Arm 1, 2, 4 and 8-bar buildup macros with a known phase. Confirm the downbeat start, increasing noise/riser/roll, drop countdown and cancel behavior. Repeat with unknown phase and confirm arming is unavailable.
5. Check PANIC, software bypass, route loss and STOP ALL separately while repeat or a macro is active. Verify bypass and route stop silence live FX and do not leave generated buildup running.

## 4. Routing-specific acceptance

- With the DJM-900NXS, check SND/RTN selection, Beat FX slot interaction, sampler audibility and the mixer disengage fallback.
- With the RX3, separately test a quiet inline master route with a physical clean fallback, then sampler-only through AUX/LINE. Verify there is no master-to-active-input feedback loop.
- Test the actual OTG hub, USB cable length and charging setup intended for a set.

## 5. Duration and diagnostics

- Run 30 minutes initially with passthrough, repeated FX changes and multiple sample pads. Save start/end diagnostics, approximate temperature, battery and any audible glitches.
- Only after the first run is clean, run two hours continuously. Record all software ring underflow/overflow changes. These counters are not a complete Android platform xrun measure.
- Measure physical round-trip latency only with speakers/PA disconnected or muted, low output gain and a controlled external loopback recording. Use a short impulse, record input/output together, and calculate the delay by cross-correlation. Record route, sample rate, buffer settings, test file, method and repeated results. Do not report the buffer estimate as physical latency.

## Result record

Add date, tablet Android build, app commit/APK SHA, USB adapter/hub, UCA202, mixer route, actual stream diagnostics, latency method/results, duration, temperature/battery notes and failures to `docs/test-results.md`. Do not mark a test passed from emulator results alone.
