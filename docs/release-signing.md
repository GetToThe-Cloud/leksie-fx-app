# Versioning and signed release distribution

## Version rules

- Application ID is `cloud.gettothe.djfx`; keep it stable so a future signed build can update an installed build.
- Use semantic version tags `vMAJOR.MINOR.PATCH`. Update `versionName` and increment `versionCode` in `app/build.gradle.kts` for every distributable build. Never reuse a released versionCode.
- Debug APKs use a temporary GitHub runner debug key. A later debug artifact can require uninstalling an earlier one and may remove app-private sample assignments.

## Signing identity

No release signing key is generated or stored by this project. Before a signed release, the owner should generate a dedicated Android upload/release keystore on a trusted machine, keep an encrypted offline backup in a separate secure location, and record the alias and recovery procedure outside GitHub. Losing the key can prevent updates to installed signed APKs.

Add these values as encrypted Actions secrets in the private repository settings:

- `ANDROID_KEYSTORE_BASE64` — base64 encoding of the keystore bytes.
- `ANDROID_KEYSTORE_PASSWORD` — keystore password.
- `ANDROID_KEY_ALIAS` — signing key alias.
- `ANDROID_KEY_PASSWORD` — key password.

Do not paste any of these values into chat, source files, workflow logs, issues or commits. The release workflow checks that the secrets exist, materializes the keystore only in the runner's temporary directory, runs JVM and native DSP tests plus lint, builds a signed APK and publishes it as a private GitHub Release. It also uploads a short-lived signed APK handoff artifact. The website may publish that signed APK and checksum while the Android source repository remains private. If secrets are missing, the workflow stops before building or publishing. Keep the debug artifact workflow separate from signed release distribution.

Before a future signing-key setup, verify the existing app ID and version history. Do not silently rotate signing identity or use the ephemeral debug key for release distribution.
