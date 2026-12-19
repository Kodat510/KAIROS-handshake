package com.kairos.handshake.pair

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.kairos.handshake.link.RadioMode

/** One thing a phone needs before Nearby can find and link other phones. */
enum class ReadyItem {
    BLUETOOTH,
    WIFI,
    LOCATION_PERMISSION,
    LOCATION_ON,
    BLUETOOTH_PERMISSIONS,
    NEARBY_WIFI_PERMISSION,
    LOCAL_NETWORK_PERMISSION,
    NOTIFICATIONS,
    PLAY_SERVICES,
}

data class ReadyCheck(
    val item: ReadyItem,
    val ok: Boolean,
    /** Required items block Start table and Join table until they pass. */
    val required: Boolean,
    /** Runtime permissions the fix asks for; empty when the fix opens a settings screen. */
    val permissions: List<String> = emptyList(),
    val detail: String? = null,
)

/** The checks for this Android version and radio mode, read fresh on every call. */
object LinkReadiness {
    private const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    private const val API_LOCAL_NETWORK = 37

    fun check(context: Context, mode: RadioMode): List<ReadyCheck> = buildList {
        val auto = mode == RadioMode.AUTO
        fun granted(permission: String) =
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

        val bluetooth = context.getSystemService(BluetoothManager::class.java)?.adapter
        add(ReadyCheck(ReadyItem.BLUETOOTH, ok = bluetooth?.isEnabled == true, required = true))

        // Only the Wi-Fi radio: no network is joined. Auto mode uses it; Bluetooth only does not.
        val wifi = context.getSystemService(WifiManager::class.java)
        add(ReadyCheck(ReadyItem.WIFI, ok = wifi?.isWifiEnabled == true, required = auto))

        // Android 10 to 12: Nearby needs location for Bluetooth scanning.
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            val fine = Manifest.permission.ACCESS_FINE_LOCATION
            add(ReadyCheck(ReadyItem.LOCATION_PERMISSION, ok = granted(fine), required = true, permissions = listOf(fine)))
            val location = context.getSystemService(LocationManager::class.java)
            add(ReadyCheck(ReadyItem.LOCATION_ON, ok = location?.isLocationEnabled == true, required = true))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val bt = listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
            add(ReadyCheck(ReadyItem.BLUETOOTH_PERMISSIONS, ok = bt.all(::granted), required = true, permissions = bt))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val nearby = Manifest.permission.NEARBY_WIFI_DEVICES
            add(ReadyCheck(ReadyItem.NEARBY_WIFI_PERMISSION, ok = granted(nearby), required = true, permissions = listOf(nearby)))
            // Not needed to link; without it deal and reminder alerts stay silent.
            val notify = Manifest.permission.POST_NOTIFICATIONS
            add(ReadyCheck(ReadyItem.NOTIFICATIONS, ok = granted(notify), required = false, permissions = listOf(notify)))
        }
        if (Build.VERSION.SDK_INT >= API_LOCAL_NETWORK) {
            add(
                ReadyCheck(
                    ReadyItem.LOCAL_NETWORK_PERMISSION,
                    ok = granted(ACCESS_LOCAL_NETWORK),
                    required = auto,
                    permissions = listOf(ACCESS_LOCAL_NETWORK),
                ),
            )
        }

        // Nearby runs inside Google Play services; this compares it with the version our client library needs.
        val play = GoogleApiAvailability.getInstance()
        val code = play.isGooglePlayServicesAvailable(context)
        add(
            ReadyCheck(
                ReadyItem.PLAY_SERVICES,
                ok = code == ConnectionResult.SUCCESS,
                required = true,
                detail = if (code == ConnectionResult.SUCCESS) null else play.getErrorString(code),
            ),
        )
    }

    fun ready(checks: List<ReadyCheck>): Boolean = checks.all { it.ok || !it.required }
}
