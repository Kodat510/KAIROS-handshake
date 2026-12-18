package com.kairos.handshake.link

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy

/** [LinkControl] over Google Nearby Connections with P2P_CLUSTER. Callbacks arrive on the main thread. */
class NearbyLink(context: Context) : LinkControl {
    private val client = Nearby.getConnectionsClient(context)
    var events: LinkEvents? = null

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            events?.onConnectionInitiated(endpointId, info.endpointName)
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            if (resolution.status.isSuccess) events?.onConnected(endpointId) else events?.onConnectionFailed(endpointId)
        }

        override fun onDisconnected(endpointId: String) {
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
            events?.onEndpointFound(endpointId, info.endpointName)
        }

        override fun onEndpointLost(endpointId: String) {
            events?.onEndpointLost(endpointId)
        }
    }

    override fun startAdvertising(endpointName: String) {
        val options = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        client.startAdvertising(endpointName, TableSession.SERVICE_ID, lifecycle, options)
            .addOnFailureListener { events?.onLinkError("Advertising failed: ${it.message}") }
    }

    override fun startDiscovery() {
        val options = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        client.startDiscovery(TableSession.SERVICE_ID, discovery, options)
            .addOnFailureListener { events?.onLinkError("Discovery failed: ${it.message}") }
    }

    override fun requestConnection(localEndpointName: String, endpointId: String) {
        client.requestConnection(localEndpointName, endpointId, lifecycle)
            .addOnFailureListener {
                events?.onLinkError("Connection request failed: ${it.message}")
                events?.onConnectionFailed(endpointId)
            }
    }

    override fun acceptConnection(endpointId: String) {
        client.acceptConnection(endpointId, payloads)
    }

    override fun rejectConnection(endpointId: String) {
        client.rejectConnection(endpointId)
    }

    override fun disconnect(endpointId: String) = client.disconnectFromEndpoint(endpointId)

    override fun stopAll() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
    }

    override fun send(endpointId: String, bytes: ByteArray) {
        client.sendPayload(endpointId, Payload.fromBytes(bytes))
            .addOnFailureListener { events?.onLinkError("Send failed: ${it.message}") }
    }
}
