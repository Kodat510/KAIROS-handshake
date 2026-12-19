package com.kairos.handshake.packs

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

/** Two phones over a fake link: the sender has two packs' files, the receiver has one of them already. */
class PackTransferTest {
    private class Files(val content: MutableMap<String, ByteArray>) : PackTransfer.PackSource {
        override fun offer() = content.map { OfferedFile(it.key, it.value.size.toLong()) }
        override fun has(path: String) = path in content
        override suspend fun install(path: String, input: InputStream): Boolean {
            val bytes = input.readBytes()
            if (bytes.decodeToString().startsWith("bad")) return false
            content[path] = bytes
            return true
        }
    }

    /** Delivers BYTES at once and each FILE as progress then success, in order. */
    private inner class Link {
        lateinit var sender: PackTransfer
        lateinit var receiver: PackTransfer
        val senderFiles = Files(mutableMapOf("asr-en/model.int8.onnx" to "english".toByteArray(), "llm/m.litertlm" to "llm!".toByteArray(), "secret/notes.txt" to "no".toByteArray()))
        val receiverFiles = Files(mutableMapOf("asr-en/model.int8.onnx" to "english".toByteArray()))
        private val inbox = HashMap<Long, ByteArray>()
        private var nextId = 1L
        val queue = ArrayDeque<() -> Unit>()
        val known = { p: String -> !p.startsWith("secret/") }
        val scope = CoroutineScope(Dispatchers.Unconfined)

        val senderWire = object : PackWire {
            override fun sendBytes(bytes: ByteArray) { queue += { receiver.onBytes(bytes) } }
            override fun sendFile(path: String): Long {
                val id = nextId++
                val data = senderFiles.content.getValue(path)
                queue += {
                    inbox[id] = data
                    receiver.onFileUpdate(id, data.size / 2L, FileUpdate.IN_PROGRESS)
                    receiver.onFileUpdate(id, data.size.toLong(), FileUpdate.SUCCESS)
                    sender.onFileUpdate(id, data.size.toLong(), FileUpdate.SUCCESS)
                }
                return id
            }
            override fun openReceived(payloadId: Long): InputStream? = null
            override fun discardReceived(payloadId: Long) = Unit
        }
        val receiverWire = object : PackWire {
            override fun sendBytes(bytes: ByteArray) { queue += { sender.onBytes(bytes) } }
            override fun sendFile(path: String): Long? = null
            override fun openReceived(payloadId: Long): InputStream? = inbox[payloadId]?.inputStream()
            override fun discardReceived(payloadId: Long) { inbox.remove(payloadId) }
        }

        fun run() {
            sender = PackTransfer(senderWire, senderFiles, scope, known = known)
            receiver = PackTransfer(receiverWire, receiverFiles, scope, known = known)
            sender.start(TransferRole.SENDER)
            receiver.start(TransferRole.RECEIVER)
            receiver.onConnected()
            sender.onConnected()
            while (queue.isNotEmpty()) queue.removeFirst().invoke()
        }
    }

    @Test fun receiverGetsOnlyMissingCatalogueFiles() = runBlocking {
        val link = Link()
        link.run()
        val r = link.receiver.state.value
        assertEquals(setOf("asr-en/model.int8.onnx", "llm/m.litertlm"), link.receiverFiles.content.keys)
        assertEquals(1, r.filesTotal)
        assertEquals(1, r.filesDone)
        assertTrue(r.finished)
        assertTrue(link.sender.state.value.finished)
    }

    @Test fun aDamagedFileIsReportedAndNotKept() = runBlocking {
        val link = Link()
        link.senderFiles.content["llm/m.litertlm"] = "bad bytes".toByteArray()
        link.run()
        val r = link.receiver.state.value
        assertEquals(listOf("llm/m.litertlm"), r.failed)
        assertTrue(r.finished)
        assertTrue("llm/m.litertlm" !in link.receiverFiles.content)
    }
}
