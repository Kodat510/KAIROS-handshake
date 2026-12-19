package com.kairos.handshake.link

import android.content.Context
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionOptions
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionType
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.google.android.gms.tasks.Task

/**
 * [LinkControl] over Google Nearby Connections with P2P_CLUSTER. Callbacks arrive on the main thread.
 *
 * Our payloads are a few hundred bytes, so Wi-Fi bandwidth is never needed. Every call uses
 * [ConnectionType.NON_DISRUPTIVE], so Nearby never drops or changes the phone's Wi-Fi network, and in
 * [RadioMode.BLUETOOTH_ONLY] the low-power options keep advertising, discovery and the link on Bluetooth
 * Low Energy with no upgrade. Every call result and callback goes to the link log with its status code.
 */
class NearbyLink(context: Context, private val radio: () -> RadioMode) : LinkControl {
    private val client = Nearby.getConnectionsClient(context)
    var events: LinkEvents? = null

    private val lowPower get() = radio() == RadioMode.BLUETOOTH_ONLY

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            val direction = if (info.isIncomingConnection) "incoming" else "outgoing"
            log("Connection initiated with ${info.endpointName} ($endpointId), $direction")
            events?.onConnectionInitiated(endpointId, info.endpointName)
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            log("Connection result $endpointId: ${describe(resolution.status.statusCode)}")
            if (resolution.status.isSuccess) {
                events?.onConnected(endpointId)
            } else {
                events?.onConnectionFailed(endpointId)
            }
        }

        override fun onDisconnected(endpointId: String) {
            log("Disconnected from $endpointId")
            events?.onDisconnected(endpointId)
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            payload.asBytes()?.let { events?.onBytes(endpointId, it) }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            log("Found endpoint ${info.endpointName} ($endpointId)")
            events?.onEndpointFound(endpointId, info.endpointName)
        }

        override fun onEndpointLost(endpointId: String) {
            log("Lost endpoint $endpointId")
            events?.onEndpointLost(endpointId)
        }
    }

    override fun startAdvertising(endpointName: String) {
        val options = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_CLUSTER)
            .setConnectionType(ConnectionType.NON_DISRUPTIVE)
            .setLowPower(lowPower)
            .build()
        client.startAdvertising(endpointName, TableSession.SERVICE_ID, lifecycle, options)
            .report("Advertise as $endpointName (${radio().name})")
    }

    override fun startDiscovery() {
        val options = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_CLUSTER)
            .setLowPower(lowPower)
            .build()
        client.startDiscovery(TableSession.SERVICE_ID, discovery, options).report("Discover (${radio().name})")
    }

    override fun stopDiscovery() {
        client.stopDiscovery()
        log("Discovery stopped")
    }

    override fun requestConnection(localEndpointName: String, endpointId: String) {
        val options = ConnectionOptions.Builder()
            .setConnectionType(ConnectionType.NON_DISRUPTIVE)
            .setLowPower(lowPower)
            .build()
        client.requestConnection(localEndpointName, endpointId, lifecycle, options)
            .addOnSuccessListener { log("Request connection to $endpointId: ${describe(ConnectionsStatusCodes.STATUS_OK)}") }
            .addOnFailureListener {
                log("Request connection to $endpointId: ${describe(it)}")
                // Already linked at the radio level: the lifecycle callback reports the result.
                if ((it as? ApiException)?.statusCode == ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT) {
                    return@addOnFailureListener
                }
                events?.onConnectionFailed(endpointId)
            }
    }

    override fun acceptConnection(endpointId: String) {
        client.acceptConnection(endpointId, payloads).report("Accept $endpointId")
    }

    override fun rejectConnection(endpointId: String) {
        client.rejectConnection(endpointId).report("Reject $endpointId")
    }

    override fun disconnect(endpointId: String) {
        client.disconnectFromEndpoint(endpointId)
        log("Disconnect $endpointId")
    }

    override fun stopAll() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        log("Nearby stopped")
    }

    override fun send(endpointId: String, bytes: ByteArray) {
        // Only failures: a success line for every message would flood the log.
        client.sendPayload(endpointId, Payload.fromBytes(bytes))
            .addOnFailureListener { log("Send to $endpointId: ${describe(it)}") }
    }

    private fun Task<Void>.report(what: String) {
        addOnSuccessListener { log("$what: ${describe(ConnectionsStatusCodes.STATUS_OK)}") }
        addOnFailureListener { log("$what: ${describe(it)}") }
    }

    private fun log(text: String) {
        events?.onLinkLog(text)
    }

    companion object {
        fun describe(error: Exception): String =
            (error as? ApiException)?.let { describe(it.statusCode) } ?: "${error::class.simpleName}: ${error.message}"

        fun describe(code: Int): String = "${ConnectionsStatusCodes.getStatusCodeString(code)} ($code)"
    }
}
