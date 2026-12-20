# Handshake

**Remembers the deal, not the conversation.**

Handshake is an offline Android app for people sitting at the same table. When someone makes a spoken promise, like Arun telling Priya "I'll bring the motor driver tomorrow", the two phones involved buzz and show the same card: *Arun will bring the motor driver, tomorrow.* Both people tap Yes, each phone signs the deal with a hardware-backed key, and both phones remind them until Priya taps Done.

Everything runs on the phones, in airplane mode with only Bluetooth and Wi-Fi on. There is no server, no account and no internet permission. Audio and transcripts are never saved, and each phone only listens to its own owner's voice.

## Demo

<!-- Demo GIF goes here. -->
*Demo recording: see the submission video.*

## Features

- **One QR, whole table.** One phone starts a table; up to four others scan its QR once and they are linked.
- **Owner voice only.** Each phone enrolls its owner's voice and drops every other voice in memory.
- **Promise to card.** A spoken promise becomes who, what and when, on device. The other person is the one named in the sentence, else the last person who spoke, else the card asks "To whom?".
- **Two signatures or nothing.** A deal is saved only when both people tap Yes and both signatures verify. Fix changes the card on both phones and asks both again.
- **Private by routing and by encryption.** Deal messages go only to the other phone in the deal, sealed end to end with a key only those two phones hold.
- **Reminders and Done.** A reminder at the due time (and an hour before), with its own haptic. The receiver taps Done, signs it, and the card turns green on both phones.
- **Meet again.** When the two phones link again with a deal still open, both say so.
- **Add to calendar.** One tap hands the deal to the phone's calendar app; no calendar permission.
- **Photo of the item.** Before signing, either person can add a photo. It is labelled on the phone ("Cable", "Electronics") and its fingerprint is signed by both, so the deal proves which photo it meant. The photo itself never leaves the phone that took it.
- **Your language.** English, Hindi, Tamil or Kannada per person, including Hinglish, Tanglish and Kanglish in Roman letters.
- **Works without packs.** Type a promise instead of saying it: the same rules make the same card, and both phones sign it. Packs, voice enrollment and the table can all wait.
- **Small install, models as packs.** The lite APK is 70 MB. Speech packs come from a nearby phone, a file, or a computer, and every file is checked against its SHA-256.
- **Ready to link.** Before a table starts, the app checks Bluetooth, Wi-Fi radio, location (Android 11 and 12), permissions, notifications and Google Play services, with a fix button for each.
- **Runs on Android 11 and newer.**

## How it works

```mermaid
flowchart LR
    subgraph A["Arun's phone"]
        MIC[Mic] --> VAD[Voice activity]
        VAD --> SPK{Arun's voice?}
        SPK -- no --> DROP[Dropped in memory]
        SPK -- yes --> ASR[Speech to text]
        ASR --> RULES[Promise rules]
        RULES --> LLM[FunctionGemma create_deal, English]
        RULES --> WHO[Who is it for?]
        LLM --> CARD[Deal card]
        WHO --> CARD
    end
    subgraph B["Priya's phone"]
        CARDB[Same card] --> SIGB[Priya signs]
    end
    C["Other phones at the table"]
    CARD -- "DRAFT, FIX, TAP, DONE (sealed, point to point)" --> CARDB
    SIGB -- "TAP + signature" --> CARD
    SPK -. "SPEAKING level only (broadcast)" .-> C
```

1. **Table.** The host shows a QR with a session secret. Joiners prove they know it (HMAC) and prove their key (ECDSA signature). The host shares the roster; members then connect to each other and authenticate with their roster keys.
2. **Listen.** Each phone keeps only segments in its owner's voice. Phones broadcast a tiny "someone is speaking" level so a louder owner elsewhere at the table wins the segment.
3. **Extract.** Promise rules filter sentences, then FunctionGemma fills one `create_deal` tool call (English). Hindi, Tamil and Kannada use the rules and the date parser.
4. **Sign.** Both phones sign the same canonical bytes with Android Keystore keys and save the deal only when both signatures verify. Every direct message is sealed with AES-256-GCM under a key derived from the session secret for that pair, so a relay or a spoofed phone name cannot read or change it.

## Install

Download from the [latest release](https://github.com/Kodat510/KAIROS-handshake/releases/latest). Each file's SHA-256 is listed in the release notes.

| Option | File | Size | What you get |
|---|---|---|---|
| Lite (recommended) | `Handshake-lite.apk` | 70 MB | App, voice detection and voice check. Add speech packs afterwards. |
| Full | `Handshake-full.apk` | 697 MB | Lite plus English and Hindi speech and FunctionGemma. Tamil and Kannada stay packs. |
| Packs | `handshake-pack-<name>-v1.zip` | 27 to 297 MB | `core`, `en`, `hi`, `ta`, `kn`, `llm`, each with a manifest of SHA-256 hashes. |

Ways to get packs onto a phone, all without internet in the app:

1. **From a nearby phone.** On a phone that has the packs: Model packs, Share my packs. On the new phone: Model packs, Receive packs. Progress, speed and time left are shown; each file is verified on arrival.
2. **From a file.** Copy a pack zip to the phone (USB, Files app), then Model packs, Import pack file. The Packs screen also shows a QR code to this release page for a computer or another phone.
3. **From a computer (developers).** `scripts/push_models.sh -s <serial> --packs core,en,hi` with a debug build.

Transfer time is an estimate, not yet measured on phones: Nearby moves files over Wi-Fi at a few MB/s, so the English pack (132 MB) should take under a minute. Over Bluetooth alone it would take many minutes, so keep Wi-Fi switched on for the transfer.

## Offline proof

- The manifest has no `INTERNET` permission. `scripts/check_no_internet.sh` reads the built APK's permissions with `aapt2` and fails the build if it appears. ML Kit image labeling brings a Google telemetry library that declares it; the manifest removes it, so Android blocks that upload (the library catches the error). ML Kit barcode is not used: ZXing reads the QR.
- All models run on device (sherpa-onnx, LiteRT-LM). Nearby Connections is used with `NON_DISRUPTIVE` connections, so the phone never joins or leaves a Wi-Fi network.
- Test it: airplane mode on, Bluetooth on, Wi-Fi on but not connected. Everything in this README works.

## Privacy

- Audio is processed in memory and never written to disk. Transcripts are never stored; only the deal card and the one sentence it came from are kept.
- Other people's voices are dropped as soon as the speaker check fails.
- Only a speaking level (start, end, loudness) is broadcast to the table. Deal content goes only to the other person in the deal, encrypted for that phone.
- Private keys are created in the Android Keystore and cannot be exported.
- No cloud backup: app data is excluded from backup and device transfer.
- Settings, Delete all: wipes deals, contacts, voice enrollment, photos, reminders and the signing key, then closes the app.

## Test results

Full numbers, each marked emulator or device: [docs/TEST_RESULTS.md](docs/TEST_RESULTS.md).

- 105 unit tests pass: promise rules (English, Hinglish, Hindi, Tamil, Tanglish, Kannada, Kanglish), date parser, canonical bytes, signing, sealing, HMAC join, message codec, router (deal messages reach one endpoint only), receiver resolution, speaking overlap rule, deal protocol on three simulated phones (including the signed photo hash), pack verification and transfer, reminder times.
- On-device self-test (Debug, Android 11 emulator, synthetic English clips): 27 of 30 correct, no false cards, speech to text about 80 ms per clip.

## Build

Requirements: JDK 21 and the Android SDK with platform `android-37.2` and build-tools `37.0.0`. Point Gradle at the SDK with `ANDROID_HOME` or a `local.properties` file containing `sdk.dir=/path/to/Android/Sdk`.

```bash
scripts/fetch_libs.sh                   # sherpa-onnx AAR (no Maven artifact), checksum verified
scripts/fetch_models.sh                 # models into models/, every file checked (add --skip-indic or --skip-llm)
./gradlew lintLiteDebug testLiteDebugUnitTest assembleLiteDebug
scripts/check_no_internet.sh
scripts/make_packs.sh                   # pack zips into dist/packs/
./gradlew assembleLiteRelease assembleFullRelease
```

Windows: `scripts\fetch_libs.ps1` and `scripts\fetch_models.ps1`. Release signing reads `HANDSHAKE_RELEASE_*` properties from `~/.gradle/gradle.properties`.

To check which build a phone runs, open Settings and read the version line, or tap it five times to open Debug, whose first line also shows the build time. Debug also has the radio test, the link log with Copy log, and the self-test.

## Open source credits

| Component | Licence |
|---|---|
| [Jetpack Compose, AndroidX, Room, CameraX](https://developer.android.com/jetpack) | Apache-2.0 |
| [Kotlin, kotlinx.coroutines, kotlinx.serialization](https://github.com/JetBrains/kotlin) | Apache-2.0 |
| [Google Nearby Connections](https://developers.google.com/nearby/connections/overview) | Google APIs Terms of Service |
| [ZXing](https://github.com/zxing/zxing) | Apache-2.0 |
| [ML Kit image labeling](https://developers.google.com/ml-kit/vision/image-labeling/android) (bundled base model) | ML Kit Terms of Service |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | Apache-2.0 |
| [Silero VAD](https://github.com/snakers4/silero-vad) | MIT |
| [WeSpeaker ResNet34 speaker model](https://github.com/wenet-e2e/wespeaker) | Apache-2.0 |
| [NVIDIA Parakeet TDT-CTC 110M](https://huggingface.co/nvidia/parakeet-tdt_ctc-110m) | CC-BY-4.0 |
| [AI4Bharat IndicConformer](https://github.com/AI4Bharat/IndicConformerASR) (Hindi, Tamil, Kannada), [sherpa-onnx export](https://huggingface.co/NiranjanYadavIN/indicconformer-sherpa-onnx) | MIT (model), Apache-2.0 (export) |
| [FunctionGemma 270M](https://huggingface.co/google/functiongemma-270m-it), [LiteRT-LM export](https://huggingface.co/soniqo/FunctionGemma-270M-LiteRT-LM) | Gemma Terms of Use |
| [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) | Apache-2.0 |
| [Space Grotesk](https://github.com/floriankarsten/space-grotesk), [Inter](https://github.com/rsms/inter) | SIL Open Font License 1.1 |
| [espeak-ng](https://github.com/espeak-ng/espeak-ng) (build tool for the synthetic self-test clips; not in the app) | GPL-3.0 |

## Team

- **Adithya Kunchinadka**: team lead, UI/UX, pitch, business
- **Dharma Teja Koppada**: Android app
- **Vishal Dinesh**: on-device AI and testing

## License

[Apache-2.0](LICENSE)
