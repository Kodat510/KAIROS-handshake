# KAIROS Handshake: build brief for the coding agent

Read this whole file before writing any code. It is the source of truth for this repo. If a request conflicts with it, ask first.

## 1. What we are building

An Android app where the phones of people sitting at one table (up to 5) catch a spoken promise between two of them and turn it into a deal that both people confirm.

Example: Arun says to Priya "I'll bring the motor driver tomorrow." Arun's and Priya's phones buzz and show the same card: **Arun will bring the motor driver, tomorrow.** Both people tap Yes. Each phone signs the deal. Later both phones remind them, and the receiver taps Done.

Tagline: "Remembers the deal, not the conversation."

Hard product rules:
- Works fully offline in airplane mode, with only Bluetooth and Wi-Fi radios on. No server, no account, no login, no cloud API at runtime.
- Never save audio. Never save a transcript. Only the final deal card is stored, plus the one sentence it came from.
- A deal is between exactly two people and exists only when both of their phones have signed it.
- Deal content only ever travels between the two phones in the deal. Other phones at the table never receive it.
- Each phone only processes its own owner's voice. Other voices are dropped in memory.

## 2. Competition context (iQOO Builders Cup, Round 2)

- Deadline: **Dec 20, 2026, 23:59 IST.** We aim to submit by 21:00 IST.
- We must submit five links: an installable APK, a demo video, a 60 to 120 s team video, this repo, a pitch deck.
- Round 2 scoring: technical merit and feasibility 35, innovation 20, business viability 20, phone readiness 15, team video 10. A narrow app that works beats a wide app that half works.
- Rules: all code written in the hackathon window (this repo starts Dec 18, 2026). Credit every open source library and model in README.md. No personal accounts or personal data in the app. Use demo names only (Arun, Priya). No iQOO or vivo names, logos or device images anywhere in the app.
- Team: Adithya Kunchinadka (team lead, UI/UX, pitch, business), Dharma Teja Koppada (Android app), Vishal Dinesh (on-device AI and testing).
- Minimum is Android 11 (API 30). Android 10 phones cannot install the app (parse error is expected). Test on Android 11 and newer.

## 3. Scope

Must have (Round 2):
1. Form a table of up to 5 phones: one phone starts a table and shows a QR code, the others scan it once.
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
11. "Add to calendar" on each card with `Intent.ACTION_INSERT` (no permission, no account).
12. Tamil and Kannada: IndicConformer packs imported from phone storage (no internet), chosen per owner in a language setting. Promise and time word rules for Tamil, Tanglish, Kannada and Kanglish, native script and Roman letters, kept as data in one Kotlin file marked "to be checked by a native speaker", with unit tests. Tamil and Kannada cards use the rules and the date parser, not FunctionGemma.

Stretch (only if all of the above work): thumbs up to accept a card with the MediaPipe gesture recognizer; camera on only while a card is showing, frames never saved.

Not now: automatic language detection, deals with more than two parties, "need more time", cloud sync, iOS.

## 4. Tech stack

Use the latest stable versions. Check official docs before adding a dependency. Do not invent artifact names; if unsure, look it up.

| Layer | Choice |
|---|---|
| Language, UI | Kotlin, Jetpack Compose, Material 3, single activity, Navigation Compose |
| DI | Manual (one `AppContainer`), no Hilt, to keep build fast |
| Async | Kotlin coroutines and Flow |
| Phone to phone | Google Nearby Connections (`play-services-nearby`), `Strategy.P2P_CLUSTER` (a table of up to 5 phones, full mesh). Every call uses `ConnectionType.NON_DISRUPTIVE` (Nearby never drops or changes the phone's Wi-Fi network; `setDisruptiveUpgrade` is deprecated). Debug setting "Radio": Auto (default) or Bluetooth only, which adds `setLowPower(true)` to advertising, discovery and connection (BLE only, no Wi-Fi upgrade). The public API has no other switch to turn off upgrades |
| Messages and QR payload | kotlinx-serialization JSON (`org.jetbrains.kotlin.plugin.serialization` + `kotlinx-serialization-json`). Canonical bytes for signing are NOT serializer output: they are built explicitly (section 7) |
| QR | ZXing core to draw and to decode the QR, with CameraX preview and ImageAnalysis frames. Not ML Kit barcode: it pulls `transport-backend-cct` (Google usage telemetry), which merges the INTERNET permission |
| Audio capture | `AudioRecord`, 16 kHz mono PCM 16-bit, `VOICE_RECOGNITION` source |
| Voice activity | Silero VAD through sherpa-onnx |
| Speech to text | sherpa-onnx offline ASR, AAR v2.0.4 from the GitHub release (no Maven artifact exists), `abiFilters` arm64-v8a only. English: `sherpa-onnx-nemo-parakeet_tdt_ctc_110m-en-36000-int8` (NeMo CTC), compared in M2 against `sherpa-onnx-moonshine-base-en-quantized-2026-02-27`. Hindi: IndicConformer `hi/model.int8.onnx` + shared root `tokens.txt` (huggingface.co/NiranjanYadavIN/indicconformer-sherpa-onnx; repo tagged Apache-2.0, underlying AI4Bharat model MIT, credit both) |
| Fallback speech to text | `SpeechRecognizer.createOnDeviceSpeechRecognizer` (API 31+), behind a setting |
| Owner voice | sherpa-onnx speaker embedding extractor with `wespeaker_en_voxceleb_resnet34_LM.onnx` (26.5 MB; the 3D-Speaker default in sherpa's examples is trained on Chinese); cosine similarity against an enrolled average |
| Promise filter | Kotlin rules (section 7) |
| Field extraction | FunctionGemma 270M in LiteRT-LM format (`model.litertlm`, 297 MB, huggingface.co/soniqo/FunctionGemma-270M-LiteRT-LM: a third-party conversion of google/functiongemma-270m-it, Gemma licence; Google publishes no official LiteRT-LM build) through `com.google.ai.edge.litertlm:litertlm-android`, one tool `create_deal`. Fallback: rules only. Its AARs declare minSdk 24 and its native libraries target API 24 to 26, so it runs on Android 11; if the runtime fails to load on a phone, that phone uses the rules only and the Debug screen says why |
| Dates | Own small Kotlin parser (section 7) |
| Photo | CameraX ImageCapture plus ML Kit image labeling 17.0.9, bundled model. Its telemetry transport (`transport-backend-cct`) declares INTERNET; the manifest removes it with `tools:node="remove"`. Labeling works without it, and the telemetry upload fails with a SecurityException that the transport catches (checked on the emulator with network on, Dec 20). Excluding the transport instead would break ML Kit, which calls its classes directly |
| Haptics | `VibrationEffect.Composition` on API 30+, checked with `Vibrator.areAllPrimitivesSupported`; waveform patterns with the same rhythm when a primitive is missing |
| Keys and signing | Android Keystore EC P-256, `SHA256withECDSA`, StrongBox when available |
| Storage | Room. Database key wrapped by a Keystore key (SQLCipher if it is quick, else plain Room for Round 2 and note it) |
| Background | Foreground service started with `ServiceCompat.startForeground`, with `microphone`, plus `connectedDevice` when Bluetooth permission allows it; AlarmManager `setAndAllowWhileIdle` for reminders (no exact-alarm permission), re-armed on boot |
| Biometric | `androidx.biometric` to open the app (optional, last) |
| Calendar | `Intent.ACTION_INSERT` on `CalendarContract.Events`: the phone's calendar app saves it, no permission, no account |
| Gesture (stretch) | MediaPipe gesture recognizer, approved for the stretch item only; check it adds no INTERNET before use |
| Build | Gradle Kotlin DSL, version catalog. AGP 9 built-in Kotlin (do not apply `org.jetbrains.kotlin.android`), Kotlin 2.5 (LiteRT-LM needs 2.3+), KSP for Room, JDK 21. GitHub Actions builds a debug APK on every push (release APK in M7) |

SDK levels: `minSdk 30` (Android 11; every dependency AAR declares minSdk 24 or lower and every native library targets API 27 or lower, checked Dec 19), `targetSdk 37`, `compileSdk 37.2` (Compose 1.13 needs 37.1+; set with `compileSdk { version = release(37) { minorApiLevel = 2 } }`). Exact versions and sources for every dependency: `docs/DEPENDENCIES.md`.

Package name: `com.kairos.handshake`. App name: "Handshake".

Do NOT add the `INTERNET` permission. If a library refuses to work without it, stop and tell me why before adding it. Its absence is part of our offline proof. CI runs `scripts/check_no_internet.sh`, which reads the built APK's permissions with `aapt2`.

Manifest notes (from the Nearby Connections get-started page, for targetSdk 37):
- `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN` (`neverForLocation`) on API 31+; `NEARBY_WIFI_DEVICES` (`neverForLocation`) on API 33+.
- `ACCESS_LOCAL_NETWORK` (API 37+, needed when targeting 37 for Wi-Fi LAN).
- `ACCESS_WIFI_STATE` and `CHANGE_WIFI_STATE` on every API level, with no `maxSdkVersion`: current Play services Nearby fails with `MISSING_PERMISSION_ACCESS_WIFI_STATE` (8032) on Android 13+ without them (seen on a real phone). Both are normal install-time permissions.
- On Android 11 and 12 Nearby needs `ACCESS_COARSE_LOCATION` and `ACCESS_FINE_LOCATION` (`maxSdkVersion="32"`), granted at runtime, with Location switched on, and `BLUETOOTH`, `BLUETOOTH_ADMIN` (`maxSdkVersion="30"`). Location is never used for anything else.
- All the above are runtime permissions where dangerous; Nearby refuses to advertise or discover until they are granted.
- LiteRT-LM GPU backend (if used): `<uses-native-library android:name="libOpenCL.so" android:required="false"/>` and `libvndksupport.so`, inside `<application>`.

## 5. Models and assets

Model files are large and must never be committed to git (GitHub's per-file limit is 100 MB).

- Put them in `models/` at the repo root (git-ignored).
- Write `scripts/fetch_models.sh` and `scripts/fetch_models.ps1` that download every model into `models/` with checksums printed.
- Two flavors. `lite` (under 100 MB) bundles only the core pack (VAD and speaker). `full` also bundles English, Hindi and FunctionGemma; Tamil and Kannada stay packs. A Gradle task copies those folders into assets for release builds only.
- Model packs: `core`, `en`, `hi`, `ta`, `kn`, `llm`. Each is a zip with `manifest.json` (path, size, SHA-256 per file), made by `scripts/make_packs.sh` into `dist/packs/`. `ModelPaths.kt` holds every file's SHA-256 and the app verifies each file before using it (`PackStore`).
- Three ways to get packs, all without INTERNET: from a nearby phone over a Nearby FILE payload (its own `P2P_POINT_TO_POINT` connection on service id `com.kairos.handshake.packs`, Wi-Fi upgrade allowed only there, never while a table runs); import of a pack zip with the system file picker (SAF), with a QR code to the GitHub Release on the Packs screen; `scripts/push_models.sh --packs ...` with adb.
- The Packs screen shows on first run and from Settings: which packs are present and what each turns on. Without a pack the app keeps working and says what is off.
- For debug builds, load models from `context.filesDir/models/` and add `scripts/push_models.sh` that pushes them with `adb push` (so debug installs stay fast).
- `scripts/fetch_libs.sh` (and `.ps1`) downloads the sherpa-onnx AAR into `app/libs/` (git-ignored, checksum verified). Run it before any Gradle build; CI runs it too.
- On first run, copy bundled models from assets to `filesDir` once (verified), with a progress screen.
- `ModelPaths.kt` is the only place that knows file names.

Actual sizes: VAD 0.6 MB, speaker 26.5 MB, English ASR 126 MB, Hindi, Tamil and Kannada ASR 189 MB each, FunctionGemma 284 MB. Pack zips: core 27.2 MB, en 131.7 MB, hi/ta/kn 197.7 MB, llm 297.2 MB. Lite release APK 70 MB. The fetch scripts pin the Hugging Face revisions and verify SHA-256 for every file that has one published.

## 6. Architecture

```
app/src/main/java/com/kairos/handshake/
  AppContainer.kt          singletons: db, keys, link, pipeline, haptics
  MainActivity.kt
  ui/                      screens: Onboarding, Enroll, Table (start or join), Home, Listen, DealCard, Settings, Debug
  identity/                device id, display name, Keystore key pair, public key export, Crypto (verify, HMAC)
  pair/                    TableInvite (QR payload), QR encode and decode (ZXing) with CameraX, LinkReadiness (Ready to link checks)
  link/                    Messages + MessageCodec, Router (broadcast vs point to point), Transport, NearbyLink, LinkSettings (radio mode), LinkLog, TableSession (join, roster, member auth), RadioTest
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
- All sending goes through `Router`. `Router.broadcast` accepts only broadcast message types (`ROSTER`, `SPEAKING`); `Router.sendTo` accepts only point-to-point types and sends to exactly one endpoint. There is no relay and no fallback from one path to the other.
- Every point-to-point message after the handshake travels sealed (`SEALED`, AES-256-GCM) under a pair key HMAC(sessionSecret, "HS-PAIR|sessionId|lowId|highId") with AAD "HS-SEAL|sessionId|from|to" (`link/Seal.kt`), so a relay or a spoofed endpoint name cannot read or change deal content.
- Pack transfer is the one exception to the Router rule: it is not table traffic, runs on its own Nearby connection only while no table runs, and carries only model files whose SHA-256 the receiver already knows.

## 7. Pipeline details

**Identity**
1. First launch: make a Keystore EC P-256 key pair (StrongBox when available, non-exportable) and a random 128-bit device id. Ask for a display name (demo name).

**Table session (up to 5 phones)**
1. One phone taps "Start table". It becomes the host and shows a QR with JSON `{v, sessionId, sessionSecret, hostName, hostPub}` (random 64-bit session id, random 128-bit secret, both base64url; host public key base64 X.509).
2. Every phone in a table advertises and discovers on Nearby with `Strategy.P2P_CLUSTER`. Endpoint names are `<sessionId>.H` for the host and `<sessionId>.<first 12 hex of device id>` for members, so phones from other tables are ignored.
3. A joiner scans the QR and connects to the host endpoint. Host sends `CHALLENGE {nonce}`. Joiner replies `HELLO {id, name, pub, nonce, mac, sig}` where `mac` = HMAC-SHA256(sessionSecret, "HS-HELLO|sessionId|hostNonce|id|pub") proves it knows the secret and `sig` = its signature over "HS-HELLO|sessionId|hostNonce|id" proves it holds the key. Host verifies both, then replies `WELCOME {hostId, sig}` with its signature over "HS-WELCOME|sessionId|joinerNonce|hostId", which the joiner checks against `hostPub` from the QR.
4. The host then broadcasts `ROSTER {sessionId, members: [{id, name, pub}]}` to everyone. Members accept a roster only from the authenticated host. No pairwise QR scanning is needed.
5. Members connect to each other directly (full mesh): for each pair of non-host members, the one with the smaller id requests the connection. Both sides send `AUTH {id, nonce}` and answer with `AUTH_PROOF {sig}` over "HS-AUTH|sessionId|peerNonce|ownId"; each side verifies against the roster key. Only authenticated links carry messages; unauthenticated connections are dropped after 15 s.
6. Every roster member is saved as a trusted contact, for meet-again later.
7. Before Start table and Join table, the Table screen shows "Ready to link" with a Fix button per item and blocks both buttons until the required items pass: Bluetooth on; Wi-Fi switched on (not connected to any network; required in Auto only); on Android 11 and 12 fine location granted and Location on; on 12+ Bluetooth scan, advertise and connect; on 13+ Nearby Wi-Fi devices; on 17 Local network (Auto only); Google Play services present and new enough.
8. The link log records every Nearby call result and callback with its status code name and a timestamp, and survives Leave. The Table and Debug screens have "Copy log", with the build, Android version, phone model and radio mode at the top.
9. Debug "Radio test": plain Nearby advertise, discover and connect between two phones (`RT.<short id>`), with test pings and round trip time, no table session. It separates radio problems from session bugs.

**Who gets what (link rules)**
- Broadcast to all phones in the table: only `ROSTER` and `SPEAKING {startMs, endMs, rms, ownerMatched}`. Never text, never audio, never deal content.
- Point to point, only between the two people in the deal, to that single endpointId: `DRAFT`, `FIX`, `TAP`, `ACK`, `DONE`, `PING`. Handshake messages (`CHALLENGE`, `HELLO`, `WELCOME`, `AUTH`, `AUTH_PROOF`) are point to point too.
- A unit test proves `DRAFT`, `TAP` and `DONE` reach exactly one endpoint and never the broadcast path.

**Enrollment**
- Owner reads 3 short sentences (about 4 s each). Store the averaged speaker embedding in Room (it is not audio). Show a threshold slider on the Debug screen, default from testing.

**Listening**
1. User taps Start. Start the foreground service from that tap (Android does not allow a microphone foreground service to start from the background). Show an ongoing notification with Pause and Stop.
2. `AudioCapture` gives 16 kHz frames. `Vad` cuts speech segments (min 0.5 s, max 8 s).
3. For each segment: speaker embedding, cosine to owner. Broadcast `SPEAKING {startMs, endMs, rms, ownerMatched}` to the table. A phone keeps a segment only if its owner's voice matches AND no other phone reported an overlapping `SPEAKING` event with `ownerMatched=true` and higher rms (that phone's owner said it). Everything else is dropped in memory. Peer times are moved to the local clock with the offset between each SPEAKING message's send time `ts` and its arrival time (Nearby latency is tens of ms, small next to 0.5 to 8 s segments), so no separate ping exchange is needed. A phone waits 500 ms after its own segment for peers' reports before deciding.
4. Kept segment goes to `Asr`. Text is kept in memory only, for at most 30 s.
5. Text goes to `Extractor`.

**Who is the receiver**
- The speaker of the promise is the owner (A). The receiver (B) is resolved in this order:
  1. a roster name said in the sentence;
  2. the roster member whose `SPEAKING` event ended most recently before A's sentence, within 20 s;
  3. if still unclear, A's card shows "To whom?" with roster chips, and nothing is sent until A picks.

**Promise rules (first pass)**
- English accept: `I'll`, `I will`, `I am going to`, `I'm going to`, `let me`, `I can do`, `I'll get`, `I'll send`, `I'll bring`, `I'll finish`.
- Hinglish accept (endings after a verb stem): `dunga`, `dungi`, `doonga`, `karunga`, `karungi`, `la dunga`, `bhej dunga`, `de dunga`, `kar dunga`, `le aaunga`, `le aunga`, `kar deta hoon`.
- Reject (soft): `dekhta hoon`, `dekhte hain`, `try karunga`, `maybe`, `I'll try`, `I might`, `let's see`, `shayad`, plus `let me see`, `let me think`, `I'll think`, `I will try` (they start like an accept phrase).
- Reject wins over accept; the longest accept phrase wins. Hinglish endings also match glued to the stem ("bhejdunga"). Keep the lists in `PromiseRules.kt` as data, with unit tests.

**Field extraction**
- Prompt FunctionGemma with one tool: `create_deal(owner: string, item: string, due_phrase: string)`. `owner` is "me" or a roster name. LiteRT-LM has no user-facing constrained decoding switch in Kotlin; use its tool calling (`ToolSet` with `@Tool`/`@ToolParam`, `automaticToolCalling = false`), read `message.toolCalls`, validate the arguments ourselves, and use greedy sampling. Anything that is not a valid `create_deal` call goes to the fallback.
- If the model errors or returns empty `item`, fall back: item = text after the promise verb, due_phrase = any matched time word.
- `DateParser` turns `due_phrase` into a date and time in the device time zone: today, tonight, tomorrow, kal (means tomorrow when the verb is future), parso, weekday names, "by Friday", "5 pm", "evening". Unknown means null, and the card shows Today, Tomorrow, Pick.

**Deal protocol over Nearby** (kotlinx-serialization JSON messages, each with `type`, `v`, `ts`; all sent point to point between A and B only):
- `DRAFT {deal}`: A sends the draft to B. Both show the card and play DEAL haptic.
- `FIX {dealId, fields}`: either side edits; the other side sees the change.
- `TAP {dealId, choice: yes|no, sig?}`: on yes, `sig` is the signature over the deal's canonical bytes.
- When a phone has its own yes signature and a valid peer signature, it saves the deal as `SIGNED` and sends `ACK`.
- `DONE {dealId, sig}`: receiver marks done, signature over canonical bytes plus `"DONE"`. Both mark `DONE`, play DONE haptic.
- `PING {openDealIds}`: sent on reconnect, drives meet-again.

**Canonical bytes**: UTF-8 JSON with sorted keys of `{id, ownerId, receiverId, item, dueIso, createdAt, sourceText, photoSha256?}`, built explicitly by our own code (fixed key order, no whitespace, absent optional keys omitted, strings escaped by one tested function). Never use serializer output for signing. Signatures are base64 DER.

**Reminders**
- Schedule at due time (and 1 hour before if the due time has a clock time). Notification plus REMIND haptic.
- Meet-again: while the service runs, Nearby discovery stays on. When a trusted contact's phone is found and there is an open deal between us, notify on both phones: "Priya is nearby. Motor driver due today."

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
- The session secret is only in the QR and in memory. Joiners must prove it (HMAC) and prove their key (signature) before they get the roster.
- Phones outside a deal never receive its content: deal messages are point to point only, enforced by `Router` types and a unit test.
- "Delete all" in Settings wipes the database, enrollment, photos, contacts and keys.

## 10. Milestones

Work one milestone at a time. At the end of each, build a debug APK, tell me exactly what to test on the phones (3 for anything that touches the link), and wait for my "ok" before starting the next.

- **M0 Skeleton:** project, version catalog, Compose shell with all screens as placeholders, Room, AppContainer, manifest permissions, GitHub Actions build, README with credits section, `.gitignore` with `models/`. Model fetch and push scripts.
- **M1 Identity, table, link:** keys, Start table and Join table with QR, HMAC join and signed member auth, roster, broadcast vs point-to-point router with unit test. Debug screen shows the roster, sends a test message to one chosen member and a SPEAKING ping to all.
- **M2 Audio:** AudioCapture, VAD, enrollment, speaker check, English ASR, all visible live on the Debug screen. Quiet-room test: three people, each phone should keep only its owner (SPEAKING overlap rule).
- **M3 Extract:** PromiseRules with unit tests, DateParser with unit tests, FunctionGemma `create_deal`, fallback path. Debug screen shows the decision for each sentence.
- **M3.5 Android 11 and link:** minSdk 30 (was 29 for a while), `ServiceCompat` foreground start, Nearby `NON_DISRUPTIVE` with a Bluetooth only mode, Ready to link checks, link log with status codes and Copy log, Radio test, build info on Debug. Gate for M4: on 3 phones in airplane mode the table forms and an A to B test message never reaches C.
- **M4 Deal:** DRAFT, FIX, TAP, signing, verifying, Room, DealCard UI, DEAL haptic. End to end: spoken promise to signed card on the two phones in the deal, nothing on the third. Receiver resolution and "To whom?".
- **M5 Remind and done:** reminders, DONE flow, meet-again (only the two people in the deal), REMIND and DONE haptics, then "Add to calendar" on each card.
- **M6 Languages and should-haves:** Hindi, Tamil and Kannada packs with a per-owner language setting and import from phone storage, Tamil/Tanglish/Kannada/Kanglish rules, photo attach. Stretch: thumbs up to accept.
- **M7 Release:** release APK with models bundled, GitHub release, README with test numbers, screenshots, credits.

## 11. Testing

- Unit tests: PromiseRules, DateParser, canonical bytes, sign and verify, HMAC join, message codec, Router (deal messages reach one endpoint only), receiver resolution, SPEAKING overlap rule.
- `docs/TEST_RESULTS.md`: 50 promises and 50 ordinary sentences, quiet room and canteen. Record correct cards, missed promises, false cards, wrong speaker, average seconds from end of sentence to card. Report real numbers only.
- Before each milestone hand-off: `./gradlew lint test assembleDebug` must pass.
- Phone tests run on Android 11+ phones in airplane mode with Bluetooth on, Wi-Fi switched on but not connected, and Location on (11 and 12), in both radio modes. Confirm the build on each phone first: Debug shows versionName, versionCode and build time.

## 12. Working rules for the agent

- Small, compiling steps. Run the build after every meaningful change.
- Do not add libraries outside section 4 without asking.
- Never commit model files, keystores, or `local.properties`.
- Keep every user-facing string in `strings.xml`.
- When something in this file turns out to be wrong (an API changed, a model does not load), say so, propose the smallest fix, and update this file.

## 13. Repo and git rules

- Remote: https://github.com/Kodat510/KAIROS-handshake.git. Push to `main` after each working step that builds. Never force-push or rewrite pushed history.
- Commits are authored by the repo owner only. No Co-Authored-By trailers, no "Generated with" lines, no AI attribution anywhere: commits, PR text, README or code comments. Check `git log --format='%an %ae%n%b'` before pushing.
- Conventional commit messages (`feat:`, `fix:`, `chore:`, `docs:`, `test:`), short and specific.
- Markdown files allowed: README.md, CLAUDE.md, docs/DEPENDENCIES.md, and docs/TEST_RESULTS.md (M7). No other .md files: no notes, plans, summaries or changelogs. Progress goes in commit messages.
- No duplicate, backup, temp or unused files (no `*_old`, `*_v2`, copies, `.bak`, scratch). Delete dead code instead of commenting it out.
- README reads like a real product repo: what it is, demo (GIF placeholder), features, how it works (one Mermaid diagram), tech stack, build and install, model download, privacy, open source credits with licences, team (Adithya Kunchinadka, Dharma Teja Koppada, Vishal Dinesh). Update it every milestone.
- LICENSE: Apache-2.0.
- `.gitignore` covers `models/`, keystores, `local.properties`, build outputs and `.claude/settings.local.json`.
- Commit after each working step with a clear message. Never rewrite history.

## 14. Platform rules (checked Dec 20, 2026)

- 16 KB pages: every `.so` must have ELF LOAD alignment 16 KB and the APK must pass `zipalign -c -P 16 -v 4`. https://developer.android.com/guide/practices/page-sizes
- Edge-to-edge is enforced at targetSdk 35 and the opt-out is gone at 36: draw behind system bars and pad with insets. https://developer.android.com/develop/ui/views/layout/edge-to-edge
- Predictive back is on at targetSdk 36: no `onBackPressed` overrides. https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture
- Android 17 (targetSdk 37): Wi-Fi LAN needs `ACCESS_LOCAL_NETWORK`; native libraries loaded with `System.load` must be read-only; orientation and resize limits are ignored on large screens. https://developer.android.com/about/versions/17/behavior-changes-17
- Foreground services (Android 14+): a `microphone` service needs RECORD_AUDIO granted before `startForeground` and can start only from a visible app or a user action; `connectedDevice` needs a Bluetooth runtime permission or CHANGE_WIFI_STATE. Android 15 blocks microphone services from BOOT_COMPLETED. https://developer.android.com/develop/background-work/services/fgs/service-types
- Notifications need POST_NOTIFICATIONS at runtime on Android 13+. https://developer.android.com/develop/ui/views/notifications/notification-permission
- Alarms without SCHEDULE_EXACT_ALARM: `set`, `setAndAllowWhileIdle` (may be late, more so on 12+), `setWindow`. Alarms are cleared on reboot: re-arm on BOOT_COMPLETED. https://developer.android.com/develop/background-work/services/alarms/schedule
- Calendar insert with `Intent.ACTION_INSERT` on `CalendarContract.Events.CONTENT_URI` needs no permission; declare a `<queries>` intent (action INSERT, mimeType `vnd.android.cursor.dir/event`) for package visibility and catch ActivityNotFoundException. https://developer.android.com/identity/providers/calendar-provider#intents
- Package visibility (Android 11+): any intent target we query must be in `<queries>`. https://developer.android.com/training/package-visibility
- Storage Access Framework (`OpenDocument`) needs no storage permission. https://developer.android.com/training/data-storage/shared/documents-files
- Nearby FILE payloads on Android 11 and 12 need READ_EXTERNAL_STORAGE (maxSdk 32) to read the received file. https://developers.google.com/nearby/connections/android/exchange-data
- Nearby endpoint names and service ids are not authenticated, and an app can relay a connection (NDSS 2025 "Nearby Threats"): authenticate members with our own keys and seal content end to end. https://developers.google.com/nearby/connections/overview
- Haptics: a composition with an unsupported primitive plays nothing; check `areAllPrimitivesSupported` first. https://developer.android.com/develop/ui/views/haptics/custom-haptic-effects
- Keystore: StrongBox is optional; on StrongBoxUnavailableException generate without it. https://developer.android.com/privacy-and-security/keystore
- Reduce APK size: split heavy models out of the APK (our packs) and keep only needed ABIs. https://developer.android.com/topic/performance/reduce-apk-size

## 15. Known issues and decisions

- minSdk is 30 (Android 11). Android 10 phones get a parse error; expected.
- The app is dark only: system bar icons are forced light (`SystemBarStyle.dark`). A light theme is not planned for Round 2.
- Direct messages are sealed end to end (AES-GCM, pair key from the session secret). Fixes the relay and spoofing findings of the NDSS "Nearby Threats" paper. Range extension by a relay is not prevented (known limitation).
- Pack transfer uses its own Nearby connection with Wi-Fi upgrade allowed, only while no table runs, so the table's NON_DISRUPTIVE rule still holds.
- Reminders use inexact `setAndAllowWhileIdle`: they can be minutes late in Doze. Date-only deals remind at 9:00; deals with a clock time also remind one hour before.
- Meet-again works through the table: when the two phones link again (same table), each sends a sealed PING with its open deal ids and both notify. Discovery outside a table is not done in Round 2.
- Hindi, Tamil and Kannada ASR write their own scripts: `Text.normalize` keeps letters of every script. The rules for these languages are in `extract/IndicRules.kt`, marked to be checked by a native speaker.
- FunctionGemma runs only for English. Hindi, Tamil and Kannada cards come from the rules and the date parser.
- English ASR sometimes writes "to morrow": normalised to "tomorrow".
- The rules fallback drops the action verb; `Extractor.withVerb` puts the verb said before the item back ("bring the motor driver").
- Self-test clips are synthetic (espeak-ng). Indic espeak voices are poor, so Indic self-test numbers say little about real speech.
- The CI workflow (`.github/workflows/build.yml`) is not pushed: the gh token lacks the `workflow` scope. Push it after `gh auth refresh -s workflow`.
- Photo attach uses ML Kit image labeling with the bundled model. ML Kit's telemetry transport declares INTERNET; the manifest strips it (`tools:node="remove"`), so the OS blocks the upload and the transport logs and carries on. Its queue database and files are wiped by Delete all. The photo stays on the phone that took it; the other phone gets only its SHA-256 (signed by both) and the labels (shown, not signed). Attaching or removing a photo clears any Yes given so far, like a Fix.
- Delete all wipes deals, contacts, enrollment, photos, reminders, settings and the Keystore key pair, then closes the app so no in-memory state survives. Model packs stay: they hold no personal data and are large to get again.
- The release APK is arm64 only. On an x86_64 emulator it runs under ARM translation, and onnxruntime crashes there while loading a model (enrollment, SIGSEGV in `model-speaker`; v0.2.0 does the same). The x86_64 debug build loads the same models natively. Real arm64 phones run the release natively.
- Packs are optional: the Packs screen says so at the top with Continue, the voice step has Skip for now, and the Table screen has Not now. Home has "Type a promise": a typed sentence goes through the same rules and extractor as speech and makes the same card, so deals work with no speech pack and no enrollment. Listening still needs a speech pack and the owner's voice.
- Thumbs-up gesture (stretch) is not done.

