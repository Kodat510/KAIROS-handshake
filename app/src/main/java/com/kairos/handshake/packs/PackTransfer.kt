package com.kairos.handshake.packs

import com.kairos.handshake.Pack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream

@Serializable
data class OfferedFile(val path: String, val size: Long)

/** Pack transfer messages (BYTES payloads). Only file lists travel this way; file contents are FILE payloads. */
@Serializable
sealed interface PackMessage {
    @Serializable @SerialName("offer")
    data class Offer(val files: List<OfferedFile>) : PackMessage

    @Serializable @SerialName("want")
    data class Want(val paths: List<String>) : PackMessage

    /** Names the FILE payload [payloadId]; may arrive before or after the file itself. */
    @Serializable @SerialName("file")
    data class FileHeader(val payloadId: Long, val path: String, val size: Long) : PackMessage

    @Serializable @SerialName("finished")
    data object Finished : PackMessage

    companion object {
        private val json = Json { ignoreUnknownKeys = true; classDiscriminator = "type" }

        fun encode(m: PackMessage): ByteArray = json.encodeToString(serializer(), m).encodeToByteArray()

        fun decode(bytes: ByteArray): PackMessage? =
            runCatching { json.decodeFromString(serializer(), bytes.decodeToString()) }.getOrNull()
    }
}

/** What [PackTransfer] needs from the radio: one connection, BYTES and FILE payloads. */
interface PackWire {
    fun sendBytes(bytes: ByteArray)

    /** Starts sending a model file; returns its payload id, or null if it could not be sent. */
    fun sendFile(path: String): Long?

    /** The received FILE payload's content, once its transfer succeeded. */
    fun openReceived(payloadId: Long): InputStream?

    /** Deletes the received copy Nearby left in shared storage. */
    fun discardReceived(payloadId: Long)
}

enum class FileUpdate { IN_PROGRESS, SUCCESS, FAILURE, CANCELED }

enum class TransferRole { SENDER, RECEIVER }

data class TransferState(
    val role: TransferRole? = null,
    val connected: Boolean = false,
    val filesTotal: Int = 0,
    val filesDone: Int = 0,
    val bytesTotal: Long = 0,
    val bytesDone: Long = 0,
    val startedAt: Long = 0,
    val finished: Boolean = false,
    val failed: List<String> = emptyList(),
) {
    fun bytesPerSecond(now: Long): Long {
        val seconds = (now - startedAt) / 1000.0
        return if (startedAt == 0L || seconds <= 0) 0 else (bytesDone / seconds).toLong()
    }

    fun secondsLeft(now: Long): Long? {
        val speed = bytesPerSecond(now)
        return if (speed <= 0) null else (bytesTotal - bytesDone).coerceAtLeast(0) / speed
    }
}

/**
 * Sends model packs from a phone that has them to one that does not, over one connection.
 *
 * Receiver gets OFFER (verified files the sender has), answers WANT (catalogue files it lacks), then
 * receives each file as a FILE payload with a FILE header naming it. Every file is installed only if its
 * SHA-256 matches the catalogue ([PackStore.install]), so a sender can never plant other content.
 * The sender sends one file at a time, the next when the previous one succeeded.
 *
 * Call it from one thread (the main thread on Android); installs run in [scope].
 */
class PackTransfer(
    private val wire: PackWire,
    private val store: PackSource,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Paths the receiver may ask for: the catalogue. */
    private val known: (String) -> Boolean = { Pack.fileFor(it) != null },
) {
    /** The part of [PackStore] the transfer uses, so tests can fake it. */
    interface PackSource {
        fun offer(): List<OfferedFile>
        fun has(path: String): Boolean
        suspend fun install(path: String, input: InputStream): Boolean
    }

    private val _state = MutableStateFlow(TransferState())
    val state: StateFlow<TransferState> = _state.asStateFlow()

    private val queue = ArrayDeque<OfferedFile>()
    private var sending: Long? = null
    private var sentDone = 0L
    private val headers = HashMap<Long, PackMessage.FileHeader>()
    private val succeeded = HashSet<Long>()
    private val wanted = HashSet<String>()
    private val progress = HashMap<Long, Long>()

    fun start(role: TransferRole) {
        reset()
        _state.value = TransferState(role = role)
    }

    /** Back to no transfer. */
    fun end() {
        reset()
        _state.value = TransferState()
    }

    fun onConnected() {
        _state.update { it.copy(connected = true) }
        if (_state.value.role == TransferRole.SENDER) wire.sendBytes(PackMessage.encode(PackMessage.Offer(store.offer())))
    }

    fun onDisconnected() {
        _state.update { it.copy(connected = false) }
    }

    fun onBytes(bytes: ByteArray) {
        when (val m = PackMessage.decode(bytes)) {
            is PackMessage.Offer -> if (_state.value.role == TransferRole.RECEIVER) onOffer(m)
            is PackMessage.Want -> if (_state.value.role == TransferRole.SENDER) onWant(m)
            is PackMessage.FileHeader -> if (_state.value.role == TransferRole.RECEIVER) {
                headers[m.payloadId] = m
                if (m.payloadId in succeeded) install(m.payloadId)
            }
            PackMessage.Finished -> Unit
            null -> Unit
        }
    }

    /** Progress of an incoming or outgoing FILE payload. */
    fun onFileUpdate(payloadId: Long, bytes: Long, status: FileUpdate) {
        when (_state.value.role) {
            TransferRole.SENDER -> if (payloadId == sending) {
                _state.update { it.copy(bytesDone = sentDone + bytes) }
                when (status) {
                    FileUpdate.SUCCESS -> {
                        sentDone += bytes
                        _state.update { it.copy(filesDone = it.filesDone + 1, bytesDone = sentDone) }
                        sendNext()
                    }
                    FileUpdate.FAILURE, FileUpdate.CANCELED -> {
                        _state.update { it.copy(failed = it.failed + "sending payload $payloadId") }
                        sendNext()
                    }
                    FileUpdate.IN_PROGRESS -> Unit
                }
            }
            TransferRole.RECEIVER -> {
                progress[payloadId] = bytes
                _state.update { it.copy(bytesDone = progress.values.sum()) }
                when (status) {
                    FileUpdate.SUCCESS -> {
                        succeeded += payloadId
                        if (payloadId in headers) install(payloadId)
                    }
                    FileUpdate.FAILURE, FileUpdate.CANCELED -> {
                        _state.update { it.copy(failed = it.failed + (headers[payloadId]?.path ?: "payload $payloadId")) }
                        wire.discardReceived(payloadId)
                        checkFinished()
                    }
                    FileUpdate.IN_PROGRESS -> Unit
                }
            }
            null -> Unit
        }
    }

    private fun onOffer(offer: PackMessage.Offer) {
        val want = offer.files.filter { known(it.path) && !store.has(it.path) }
        wanted += want.map { it.path }
        _state.update {
            it.copy(filesTotal = want.size, bytesTotal = want.sumOf { f -> f.size }, startedAt = clock(), finished = want.isEmpty())
        }
        wire.sendBytes(PackMessage.encode(PackMessage.Want(want.map { it.path })))
    }

    private fun onWant(want: PackMessage.Want) {
        val mine = store.offer().associateBy { it.path }
        val files = want.paths.mapNotNull { mine[it] }
        queue.clear()
        queue += files
        _state.update {
            it.copy(filesTotal = files.size, bytesTotal = files.sumOf { f -> f.size }, startedAt = clock(), finished = files.isEmpty())
        }
        sendNext()
    }

    private fun sendNext() {
        sending = null
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            val id = wire.sendFile(next.path)
            if (id == null) {
                _state.update { it.copy(failed = it.failed + next.path) }
                continue
            }
            sending = id
            wire.sendBytes(PackMessage.encode(PackMessage.FileHeader(id, next.path, next.size)))
            return
        }
        wire.sendBytes(PackMessage.encode(PackMessage.Finished))
        _state.update { it.copy(finished = true) }
    }

    private fun install(payloadId: Long) {
        val header = headers[payloadId] ?: return
        succeeded.remove(payloadId)
        if (header.path !in wanted) {
            wire.discardReceived(payloadId)
            return
        }
        val input = wire.openReceived(payloadId)
        scope.launch {
            val ok = input != null && input.use { store.install(header.path, it) }
            wire.discardReceived(payloadId)
            _state.update {
                if (ok) it.copy(filesDone = it.filesDone + 1) else it.copy(failed = it.failed + header.path)
            }
            checkFinished()
        }
    }

    private fun checkFinished() {
        val s = _state.value
        if (s.filesDone + s.failed.size >= s.filesTotal) _state.update { it.copy(finished = true) }
    }

    private fun reset() {
        queue.clear()
        sending = null
        sentDone = 0
        headers.clear()
        succeeded.clear()
        wanted.clear()
        progress.clear()
    }
}
