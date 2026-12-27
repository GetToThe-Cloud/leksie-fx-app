# Galaxy Tab A9+ and UCA202 hardware test plan

No physical acceptance test has been run yet. Start at low level in a quiet rehearsal area. Do not start with the PA or headphones at performance volume.

## 1. Install and identify routes

1. Download the [signed v0.5.0 pre-release APK](https://github.com/GetToThe-Cloud/leksie-fx-app/releases/tag/v0.5.0) and its `.sha256` file, then install it or update the signed v0.4.0 installation. The same application ID and stable signing identity should preserve app data. Do not use the CI debug APK for this update test: its different signature can require uninstalling the signed app and erase local banks/settings.
2. Connect the UCA202 through the USB-C OTG adapter/hub. Check whether the tablet can charge at the same time; record hub, charger and cable details.
3. Open the app and confirm that the UCA202 appears independently as input and output. Record the names shown. Grant microphone permission only when prompted for live input.
4. Start **SAMPLER TEST** at low level. Import a short user-owned mono file and a stereo file under ten seconds, trigger several pads, and verify that **STOP ALL SAMPLES** stops them. Confirm one-shot playback is not quantized. In pad edit mode, check the waveform against trim start/end, pitch at −12/0/+12 semitones, reverse direction and the 2/4/8-pad split. Confirm a split replaces only consecutive assignments and that each slice plays its trim range.
5. Stop, reconnect the UCA202, and verify that the device list updates without automatically resuming audio.

## 1A. Local Wi-Fi sample transfer from a MacBook

1. Keep the tablet connected to Wi-Fi. In Sampler, open **TRANSFER → START TRANSFER** and record the tablet's Wi-Fi network and displayed IPv4 link.
2. Connect the MacBook to that same Wi-Fi network. Open the copied link in Safari or Chrome and upload a user-owned WAV, MP3 or M4A file under 8 MiB. Check the browser's progress and success result.
3. On Android 10 or newer, confirm the file appears under **Music/BeatFlux**. Use **EDIT → select pad → LOAD AUDIO** to assign it, start sampler output at low level, and verify playback.
4. Upload a file over 8 MiB and a non-audio extension; confirm both are rejected. Upload two files with the same name and confirm neither overwrites the other.
5. Press **STOP SERVER** and confirm the URL stops responding. Restart the session and confirm a fresh link works. Send BeatFlux to the background during another session and confirm the server stops.
6. If the link cannot be opened, verify the router does not isolate wireless clients. Record the tablet Android version, browser/version, Wi-Fi type, filenames, sizes and results.

Android 8 and 9 store uploads in the app-specific Music folder, so verify whether Android's file picker exposes it on the actual device.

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
6. At low input level, audition Echo, Reverb, Gate, Stutter, Roll and Reverse Roll. Confirm loop sizes track BPM/division, wet amount stays bounded, bypass returns to dry live input and the sample bus remains independent.
7. With the live FX echo/reverb active, test Echo Out; then test Vinyl Brake and Backspin. Check each release ramps in/out without a click and returns to live input. Test sampler-only mode and confirm the releases cannot affect sample playback.
8. Save a combo preset, change its FX values, update it, recall it and restart the app. Save a scene with a distinctive BPM, bank and pad trim, change those settings, recall the scene and verify the saved bank/pad state is restored. Scene recall must not start audio.
9. Save a route profile for the USB interface, disconnect/reconnect it and apply the profile. A missing input/output match must show a warning and leave audio stopped; after selecting routes manually, pressing Start should work explicitly.

## 4. Phase 4 lifecycle, drift and accessibility checks

1. Start live USB at low gain and watch the displayed input/output rates, ring fill, drift trim and overflow/underflow counters for five minutes. Confirm ring fill settles around its 512-frame target (about 10.7 ms of queued source audio at 48 kHz) and does not trend to empty or full. This queue depth is not a round-trip latency measurement. Record the observed correction range; the displayed ppm is the app's adjustment, not a hardware clock measurement.
2. Repeat start, stop and sampler-only start 20 times. While stopped, switch between the app, Home and screen off/on. Confirm the engine restarts only after an explicit Start.
3. Enable Android TalkBack. Navigate the route selectors, Start, Stop, meters, FX controls and sampler pads. Confirm the meters announce peak/RMS state, pad labels and playback state are read, and a pad can be triggered or selected with TalkBack.
4. While running, remove the selected UCA202 route and verify immediate mute/stop with a visible message. Reconnect and confirm audio stays stopped until explicit Start. Repeat with input and output disconnects separately, then test permission revocation and audio-focus loss.
5. On the Tab A9+ in landscape, verify all sixteen sampler pads, bank controls, sample output meter, sample level and Stop All fit without scrolling. Check 4/8-pad paging and confirm assignments remain in their original slots.
6. On a phone-sized Android display, check portrait and landscape layouts. Confirm the shared route, meters, page tabs and BPM/TAP remain reachable and that FX controls and Stop All are not clipped.
7. Switch dark/light themes and navigate between FX and Sampler while audio is running. Confirm the engine, BPM, active bank and pad state continue without a restart or trigger.

## 5. Routing-specific acceptance

- With the DJM-900NXS, check SND/RTN selection, Beat FX slot interaction, sampler audibility and the mixer disengage fallback.
- With the RX3, first identify and record the actual input/output device names and connector route. At low gain, test a quiet inline master route only when a physical clean fallback is available. Then test sampler-only output through AUX/LINE with live input disabled. Confirm RX3 master output never feeds the active UCA202 input, listen for feedback before raising level, and verify unplugging either USB direction mutes/stops. Record the mixer channel/selector positions and cable path.
- Test the actual OTG hub, USB cable length and charging setup intended for a set.

## 6. Duration and diagnostics

- Run 30 minutes initially with passthrough, repeated FX changes and multiple sample pads. Save start/end diagnostics, approximate temperature, battery and any audible glitches.
- Only after the first run is clean, run two hours continuously. Record all software ring underflow/overflow changes. These counters are not a complete Android platform xrun measure.
- Measure physical round-trip latency only with speakers/PA disconnected or muted, low output gain and a controlled external loopback recording. Use a short impulse, record input/output together, and calculate the delay by cross-correlation. Record route, sample rate, buffer settings, test file, method and repeated results. Do not report the buffer estimate as physical latency.

## Result record

Add date, tablet Android build, app commit/APK SHA, USB adapter/hub, UCA202, mixer route, actual stream diagnostics, latency method/results, duration, temperature/battery notes and failures to `docs/test-results.md`. Do not mark a test passed from emulator results alone.
