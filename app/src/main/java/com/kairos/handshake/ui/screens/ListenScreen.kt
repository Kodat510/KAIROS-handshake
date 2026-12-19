package com.kairos.handshake.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kairos.handshake.R
import com.kairos.handshake.listen.ListenPipeline
import com.kairos.handshake.listen.ListenProblem
import com.kairos.handshake.listen.ListenService
import com.kairos.handshake.listen.ListenState
import com.kairos.handshake.listen.ListenStatus
import com.kairos.handshake.listen.SegmentDecision
import kotlinx.coroutines.delay

private const val LEVEL_SCALE = 8f
private const val RECENT_MS = 3_000L
private const val TICK_MS = 500L
private const val DIMMED = 0.35f

/** Permissions to ask before listening: the microphone, and notifications for the ongoing notice. */
internal fun listenPermissions(): Array<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

internal fun hasMic(context: Context) =
    context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

@Composable
fun ListenScreen(pipeline: ListenPipeline, onEnroll: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by pipeline.state.collectAsStateWithLifecycle()
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasMic(context)) ListenService.start(context)
    }
    val start = { if (hasMic(context)) ListenService.start(context) else ask.launch(listenPermissions()) }

    // Arriving here is the user's Start tap.
    LaunchedEffect(Unit) { if (state.status == ListenStatus.IDLE) start() }

    ScreenScaffold(title = stringResource(R.string.screen_listen)) {
        Text(statusText(state), style = MaterialTheme.typography.bodyLarge)

        val recent = now - state.lastDecisionAt < RECENT_MS
        val mine = recent && state.lastDecision == SegmentDecision.KEPT
        val other = recent && state.lastDecision != null && state.lastDecision != SegmentDecision.KEPT
        Text(stringResource(R.string.listen_you), style = MaterialTheme.typography.titleMedium)
        LinearProgressIndicator(
            progress = { if (state.status == ListenStatus.LISTENING) (state.level * LEVEL_SCALE).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth().alpha(if (mine || state.vadSpeaking) 1f else DIMMED),
        )
        Text(
            stringResource(R.string.listen_other),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alpha(if (other) 1f else DIMMED),
        )

        when (state.status) {
            ListenStatus.LISTENING, ListenStatus.LOADING ->
                PrimaryAction(stringResource(R.string.listen_pause)) { ListenService.pause(context) }
            ListenStatus.PAUSED, ListenStatus.IDLE ->
                PrimaryAction(stringResource(if (state.status == ListenStatus.PAUSED) R.string.listen_resume else R.string.action_start), onClick = start)
        }
        if (state.problem == ListenProblem.NOT_ENROLLED) SecondaryAction(stringResource(R.string.screen_enroll), onEnroll)
        SecondaryAction(stringResource(R.string.action_stop)) {
            ListenService.stop(context)
            onBack()
        }
    }
}

@Composable
private fun statusText(state: ListenState): String = when (state.problem) {
    ListenProblem.MODELS_MISSING -> stringResource(R.string.listen_problem_models, state.detail.orEmpty())
    ListenProblem.NOT_ENROLLED -> stringResource(R.string.listen_problem_enroll)
    ListenProblem.MIC_DENIED -> stringResource(R.string.listen_problem_mic)
    ListenProblem.FAILED -> stringResource(R.string.listen_problem_failed, state.detail.orEmpty())
    null -> when (state.status) {
        ListenStatus.LOADING -> stringResource(R.string.listen_loading)
        ListenStatus.LISTENING -> stringResource(R.string.listen_status_on)
        ListenStatus.PAUSED -> stringResource(R.string.listen_status_paused)
        ListenStatus.IDLE -> stringResource(R.string.listen_status_idle)
    }
}
