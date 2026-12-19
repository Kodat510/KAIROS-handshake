# Test results

Real numbers only. Each result says where it ran: **unit** (JVM), **emulator** (Android 11 x86_64 emulator, API 30, Google APIs image), or **device** (a real phone). Build: 0.2.0 (versionCode 4).

## Unit tests (unit, Dec 20, 2026)

`./gradlew testLiteDebugUnitTest`: 102 tests, 0 failures.

| Area | What is checked |
|---|---|
| Promise rules | English accept and reject lists, longest phrase wins, reject wins; Hinglish endings glued to the stem |
| Indic rules | Hindi (Devanagari), Tamil, Tanglish, Kannada, Kanglish: accept, reject, item and due date; lists apply only to the chosen language |
| Date parser | today, tonight, tomorrow, kal, parso, weekdays, "by Friday", clock times, parts of the day, "to morrow" |
| Extractor | LLM call used only when valid and grounded in the sentence; fallback item and due phrase; action verb kept |
| Canonical bytes | sorted keys, no whitespace, absent optional keys omitted, escaping, Done bytes |
| Signing and sealing | ECDSA sign and verify; AES-GCM seal opens only for the addressee with the pair key and the right session |
| Table session | HMAC join, signed welcome, member auth, roster; a test message from A to B is delivered sealed to B only, never to C |
| Router | broadcast accepts only ROSTER and SPEAKING; deal messages reach exactly one endpoint |
| Deal protocol | three simulated phones: both Yes saves the same signed deal on both; one Yes saves nothing; Fix clears earlier Yes; forged signature ignored; No declines on both; "To whom?" sends nothing until picked; a draft not addressed to a phone is dropped; Done signed by the receiver and verified by the owner; Done made while apart arrives on reconnect; meet-again only for deals open on both phones; the third phone receives nothing in any of these |
| Receiver | name said wins; last owner-matched speaker within 20 s; older or later speech ignored; two names ask "To whom?" |
| Speaking overlap | a louder owner-matched peer takes the segment; clock offset from message time |
| Packs | file verified by SHA-256 before it is kept; damaged file rejected; zip import with manifest; transfer between two simulated phones over a fake link, verified on arrival |
| Reminders | an hour before and at a clock time; 9:00 for a date-only deal; past times skipped |

## Self-test with synthetic clips (emulator, Dec 20, 2026)

Debug, Self-test: 39 clips made offline with espeak-ng (`scripts/make_selftest.sh`), run through the app's Silero VAD, sherpa-onnx speech model and extractor on the emulator. FunctionGemma not installed, so cards come from the rules. No speaker check (the clips are not the owner's voice). A clip passes when a promise makes a card and an ordinary sentence does not.

| Set | Clips | Correct | Missed promises | False cards | Speech to text per clip |
|---|---|---|---|---|---|
| English promises | 15 | 12 | 3 | | about 80 ms |
| English ordinary (including soft phrasings like "I'll try", "maybe") | 15 | 15 | | 0 | about 75 ms |
| Hindi (Devanagari) | 3 | 1 | 2 | 0 | about 120 ms |
| Tamil | 3 | 2 | 1 | 0 | about 145 ms |
| Kannada | 3 | 2 | 1 | 0 | about 125 ms |
| **All** | **39** | **32** | **7** | **0** | |

Notes:
- The 3 missed English promises are clips where the synthetic voice lost "I'm" or "I'll" ("Going to finish the slides by five PM", "May you Max tomorrow evening"). The rules are right to reject what was heard.
- espeak-ng's Hindi, Tamil and Kannada voices are robotic and two Hindi clips produced no text at all. These numbers measure the synthetic voices more than the models; real speech is expected to do much better and must be measured on phones.
- Items from misheard speech are misheard too ("ring the mote and rhym" for "bring the motor driver"). Fix on the card is there for this.

## Packs (emulator, Dec 20, 2026)

- `scripts/push_models.sh --packs core,en` then `--packs hi,ta,kn`: every file verified against its SHA-256 and shown as Ready on the Packs screen. All four speech models loaded and ran in the self-test.
- Pack zips (`scripts/make_packs.sh`): core 27.2 MB, en 131.7 MB, hi 197.7 MB, ta 197.7 MB, kn 197.7 MB, llm 297.2 MB.
- Lite release APK: 63 MB.
- Nearby pack transfer between two phones: not tested yet (needs two phones; the emulator has no Nearby).

## 16 KB pages and Android 17 (emulator, Dec 20, 2026)

- Android 17 (API 37) Google APIs image with 16 KB pages (`getconf PAGE_SIZE` = 16384): the lite debug build installs, loads the sherpa-onnx native libraries and gives the same self-test result as Android 11 (27 of 30 English clips).
- Release APKs: all 11 native libraries (arm64-v8a) have ELF LOAD alignment of at least 16 KB; `zipalign -c -P 16 -v 4` passes.
- Compose UI tests (`connectedLiteDebugAndroidTest`, Android 11 emulator): 4 of 4 pass (onboarding, table, deal card, packs).

## Screens (emulator, Dec 20, 2026)

Checked by screenshot on Android 11: Packs, Onboarding, Enroll, Home (empty state), Settings (language), Debug, and a deal card from a typed sentence ("I will bring the motor driver tomorrow at 5 pm" became "You will bring the motor driver, Tomorrow, 5:00 PM", with "To whom?" because no table was running). Android 17 edge-to-edge with gesture navigation, and 200% font size: text reflows and scrolls, nothing is cut off.

## Spoken promises on phones (device)

Not measured yet. To fill in from the 3-phone test: 50 promises and 50 ordinary sentences, quiet room and canteen.

| Room | Promises said | Correct cards | Missed | Ordinary said | False cards | Wrong speaker | Seconds from end of sentence to card |
|---|---|---|---|---|---|---|---|
| Quiet room | | | | | | | |
| Canteen | | | | | | | |
