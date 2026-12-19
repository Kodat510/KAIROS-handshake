package com.kairos.handshake.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kairos.handshake.R
import com.kairos.handshake.link.RadioMode
import com.kairos.handshake.pair.LinkReadiness
import com.kairos.handshake.pair.ReadyCheck
import com.kairos.handshake.pair.ReadyItem
import kotlinx.coroutines.delay

private const val RECHECK_MS = 1_000L
private const val PLAY_SERVICES_PACKAGE = "com.google.android.gms"

/** The link checks, read again every second so quick settings changes show up at once. */
@Composable
fun rememberLinkReadiness(mode: RadioMode): List<ReadyCheck> {
    val context = LocalContext.current
    var checks by remember(mode) { mutableStateOf(LinkReadiness.check(context, mode)) }
    LaunchedEffect(mode) {
        while (true) {
            checks = LinkReadiness.check(context, mode)
            delay(RECHECK_MS)
        }
    }
    return checks
}

/** "Ready to link": one row per check, with a Fix button for each one that fails. */
@Composable
fun ReadyChecklist(checks: List<ReadyCheck>) {
    val context = LocalContext.current
    // A permission asked for once and still missing was denied for good: the fix opens app settings.
    var asked by rememberSaveable { mutableStateOf(setOf<String>()) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.ready_title), style = MaterialTheme.typography.titleMedium)
        checks.forEach { check ->
            ReadyRow(check) {
                if (check.permissions.isNotEmpty()) {
                    if (check.item.name in asked) {
                        open(context, appSettings(context.packageName))
                    } else {
                        asked = asked + check.item.name
                        request.launch(check.permissions.toTypedArray())
                    }
                } else {
                    fix(context, check.item)
                }
            }
        }
        if (!LinkReadiness.ready(checks)) {
            Text(stringResource(R.string.ready_blocked), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun ReadyRow(check: ReadyCheck, onFix: () -> Unit) {
    val (title, help) = labels(check.item)
    val status = when {
        check.ok -> stringResource(R.string.ready_ok)
        check.required -> stringResource(R.string.ready_needed)
        else -> stringResource(R.string.ready_optional)
    }
    val color = when {
        check.ok -> MaterialTheme.colorScheme.primary
        check.required -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("$status  ${stringResource(title)}", color = color, style = MaterialTheme.typography.bodyLarge)
            Text(
                listOfNotNull(stringResource(help), check.detail).joinToString(" "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!check.ok) OutlinedButton(onClick = onFix) { Text(stringResource(R.string.ready_fix)) }
    }
}

private fun labels(item: ReadyItem): Pair<Int, Int> = when (item) {
    ReadyItem.BLUETOOTH -> R.string.ready_bluetooth to R.string.ready_bluetooth_help
    ReadyItem.WIFI -> R.string.ready_wifi to R.string.ready_wifi_help
    ReadyItem.LOCATION_PERMISSION -> R.string.ready_location_permission to R.string.ready_location_permission_help
    ReadyItem.LOCATION_ON -> R.string.ready_location_on to R.string.ready_location_on_help
    ReadyItem.BLUETOOTH_PERMISSIONS -> R.string.ready_bt_permissions to R.string.ready_bt_permissions_help
    ReadyItem.NEARBY_WIFI_PERMISSION -> R.string.ready_nearby_wifi to R.string.ready_nearby_wifi_help
    ReadyItem.LOCAL_NETWORK_PERMISSION -> R.string.ready_local_network to R.string.ready_local_network_help
    ReadyItem.NOTIFICATIONS -> R.string.ready_notifications to R.string.ready_notifications_help
    ReadyItem.PLAY_SERVICES -> R.string.ready_play to R.string.ready_play_help
}

/** Fixes that are a settings screen rather than a permission prompt. */
private fun fix(context: Context, item: ReadyItem) {
    val intent = when (item) {
        // Shows the system "turn on Bluetooth" dialog; Bluetooth settings if that is refused.
        ReadyItem.BLUETOOTH -> Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
        ReadyItem.WIFI -> Intent(Settings.Panel.ACTION_WIFI)
        ReadyItem.LOCATION_ON -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        ReadyItem.PLAY_SERVICES -> appSettings(PLAY_SERVICES_PACKAGE)
        else -> appSettings(context.packageName)
    }
    val fallback = if (item == ReadyItem.BLUETOOTH) Intent(Settings.ACTION_BLUETOOTH_SETTINGS) else null
    open(context, intent, fallback)
}

private fun appSettings(packageName: String) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

private fun open(context: Context, intent: Intent, fallback: Intent? = null) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        fallback?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    } catch (e: SecurityException) {
        fallback?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
