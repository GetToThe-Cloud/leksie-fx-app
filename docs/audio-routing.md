# Audio routing and gain staging

## DJM-900NXS external effect

```text
DJM SEND L/R → UCA202 RCA IN L/R → Android FX / sampler → UCA202 RCA OUT L/R → DJM RETURN L/R
```

Use the original DJM-900NXS SEND/RETURN effect selection and enable its external return. Do not confuse this with NXS2 instructions. The send/return effect uses the mixer's Beat FX slot; choose the send level conservatively. Hardware mixer disengagement is the fallback to the dry mixer signal. If SEND/RETURN is disengaged, the app's sampler output may not reach the master. App bypass is not a cable-level fail-through.

Start with the channel/send and return low and the app output at 25%. Raise the return and app input/output levels gradually while watching both actual meters. The UCA202 has no dedicated input gain knob, so lower the DJM send if its input clips; digital attenuation after the converter cannot undo analog clipping. Keep RCA leads short and investigate hum/ground loops with the PA muted.

## XDJ-RX3 inline or sampler-only

For inline FX, connect the RX3 master output to the UCA202 input and UCA202 output to the amplification/PA path. Never feed processed master output back into an active input of the same mixer. Keep a physical route available to restore unprocessed audio if the tablet disconnects. Test quietly before any live use.

For sampler-only, connect the UCA202 output to an available RX3 AUX/LINE input and select that input. Never connect line-level output to PHONO. A sampler-only test can use the tablet output route in a quiet rehearsal, but Bluetooth is excluded.

## Output limitations and emergency actions

The UCA202 has one stereo output pair. There is no independent cue/preview bus. Samples are mixed into that stereo output. **FX BYPASS** keeps dry input and samples. **STOP ALL SAMPLES** stops pad voices. **PANIC MUTE** silences the app output. Neither software action is a hardware fail-through or a replacement for the mixer/PA emergency path.

## Loopback safety

Do not connect output back to input with speakers or the PA active. Physical round-trip tests require a controlled cable loopback/recording setup, low output gain, muted/disconnected speakers and the procedure in `hardware-test-plan.md`.
