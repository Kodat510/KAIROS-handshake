package com.kairos.handshake.ui.screens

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
import android.Manifest
import com.kairos.handshake.R
import com.kairos.handshake.link.Phase
import com.kairos.handshake.link.TableSession
import com.kairos.handshake.pair.LinkPermissions
import com.kairos.handshake.pair.QrScanner
import com.kairos.handshake.pair.TableInvite
import com.kairos.handshake.pair.qrBitmap
import com.kairos.handshake.ui.theme.MonoSmall

private const val QR_SIZE_PX = 720
private const val JOIN_LOG_LINES = 6

@Composable
fun TableScreen(table: TableSession, myId: String, onContinue: () -> Unit) {
    val state by table.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val invalidCode = stringResource(R.string.table_scan_invalid)
    var scanning by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var pendingJoin by rememberSaveable { mutableStateOf(false) }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val required = LinkPermissions.required() + if (pendingJoin) listOf(Manifest.permission.CAMERA) else emptyList()
        denied = required.any { result[it] == false }
        if (!denied) {
            if (pendingJoin) scanning = true else table.startTable()
        }
    }
    fun ask(join: Boolean) {
        pendingJoin = join
        val camera = if (join) listOf(Manifest.permission.CAMERA) else emptyList()
        permissions.launch((LinkPermissions.required() + LinkPermissions.optional() + camera).toTypedArray())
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
                Text(stringResource(R.string.table_intro), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.table_radio_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (denied) {
                    Text(stringResource(R.string.table_permissions_needed), color = MaterialTheme.colorScheme.error)
                }
                PrimaryAction(stringResource(R.string.table_start)) { ask(join = false) }
                SecondaryAction(stringResource(R.string.table_join)) { ask(join = true) }
                SecondaryAction(stringResource(R.string.action_back), onContinue)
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
                        Text(
                            stringResource(R.string.table_radio_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // What the link is doing, so a stuck join explains itself.
                        state.log.take(JOIN_LOG_LINES).forEach { Text(it.text, style = MonoSmall) }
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
            }
        }
    }
}
