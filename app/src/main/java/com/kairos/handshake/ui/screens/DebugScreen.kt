package com.kairos.handshake.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.kairos.handshake.audio.VoiceStore
import com.kairos.handshake.listen.ListenService
import com.kairos.handshake.listen.ListenStatus
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kairos.handshake.AppContainer
import com.kairos.handshake.ModelPaths
import com.kairos.handshake.R
import com.kairos.handshake.ui.theme.MonoSmall
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Identity, table roster with a test sender, live audio pipeline, link log, and model and database status. */
@Composable
fun DebugScreen(container: AppContainer, onBack: () -> Unit) {
    val table = container.table
    val state by table.state.collectAsStateWithLifecycle()
    val db = container.database
    val dealsFlow = remember { db.deals().observeCount() }
    val contactsFlow = remember { db.contacts().observeCount() }
    val deals by dealsFlow.collectAsStateWithLifecycle(initialValue = 0)
    val contacts by contactsFlow.collectAsStateWithLifecycle(initialValue = 0)
    val identity = container.identity
    val myId = identity.deviceId
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val time = remember { SimpleDateFormat("HH:mm:ss", Locale.ROOT) }
    val context = LocalContext.current
    val listen by container.listen.state.collectAsStateWithLifecycle()
    val threshold by container.voice.threshold.collectAsStateWithLifecycle()
    val voiceFlow = remember { db.voice().observeCount() }
    val enrolled by voiceFlow.collectAsStateWithLifecycle(initialValue = 0)
    val extraction = container.extraction
    val lastExtraction by extraction.last.collectAsStateWithLifecycle()
    val extracting by extraction.busy.collectAsStateWithLifecycle()
    var testSentence by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val askListen = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasMic(context)) ListenService.start(context)
    }

    ScreenScaffold(title = stringResource(R.string.screen_debug)) {
        Text(
            stringResource(
                R.string.debug_identity,
                identity.name.orEmpty(),
                myId.take(8),
                stringResource(if (identity.strongBox) R.string.debug_yes else R.string.debug_no),
            ),
            style = MonoSmall,
        )
        Text(stringResource(R.string.debug_table, state.phase.name), style = MonoSmall)

        RosterList(state.roster, myId, state.hostId, state.linked, selected) { selected = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { selected?.let(table::sendTest) },
                enabled = selected != null && selected in state.linked,
            ) { Text(stringResource(R.string.debug_send_test)) }
            OutlinedButton(
                onClick = { table.pingSpeaking() },
                enabled = state.linked.isNotEmpty(),
            ) { Text(stringResource(R.string.debug_send_speaking)) }
        }

        HorizontalDivider()
        Text(stringResource(R.string.debug_audio), style = MaterialTheme.typography.titleMedium)
        val yes = stringResource(R.string.debug_yes)
        val no = stringResource(R.string.debug_no)
        val none = stringResource(R.string.debug_none)
        Text(stringResource(R.string.debug_enrolled, if (enrolled > 0) yes else no), style = MonoSmall)
        Text(
            stringResource(R.string.debug_audio_status, listen.status.name, if (listen.vadSpeaking) yes else no, listen.level),
            style = MonoSmall,
        )
        Text(
            stringResource(
                R.string.debug_speaker,
                listen.lastScore?.let { String.format(Locale.ROOT, "%.3f", it) } ?: none,
                listen.lastDecision?.name ?: none,
            ),
            style = MonoSmall,
        )
        Text(stringResource(R.string.debug_threshold, threshold), style = MonoSmall)
        // value, steps (0 = continuous), range
        val slider = rememberSliderState(threshold, 0, VoiceStore.MIN_THRESHOLD..VoiceStore.MAX_THRESHOLD)
        Slider(slider, { value ->
            slider.value = value
            container.voice.setThreshold(value)
        })
        Text(stringResource(R.string.debug_asr_text, listen.lastText ?: none), style = MonoSmall)
        Text(
            stringResource(R.string.debug_latency, listen.segmentMs, listen.speakerMs, listen.asrMs, listen.endToTextMs),
            style = MonoSmall,
        )
        Text(stringResource(R.string.debug_counts, listen.kept, listen.dropped), style = MonoSmall)
        listen.problem?.let { Text("${it.name} ${listen.detail.orEmpty()}", style = MonoSmall, color = MaterialTheme.colorScheme.error) }
        if (listen.status == ListenStatus.IDLE || listen.status == ListenStatus.PAUSED) {
            OutlinedButton(onClick = {
                if (hasMic(context)) ListenService.start(context) else askListen.launch(listenPermissions())
            }) { Text(stringResource(R.string.debug_listen_start)) }
        } else {
            OutlinedButton(onClick = { ListenService.stop(context) }) { Text(stringResource(R.string.debug_listen_stop)) }
        }

        HorizontalDivider()
        Text(stringResource(R.string.debug_extract), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.debug_extract_llm_model, if (container.llm.available) yes else no),
            style = MonoSmall,
        )
        OutlinedTextField(
            value = testSentence,
            onValueChange = { testSentence = it },
            label = { Text(stringResource(R.string.debug_extract_input)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = { scope.launch { extraction.submit(testSentence) } },
            enabled = testSentence.isNotBlank() && !extracting,
        ) { Text(stringResource(if (extracting) R.string.debug_extract_running else R.string.debug_extract_run)) }
        lastExtraction?.let { x ->
            Text(stringResource(R.string.debug_extract_sentence, x.sentence), style = MonoSmall)
            Text(stringResource(R.string.debug_extract_rule, x.rules.decision.name, x.rules.phrase ?: none), style = MonoSmall)
            x.fields?.let { f ->
                Text(stringResource(R.string.debug_extract_fields, f.owner, f.item, f.duePhrase ?: none), style = MonoSmall)
                Text(
                    stringResource(
                        R.string.debug_extract_due,
                        f.due?.at?.toString() ?: none,
                        if (f.due?.clockTime == true) yes else no,
                        f.source.name,
                    ),
                    style = MonoSmall,
                )
            }
            Text(stringResource(R.string.debug_extract_latency, x.llmMs, x.totalMs), style = MonoSmall)
        }

        HorizontalDivider()
        Text(stringResource(R.string.debug_log), style = MaterialTheme.typography.titleMedium)
        state.log.forEach { line ->
            Text("${time.format(Date(line.ts))}  ${line.text}", style = MonoSmall)
        }

        HorizontalDivider()
        Text(stringResource(R.string.debug_db_counts, deals, contacts), style = MonoSmall)
        Text(stringResource(R.string.debug_model_dir, container.modelDir.absolutePath), style = MonoSmall)
        ModelPaths.all.forEach { rel ->
            val present = ModelPaths.file(container.filesDir, rel).isFile
            val line = if (present) R.string.debug_model_present else R.string.debug_model_missing
            Text(stringResource(line, rel), style = MonoSmall)
        }
        SecondaryAction(stringResource(R.string.action_back), onBack)
    }
}
