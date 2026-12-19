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
        applicationId = "com.kairos.handshake"
        // Android 10: the test phones. Haptic compositions (API 30) fall back to waveforms below 30.
        minSdk = 29
        targetSdk = 37
        versionCode = 3
        versionName = "0.2.0"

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

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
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

// Release builds bundle models/ (repo root) as assets/models/. Debug builds do not:
// they load from filesDir/models/, filled by scripts/push_models.sh.
abstract class CopyModelsTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val models: ConfigurableFileCollection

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
        src.copyRecursively(target, overwrite = true)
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
    // sherpa-onnx has no Maven artifact: scripts/fetch_libs.sh downloads the release AAR into app/libs/.
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))
    implementation(libs.litertlm.android)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
