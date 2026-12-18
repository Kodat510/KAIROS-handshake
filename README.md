# Handshake

Remembers the deal, not the conversation.

Handshake is an offline Android app that lets two phones catch a spoken promise between two people and turn it into a deal that both people confirm. When Arun says "I'll bring the motor driver tomorrow", both phones buzz and show the same card: Arun will bring the motor driver, tomorrow. Both people tap Yes, each phone signs the deal with a hardware-backed key, and later both phones remind them until the receiver taps Done. Everything runs on the phones, in airplane mode with only Bluetooth and Wi-Fi on: no server, no account, no internet permission. Audio and transcripts are never saved, and each phone only listens to its own owner's voice.

## Build

Requirements: JDK 21 and the Android SDK with platform `android-37.2` and build-tools `37.0.0`. Point Gradle at the SDK with `ANDROID_HOME` or a `local.properties` file containing `sdk.dir=/path/to/Android/Sdk`.

```bash
./gradlew lint test assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk

scripts/check_no_internet.sh            # fails if the APK requests INTERNET
```

Models are not in git. To get them:

```bash
scripts/fetch_models.sh                 # into models/, prints SHA-256 of each file
# Windows: powershell -ExecutionPolicy Bypass -File scripts\fetch_models.ps1

# Debug builds load models from the app's private files dir. Install the APK, then:
scripts/push_models.sh                  # add -s SERIAL when two phones are connected

# Release builds bundle models/ into the APK automatically.
./gradlew assembleRelease
```

Every push to `main` builds a debug APK on GitHub Actions (`.github/workflows/build.yml`).

Library versions and their sources: [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md).

## Open source credits
