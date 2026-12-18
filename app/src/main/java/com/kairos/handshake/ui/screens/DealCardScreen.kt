package com.kairos.handshake.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kairos.handshake.R

/** Placeholder of the hero saffron card. Real content arrives in M4. */
@Composable
fun DealCardScreen(onDone: () -> Unit) {
    ScreenScaffold(title = stringResource(R.string.screen_deal_card)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(
                stringResource(R.string.placeholder_body),
                modifier = Modifier.padding(24.dp),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDone) { Text(stringResource(R.string.action_no)) }
            OutlinedButton(onClick = onDone) { Text(stringResource(R.string.action_fix)) }
            OutlinedButton(onClick = onDone) { Text(stringResource(R.string.action_yes)) }
        }
    }
}
