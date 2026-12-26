# Test results

## Automated

| Check | Result | Evidence |
| --- | --- | --- |
| Kotlin JVM tests | Passed (3 test methods) | `testDebugUnitTest` in [GitHub Actions run 51945024601](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51945024601) |
| Native DSP host tests | Passed (1 CTest executable, 5 DSP checks) | `ctest --output-on-failure` in [GitHub Actions run 51945024601](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51945024601) |
| Android lint and debug APK | Passed; ARM64 and x86_64 APK built | `lintDebug` and `assembleDebug` in [GitHub Actions run 51945024601](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51945024601); artifact `DJ-Performance-FX-v0.1.0-02a2936-debug` |
| Compose instrumentation smoke | Not run; available as a manual emulator job | `.github/workflows/ci.yml` |

## Physical hardware

Not run. Galaxy Tab A9+, Android version, UCA202 route negotiation, DJM-900NXS SEND/RETURN, RX3 routing, charging/OTG, physical round-trip latency, 30-minute and two-hour stability remain open. Use `hardware-test-plan.md` and record results here before describing the app as hardware-validated.
