package com.kairos.handshake.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kairos.handshake.R
import com.kairos.handshake.link.Phase
import com.kairos.handshake.link.TableSession

@Composable
fun HomeScreen(
    table: TableSession,
    onStart: () -> Unit,
    onTable: () -> Unit,
    onSampleDeal: () -> Unit,
    onSettings: () -> Unit,
) {
    val state by table.state.collectAsStateWithLifecycle()
    val atTable = state.phase == Phase.HOSTING || state.phase == Phase.JOINED

    ScreenScaffold(title = stringResource(R.string.screen_home)) {
        Text(
            if (atTable) {
                pluralStringResource(R.plurals.home_status_table, state.roster.size, state.roster.size)
            } else {
                stringResource(R.string.home_status_idle)
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.home_empty), style = MaterialTheme.typography.bodyLarge)
        Button(
            onClick = onStart,
            modifier = Modifier.fillMaxWidth().height(72.dp),
        ) {
            Text(stringResource(R.string.action_start), style = MaterialTheme.typography.headlineSmall)
        }
        SecondaryAction(stringResource(R.string.screen_table), onTable)
        SecondaryAction(stringResource(R.string.screen_deal_card), onSampleDeal)
        TextButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.screen_settings))
        }
    }
}
