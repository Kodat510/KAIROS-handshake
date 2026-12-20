package com.kairos.handshake.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.kairos.handshake.AppContainer
import com.kairos.handshake.R
import com.kairos.handshake.audio.Enroller
import com.kairos.handshake.audio.Voice
import com.kairos.handshake.listen.ListenService
import com.kairos.handshake.listen.ListenStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val SENTENCES = listOf(R.string.enroll_sentence_1, R.string.enroll_sentence_2, R.string.enroll_sentence_3)
private const val LEVEL_SCALE = 8f

/** The owner reads three short sentences; the averaged speaker embedding is saved. No audio is kept. */
@Composable
fun EnrollScreen(container: AppContainer, onContinue: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val embeddings = remember { mutableStateListOf<FloatArray>() }
    var recording by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }
    // A message resource, with the error detail for enroll_failed.
    var note by remember { mutableStateOf<Int?>(null) }
    var failure by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    var hadVoice by remember { mutableStateOf(false) }
    val missing = remember { container.models.missingForEnroll() }

    LaunchedEffect(Unit) { hadVoice = container.voice.owner() != null }

    fun record() {
        if (container.listen.state.value.status != ListenStatus.IDLE) ListenService.stop(context)
        recording = true
        note = null
        scope.launch {
            try {
                when (val result = container.enroller.record { level = it }) {
                    is Enroller.Result.Ok -> embeddings += result.embedding
                    Enroller.Result.TooShort -> note = R.string.enroll_too_short
                }
                if (embeddings.size == Enroller.SENTENCES) {
                    container.voice.save(Voice.average(embeddings), embeddings.size)
                    saved = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: e.javaClass.simpleName
                note = R.string.enroll_failed
            } finally {
                recording = false
                level = 0f
            }
        }
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) record() else note = R.string.enroll_mic_needed
    }

    ScreenScaffold(title = stringResource(R.string.screen_enroll)) {
        when {
            missing.isNotEmpty() -> Text(stringResource(R.string.enroll_models_missing), color = MaterialTheme.colorScheme.error)
            saved -> Text(stringResource(R.string.enroll_done), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            else -> {
                Text(stringResource(R.string.enroll_intro), style = MaterialTheme.typography.bodyLarge)
                if (hadVoice && embeddings.isEmpty()) {
                    Text(stringResource(R.string.enroll_already), style = MaterialTheme.typography.bodySmall)
                }
                val step = embeddings.size
                Text(
                    stringResource(R.string.enroll_step, step + 1, Enroller.SENTENCES),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(stringResource(SENTENCES[step]), style = MaterialTheme.typography.headlineSmall)
                LinearProgressIndicator(progress = { (level * LEVEL_SCALE).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                PrimaryAction(
                    stringResource(if (recording) R.string.enroll_recording else R.string.enroll_record),
                    enabled = !recording,
                ) {
                    val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (granted) record() else askMic.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        note?.let { Text(stringResource(it, failure), color = MaterialTheme.colorScheme.error) }
        val ready = saved || hadVoice || missing.isNotEmpty()
        PrimaryAction(stringResource(R.string.action_continue), enabled = !recording && ready, onClick = onContinue)
        // Teaching the voice can wait: listening asks for it, typed promises do not need it.
        if (!ready) SecondaryAction(stringResource(R.string.enroll_skip), onContinue)
        SecondaryAction(stringResource(R.string.action_back), onBack)
    }
}
