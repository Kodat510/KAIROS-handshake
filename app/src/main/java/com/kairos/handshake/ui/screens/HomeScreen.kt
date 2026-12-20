package com.kairos.handshake.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedTextField
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kairos.handshake.AppContainer
import com.kairos.handshake.R
import com.kairos.handshake.data.Deal
import com.kairos.handshake.data.DealStatus
import com.kairos.handshake.deal.CardStatus
import com.kairos.handshake.link.Phase

@Composable
fun HomeScreen(
    container: AppContainer,
    onStart: () -> Unit,
    onTable: () -> Unit,
    onDeal: (String) -> Unit,
    onSettings: () -> Unit,
    onPacks: () -> Unit,
    speechReady: Boolean,
) {
    val state by container.table.state.collectAsStateWithLifecycle()
    val cards by container.deals.cards.collectAsStateWithLifecycle()
    val deals by remember { container.database.deals().observeHome(System.currentTimeMillis() - RECENT_DONE_MS) }
        .collectAsStateWithLifecycle(emptyList())
    val me = container.identity.deviceId
    val atTable = state.phase == Phase.HOSTING || state.phase == Phase.JOINED
    val linkedNames = state.linked.map { container.nameOf(it) }

    ScreenScaffold(title = stringResource(R.string.screen_home)) {
        Text(
            when {
                linkedNames.isNotEmpty() -> stringResource(R.string.home_status_linked, linkedNames.joinToString(", "))
                atTable -> stringResource(R.string.home_status_waiting)
                else -> stringResource(R.string.home_status_idle)
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!speechReady) {
            Text(stringResource(R.string.home_packs_missing), color = MaterialTheme.colorScheme.error)
            SecondaryAction(stringResource(R.string.home_get_packs), onPacks)
        }

        val pending = cards.filter { it.status == CardStatus.OPEN || it.status == CardStatus.NEEDS_RECEIVER }
        if (pending.isNotEmpty()) {
            SectionTitle(stringResource(R.string.home_pending))
            pending.forEach { card ->
                DealRow(
                    title = card.deal.item,
                    subtitle = if (card.status == CardStatus.NEEDS_RECEIVER) stringResource(R.string.deal_to_whom)
                    else stringResource(R.string.home_needs_answer, container.nameOf(card.peerId.orEmpty())),
                    highlight = true,
                ) { onDeal(card.deal.id) }
            }
        }

        val open = deals.filter { it.status == DealStatus.SIGNED }
        if (open.isEmpty() && pending.isEmpty()) {
            Text(stringResource(R.string.home_empty), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.home_empty_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        open.groupBy { if (it.ownerId == me) it.receiverId else it.ownerId }.forEach { (person, list) ->
            SectionTitle(container.nameOf(person))
            list.forEach { deal -> DealRow(deal.item, summary(deal, me, container::nameOf), highlight = false) { onDeal(deal.id) } }
        }
        val done = deals.filter { it.status == DealStatus.DONE }
        if (done.isNotEmpty()) {
            SectionTitle(stringResource(R.string.home_done))
            done.forEach { deal -> DealRow(deal.item, stringResource(R.string.deal_done), highlight = false) { onDeal(deal.id) } }
        }

        TypePromise(container)

        Button(
            onClick = onStart,
            enabled = speechReady,
            modifier = Modifier.fillMaxWidth().height(72.dp),
        ) {
            Text(stringResource(R.string.action_start_listening), style = MaterialTheme.typography.headlineSmall)
        }
        SecondaryAction(stringResource(R.string.screen_table), onTable)
        TextButton(onClick = onSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.screen_settings))
        }
    }
}

/**
 * Make a card by typing the promise instead of saying it: works with no speech pack and no voice
 * enrollment. The sentence goes through the same rules and extractor as speech.
 */
@Composable
private fun TypePromise(container: AppContainer) {
    var text by rememberSaveable { mutableStateOf("") }
    var notPromise by remember { mutableStateOf(false) }
    val busy by container.extraction.busy.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    SectionTitle(stringResource(R.string.home_type_title))
    OutlinedTextField(
        value = text,
        onValueChange = { text = it.take(MAX_TYPED); notPromise = false },
        label = { Text(stringResource(R.string.home_type_label)) },
        placeholder = { Text(stringResource(R.string.home_type_hint)) },
        modifier = Modifier.fillMaxWidth(),
    )
    if (notPromise) {
        Text(stringResource(R.string.home_type_not_promise), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
    SecondaryAction(stringResource(R.string.home_type_make)) {
        val sentence = text.trim()
        if (sentence.isEmpty() || busy) return@SecondaryAction
        scope.launch {
            val result = container.extraction.submit(sentence)
            notPromise = result.fields == null
            if (!notPromise) text = ""
        }
    }
}

@Composable
private fun summary(deal: Deal, me: String, nameOf: (String) -> String): String {
    val who = if (deal.ownerId == me) stringResource(R.string.home_you_owe) else stringResource(R.string.home_they_owe, nameOf(deal.ownerId))
    return stringResource(R.string.deal_due_at, who, dueText(deal.dueIso))
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
}

@Composable
private fun DealRow(title: String, subtitle: String, highlight: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick),
        colors = if (highlight) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
        } else {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        },
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private const val RECENT_DONE_MS = 24 * 60 * 60 * 1000L
private const val MAX_TYPED = 300
