# Test results

## Automated

| Check | Result | Evidence |
| --- | --- | --- |
| Kotlin JVM tests | Pending first GitHub Actions run | `TapTempoTest` covers steady taps, ignored outliers and timeout reset |
| Native DSP host tests | Pending first GitHub Actions run | CMake/CTest covers silence, wet-zero passthrough, finite values and bounded echo/limiter output |
| Android lint and debug APK | Pending first GitHub Actions run | `.github/workflows/ci.yml` |
| Compose instrumentation smoke | Configured as manual emulator job | `.github/workflows/ci.yml` |

## Physical hardware

Not run. Galaxy Tab A9+, Android version, UCA202 route negotiation, DJM-900NXS SEND/RETURN, RX3 routing, charging/OTG, physical round-trip latency, 30-minute and two-hour stability remain open. Use `hardware-test-plan.md` and record results here before describing the app as hardware-validated.
