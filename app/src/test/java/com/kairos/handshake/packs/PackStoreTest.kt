package com.kairos.handshake.packs

import com.kairos.handshake.ModelFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PackStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private val good = "model bytes".toByteArray()
    private val catalogue = mapOf("asr-en/model.int8.onnx" to ModelFile("asr-en/model.int8.onnx", sha(good)))
    private fun store() = PackStore(tmp.root) { catalogue[it] }

    @Test fun installsOnlyBytesThatMatchTheCatalogue() = runBlocking {
        val store = store()
        assertTrue(store.installFile("asr-en/model.int8.onnx", good.inputStream()) {})
        assertTrue(store.has("asr-en/model.int8.onnx"))
        assertFalse(store.installFile("asr-en/model.int8.onnx", "tampered".byteInputStream()) {})
        // The good copy stays; nothing half-written is left behind.
        assertTrue(store.has("asr-en/model.int8.onnx"))
        assertFalse(File(tmp.root, "models/asr-en/model.int8.onnx.part").exists())
    }

    @Test fun refusesPathsOutsideTheCatalogue() = runBlocking {
        val store = store()
        assertFalse(store.installFile("../../evil.so", good.inputStream()) {})
        assertFalse(File(tmp.root, "evil.so").exists())
    }

    @Test fun importsAZipAndSkipsUnknownOrDamagedEntries() = runBlocking {
        val zip = zipOf(
            "manifest.json" to """{"pack":"en","version":1,"files":[]}""".toByteArray(),
            "asr-en/model.int8.onnx" to good,
            "../escape.txt" to good,
            "llm/other.bin" to "x".toByteArray(),
        )
        val result = store().importZip(zip.inputStream())
        assertEquals(listOf("asr-en/model.int8.onnx"), result.installed)
        assertEquals(listOf("../escape.txt", "llm/other.bin"), result.rejected)
        assertEquals("en", result.manifestPack)
    }

    @Test fun aChangedFileIsNoLongerVerified() = runBlocking {
        val store = store()
        store.installFile("asr-en/model.int8.onnx", good.inputStream()) {}
        val file = File(tmp.root, "models/asr-en/model.int8.onnx")
        file.writeText("swapped after install, different length")
        assertFalse(store.has("asr-en/model.int8.onnx"))
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, bytes) ->
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
}
