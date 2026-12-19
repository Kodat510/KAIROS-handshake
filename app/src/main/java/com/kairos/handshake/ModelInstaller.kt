package com.kairos.handshake

import android.content.Context
import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Release builds carry the models in assets/models/. On first run they are copied once into
 * filesDir/models/, where every loader reads them. Debug builds carry no models (scripts/push_models.sh).
 */
class ModelInstaller(context: Context) {
    private val assets: AssetManager = context.assets
    private val filesDir: File = context.filesDir
    private val marker = File(ModelPaths.root(filesDir), ".installed-${BuildConfig.VERSION_CODE}")

    /** True when this APK bundles models that are not yet copied for this version. */
    fun needed(): Boolean = !marker.isFile && bundled().isNotEmpty()

    /** Copies every bundled model. [onProgress] gets bytes done and total; total is 0 if unknown. */
    suspend fun install(onProgress: (done: Long, total: Long) -> Unit) = withContext(Dispatchers.IO) {
        val files = bundled()
        val total = files.sumOf { size(it) }
        var done = 0L
        val buffer = ByteArray(BUFFER_BYTES)
        files.forEach { rel ->
            val target = ModelPaths.file(filesDir, rel)
            target.parentFile?.mkdirs()
            val part = File(target.path + ".part")
            assets.open(ModelPaths.asset(rel)).use { input ->
                part.outputStream().use { output ->
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
            }
            if (!part.renameTo(target)) throw IOException("could not move $rel into place")
        }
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

    private companion object {
        const val BUFFER_BYTES = 1 shl 20
    }
}
