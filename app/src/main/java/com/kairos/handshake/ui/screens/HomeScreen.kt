package com.kairos.handshake.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kairos.handshake.R

@Composable
fun HomeScreen(
    onStart: () -> Unit,
    onPair: () -> Unit,
    onSampleDeal: () -> Unit,
    onSettings: () -> Unit,
) {
    ScreenScaffold(title = stringResource(R.string.screen_home)) {
        Text(
            stringResource(R.string.home_status_offline),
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
        SecondaryAction(stringResource(R.string.screen_pair), onPair)
        SecondaryAction(stringResource(R.string.screen_deal_card), onSampleDeal)
        TextButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.screen_settings))
        }
    }
}
