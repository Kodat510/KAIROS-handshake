# Dependencies

Checked against official sources on 2026-12-18. Versions are the newest **stable** release on that date (no alpha, beta or rc). The version catalog is `gradle/libs.versions.toml`; this file explains where each entry came from.

M0 only uses the "Build and core" group. The rest are added in the milestone named in the last column, and not before.

## Build toolchain

| Item | Version | Source |
|---|---|---|
| JDK | 21 (Temurin 21.0.13.1+2). AGP 9.5 needs JDK 17 or newer | https://adoptium.net/temurin/releases/?version=21 |
| Gradle | 9.9.4 (AGP 9.5 needs 9.6.0 or newer) | https://services.gradle.org/versions/current |
| Android Gradle Plugin | `com.android.application` 9.5.3 | https://developer.android.com/build/releases/gradle-plugin |
| Kotlin | 2.5.0, used through AGP 9 built-in Kotlin. The `org.jetbrains.kotlin.android` plugin is **not** applied | https://developer.android.com/build/migrate-to-built-in-kotlin |
| Compose compiler | `org.jetbrains.kotlin.plugin.compose` 2.5.0 (same as Kotlin) | https://developer.android.com/develop/ui/compose/compiler |
| Serialization plugin | `org.jetbrains.kotlin.plugin.serialization` 2.5.0 (same as Kotlin) | https://github.com/Kotlin/kotlinx.serialization |
| KSP (for Room) | `com.google.devtools.ksp` 2.3.16 (KSP 2.3+ is not tied to a Kotlin version) | https://developer.android.com/build/migrate-to-ksp |
| compileSdk | 37.2, set with `compileSdk { version = release(37) { minorApiLevel = 2 } }`. Compose 1.13 (BOM 2026.12.00) needs 37.1 or newer | SDK manager `repository2-3.xml`, Gradle error from Compose AAR metadata |
| targetSdk | 37 (latest stable; 38 is still beta; AGP 9.5 supports up to 37) | same |
| minSdk | 30 (Android 11) | CLAUDE.md section 4; minimum SDK of every dependency checked below |

### Minimum SDK check (Dec 19, 2026)

Read from each AAR's `AndroidManifest.xml` and from the Android note (`NT_VERSION`) of each native library in the release APK:

| Dependency | AAR minSdk | Native libraries |
|---|---|---|
| LiteRT-LM 0.21.0 (+ `litert-api`, `litert-gpu`, `litert-ynnpack` 2.5.0) | 24 | `liblitertlm_jni.so` API 26, `libLiteRt.so` and accelerators API 24 |
| sherpa-onnx 2.0.4 | 21 | `libsherpa-onnx-*.so` API 21, `libonnxruntime.so` API 27 |
| Compose BOM 2026.12.00 (ui, material3) | 24 | `libandroidx.graphics.path.so` API 23 |
| CameraX 1.7.0 | 24 | `libimage_processing_util_jni.so`, `libsurface_util_jni.so` API 24 |
| Nearby `play-services-nearby` 19.5.1 | 24 | none |
| Room 2.8.5 | 23 | none |
| Activity, Lifecycle, Navigation, Core | 23 to 24 | none |
| ML Kit image labeling 17.0.9 | 21 | `libmlkitcommonpipeline.so` API 21, 16 KB aligned |

All native libraries use only the `LIBC` and `LIBC_N` symbol versions, so none needs more than API 29. None of these needs a higher API than 30 (our minSdk).

Why Kotlin 2.5.0 and not the 2.2.10 that AGP 9.5 bundles: LiteRT-LM 0.17 and newer need Kotlin 2.3 or newer (LiteRT-LM getting started doc). Putting the 2.5.0 Compose plugin on the build classpath makes AGP use KGP 2.5.0.

## Build and core (M0)

| Library | Coordinate | Source |
|---|---|---|
| Compose BOM | `androidx.compose:compose-bom:2026.12.00` | https://developer.android.com/develop/ui/compose/bom |
| Material 3, UI, tooling | `androidx.compose.material3:material3`, `androidx.compose.ui:ui`, `ui-tooling-preview`, `ui-tooling` (versions from the BOM) | same |
| Activity Compose | `androidx.activity:activity-compose:1.13.0` | https://developer.android.com/jetpack/androidx/releases/activity |
| Navigation Compose | `androidx.navigation:navigation-compose:2.10.2` | https://developer.android.com/jetpack/androidx/releases/navigation |
| Lifecycle | `androidx.lifecycle:lifecycle-runtime-compose:2.11.1`, `lifecycle-viewmodel-compose:2.11.1` | https://developer.android.com/jetpack/androidx/releases/lifecycle |
| Core KTX | `androidx.core:core-ktx:1.20.0` | https://developer.android.com/jetpack/androidx/releases/core |
| Room | `androidx.room:room-runtime:2.8.5`, `room-ktx:2.8.5`, `ksp("androidx.room:room-compiler:2.8.5")` | https://developer.android.com/jetpack/androidx/releases/room |
| Coroutines | `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0` | https://github.com/Kotlin/kotlinx.coroutines/releases |
| Tests | `junit:junit:4.13.2` | https://junit.org/junit4/ |

## Phone to phone (M1)

| Library | Coordinate | Source |
|---|---|---|
| kotlinx-serialization (messages, QR payload) | `org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0` | https://github.com/Kotlin/kotlinx.serialization/releases |
| Nearby Connections (`Strategy.P2P_CLUSTER`) | `com.google.android.gms:play-services-nearby:19.5.1` | https://developers.google.com/nearby/connections/android/get-started (version from Google Maven `maven-metadata.xml`) |
| ZXing core (draw and decode QR) | `com.google.zxing:core:3.5.4` | https://github.com/zxing/zxing/releases |
| CameraX | `androidx.camera:camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`, all `1.7.0` | https://developer.android.com/jetpack/androidx/releases/camera |

Not used: ML Kit barcode scanning (`com.google.mlkit:barcode-scanning:17.3.0`). Its dependency `com.google.android.datatransport:transport-backend-cct:2.3.3` (usage telemetry) merges `android.permission.INTERNET`, found by `scripts/check_no_internet.sh`. ZXing decodes the QR instead.

The Nearby manifest permissions are listed in the official get-started page and copied into `AndroidManifest.xml`. With targetSdk 37 the list includes `ACCESS_LOCAL_NETWORK` (API 37+). It also includes location permissions limited to API 32 and below, because Nearby needs them on Android 11 and 12 (with Location switched on). `ACCESS_WIFI_STATE` and `CHANGE_WIFI_STATE` are requested on every API level: without them current Play services Nearby fails with `MISSING_PERMISSION_ACCESS_WIFI_STATE` (8032).

Options as used, checked with `javap` on `play-services-nearby-19.5.1.aar`:
- `AdvertisingOptions.Builder`: `setStrategy`, `setConnectionType(int)`, `setLowPower(boolean)`; `setDisruptiveUpgrade` is `@Deprecated` (replaced by `setConnectionType`).
- `DiscoveryOptions.Builder`: `setStrategy`, `setLowPower(boolean)`.
- `ConnectionOptions.Builder`: `setConnectionType(int)`, `setLowPower(boolean)`; passed to `requestConnection(name, endpointId, callback, options)`.
- `ConnectionType`: `BALANCED`, `DISRUPTIVE`, `NON_DISRUPTIVE`. We always pass `NON_DISRUPTIVE`. There is no public method to pick mediums or turn off bandwidth upgrades except `setLowPower(true)` (low-power mediums such as BLE only), used in the Bluetooth only radio mode.
- Payloads: `Payload.fromBytes`, `Payload.fromFile(ParcelFileDescriptor)`, `setSensitive(boolean)`, `setFileName(String)`; `Payload.File.asUri()` and `asParcelFileDescriptor()` (`asJavaFile()` is deprecated). `ConnectionsClient.MAX_BYTES_DATA_SIZE` is 1047552.
- `PayloadTransferUpdate.Status` has `SUCCESS`, `FAILURE`, `IN_PROGRESS`, `CANCELED`. Some guides name an `ERROR` status: it does not exist in 19.5.1.
- Pack transfer: `Strategy.P2P_POINT_TO_POINT` with `ConnectionType.DISRUPTIVE` on its own service id, so files can move over Wi-Fi; only while no table runs. Receiving a FILE payload on Android 11 and 12 needs `READ_EXTERNAL_STORAGE` (maxSdk 32).
- Security: endpoint names and service ids are not authenticated, and an app can relay a connection (NDSS 2025, "Nearby Threats: Reversing, Analyzing, and Attacking Google's 'Nearby Connections' on Android"). We authenticate members with our own keys and seal every direct message with AES-256-GCM.
- Play services check: `GoogleApiAvailability.isGooglePlayServicesAvailable` from `play-services-base` (already on the classpath through Nearby and LiteRT-LM).

## Audio (M2, M6)

**sherpa-onnx** has no Maven Central artifact (`repo1.maven.org/maven2/com/k2fsa/` returns 404). Use the AAR from the GitHub release:

```
scripts/fetch_libs.sh   # downloads into app/libs/ and checks sha256 1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc
```

Then `implementation(files("libs/sherpa-onnx-2.0.4.aar"))`. The AAR is 58 MB with all ABIs; the app sets `abiFilters += "arm64-v8a"`, which leaves 36 MB of native libraries. The AAR ships no consumer R8 rules, so `app/proguard-rules.pro` keeps `com.k2fsa.sherpa.onnx.**` (JNI reads config fields by name). Kotlin package `com.k2fsa.sherpa.onnx`; classes `Vad` + `SileroVadModelConfig` + `VadModelConfig`, `OfflineRecognizer` + `OfflineRecognizerConfig` + `OfflineModelConfig`, `SpeakerEmbeddingExtractor` + `SpeakerEmbeddingExtractorConfig`. Every constructor takes `assetManager: AssetManager? = null`; pass `null` to load from a file path (our case, since models live in `filesDir/models/`).

- Release page: https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.4
- Kotlin API source: https://github.com/k2-fsa/sherpa-onnx/tree/master/sherpa-onnx/kotlin-api
- Docs: https://k2-fsa.github.io/sherpa/onnx/android/index.html

## Extraction (M3)

| Library | Coordinate | Source |
|---|---|---|
| LiteRT-LM | `com.google.ai.edge.litertlm:litertlm-android:0.21.0` (Google Maven) | https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md |

API as used (checked against the 0.21.0 AAR with `javap`): `Engine(EngineConfig(modelPath = ..., backend = Backend.CPU(), cacheDir = ...))`, `engine.initialize()` off the main thread, `engine.createConversation(ConversationConfig(systemInstruction = Contents.of(...), tools = listOf(tool(DealTools())), samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0, seed = 0), automaticToolCalling = false))`, then `conversation.sendMessage(text).toolCalls` (each `ToolCall` has `name` and `arguments`). Tools are a `ToolSet` class with `@Tool(description)` and `@ToolParam(description)`, read with kotlin-reflect (a transitive dependency); method names become snake case (`createDeal` is `create_deal`). R8 keeps `DealTools` and Kotlin metadata (`app/proguard-rules.pro`). It adds no INTERNET permission. GPU backend (not used) would need `<uses-native-library android:name="libOpenCL.so" android:required="false"/>` and `libvndksupport.so` in the manifest.

## Photo (M6)

| Library | Coordinate | Source |
|---|---|---|
| ML Kit image labeling, **bundled** base model | `com.google.mlkit:image-labeling:17.0.9` (adds about 7.5 MB to the lite APK: a 3 MB model and `libmlkitcommonpipeline.so`). Its dependency `transport-backend-cct:2.3.3` declares INTERNET; `app/src/main/AndroidManifest.xml` removes it with `tools:node="remove"` | https://developers.google.com/ml-kit/vision/image-labeling/android |

API as used: `ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.6f).build())`, then `process(InputImage.fromBitmap(bitmap, 0))` with success and failure listeners; each `ImageLabel` has `text` and `confidence`. The app keeps the top 3. Checked on the Android 11 emulator with network on: the labeler works with INTERNET removed, the telemetry job's upload fails with `SecurityException: Permission denied (missing INTERNET permission?)`, which `TransportRuntime.Executor` catches and logs, and the app keeps running. Not chosen: excluding `transport-backend-cct`, because `mlkit:common` calls its classes directly.

## Reminders, optional (M5, last)

| Library | Coordinate | Source |
|---|---|---|
| WorkManager | `androidx.work:work-runtime-ktx:2.12.0` | https://developer.android.com/jetpack/androidx/releases/work |
| Biometric | `androidx.biometric:biometric:1.4.0` | https://developer.android.com/jetpack/androidx/releases/biometric |

## Models (not in git; fetched by `scripts/fetch_models.sh`)

| Model | File | Size | Source |
|---|---|---|---|
| Silero VAD | `silero_vad.onnx` | 0.6 MB | https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models |
| Speaker embedding | `wespeaker_en_voxceleb_resnet34_LM.onnx` | 26.5 MB | https://github.com/k2-fsa/sherpa-onnx/releases/tag/speaker-recongition-models (the misspelling is in the real tag) |
| English ASR | `sherpa-onnx-nemo-parakeet_tdt_ctc_110m-en-36000-int8` | 104 MB archive | https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models |
| Hindi ASR | `hi/model.int8.onnx` + shared root `tokens.txt` | 189 MB | https://huggingface.co/NiranjanYadavIN/indicconformer-sherpa-onnx (revision `dc0fe4b4f11c4970a76b2935a4191d7da3d128cc`; Apache-2.0 repo, AI4Bharat IndicConformer MIT) |
| Tamil ASR | `ta/model.int8.onnx` (SHA-256 `abb7b59d706b8d27ba3fb5e5e3db7671c9e1a09bf7bc6122de507c60030e65fb`) + shared `tokens.txt` | 189 MB | same repo and revision |
| Kannada ASR | `kn/model.int8.onnx` (SHA-256 `b226ce7e4ea35b0dd66991964bd00e011b6b14b0fcdf4f7d1cccd777781c94dc`) + shared `tokens.txt` | 189 MB | same repo and revision |
| FunctionGemma 270M | `model.litertlm` | 297 MB | https://huggingface.co/soniqo/FunctionGemma-270M-LiteRT-LM (third-party conversion of https://huggingface.co/google/functiongemma-270m-it, Gemma licence) |

The English ASR choice is provisional. M2 compares it with `sherpa-onnx-moonshine-base-en-quantized-2026-02-27` (111 MB) on Indian-accented speech and keeps the better one.

## Fonts (bundled in `app/src/main/res/font/`)

| Font | File | Licence | Source |
|---|---|---|---|
| Space Grotesk (variable) | `space_grotesk.ttf` | SIL OFL 1.1 | https://github.com/google/fonts/tree/main/ofl/spacegrotesk |
| Inter (variable) | `inter.ttf` | SIL OFL 1.1 | https://github.com/google/fonts/tree/main/ofl/inter |

The IndicConformer models load with the same sherpa-onnx config as English (`OfflineNemoEncDecCtcModelConfig`, greedy search): checked Dec 20 with sherpa-onnx 2.0.4 (Python, same version as the AAR) on synthetic clips; each writes its own script. The shared `tokens.txt` (SHA-256 `ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2`, 5633 tokens) is the same file for all three.

## Packaging

- `packaging.jniLibs.useLegacyPackaging = true`: native libraries are stored compressed (smaller download) and extracted at install. Every `.so` is still built with 16 KB ELF alignment.
- Flavors `lite` (core pack bundled) and `full` (core, English, Hindi, FunctionGemma bundled). Debug builds add the `x86_64` ABI for the emulator; release builds are `arm64-v8a` only.
- Self-test clips: `scripts/make_selftest.sh` makes them with espeak-ng (GPL-3.0, a build-time tool only, nothing of it ships except the generated audio) and ffmpeg.

