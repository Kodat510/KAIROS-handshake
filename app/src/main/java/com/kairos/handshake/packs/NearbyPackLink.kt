package com.kairos.handshake.packs

import android.content.Context
import android.net.Uri
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionOptions
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionType
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.kairos.handshake.link.NearbyLink
import kotlinx.coroutines.CoroutineScope
import java.io.File
import java.io.InputStream

/**
 * Pack transfer over its own Nearby connection, separate from the table link: P2P_POINT_TO_POINT, and
 * ConnectionType.DISRUPTIVE so Nearby may move this one connection to Wi-Fi for bandwidth (a 300 MB file
 * over Bluetooth would take most of an hour). Start it only when no table or radio test is running.
 * Senders advertise `PK.<short id>`; a receiver connects to the first sender it finds.
 * Only file lists and model files travel here; every file is checked against the catalogue on arrival.
 */
class NearbyPackLink(
    private val context: Context,
    store: PackStore,
    scope: CoroutineScope,
    private val shortId: () -> String,
) : PackWire {
    private val client = Nearby.getConnectionsClient(context)
    val transfer = PackTransfer(this, store, scope)
    private val modelFile: (String) -> File = store::fileOf
    private var endpoint: String? = null
    private val received = HashMap<Long, Payload>()

    /** Lines for the screen, newest first. */
    var onLog: (String) -> Unit = {}

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> payload.asBytes()?.let(transfer::onBytes)
                Payload.Type.FILE -> received[payload.id] = payload
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val status = when (update.status) {
                PayloadTransferUpdate.Status.SUCCESS -> FileUpdate.SUCCESS
                PayloadTransferUpdate.Status.FAILURE -> FileUpdate.FAILURE
                PayloadTransferUpdate.Status.CANCELED -> FileUpdate.CANCELED
                else -> FileUpdate.IN_PROGRESS
            }
            // BYTES payloads report updates too. Incoming files are known from onPayloadReceived; outgoing
            // updates for anything but the file being sent are ignored by the transfer.
            val isFile = update.payloadId in received || transfer.state.value.role == TransferRole.SENDER
            if (isFile) transfer.onFileUpdate(update.payloadId, update.bytesTransferred, status)
        }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (info.endpointName.startsWith(PREFIX)) client.acceptConnection(endpointId, payloads) else client.rejectConnection(endpointId)
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            onLog("Connection $endpointId: ${NearbyLink.describe(resolution.status.statusCode)}")
            if (resolution.status.isSuccess) {
                endpoint = endpointId
                client.stopAdvertising()
                client.stopDiscovery()
                transfer.onConnected()
            }
        }

        override fun onDisconnected(endpointId: String) {
            onLog("Disconnected")
            if (endpointId == endpoint) endpoint = null
            transfer.onDisconnected()
        }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (!info.endpointName.startsWith(PREFIX) || endpoint != null) return
            onLog("Found ${info.endpointName}, connecting")
            client.stopDiscovery()
            val options = ConnectionOptions.Builder().setConnectionType(ConnectionType.DISRUPTIVE).build()
            client.requestConnection(PREFIX + shortId(), endpointId, lifecycle, options)
                .addOnFailureListener { onLog("Request failed: ${NearbyLink.describe(it)}") }
        }

        override fun onEndpointLost(endpointId: String) = Unit
    }

    fun share() {
        stopRadio()
        transfer.start(TransferRole.SENDER)
        val options = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_POINT_TO_POINT)
            .setConnectionType(ConnectionType.DISRUPTIVE)
            .build()
        client.startAdvertising(PREFIX + shortId(), SERVICE_ID, lifecycle, options)
            .addOnSuccessListener { onLog("Sharing packs. Waiting for a phone.") }
            .addOnFailureListener { onLog("Could not share: ${NearbyLink.describe(it)}") }
    }

    fun receive() {
        stopRadio()
        transfer.start(TransferRole.RECEIVER)
        val options = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        client.startDiscovery(SERVICE_ID, discovery, options)
            .addOnSuccessListener { onLog("Looking for a phone that shares packs") }
            .addOnFailureListener { onLog("Could not look: ${NearbyLink.describe(it)}") }
    }

    /** Ends any transfer and frees the radio. */
    fun stop() {
        stopRadio()
        transfer.end()
    }

    private fun stopRadio() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        endpoint = null
        received.values.forEach { discard(it) }
        received.clear()
    }

    override fun sendBytes(bytes: ByteArray) {
        val to = endpoint ?: return
        client.sendPayload(to, Payload.fromBytes(bytes))
    }

    override fun sendFile(path: String): Long? {
        val to = endpoint ?: return null
        val payload = runCatching { Payload.fromFile(modelFile(path)) }.getOrNull() ?: return null
        payload.setSensitive(true)
        client.sendPayload(to, payload).addOnFailureListener { onLog("Send $path: ${NearbyLink.describe(it)}") }
        return payload.id
    }

    override fun openReceived(payloadId: Long): InputStream? {
        val file = received[payloadId]?.asFile() ?: return null
        file.asUri()?.let { uri -> return context.contentResolver.openInputStream(uri) }
        return file.asParcelFileDescriptor()?.let { android.os.ParcelFileDescriptor.AutoCloseInputStream(it) }
    }

    override fun discardReceived(payloadId: Long) {
        received.remove(payloadId)?.let(::discard)
    }

    private fun discard(payload: Payload) {
        val uri: Uri = payload.asFile()?.asUri() ?: return
        runCatching {
            if (uri.scheme == "file") uri.path?.let { File(it).delete() } else context.contentResolver.delete(uri, null, null)
        }
    }

    private companion object {
        const val PREFIX = "PK."
        const val SERVICE_ID = "com.kairos.handshake.packs"
    }
}
