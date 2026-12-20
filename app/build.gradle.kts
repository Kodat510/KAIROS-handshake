import com.android.build.api.variant.BuildConfigField
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.kairos.handshake"
    // Compose 1.13 needs compileSdk 37.1+. 37.2 is the latest stable minor release.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        applicationId = "com.kairos.handshake"
        // Android 11+: haptic compositions; platform rules in CLAUDE.md section 14.
        minSdk = 30
        targetSdk = 37
        versionCode = 6
        versionName = "0.2.2"

        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    // Release signing reads ~/.gradle/gradle.properties. Without those properties
    // (CI, a fresh clone) the release APK is built unsigned instead of failing.
    val releaseStore = providers.gradleProperty("HANDSHAKE_RELEASE_STORE_FILE").orNull
    signingConfigs {
        if (releaseStore != null && file(releaseStore).exists()) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = providers.gradleProperty("HANDSHAKE_RELEASE_STORE_PASSWORD").get()
                keyAlias = providers.gradleProperty("HANDSHAKE_RELEASE_KEY_ALIAS").get()
                keyPassword = providers.gradleProperty("HANDSHAKE_RELEASE_KEY_PASSWORD").get()
            }
        }
    }

    // lite: code, native libraries, VAD and speaker model; the rest come as model packs.
    // full: every model bundled, one file for judges.
    flavorDimensions += "models"
    productFlavors {
        create("lite") { dimension = "models" }
        create("full") { dimension = "models" }
    }

    buildTypes {
        debug {
            // x86_64 only so native libraries load on the emulator; release stays arm64-v8a.
            ndk { abiFilters += "x86_64" }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        // Compressed in the APK and extracted at install: the lite APK moves faster between phones.
        // Every .so is 16 KB aligned (checked with readelf and zipalign -P 16), as the page-size guide asks.
        jniLibs { useLegacyPackaging = true }
    }

    androidResources {
        // Models are copied out of the APK on first run; stored uncompressed they copy faster
        // and report their size for the progress bar.
        noCompress += listOf("onnx", "litertlm")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        // Version-bump hints are expected while we pin versions on purpose.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
        // arm64-v8a only on purpose: the target is phones, and the native model runtimes ship arm64 builds.
        disable += "ChromeOsAbiSupport"
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Release builds bundle part of models/ (repo root) as assets/models/: the lite flavor only VAD and
// speaker, the full flavor English, Hindi and the LLM too (Tamil and Kannada stay packs, to keep it
// under 1 GB). Debug builds bundle nothing: they load packs pushed by scripts/push_models.sh.
abstract class CopyModelsTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val models: ConfigurableFileCollection

    /** Top-level folders of models/ to bundle, for example vad and speaker. */
    @get:Input
    abstract val folders: ListProperty<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        val target = File(out, "models")
        target.mkdirs()
        val src = models.files.firstOrNull { it.isDirectory }
        if (src == null) {
            logger.warn("models/ not found. Release APK will have no models. Run scripts/fetch_models.sh first.")
            return
        }
        folders.get().forEach { name ->
            val dir = File(src, name)
            if (dir.isDirectory) dir.copyRecursively(File(target, name), overwrite = true)
            else logger.warn("models/$name not found. Run scripts/fetch_models.sh first.")
        }
    }
}

// Build time on the Debug screen, so testers can tell which build each phone runs.
// A ValueSource is read on every build, also when the configuration cache is reused.
abstract class BuildTimeSource : ValueSource<String, ValueSourceParameters.None> {
    override fun obtain(): String =
        ZonedDateTime.now(ZoneId.of("Asia/Kolkata")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'IST'"))
}

androidComponents {
    val buildTime = providers.of(BuildTimeSource::class.java) {}
    onVariants { variant ->
        variant.buildConfigFields?.put(
            "BUILD_TIME",
            buildTime.map { BuildConfigField("String", "\"$it\"", "when this APK was built") },
        )
    }
    onVariants(selector().withBuildType("release")) { variant ->
        val task = tasks.register<CopyModelsTask>("copy${variant.name.replaceFirstChar { it.uppercase() }}Models") {
            models.from(rootProject.layout.projectDirectory.dir("models"))
            folders.set(
                if (variant.flavorName == "lite") listOf("vad", "speaker")
                else listOf("vad", "speaker", "asr-en", "asr-hi", "llm"),
            )
        }
        variant.sources.assets?.addGeneratedSourceDirectory(task, CopyModelsTask::outputDir)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.services.nearby)
    implementation(libs.zxing.core)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    // Bundled on-device model. Its telemetry transport merges INTERNET, which the manifest removes.
    implementation(libs.mlkit.image.labeling)
    // sherpa-onnx has no Maven artifact: scripts/fetch_libs.sh downloads the release AAR into app/libs/.
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))
    implementation(libs.litertlm.android)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    // Compose UI tests on an emulator (test only, never in a release APK).
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
