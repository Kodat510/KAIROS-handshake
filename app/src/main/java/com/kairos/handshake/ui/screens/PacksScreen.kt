package com.kairos.handshake.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kairos.handshake.AppContainer
import com.kairos.handshake.Pack
import com.kairos.handshake.R
import com.kairos.handshake.link.Phase
import com.kairos.handshake.packs.PackStatus
import com.kairos.handshake.packs.TransferRole
import com.kairos.handshake.pair.qrBitmap
import com.kairos.handshake.ui.theme.MonoSmall
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MB = 1024.0 * 1024.0
private const val QR_PX = 480
private const val LOG_LINES = 6
const val RELEASE_URL = "https://github.com/Kodat510/KAIROS-handshake/releases/latest"

/** Which model packs are here, what each one enables, and the three ways to get the missing ones. */
@Composable
fun PacksScreen(container: AppContainer, onDone: () -> Unit) {
    val context = LocalContext.current
    val store = container.packs
    val status by store.status.collectAsStateWithLifecycle()
    val link = container.packLink
    val transfer by link.transfer.state.collectAsStateWithLifecycle()
    val table by container.table.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    var importDone by remember { mutableLongStateOf(0L) }
    var importTotal by remember { mutableLongStateOf(0L) }
    var importMessage by remember { mutableStateOf<String?>(null) }
    val log = remember { mutableStateListOf<String>() }
    link.onLog = { line -> log.add(0, line) }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val importedText = stringResource(R.string.packs_import_result)
    val importFailedText = stringResource(R.string.packs_import_failed)

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        importTotal = sizeOf(context, uri)
        importDone = 0
        importing = true
        importMessage = null
        scope.launch {
            val result = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input -> store.importZip(input) { importDone = it } }
            }.getOrNull()
            importing = false
            importMessage = if (result == null || result.installed.isEmpty()) importFailedText
            else String.format(importedText, result.installed.size, result.rejected.size)
        }
    }
    val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { link.receive() }

    ScreenScaffold(title = stringResource(R.string.packs_title)) {
        Text(stringResource(R.string.packs_intro), style = MaterialTheme.typography.bodyLarge)
        // Packs are optional: say so first, with the way on, before the list and the ways to get them.
        Text(stringResource(R.string.packs_optional), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        PrimaryAction(stringResource(R.string.action_continue), onClick = onDone)
        Pack.entries.forEach { pack -> PackRow(pack, status[pack] ?: PackStatus.MISSING) }

        HorizontalDivider()
        Text(stringResource(R.string.packs_nearby_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.packs_nearby_help), style = MaterialTheme.typography.bodyMedium)
        val idle = table.phase == Phase.IDLE
        if (!idle) Text(stringResource(R.string.packs_leave_table), color = MaterialTheme.colorScheme.error)
        if (transfer.role == null) {
            PrimaryAction(stringResource(R.string.packs_receive), enabled = idle) {
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
                    storage.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                } else {
                    link.receive()
                }
            }
            SecondaryAction(stringResource(R.string.packs_share)) { if (idle) link.share() }
        } else {
            TransferProgress(transfer, now)
            SecondaryAction(stringResource(if (transfer.finished) R.string.action_done else R.string.action_stop)) {
                link.stop()
            }
        }
        log.take(LOG_LINES).forEach { Text(it, style = MonoSmall) }

        HorizontalDivider()
        Text(stringResource(R.string.packs_file_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.packs_file_help), style = MaterialTheme.typography.bodyMedium)
        val qr = remember { qrBitmap(RELEASE_URL, QR_PX).asImageBitmap() }
        val qrLabel = stringResource(R.string.packs_qr_description)
        Image(
            bitmap = qr,
            contentDescription = null,
            modifier = Modifier.size(160.dp).background(Color.White).padding(8.dp).semantics { contentDescription = qrLabel },
        )
        Text(RELEASE_URL, style = MonoSmall)
        if (importing) {
            if (importTotal > 0) {
                LinearProgressIndicator(progress = { (importDone.toFloat() / importTotal).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Text(stringResource(R.string.packs_import_progress, importDone / MB))
        } else {
            PrimaryAction(stringResource(R.string.packs_import)) { pick.launch(arrayOf("application/zip", "application/octet-stream")) }
        }
        importMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

        HorizontalDivider()
        Text(stringResource(R.string.packs_adb_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.packs_adb_help), style = MaterialTheme.typography.bodyMedium)
        Text("scripts/push_models.sh --packs en,llm", style = MonoSmall)

        PrimaryAction(stringResource(R.string.action_continue), onClick = onDone)
    }
}

@Composable
private fun PackRow(pack: Pack, status: PackStatus) {
    val (name, enables) = packLabels(pack)
    val statusText = stringResource(
        when (status) {
            PackStatus.READY -> R.string.packs_status_ready
            PackStatus.PARTIAL -> R.string.packs_status_partial
            PackStatus.MISSING -> R.string.packs_status_missing
        },
    )
    val color = if (status == PackStatus.READY) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(name), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.packs_size, pack.approxMb), style = MaterialTheme.typography.bodyMedium)
            Text(statusText, color = color, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            stringResource(enables),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TransferProgress(t: com.kairos.handshake.packs.TransferState, now: Long) {
    Text(
        stringResource(
            when {
                t.finished -> R.string.packs_transfer_done
                !t.connected -> R.string.packs_transfer_waiting
                t.role == TransferRole.SENDER -> R.string.packs_transfer_sending
                else -> R.string.packs_transfer_receiving
            },
        ),
        style = MaterialTheme.typography.bodyLarge,
    )
    if (t.bytesTotal > 0) {
        LinearProgressIndicator(progress = { (t.bytesDone.toFloat() / t.bytesTotal).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        val left = t.secondsLeft(now)
        Text(
            stringResource(
                R.string.packs_transfer_stats,
                t.bytesDone / MB,
                t.bytesTotal / MB,
                t.bytesPerSecond(now) / MB,
                left?.let { "${it / 60} min ${it % 60} s" } ?: "-",
                t.filesDone,
                t.filesTotal,
            ),
            style = MonoSmall,
        )
    }
    if (t.failed.isNotEmpty()) {
        Text(stringResource(R.string.packs_transfer_failed, t.failed.joinToString()), color = MaterialTheme.colorScheme.error)
    }
}

private fun packLabels(pack: Pack): Pair<Int, Int> = when (pack) {
    Pack.CORE -> R.string.pack_core to R.string.pack_core_enables
    Pack.ENGLISH -> R.string.pack_en to R.string.pack_en_enables
    Pack.HINDI -> R.string.pack_hi to R.string.pack_hi_enables
    Pack.TAMIL -> R.string.pack_ta to R.string.pack_ta_enables
    Pack.KANNADA -> R.string.pack_kn to R.string.pack_kn_enables
    Pack.LLM -> R.string.pack_llm to R.string.pack_llm_enables
}

private fun sizeOf(context: android.content.Context, uri: Uri): Long =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
    } ?: 0L
