# Handshake

**Remembers the deal, not the conversation.**

Handshake is an offline Android app for people sitting at the same table. When someone makes a spoken promise, like Arun telling Priya "I'll bring the motor driver tomorrow", the two phones involved buzz and show the same card: *Arun will bring the motor driver, tomorrow.* Both people tap Yes, each phone signs the deal with a hardware-backed key, and both phones remind them until Priya taps Done.

Everything runs on the phones, in airplane mode with only Bluetooth and Wi-Fi on. There is no server, no account and no internet permission. Audio and transcripts are never saved, and each phone only listens to its own owner's voice.

**Status:** in active development. Done: app shell, table linking over Nearby with signed join, on-device voice pipeline (voice enrollment, owner-only speech, English speech to text), promise detection and field extraction (rules, date parser, FunctionGemma `create_deal`), Android 10 support and a link readiness check. Next: deal cards signed on both phones.

## Demo

<!-- Demo GIF goes here (M7). -->
*Demo recording coming with the first release.*

## Features

- **One QR, whole table.** One phone starts a table; up to four others scan its QR once and they are linked.
- **Owner voice only.** Each phone enrolls its owner's voice and drops every other voice in memory.
- **Promise to card.** A spoken promise becomes who, what and when, on device.
- **Two signatures or nothing.** A deal is saved only when both people tap Yes and both signatures verify.
- **Private by routing.** Deal content travels only between the two phones in the deal. Other phones at the table never receive it.
- **Reminders with their own feel.** Distinct haptics for a new deal, a reminder and a finished deal.
- **Works in airplane mode.** Nothing ever leaves the table. Nearby never joins or drops a Wi-Fi network, and a Bluetooth only mode keeps the link on Bluetooth Low Energy.
- **Ready to link.** Before a table starts, the app checks Bluetooth, Wi-Fi radio, location (Android 10 to 12), permissions and Google Play services, with a fix button for each.
- **Runs on Android 10 and newer.**

## How it works

```mermaid
flowchart LR
    subgraph A["Arun's phone"]
        MIC[Mic] --> VAD[Voice activity]
        VAD --> SPK{Arun's voice?}
        SPK -- no --> DROP[Dropped in memory]
        SPK -- yes --> ASR[Speech to text]
        ASR --> RULES[Promise rules]
        RULES --> LLM[FunctionGemma create_deal]
        LLM --> CARD[Deal card]
    end
    subgraph B["Priya's phone"]
        CARDB[Same card] --> SIGB[Priya signs]
    end
    C["Other phones at the table"]
    CARD -- "DRAFT, TAP, DONE (point to point)" --> CARDB
    SIGB -- "TAP + signature" --> CARD
    SPK -. "SPEAKING level only (broadcast)" .-> C
```

1. **Table.** The host shows a QR with a session secret. Joiners prove they know it (HMAC) and prove their key (ECDSA signature). The host shares the roster; members then connect to each other and authenticate with their roster keys.
2. **Listen.** Each phone keeps only segments in its owner's voice. Phones broadcast a tiny "someone is speaking" level so a louder owner elsewhere at the table wins the segment.
3. **Extract.** Promise rules filter sentences, then FunctionGemma fills one `create_deal` tool call. A rules-only path takes over if the model fails.
4. **Sign.** Both phones sign the same canonical bytes with Android Keystore keys and save the deal only when both signatures verify.

## Tech stack

| Layer | Choice |
|---|---|
| App | Kotlin, Jetpack Compose, Material 3, Navigation Compose, coroutines and Flow |
| Phone to phone | Google Nearby Connections, `P2P_CLUSTER`, non-disruptive connections, optional Bluetooth Low Energy only mode |
| Messages | kotlinx-serialization JSON; signatures over explicitly built canonical bytes |
| Keys | Android Keystore EC P-256, `SHA256withECDSA`, StrongBox when available |
| QR | ZXing (draw and decode) with CameraX |
| Voice | sherpa-onnx: Silero VAD, WeSpeaker speaker embeddings, NeMo Parakeet English ASR, IndicConformer Hindi ASR |
| Extraction | FunctionGemma 270M on LiteRT-LM, one `create_deal` tool |
| Storage | Room |
| Haptics | Haptic compositions on Android 11+, matching waveforms on Android 10 |
| Build | Gradle Kotlin DSL, version catalog, AGP 9, Kotlin 2.5, JDK 21 |

Exact versions and where they come from: [docs/DEPENDENCIES.md](docs/DEPENDENCIES.md).

## Build and install

Requirements: JDK 21 and the Android SDK with platform `android-37.2` and build-tools `37.0.0`. Point Gradle at the SDK with `ANDROID_HOME` or a `local.properties` file containing `sdk.dir=/path/to/Android/Sdk`.

```bash
scripts/fetch_libs.sh                   # sherpa-onnx AAR (no Maven artifact), checksum verified
# Windows: powershell -ExecutionPolicy Bypass -File scripts\fetch_libs.ps1
./gradlew lint test assembleDebug
scripts/check_no_internet.sh            # fails if the APK requests INTERNET

# Install on every phone at the table (Android 10 or newer)
adb devices
adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

## Models

Models are not in git. Fetch them once (about 650 MB; every file is checked against a pinned SHA-256):

```bash
scripts/fetch_models.sh                 # add --skip-hindi or --skip-llm to fetch less
# Windows: powershell -ExecutionPolicy Bypass -File scripts\fetch_models.ps1
```

Debug builds read models from the app's private files folder. After installing, push them to each phone:

```bash
scripts/push_models.sh -s <serial>
```

To check which build a phone runs, open Settings and look at the version line (`0.2.0 (3)` is versionName and versionCode), or tap it five times to open Debug, whose first line also shows the build time.

Release builds (`./gradlew assembleRelease`) bundle the `models/` folder into the APK and copy it into app storage once, on first launch. Release signing reads `HANDSHAKE_RELEASE_*` properties from `~/.gradle/gradle.properties`; without them the release APK is built unsigned.

## Privacy

- No `INTERNET` permission, checked on every build.
- Audio is processed in memory and never written to disk. Transcripts are never stored; only the deal card and the one sentence it came from are kept.
- Other people's voices are dropped as soon as the speaker check fails.
- Only a speaking level (start, end, loudness) is broadcast to the table. Deal content goes only to the other person in the deal.
- Private keys are created in the Android Keystore and cannot be exported.
- No cloud backup: app data is excluded from backup and device transfer.

## Open source credits

| Component | Licence |
|---|---|
| [Jetpack Compose, AndroidX, Room, CameraX](https://developer.android.com/jetpack) | Apache-2.0 |
| [Kotlin, kotlinx.coroutines, kotlinx.serialization](https://github.com/JetBrains/kotlin) | Apache-2.0 |
| [Google Nearby Connections](https://developers.google.com/nearby/connections/overview) | Google APIs Terms of Service |
| [ZXing](https://github.com/zxing/zxing) | Apache-2.0 |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | Apache-2.0 |
| [Silero VAD](https://github.com/snakers4/silero-vad) | MIT |
| [WeSpeaker ResNet34 speaker model](https://github.com/wenet-e2e/wespeaker) | Apache-2.0 |
| [NVIDIA Parakeet TDT-CTC 110M](https://huggingface.co/nvidia/parakeet-tdt_ctc-110m) | CC-BY-4.0 |
| [AI4Bharat IndicConformer](https://github.com/AI4Bharat/IndicConformerASR), [sherpa-onnx export](https://huggingface.co/NiranjanYadavIN/indicconformer-sherpa-onnx) | MIT (model), Apache-2.0 (export) |
| [FunctionGemma 270M](https://huggingface.co/google/functiongemma-270m-it), [LiteRT-LM export](https://huggingface.co/soniqo/FunctionGemma-270M-LiteRT-LM) | Gemma Terms of Use |
| [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) | Apache-2.0 |
| [Space Grotesk](https://github.com/floriankarsten/space-grotesk), [Inter](https://github.com/rsms/inter) | SIL Open Font License 1.1 |

## Team

- **Adithya Kunchinadka**: team lead, UI/UX, pitch, business
- **Dharma Teja Koppada**: Android app
- **Vishal Dinesh**: on-device AI and testing

## License

[Apache-2.0](LICENSE)
