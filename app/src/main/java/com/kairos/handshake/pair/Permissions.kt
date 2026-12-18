package com.kairos.handshake.pair

import android.Manifest
import android.os.Build

/** Runtime permissions Nearby Connections needs before it will advertise or discover. */
object LinkPermissions {
    private const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    private const val API_LOCAL_NETWORK = 37

    fun required(): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    /** Asked for, but not required: without it Nearby falls back to Bluetooth only. */
    fun optional(): List<String> =
        if (Build.VERSION.SDK_INT >= API_LOCAL_NETWORK) listOf(ACCESS_LOCAL_NETWORK) else emptyList()
}
