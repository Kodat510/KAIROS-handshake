package com.kairos.handshake.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kairos.handshake.R
import com.kairos.handshake.link.RosterMember

/** Roster rows: name, host tag, link state. With [onSelect], other members get a radio button. */
@Composable
internal fun RosterList(
    roster: List<RosterMember>,
    myId: String,
    hostId: String?,
    linked: Set<String>,
    selected: String? = null,
    onSelect: ((String) -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.roster_title), style = MaterialTheme.typography.titleMedium)
        roster.forEach { member ->
            val isMe = member.id == myId
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (onSelect != null) {
                    RadioButton(
                        selected = member.id == selected,
                        onClick = { onSelect(member.id) },
                        enabled = !isMe && member.id in linked,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isMe) stringResource(R.string.roster_you, member.name) else member.name,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (member.id == hostId) {
                        Text(
                            stringResource(R.string.roster_host),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!isMe) {
                    val isLinked = member.id in linked
                    Text(
                        stringResource(if (isLinked) R.string.roster_linked else R.string.roster_connecting),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLinked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
