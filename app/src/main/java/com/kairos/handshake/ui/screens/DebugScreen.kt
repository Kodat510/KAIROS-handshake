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
import android.os.Build
import androidx.compose.material3.FilterChip
import com.kairos.handshake.AppContainer
import com.kairos.handshake.BuildConfig
import com.kairos.handshake.haptics.Pattern
import com.kairos.handshake.link.Phase
import com.kairos.handshake.link.RadioMode
import com.kairos.handshake.pair.LinkReadiness
import com.kairos.handshake.ModelPaths
import com.kairos.handshake.R
import com.kairos.handshake.ui.theme.MonoSmall
import java.util.Locale

private const val RADIO_LOG_LINES = 20

/** Build, identity, table roster with a test sender, live audio pipeline, link log, and model and database status. */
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

    val radio by container.linkSettings.radio.collectAsStateWithLifecycle()
    val radioTest by container.radioTest.state.collectAsStateWithLifecycle()
    val llmFailure by container.llm.failure.collectAsStateWithLifecycle()

    ScreenScaffold(title = stringResource(R.string.screen_debug)) {
        val yes = stringResource(R.string.debug_yes)
        val no = stringResource(R.string.debug_no)
        val none = stringResource(R.string.debug_none)
        // Which build this phone runs: compare versionCode and build time across the phones.
        Text(
            stringResource(
                R.string.debug_build,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
                BuildConfig.BUILD_TIME,
                Build.VERSION.RELEASE,
                Build.VERSION.SDK_INT,
            ),
            style = MonoSmall,
        )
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
        Text(stringResource(R.string.debug_radio), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RadioMode.entries.forEach { mode ->
                FilterChip(
                    selected = radio == mode,
                    onClick = { container.linkSettings.setRadio(mode) },
                    label = { Text(stringResource(radioLabel(mode))) },
                )
            }
        }
        Text(stringResource(R.string.debug_radio_applies), style = MonoSmall)
        Text(stringResource(R.string.debug_radio_test_help), style = MonoSmall)
        if (radioTest.running) {
            Text(
                stringResource(
                    R.string.debug_radio_test_status,
                    radioTest.peer ?: none,
                    if (radioTest.connected) yes else no,
                    radioTest.pings,
                    radioTest.lastRttMs?.toString() ?: none,
                ),
                style = MonoSmall,
            )
            OutlinedButton(onClick = container::stopRadioTest) { Text(stringResource(R.string.debug_radio_test_stop)) }
        } else {
            val checks = rememberLinkReadiness(radio)
            OutlinedButton(
                onClick = container::startRadioTest,
                enabled = state.phase == Phase.IDLE && LinkReadiness.ready(checks),
            ) { Text(stringResource(R.string.debug_radio_test_start)) }
            if (state.phase != Phase.IDLE) Text(stringResource(R.string.debug_radio_test_leave), style = MonoSmall)
            if (!LinkReadiness.ready(checks)) Text(stringResource(R.string.debug_radio_test_not_ready), style = MonoSmall)
        }
        if (radioTest.log.isNotEmpty()) {
            LinkLogView(stringResource(R.string.debug_radio_test_log), radioTest.log, radio, RADIO_LOG_LINES)
        }

        HorizontalDivider()
        Text(stringResource(R.string.debug_haptics), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(
                if (container.haptics.usesPrimitives) R.string.debug_haptics_primitives else R.string.debug_haptics_waveform,
            ),
            style = MonoSmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pattern.entries.forEach { p ->
                OutlinedButton(onClick = { container.haptics.play(p) }) { Text(p.name) }
            }
        }

        HorizontalDivider()
        Text(stringResource(R.string.debug_audio), style = MaterialTheme.typography.titleMedium)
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
        llmFailure?.let {
            Text(stringResource(R.string.debug_extract_llm_failed, it), style = MonoSmall, color = MaterialTheme.colorScheme.error)
        }
        if (!container.llm.available) Text(stringResource(R.string.debug_extract_rules_only), style = MonoSmall)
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
        SelfTestSection(container)

        HorizontalDivider()
        LinkLogView(stringResource(R.string.debug_log), state.log, radio)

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

@Composable
private fun SelfTestSection(container: AppContainer) {
    val test by container.selfTest.state.collectAsStateWithLifecycle()
    Text(stringResource(R.string.debug_selftest), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.debug_selftest_help), style = MonoSmall)
    OutlinedButton(onClick = { container.scope.launch { container.selfTest.run() } }, enabled = !test.running) {
        Text(stringResource(if (test.running) R.string.debug_selftest_running else R.string.debug_selftest_run))
    }
    if (test.total > 0) {
        Text(
            stringResource(R.string.debug_selftest_summary, test.results.count { it.pass }, test.results.size, test.done, test.total),
            style = MonoSmall,
        )
    }
    if (test.skipped.isNotEmpty()) Text(stringResource(R.string.debug_selftest_skipped, test.skipped.joinToString()), style = MonoSmall)
    test.results.forEach { r ->
        Text(
            stringResource(
                R.string.debug_selftest_line,
                if (r.pass) stringResource(R.string.debug_selftest_pass) else stringResource(R.string.debug_selftest_fail),
                r.clip, r.heard, r.item ?: "-", r.asrMs,
            ),
            style = MonoSmall,
            color = if (r.pass) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
        )
    }
}
