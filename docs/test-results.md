# Test results

## Automated

| Check | Result | Evidence |
| --- | --- | --- |
| Kotlin JVM tests | Passed | `testDebugUnitTest` in [GitHub Actions run 51959078914](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51959078914) |
| Android lint and debug APK | Passed; ARM64 and x86_64 APKs built | `lintDebug` and `assembleDebug` in [GitHub Actions run 51959078914](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51959078914) |
| Native DSP host tests | Passed (1 CTest executable, 0 failures) | `ctest --output-on-failure` in [GitHub Actions run 51959078914](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51959078914) |
| Installable debug APK artifact | Produced; 18,988,897-byte artifact | [BeatFlux-v0.2.0-d66672d-debug](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51959078914/artifacts/17916273267) |
| Compose instrumentation smoke | Running; result not yet recorded | Manual emulator job in [GitHub Actions run 51959078914](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51959078914) |

The run also uploaded the Android test reports as artifact `android-test-reports-d66672d87670dff6217d16974fe30ee282259a41` (ID `17916457349`).

## Physical hardware

Not run. Galaxy Tab A9+, Android version, UCA202 route negotiation, DJM-900NXS SEND/RETURN, RX3 routing, charging/OTG, physical round-trip latency, 30-minute and two-hour stability remain open. Use `hardware-test-plan.md` and record results here before describing the app as hardware-validated.
