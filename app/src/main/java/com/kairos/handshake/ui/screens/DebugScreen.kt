package com.kairos.handshake.ui.screens

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kairos.handshake.AppContainer
import com.kairos.handshake.ModelPaths
import com.kairos.handshake.R
import com.kairos.handshake.ui.theme.MonoSmall

/** M0: proves Room opens and shows where models are expected. Live pipeline stats come in M2 and M3. */
@Composable
fun DebugScreen(container: AppContainer, onBack: () -> Unit) {
    val db = container.database
    val dealsFlow = remember { db.deals().observeCount() }
    val contactsFlow = remember { db.contacts().observeCount() }
    val deals by dealsFlow.collectAsStateWithLifecycle(initialValue = 0)
    val contacts by contactsFlow.collectAsStateWithLifecycle(initialValue = 0)
    val modelDir = container.modelDir

    ScreenScaffold(title = stringResource(R.string.screen_debug)) {
        Text(stringResource(R.string.debug_db_counts, deals, contacts), style = MonoSmall)
        Text(stringResource(R.string.debug_model_dir, modelDir.absolutePath), style = MonoSmall)
        ModelPaths.all.forEach { rel ->
            val present = ModelPaths.file(container.filesDir, rel).isFile
            val line = if (present) R.string.debug_model_present else R.string.debug_model_missing
            Text(stringResource(line, rel), style = MonoSmall)
        }
        SecondaryAction(stringResource(R.string.action_back), onBack)
    }
}
