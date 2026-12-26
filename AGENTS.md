# Repository guidance

- Keep the app native Kotlin/Jetpack Compose with a C++17 Oboe audio callback. Do not add a network permission, analytics, ads, paid audio SDK or bundled copyrighted music.
- Never allocate, log, call JNI, perform file I/O, block, or take a mutex from an Oboe audio callback. Keep sample decode and ownership work on non-audio threads; publish sample changes as bounded audio commands.
- Keep the chosen sample rate and route visible. If a route disappears, mute and stop; require an explicit user restart after reconnect.
- Do not claim physical compatibility, measured latency or live stability until results are recorded in `docs/test-results.md`.
- Preserve the private repository and the stable application ID `cloud.gettothe.djfx`. Keep the checked-in `BUILD_PROMPT.md` authoritative.
- Run `./gradlew testDebugUnitTest lintDebug assembleDebug` and the CMake host DSP tests for code changes. Keep APKs and user samples out of Git.
