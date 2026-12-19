package com.kairos.handshake

import android.content.Context
import android.content.res.AssetManager
import com.kairos.handshake.packs.PackStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Release APKs carry some models in assets/models/ (the lite APK the core pack, the full APK more).
 * On first run they are copied once into filesDir/models/ through [PackStore], which checks each file's
 * SHA-256 while copying. Debug APKs carry none (scripts/push_models.sh).
 */
class ModelInstaller(context: Context, private val store: PackStore) {
    private val assets: AssetManager = context.assets
    private val filesDir: File = context.filesDir
    private val marker = File(ModelPaths.root(filesDir), ".installed-${BuildConfig.VERSION_CODE}")

    /** True when this APK bundles models that are not yet copied for this version. */
    fun needed(): Boolean = !marker.isFile && bundled().isNotEmpty()

    /** Copies every bundled model. [onProgress] gets bytes done and total; total is 0 if unknown. */
    suspend fun install(onProgress: (done: Long, total: Long) -> Unit) = withContext(Dispatchers.IO) {
        val files = bundled().filterNot(store::has)
        val total = files.sumOf { size(it) }
        var before = 0L
        files.forEach { rel ->
            val ok = assets.open(ModelPaths.asset(rel)).use { input ->
                store.installFile(rel, input) { n -> onProgress(before + n, total) }
            }
            if (!ok) throw IOException("bundled $rel did not match its checksum")
            before += size(rel)
        }
        marker.parentFile?.mkdirs()
        marker.writeText(files.joinToString("\n"))
    }

    private fun bundled(): List<String> = ModelPaths.all.filter { rel ->
        try {
            assets.open(ModelPaths.asset(rel)).close()
            true
        } catch (_: FileNotFoundException) {
            false
        }
    }

    /** Uncompressed assets (onnx, litertlm) report their size; compressed ones count as 0. */
    private fun size(rel: String): Long = try {
        assets.openFd(ModelPaths.asset(rel)).use { it.length }
    } catch (_: IOException) {
        0L
    }
}
