package com.kairos.handshake.packs

import com.kairos.handshake.ModelFile
import com.kairos.handshake.ModelPaths
import com.kairos.handshake.Pack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

enum class PackStatus {
    /** No file of the pack is here. */
    MISSING,

    /** Some files are here, or not yet checked. */
    PARTIAL,

    /** Every file is here and matched its SHA-256 once. */
    READY,
}

data class ImportResult(val installed: List<String>, val rejected: List<String>, val manifestPack: String?)

/**
 * The model files on this phone, under filesDir/models/. A file counts only after its SHA-256 matched the
 * catalogue in [Pack]; the check runs once per file and is remembered in models/.verified (path, size, mtime).
 * Files are written to a .part file while hashing and moved into place only when the hash matches.
 */
class PackStore(
    private val filesDir: File,
    /** The catalogue; tests pass their own. */
    private val lookup: (String) -> ModelFile? = Pack::fileFor,
) : PackTransfer.PackSource {
    private val root get() = ModelPaths.root(filesDir)
    private val record get() = File(root, VERIFIED)

    private val _status = MutableStateFlow(compute())
    val status: StateFlow<Map<Pack, PackStatus>> = _status.asStateFlow()

    fun ready(pack: Pack): Boolean = status.value[pack] == PackStatus.READY

    /** Re-reads the files on disk (cheap: no hashing). */
    fun refresh() {
        _status.value = compute()
    }

    /** Hashes every present file that is not verified yet (bundled copies, adb pushes); deletes mismatches. */
    suspend fun verifyPresent() = withContext(Dispatchers.IO) {
        Pack.entries.flatMap { it.files }.forEach { f ->
            val file = ModelPaths.file(filesDir, f.path)
            if (file.isFile && !isVerified(f.path, file)) {
                if (sha256(file.inputStream()) == f.sha256) markVerified(f.path, file) else file.delete()
            }
        }
        refresh()
    }

    /**
     * Installs one catalogue file from [input]. Returns false, and keeps nothing, if the path is not in the
     * catalogue or the bytes do not match its SHA-256.
     */
    suspend fun installFile(path: String, input: InputStream, onBytes: (Long) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            val expected = lookup(path) ?: return@withContext false
            val ok = write(expected, input, onBytes)
            refresh()
            ok
        }

    /**
     * Imports a pack zip: manifest.json plus files at their models/ paths. Every entry must be a catalogue
     * path and match its SHA-256; anything else is skipped and reported.
     */
    suspend fun importZip(input: InputStream, onBytes: (Long) -> Unit = {}): ImportResult = withContext(Dispatchers.IO) {
        val installed = mutableListOf<String>()
        val rejected = mutableListOf<String>()
        var manifestPack: String? = null
        var done = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name.removePrefix("models/")
                when {
                    name == MANIFEST -> manifestPack = PackManifest.parse(zip.readBytes().decodeToString())?.pack
                    else -> {
                        val expected = lookup(name)
                        val ok = expected != null && write(expected, zip) { n -> onBytes(done + n) }
                        if (ok) installed += name else rejected += name
                    }
                }
                done += entry.compressedSize.coerceAtLeast(0)
            }
        }
        refresh()
        ImportResult(installed, rejected, manifestPack)
    }

    override suspend fun install(path: String, input: InputStream): Boolean = installFile(path, input) {}

    /** Verified files of [READY] packs, as offered to another phone. */
    override fun offer(): List<OfferedFile> = Pack.entries.filter(::ready).flatMap { p ->
        p.files.map { OfferedFile(it.path, ModelPaths.file(filesDir, it.path).length()) }
    }

    override fun has(path: String): Boolean {
        val file = ModelPaths.file(filesDir, path)
        return file.isFile && isVerified(path, file)
    }

    fun fileOf(path: String): File = ModelPaths.file(filesDir, path)

    private fun write(expected: ModelFile, input: InputStream, onBytes: (Long) -> Unit): Boolean {
        val target = ModelPaths.file(filesDir, expected.path)
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        try {
            part.outputStream().use { out ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                    total += n
                    onBytes(total)
                }
            }
        } catch (e: IOException) {
            part.delete()
            return false
        }
        if (hex(digest.digest()) != expected.sha256) {
            part.delete()
            return false
        }
        target.delete()
        if (!part.renameTo(target)) {
            part.delete()
            return false
        }
        markVerified(expected.path, target)
        return true
    }

    private fun compute(): Map<Pack, PackStatus> {
        val verified = readRecord()
        return Pack.entries.associateWith { pack ->
            val states = pack.files.map { f ->
                val file = ModelPaths.file(filesDir, f.path)
                when {
                    !file.isFile -> 0
                    verified[f.path] == stamp(file) -> 2
                    else -> 1
                }
            }
            when {
                states.all { it == 2 } -> PackStatus.READY
                states.all { it == 0 } -> PackStatus.MISSING
                else -> PackStatus.PARTIAL
            }
        }
    }

    private fun isVerified(path: String, file: File) = readRecord()[path] == stamp(file)

    @Synchronized
    private fun markVerified(path: String, file: File) {
        val map = readRecord().toMutableMap()
        map[path] = stamp(file)
        root.mkdirs()
        record.writeText(map.entries.joinToString("\n") { "${it.key}\t${it.value}" })
    }

    @Synchronized
    private fun readRecord(): Map<String, String> =
        if (!record.isFile) emptyMap()
        else record.readLines().mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()

    private fun stamp(file: File) = "${file.length()}:${file.lastModified()}"

    companion object {
        const val MANIFEST = "manifest.json"
        private const val VERIFIED = ".verified"
        private const val BUFFER = 1 shl 20

        fun sha256(input: InputStream): String = input.use {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(BUFFER)
            while (true) {
                val n = it.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
            hex(digest.digest())
        }

        private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    }
}
