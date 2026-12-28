# BeatFlux performance UI

## Structure

- `ui/theme/Color.kt`, `Typography.kt` and `Theme.kt` define the dark and light Material 3 tokens, numeric typography and theme wrapper.
- `ui/components/PerformanceTopBar.kt` contains the shared BeatFlux brand, Effecten/Jingles navigation, actual route and stream-rate status, input/output meters, BPM/Tap and theme/settings actions.
- `ui/screens/FullFxScreen.kt` contains the vertical amount fader, effect selectors, FX parameters, three-band EQ, beat divisions, quick pads, release controls and expandable advanced FX/preset area.
- `ResponsiveSamplerScreen.kt` provides phone and tablet sampler layouts with square 4/8/16 pad grids, bank and scene shortcuts, pad playback/quantize controls, a tablet EQ rail and the sample output footer.
- `PerformanceScreen.kt` hosts page state, bank/edit controls and the pad editor. Its controls call the existing `AudioController` methods; meter/progress values come from the engine's 100 ms `StateFlow` poll.

## Layout decisions

- A full top strip is used when there is room. Phone widths use a brand/BPM row, Effecten/Jingles tabs and a compact route plus input/output meter row. The route and both audio meters stay visible on both pages.
- Full FX uses a vertical amount fader, six effect modes and three EQ faders. The action area pairs Echo uit, Plaat remt and Terugspin with a large Loslaten button; a sample status bar remains visible.
- Sampler uses square pad tiles that resize with the available grid cell. Phones use a 4-column portrait grid and split pads/controls in landscape. Tablet portrait uses a large grid with side controls; tablet landscape adds an EQ and quick-sample rail. 4/8/16 layouts keep all assignments reachable.
- Advanced break FX, buildup and combo presets are collapsible to leave more room for the live controls. Stop All remains on the collapsed row in Full FX and in the Sampler footer.
- The light theme uses dark foreground text on the cyan and orange action colors so button labels retain contrast. The system navigation bars follow the selected app theme. Changing theme only updates presentation state.
- The EQ UI displays −12 dB to +6 dB because the current native isolator limits boost to +6 dB. Raising this to +12 dB needs a separate DSP gain and clipping review; the UI does not expose a range the engine would clamp.

## Current UI limits

- Pad playback shows the engine's normalized progress bar and percentage. The current native status API does not expose per-pad duration, so the UI does not invent an elapsed/total time label.
- Route and negotiated input/output sample rates are shown after a stream starts. Before that, the UI shows the selected devices and stopped state rather than a guessed rate.
- FX amount, feedback, wet/dry, filter and output level are bound to `PerformanceState`; edit, bank, layout, pad trigger, sample level and Stop All use existing controller methods. Controls that require beat phase remain disabled until phase is known.
- Local emulator instrumentation and CPU layout previews do not verify touch accuracy, audio continuity, route negotiation, latency or sustained operation on a physical tablet.

## Owner hardware checks

Run the relevant checks in `hardware-test-plan.md` on the actual Galaxy Tab A9+ and the intended USB-C hub:

1. Verify the square 4/8/16 pad grid on phone portrait/landscape and tablet portrait/landscape. Confirm all sixteen pads, bank controls, sample level and Stop All remain reachable and paging keeps all assignments.
2. Verify the shared route, BPM/Tap and input/output meters remain visible on both pages. After live start, check the shown negotiated rates and exact route names against the Settings diagnostics.
3. Use a phone-sized Android display in portrait and landscape to check that the compact top strip, FX controls and Stop All remain reachable, and no label or slider is clipped.
4. With TalkBack, inspect the FX amount dial, each effect action, route status, meters and sample pads. Verify screen rotation and theme changes do not stop a running audio session or reset pad/bank state.
5. Test pad presses with multiple fingers, locked/edit modes, editor save/cancel, load/clear, sample progress and Stop All. Record any target misses, visual clipping, audio interruptions or performance drops in `docs/test-results.md`.

No physical tablet, USB audio or live-performance result is claimed until these checks are recorded in `docs/test-results.md`.
