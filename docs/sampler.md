# Sampler guide

## Using the Sampler page

The **SAMPLER** page shares the same banks and audio engine as the compact sampler on **FULL FX**. Changing pages or banks does not stop voices already playing. The current bank determines the samples used by the next trigger.

1. Connect the tablet's USB audio output to a mixer LINE/AUX input and select that output in Full FX. The sampler-only start button opens output without opening an input stream or asking for microphone permission.
2. Select one of Party, Après-ski, EDM or Custom, or create/import a bank. Empty pads are valid.
3. Use **EDIT MODE**, select a pad and choose **EDIT PAD**. You can rename/recolor the pad, load or clear audio, set gain, trim, fades, playback mode, retrigger policy, choke group, quantization and FX routing.
4. Choose 4, 8 or 16 visible pads. The 4- and 8-pad layouts use page arrows; assignments remain in their original 16 slots.
5. Set the sample master level. The sample meter shows the sampler bus. Optional **DUCK** lowers the live music bus while samples play; it leaves the samples themselves at their set level.
6. **STOP ALL SAMPLES** stops every sample voice from either page. **PANIC MUTE** silences all app output.

One-shot pads default to immediate restart on every tap. **Overlap** uses another available voice, and **Ignore** leaves the current one-shot playing. Hold/Gate plays while a pad is held and releases on pointer-up. Toggle Loop starts or stops a sample loop. A nonzero choke group releases another pad in that same group. Quantized playback waits for the next selected grid using the manually entered BPM. No tempo detection or beat-stretching is implemented.

The progress display is sampled every 100 ms. Existing voices retain the settings they had at trigger time; pad edits affect later triggers.

## Offline bank files

Export creates a ZIP with `manifest.properties` as the first entry and `samples/pad-NN.audio` assets for pads with assigned audio. The manifest declares format `djfx-sample-bank`, version `1`, exactly 16 pad slots and all supported pad settings. Paths are allow-listed; nested paths, extra files, duplicate assets, missing assets and unsupported versions are rejected.

Limits are 64 KiB for the manifest, 8 MiB per sample, 72 MiB total and 17 ZIP entries. Imported samples are decoded before they are moved from a temporary app-private directory into their bank. Each sample must still decode as audio supported by Android and be no longer than 10 seconds. An invalid archive is not added as a bank. Export reports an error if a SAF source is no longer available.

The app does not upload samples. Files picked from SAF remain on the device; imported bank audio is copied into app-private storage. Keep the original SAF files available for banks that reference them. Uninstalling or clearing app data removes app-private imported banks and saved assignments.

## Implementation decisions and limits

- Pad configuration is packed into atomic native values. Sample loads, clears, triggers and releases enter a fixed 256-command queue. Decode, file access and sample ownership cleanup stay off the Oboe callback.
- Eight fixed voices support multiple pads. Restart reuses the pad's active voice, overlap uses an available voice, and the oldest voice is stolen when the pool is full.
- Bank switches replace the 16 sample slots while existing voices retain their sample buffers until those voices finish or are stopped. This lets a playing one-shot finish across bank navigation.
- Fade-out, hold release, loop stop and choke use a short ramp (at least 64 frames, about 1.33 ms at 48 kHz) to reduce clicks. Loop boundaries are not crossfaded.
- Ducking uses sample-bus peak detection with configurable depth, attack and release. It applies to live input after the FX path and does not lower samples.
- Audio imports decode to 48 kHz stereo float, with a 10-second limit. Per-pad pitch, beat-stretching, MIDI, cloud sync, waveform editing and sample reordering/duplication are not implemented.
- Banks are capped at eight. Pad/page and bank selection are stored locally; page selection itself returns to Full FX after process restart.

## Hardware checks for the owner

Use the tablet, Android version and interface listed in `hardware-test-plan.md`. Keep the mixer and PA muted or low while checking:

1. On a clean install with microphone permission not granted, open Sampler, start sampler output and verify the app makes no permission request and opens no input stream.
2. Load a short user-owned mono WAV, stereo WAV and MP3. Verify output identity, both channels, master and pad gain, trim and fades. Replace a loaded pad and clear it; confirm clearing does not remove the original SAF file.
3. Trigger the same one-shot at about 20, 50 and 100 ms intervals. Check each attack restarts cleanly. Trigger different pads together and test Overlap and Ignore.
4. Hold a pad, release it, toggle a loop on/off, and test two pads in one choke group. Check the visible pad feedback and progress.
5. Set BPM manually and compare immediate, beat, eighth, sixteenth and thirty-second starts against the grid. Enable ducking and confirm only live input drops while samples remain unchanged.
6. Switch banks and pages during a one-shot, then trigger again. Change between 4, 8 and 16 pads, visit every page and confirm all 16 assignments remain intact.
7. Export a bank, import it as a new bank, restart the app and confirm its settings/audio remain. Try a corrupted ZIP, missing asset and unsupported version; each must show an error and leave banks unchanged.
8. Test UCA202 output through the RX3 AUX/LINE route and the DJM SEND/RETURN setup from `audio-routing.md`. Unplug/reconnect USB during output and confirm the app stops and never falls back to the tablet speaker without an explicit restart.
9. After short checks, run the 30-minute and two-hour stability tests and controlled round-trip loopback latency measurement in `hardware-test-plan.md`. Record actual tablet/Android/interface details, route, settings, counter changes and results in `test-results.md`.

No physical compatibility, measured latency or live-stability claim is made until those results are recorded.

