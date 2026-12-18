# KAIROS Handshake: build brief for the coding agent

Read this whole file before writing any code. It is the source of truth for this repo. If a request conflicts with it, ask first.

## 1. What we are building

An Android app where two phones catch a spoken promise between two people and turn it into a deal that both people confirm.

Example: Arun says "I'll bring the motor driver tomorrow." Both phones buzz and show the same card: **Arun will bring the motor driver, tomorrow.** Both people tap Yes. Each phone signs the deal. Later both phones remind them, and the receiver taps Done.

Tagline: "Remembers the deal, not the conversation."

Hard product rules:
- Works fully offline in airplane mode, with only Bluetooth and Wi-Fi radios on. No server, no account, no login, no cloud API at runtime.
- Never save audio. Never save a transcript. Only the final deal card is stored, plus the one sentence it came from.
- A deal exists only when both phones have signed it.
- Each phone only processes its own owner's voice. Other voices are dropped in memory.

## 2. Competition context (iQOO Builders Cup, Round 2)

- Deadline: **Dec 20, 2026, 23:59 IST.** We aim to submit by 21:00 IST.
- We must submit five links: an installable APK, a demo video, a 60 to 120 s team video, this repo, a pitch deck.
- Round 2 scoring: technical merit and feasibility 35, innovation 20, business viability 20, phone readiness 15, team video 10. A narrow app that works beats a wide app that half works.
- Rules: all code written in the hackathon window (this repo starts Dec 18, 2026). Credit every open source library and model in README.md. No personal accounts or personal data in the app. Use demo names only (Arun, Priya). No iQOO or vivo names, logos or device images anywhere in the app.
- Team: Adithya (lead: models, testing, haptics, assets) and Dharma Teja (app core).

## 3. Scope

Must have (Round 2):
1. Pair two phones by scanning a QR code.
2. Listen while the app is open, owner voice only.
3. Turn a spoken promise into who, what, when.
4. Show the same card on both phones with the "Deal?" haptic. Yes, Fix, No.
5. Both phones sign. Saved only when both signatures verify.
6. Reminder notification at the due time with its own haptic.
7. Mark Done, signed, card turns green on both.

Should have (do after must-haves work end to end):
8. Attach a photo of the item, labelled on device.
9. Meet-again reminder: when the other phone is nearby and a deal is open, both phones notify.
10. Hindi and Hinglish ("kal la dunga" makes a card, "dekhta hoon" does not).

Not now: Tamil, automatic language detection, teams of three, "need more time", cloud sync, iOS.

## 4. Tech stack

Use the latest stable versions. Check official docs before adding a dependency. Do not invent artifact names; if unsure, look it up.

| Layer | Choice |
|---|---|
| Language, UI | Kotlin, Jetpack Compose, Material 3, single activity, Navigation Compose |
| DI | Manual (one `AppContainer`), no Hilt, to keep build fast |
| Async | Kotlin coroutines and Flow |
| Phone to phone | Google Nearby Connections (`play-services-nearby`), `Strategy.P2P_POINT_TO_POINT` |
| QR | ZXing core to draw the QR; ML Kit barcode scanning, bundled model, with CameraX preview |
| Audio capture | `AudioRecord`, 16 kHz mono PCM 16-bit, `VOICE_RECOGNITION` source |
| Voice activity | Silero VAD through sherpa-onnx |
| Speech to text | sherpa-onnx offline ASR. English: a small English model from the sherpa-onnx pretrained list. Hindi: IndicConformer Hindi int8 sherpa-onnx pack (huggingface.co/NiranjanYadavIN/indicconformer-sherpa-onnx) |
| Fallback speech to text | `SpeechRecognizer.createOnDeviceSpeechRecognizer` (API 31+), behind a setting |
| Owner voice | sherpa-onnx speaker embedding extractor; cosine similarity against an enrolled average |
| Promise filter | Kotlin rules (section 7) |
| Field extraction | FunctionGemma 270M in LiteRT-LM format (huggingface.co/soniqo/FunctionGemma-270M-LiteRT-LM) through the LiteRT-LM Kotlin API, one tool `create_deal`. Fallback: rules only |
| Dates | Own small Kotlin parser (section 7) |
| Photo | CameraX ImageCapture plus ML Kit image labeling, bundled model |
| Haptics | `VibrationEffect.Composition`, checked with `Vibrator.areAllPrimitivesSupported`, waveform fallback |
| Keys and signing | Android Keystore EC P-256, `SHA256withECDSA`, StrongBox when available |
| Storage | Room. Database key wrapped by a Keystore key (SQLCipher if it is quick, else plain Room for Round 2 and note it) |
| Background | Foreground service with types `microphone` and `connectedDevice`; WorkManager and AlarmManager for reminders |
| Biometric | `androidx.biometric` to open the app (optional, last) |
| Build | Gradle Kotlin DSL, version catalog, GitHub Actions builds a release APK |

SDK levels: `minSdk 30` (needed for haptic compositions), `targetSdk` and `compileSdk` the latest stable.

Package name: `com.kairos.handshake`. App name: "Handshake".

Do NOT add the `INTERNET` permission. If a library refuses to work without it, stop and tell me why before adding it. Its absence is part of our offline proof.

## 5. Models and assets

Model files are large and must never be committed to git (GitHub's per-file limit is 100 MB).

- Put them in `models/` at the repo root (git-ignored).
- Write `scripts/fetch_models.sh` and `scripts/fetch_models.ps1` that download every model into `models/` with checksums printed.
- A Gradle task copies `models/` into `app/src/main/assets/models/` for release builds only.
- For debug builds, load models from `context.filesDir/models/` and add `scripts/push_models.sh` that pushes them with `adb push` (so debug installs stay fast).
- On first run, copy models from assets to `filesDir` once, with a progress screen.
- `ModelPaths.kt` is the only place that knows file names.

Expected sizes, roughly: VAD 2 MB, speaker 25 MB, English ASR under 150 MB, Hindi ASR about 130 MB, FunctionGemma about 283 MB.

## 6. Architecture

```
app/src/main/java/com/kairos/handshake/
  AppContainer.kt          singletons: db, keys, link, pipeline, haptics
  MainActivity.kt
  ui/                      screens: Onboarding, Enroll, Pair, Home, Listen, DealCard, Settings, Debug
  identity/                device id, Keystore key pair, public key export
  pair/                    QR encode and scan, contact storage
  link/                    NearbyLink: advertise, discover, connect, send, receive; Message codec
  audio/                   AudioCapture, Vad, SpeakerCheck, Asr (sherpa and android impls)
  extract/                 PromiseRules, DateParser, LlmExtractor, Extractor (rules first, then LLM)
  deal/                    Deal model, canonical bytes, Signer, Verifier, DealRepository
  listen/                  ListenService (foreground), ListenPipeline wiring audio to extract to link
  remind/                  ReminderScheduler, ReminderReceiver, MeetAgainWatcher
  camera/                  PhotoCapture, Labeler
  haptics/                 Haptics with DEAL, REMIND, DONE patterns
  data/                    Room entities, DAOs, AppDatabase
```

Rules:
- Every heavy model sits behind a Kotlin interface (`Asr`, `SpeakerCheck`, `Vad`, `LlmExtractor`) so we can swap or fake it.
- Models run on `Dispatchers.Default` with one dedicated thread per model; never on the main thread.
- Load the LLM lazily, only when a sentence passes the promise rules. Unload after 60 s idle.
- No audio buffer may outlive its processing. No file write of audio, ever.

## 7. Pipeline details

**Pairing**
1. First launch: make a Keystore EC key pair and a random 128-bit device id. Ask for a display name (demo name).
2. Pair screen shows a QR with JSON `{v:1, id, name, pub}` (public key base64, X.509 encoded).
3. The other phone scans it, stores the contact, then both connect over Nearby. Each side sends a random nonce; the other signs it; both verify against the scanned key. Only then is the contact marked trusted.
4. Pairing is two-way: both phones scan each other, or after one scan, the scanned phone receives the scanner's QR payload over the authenticated link.

**Enrollment**
- Owner reads 3 short sentences (about 4 s each). Store the averaged speaker embedding in Room (it is not audio). Show a threshold slider on the Debug screen, default from testing.

**Listening**
1. User taps Start. Start the foreground service from that tap (Android does not allow a microphone foreground service to start from the background). Show an ongoing notification with Pause and Stop.
2. `AudioCapture` gives 16 kHz frames. `Vad` cuts speech segments (min 0.5 s, max 8 s).
3. For each segment: speaker embedding, cosine to owner. Below threshold: drop. Also send `LEVEL {segStartMs, segEndMs, rms}` to the peer; if the peer reports a louder segment overlapping in time, drop ours (the peer owns it). Clock offset is estimated at connect with a simple ping exchange.
4. Kept segment goes to `Asr`. Text is kept in memory only, for at most 30 s.
5. Text goes to `Extractor`.

**Promise rules (first pass)**
- English accept: `I'll`, `I will`, `I am going to`, `I'm going to`, `let me`, `I can do`, `I'll get`, `I'll send`, `I'll bring`, `I'll finish`.
- Hinglish accept (endings after a verb stem): `dunga`, `dungi`, `doonga`, `karunga`, `karungi`, `la dunga`, `bhej dunga`, `de dunga`, `kar dunga`, `le aaunga`, `le aunga`, `kar deta hoon`.
- Reject (soft): `dekhta hoon`, `dekhte hain`, `try karunga`, `maybe`, `I'll try`, `I might`, `let's see`, `shayad`.
- Reject wins over accept. Keep the lists in `PromiseRules.kt` as data, with unit tests.

**Field extraction**
- Prompt FunctionGemma with one tool: `create_deal(owner: string, item: string, due_phrase: string)`. `owner` is "me" or the peer's name. Use the LiteRT-LM constrained decoding or function calling API so output is always valid.
- If the model errors or returns empty `item`, fall back: item = text after the promise verb, due_phrase = any matched time word.
- `DateParser` turns `due_phrase` into a date and time in the device time zone: today, tonight, tomorrow, kal (means tomorrow when the verb is future), parso, weekday names, "by Friday", "5 pm", "evening". Unknown means null, and the card shows Today, Tomorrow, Pick.

**Deal protocol over Nearby** (JSON messages, each with `type`, `v`, `ts`):
- `DRAFT {deal}`: proposer sends the draft. Both show the card and play DEAL haptic.
- `FIX {dealId, fields}`: either side edits; the other side sees the change.
- `TAP {dealId, choice: yes|no, sig?}`: on yes, `sig` is the signature over the deal's canonical bytes.
- When a phone has its own yes signature and a valid peer signature, it saves the deal as `SIGNED` and sends `ACK`.
- `DONE {dealId, sig}`: receiver marks done, signature over canonical bytes plus `"DONE"`. Both mark `DONE`, play DONE haptic.
- `PING {openDealIds}`: sent on reconnect, drives meet-again.

**Canonical bytes**: UTF-8 JSON with sorted keys of `{id, ownerId, receiverId, item, dueIso, createdAt, sourceText, photoSha256?}`. Signatures are base64 DER.

**Reminders**
- Schedule at due time (and 1 hour before if the due time has a clock time). Notification plus REMIND haptic.
- Meet-again: while the service runs, Nearby discovery stays on. When a trusted peer connects and there is an open deal between us, notify on both phones: "Priya is nearby. Motor driver due today."

**Haptics**
- DEAL: `PRIMITIVE_QUICK_RISE` then `PRIMITIVE_CLICK`.
- REMIND: `PRIMITIVE_TICK`, 100 ms gap, `PRIMITIVE_TICK`, then `PRIMITIVE_CLICK`.
- DONE: `PRIMITIVE_SLOW_RISE` then `PRIMITIVE_QUICK_FALL`.
- If any primitive is unsupported, use waveform versions of all three (do not mix).

**Photo**
- Camera button on a card. One photo, ML Kit labels (top 3 above 0.6 confidence) shown as chips. Store the photo in app-private storage. Its SHA-256 is part of canonical bytes, so attach before both tap Yes.

## 8. UI

- Dark UI. Ink `#121316`, paper `#F6F4EE`, saffron accent `#F2C230`, deep saffron `#8A5A00`. Fonts: Space Grotesk for headings, Inter for body (bundle the font files, no downloadable fonts).
- The deal card is the hero: saffron card, owner, item, due, the heard sentence in small text, "Signed by both" state with two check marks.
- Home: list of open deals, grouped by person; a big Start or Stop button; airplane-mode-friendly status line ("Offline. Linked to Priya.").
- Listen screen: live meter labelled "You", peer voice shown greyed out as "Other voice, dropped".
- Debug screen (hidden behind 5 taps on the version): live VAD, speaker score, last ASR text, rule decision, extraction JSON, latency per stage. We use this for testing and filming.
- No emojis in UI strings. No em dashes in UI strings.

## 9. Security and privacy checklist

- Mic only starts from a user tap or the notification action. Ongoing notification while listening.
- Drop non-owner audio immediately. No audio or transcript on disk. Grep the code for `FileOutputStream` in audio code before release.
- The LLM can only produce `create_deal` arguments. It can never trigger any other action.
- Keys never leave the Keystore. Private keys are non-exportable.
- "Delete all" in Settings wipes the database, enrollment, photos, contacts and keys.

## 10. Milestones

Work one milestone at a time. At the end of each, build a debug APK, tell me exactly what to test on two phones, and wait for my "ok" before starting the next.

- **M0 Skeleton:** project, version catalog, Compose shell with all screens as placeholders, Room, AppContainer, manifest permissions, GitHub Actions build, README with credits section, `.gitignore` with `models/`. Model fetch and push scripts.
- **M1 Identity, pair, link:** keys, QR show and scan, Nearby connect with signed challenge, send a text message both ways on the Debug screen.
- **M2 Audio:** AudioCapture, VAD, enrollment, speaker check, English ASR, all visible live on the Debug screen. Quiet-room test: two people, each phone should keep only its owner.
- **M3 Extract:** PromiseRules with unit tests, DateParser with unit tests, FunctionGemma `create_deal`, fallback path. Debug screen shows the decision for each sentence.
- **M4 Deal:** DRAFT, FIX, TAP, signing, verifying, Room, DealCard UI, DEAL haptic. End to end: spoken promise to signed card on both phones.
- **M5 Remind and done:** reminders, DONE flow, meet-again, REMIND and DONE haptics.
- **M6 Should-haves:** photo attach, Hindi model, settings for language.
- **M7 Release:** release APK with models bundled, GitHub release, README with test numbers, screenshots, credits.

## 11. Testing

- Unit tests: PromiseRules, DateParser, canonical bytes, sign and verify, message codec.
- `docs/TEST_RESULTS.md`: 50 promises and 50 ordinary sentences, quiet room and canteen. Record correct cards, missed promises, false cards, wrong speaker, average seconds from end of sentence to card. Report real numbers only.
- Before each milestone hand-off: `./gradlew lint test assembleDebug` must pass.

## 12. Working rules for the agent

- Small, compiling steps. Run the build after every meaningful change.
- Do not add libraries outside section 4 without asking.
- Never commit model files, keystores, or `local.properties`.
- Keep every user-facing string in `strings.xml`.
- When something in this file turns out to be wrong (an API changed, a model does not load), say so, propose the smallest fix, and update this file.
- Commit after each working step with a clear message. Never rewrite history.