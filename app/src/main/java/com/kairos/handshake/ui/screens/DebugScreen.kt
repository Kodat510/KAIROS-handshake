package com.kairos.handshake.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

/** Identity, table roster with a test sender, link log, and model and database status. */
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
