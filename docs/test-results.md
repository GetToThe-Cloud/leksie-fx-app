# Test results

## Automated

| Check | Result | Evidence |
| --- | --- | --- |
| Kotlin JVM tests | Passed | `testDebugUnitTest` in [GitHub Actions run 51963615813](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813) |
| Android lint and debug APK | Passed; ARM64 and x86_64 APKs built | `lintDebug` and `assembleDebug` in [GitHub Actions run 51963615813](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813) |
| Native DSP host tests | Passed (1 CTest executable, 0 failures) | `ctest --output-on-failure` in [GitHub Actions run 51963615813](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813) |
| Compose instrumentation smoke | Passed (6 tests) on Android API 35 x86_64 emulator with software acceleration | Manual emulator job in [GitHub Actions run 51963615813](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813) |
| Phase 3 Kotlin tests, lint and Android debug build | Passed; ARM64 and x86_64 native builds | [GitHub Actions run 51982810607](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51982810607) |
| Phase 3 native DSP host tests | Passed (CTest executable, 0 failures) | [GitHub Actions run 51982810607](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51982810607) |
| Phase 3 debug APK artifact | Produced; 19,036,708-byte artifact | [BeatFlux-v0.2.0-9a834f7-debug](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51982810607/artifacts/17925880678) |
| Phase 4 Kotlin tests, lint and Android debug build | Passed; ARM64 and x86_64 native builds | [GitHub Actions run 52022286073](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52022286073) |
| Phase 4 native DSP, ring interpolation and drift simulation | Passed; 17 host DSP/sampler checks, 0 CTest failures | [GitHub Actions run 52022286073](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52022286073) |
| Phase 4 Compose accessibility instrumentation | Not run; manual emulator job was skipped | [GitHub Actions run 52022286073](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52022286073) |
| Phase 4 installable debug APK artifact | Produced; versionName 0.3.0, versionCode 3; 19,043,513 bytes | [BeatFlux-v0.3.0-4bb0c6f-debug](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52022286073/artifacts/17940898186) |
| Phase 3 feature update Kotlin tests, lint and Android debug build | Passed; ARM64 and x86_64 native builds | [GitHub Actions run 52028242747](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52028242747) |
| Phase 3 feature update native DSP host tests | Passed (1 CTest executable, 0 failures) | [GitHub Actions run 52028242747](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52028242747) |
| Phase 3 feature update Compose instrumentation | Not run; manual emulator job was skipped | [GitHub Actions run 52028242747](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52028242747) |
| Phase 3 feature update installable debug APK artifact | Produced; versionName 0.4.0, versionCode 4; 19,147,499-byte artifact archive | [BeatFlux-v0.4.0-5becb28-debug](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52028242747/artifacts/17943517990) |
| Phase 3 Compose instrumentation | Not run; manual emulator job was skipped | [GitHub Actions run 51982810607](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51982810607) |
| Installable debug APK artifact | Produced; 18,988,899-byte artifact | [BeatFlux-v0.2.0-c1004fc-debug](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/51963615813/artifacts/17918625064) |

The run also uploaded the Android test reports as artifact `android-test-reports-c1004fc9078fca9b4bfabb74dbb421bde684ba21` (ID `17917794123`).

## Latest responsive UI validation

| Check | Result | Evidence |
| --- | --- | --- |
| Kotlin JVM tests, Android lint and ARM64/x86_64 debug APK build | Passed | [Android CI run 52051052922](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52051052922) |
| Native DSP host tests | Passed (1 CTest executable, 0 failures) | [Android CI run 52051052922](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52051052922) |
| Compose instrumentation smoke | Passed (8/8 tests) on Android API 35 x86_64 emulator | [Manual emulator job in run 52051052922](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52051052922) |
| Installable debug APK artifact | Produced; versionName 0.4.0, versionCode 4; 19,336,922-byte Actions artifact | [BeatFlux-v0.4.0-a1e16e4-debug](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52051052922/artifacts/17951639172) |
| Android test reports | Uploaded | [android-test-reports-a1e16e46be2d33101709adb929df8bbadb2623eb](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52051052922/artifacts/17951663909) |
| Signed public pre-release APK | Signed release workflow run 52081156689 succeeded from commit 40cdc97bc3b61df7d09c615e7a2df04ca5a092e8; APK is 5,076,245 bytes and its SHA-256 file is attached | [BeatFlux v0.4.0](https://github.com/GetToThe-Cloud/leksie-fx-app/releases/tag/v0.4.0), [release workflow](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52081156689) |

The emulator runner retried ADB startup while booting. It recovered, started all eight tests, and finished with zero skipped or failed tests. The debug APK is an installable CI build, not a signed release.

Publication note: GitHub created the v0.4.0 tag at main commit e63abc50c984ecc09ef8e4d4ae518dd40634e92f even though the release form showed the feature branch. The tag-triggered release job was canceled. The signed manual workflow built the attached APK from feature commit 40cdc97bc3b61df7d09c615e7a2df04ca5a092e8. The APK and checksum are the correct v0.4.0 build; the GitHub-generated source archives for tag v0.4.0 do not match that APK.

## v0.5.0 local Wi-Fi transfer validation

| Check | Result | Evidence |
| --- | --- | --- |
| Kotlin JVM tests, Android lint, ARM64/x86_64 debug APK build and native DSP host tests | Passed | [Android CI run 52091815966](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52091815966) |
| Sample transfer validation unit tests | Passed as part of the Kotlin JVM suite | [Android CI run 52091815966](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52091815966) |
| Compose instrumentation | Passed, 9/9 tests on Android API 35 x86_64 emulator; zero skipped or failed | [Manual emulator run 52092324347](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52092324347) |
| Installable debug APK artifact | Produced; versionName 0.5.0, versionCode 5; 19,361,594-byte Actions archive | [BeatFlux-v0.5.0-da04715-debug](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52092324347/artifacts/17968977465) |
| Android test reports | Uploaded | [android-test-reports-da04715](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52092324347/artifacts/17969421069) |
| Signed public v0.5.0 release | Published as a signed pre-release from commit `03534829c0e7227bf39f96e80ee4b768c2b12bc3`; release tests, lint, APK build, native DSP tests, checksum and publication passed in run 52096271163 | [BeatFlux-v0.5.0.apk](https://github.com/GetToThe-Cloud/leksie-fx-app/releases/download/v0.5.0/BeatFlux-v0.5.0.apk) (5,092,693 bytes; SHA-256 `fcd90b7edf3f261b085ab4bec821043f3bf10cb4441cc60516d419e760f9846c`), [checksum file](https://github.com/GetToThe-Cloud/leksie-fx-app/releases/download/v0.5.0/BeatFlux-v0.5.0.apk.sha256), [release workflow](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52096271163) |

The debug APK is signed with the debug key, so it cannot update the signed v0.5.0 installation in place. The physical MacBook-to-tablet transfer, app background-stop behavior, MediaStore visibility on the Tab A9+, and physical sample playback remain to be checked using the steps above. No hardware compatibility or live-stability claim is made.

## Physical hardware

Not run. Galaxy Tab A9+, Android version, UCA202 route negotiation, DJM-900NXS SEND/RETURN, RX3 routing, charging/OTG, TalkBack acceptance, physical round-trip latency, 30-minute and two-hour stability remain open. The host drift test covers synthetic ±1500 ppm clock offsets and does not establish hardware clock offset, latency or live stability. Use `hardware-test-plan.md` and record results here before describing the app as hardware-validated.

## v0.5.3 sampler EQ, duration and layout update

| Check | Result | Evidence |
| --- | --- | --- |
| Kotlin JVM tests, Android lint and ARM64/x86_64 debug APK build | Passed | [Android CI run 52105543897](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52105543897) |
| Native DSP host tests | Passed | [Android CI run 52105543897](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52105543897) |
| Installable debug APK artifact | Produced; versionName 0.5.3, versionCode 8; 19,646,224-byte Actions artifact ZIP | [BeatFlux-v0.5.3-1df3418-debug](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52105543897/artifacts/17975175932) |
| Compose and long-sample decoder instrumentation | Not run; the manual emulator job was skipped | [Android CI run 52105543897](https://github.com/GetToThe-Cloud/leksie-fx-app/actions/runs/52105543897) |

The tests for decoding a 12-second WAV and for expanding four-pad tiles were added but have not yet run on an emulator. Physical tablet EQ response, pad sizing, USB routing and sustained playback remain open. No hardware compatibility, latency or live-stability claim is made.
