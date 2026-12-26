# Test results

## Automated

| Check | Result | Evidence |
| --- | --- | --- |
| Kotlin JVM tests | Passed | `testDebugUnitTest` in [GitHub Actions run 51963615813](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813) |
| Android lint and debug APK | Passed; ARM64 and x86_64 APKs built | `lintDebug` and `assembleDebug` in [GitHub Actions run 51963615813](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813) |
| Native DSP host tests | Passed (1 CTest executable, 0 failures) | `ctest --output-on-failure` in [GitHub Actions run 51963615813](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813) |
| Compose instrumentation smoke | Passed (6 tests) on Android API 35 x86_64 emulator with software acceleration | Manual emulator job in [GitHub Actions run 51963615813](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813) |
| Installable debug APK artifact | Produced; 18,988,899-byte artifact | [BeatFlux-v0.2.0-c1004fc-debug](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813/artifacts/17918625064) |

The run also uploaded the Android test reports as artifact `android-test-reports-c1004fc9078fca9b4bfabb74dbb421bde684ba21` (ID `17917794123`).

## Physical hardware

Not run. Galaxy Tab A9+, Android version, UCA202 route negotiation, DJM-900NXS SEND/RETURN, RX3 routing, charging/OTG, physical round-trip latency, 30-minute and two-hour stability remain open. Use `hardware-test-plan.md` and record results here before describing the app as hardware-validated.
