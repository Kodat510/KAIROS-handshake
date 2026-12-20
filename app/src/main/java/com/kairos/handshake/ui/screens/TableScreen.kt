package com.kairos.handshake.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kairos.handshake.R
import com.kairos.handshake.link.LinkSettings
import com.kairos.handshake.link.Phase
import com.kairos.handshake.link.RadioMode
import com.kairos.handshake.link.TableSession
import com.kairos.handshake.pair.LinkReadiness
import com.kairos.handshake.pair.QrScanner
import com.kairos.handshake.pair.TableInvite
import com.kairos.handshake.pair.qrBitmap

private const val QR_SIZE_PX = 720
private const val JOIN_LOG_LINES = 12

@Composable
fun TableScreen(table: TableSession, settings: LinkSettings, myId: String, onContinue: () -> Unit) {
    val state by table.state.collectAsStateWithLifecycle()
    val radio by settings.radio.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val invalidCode = stringResource(R.string.table_scan_invalid)
    var scanning by rememberSaveable { mutableStateOf(false) }
    var cameraDenied by rememberSaveable { mutableStateOf(false) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraDenied = !granted
        scanning = granted
    }
    fun join() {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            scanning = true
        } else {
            camera.launch(Manifest.permission.CAMERA)
        }
    }

    ScreenScaffold(title = stringResource(R.string.screen_table)) {
        when {
            scanning -> {
                Text(stringResource(R.string.table_scan_hint), style = MaterialTheme.typography.bodyLarge)
                QrScanner(
                    onText = { text ->
                        val invite = TableInvite.parse(text)
                        if (invite == null) {
                            Toast.makeText(context, invalidCode, Toast.LENGTH_SHORT).show()
                            false
                        } else {
                            scanning = false
                            table.join(invite)
                            true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                )
                SecondaryAction(stringResource(R.string.action_cancel)) { scanning = false }
            }

            state.phase == Phase.IDLE -> {
                val checks = rememberLinkReadiness(radio)
                val ready = LinkReadiness.ready(checks)
                Text(stringResource(R.string.table_intro), style = MaterialTheme.typography.bodyLarge)
                ReadyChecklist(checks)
                Text(
                    stringResource(R.string.table_radio_mode, stringResource(radioLabel(radio))),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (cameraDenied) {
                    Text(stringResource(R.string.table_camera_needed), color = MaterialTheme.colorScheme.error)
                }
                PrimaryAction(stringResource(R.string.table_start), enabled = ready) { table.startTable() }
                PrimaryAction(stringResource(R.string.table_join), enabled = ready) { join() }
                SecondaryAction(stringResource(R.string.table_later), onContinue)
                if (state.log.isNotEmpty()) {
                    LinkLogView(stringResource(R.string.table_last_log), state.log, radio, JOIN_LOG_LINES)
                }
            }

            else -> {
                when (state.phase) {
                    Phase.HOSTING -> {
                        Text(stringResource(R.string.table_hosting), style = MaterialTheme.typography.bodyLarge)
                        state.invite?.let { invite ->
                            val bitmap = remember(invite) { qrBitmap(invite.encode(), QR_SIZE_PX).asImageBitmap() }
                            Image(
                                bitmap = bitmap,
                                contentDescription = stringResource(R.string.table_qr_description),
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White).padding(8.dp),
                            )
                        }
                    }
                    Phase.JOINING -> {
                        Text(stringResource(R.string.table_joining, state.hostName.orEmpty()))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    else -> Text(
                        stringResource(R.string.table_joined, state.hostName.orEmpty()),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (state.phase != Phase.JOINING) {
                    RosterList(state.roster, myId, state.hostId, state.linked)
                    PrimaryAction(stringResource(R.string.action_continue), onClick = onContinue)
                }
                SecondaryAction(
                    stringResource(if (state.phase == Phase.HOSTING) R.string.table_end else R.string.table_leave),
                ) { table.leave() }
                // What the link is doing, so a stuck join explains itself and can be pasted into a report.
                LinkLogView(stringResource(R.string.table_log), state.log, radio, JOIN_LOG_LINES)
            }
        }
    }
}

fun radioLabel(mode: RadioMode): Int = when (mode) {
    RadioMode.AUTO -> R.string.radio_auto
    RadioMode.BLUETOOTH_ONLY -> R.string.radio_bluetooth_only
}
