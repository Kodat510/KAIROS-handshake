package com.kairos.handshake.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.kairos.handshake.R
import com.kairos.handshake.extract.Lang
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private const val DEBUG_TAPS = 5

@Composable
fun SettingsScreen(
    versionName: String,
    versionCode: Int,
    language: Lang,
    packReady: (Lang) -> Boolean,
    onLanguage: (Lang) -> Unit,
    onEnroll: () -> Unit,
    onPacks: () -> Unit,
    onOpenDebug: () -> Unit,
    onDeleteAll: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val unlockedText = stringResource(R.string.debug_unlocked)
    var taps by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text(stringResource(R.string.settings_delete_all_title)) },
            text = { Text(stringResource(if (deleting) R.string.settings_deleting else R.string.settings_delete_all_text)) },
            confirmButton = {
                TextButton(
                    enabled = !deleting,
                    onClick = {
                        deleting = true
                        onDeleteAll()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.settings_delete_all_confirm)) }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    ScreenScaffold(title = stringResource(R.string.screen_settings)) {
        Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            stringResource(R.string.settings_language_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Lang.entries.forEach { lang ->
                FilterChip(
                    selected = lang == language,
                    onClick = { onLanguage(lang) },
                    label = { Text(stringResource(languageName(lang))) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        if (!packReady(language)) {
            Text(stringResource(R.string.settings_language_pack_missing), color = MaterialTheme.colorScheme.error)
        }
        SecondaryAction(stringResource(R.string.settings_enroll_again), onEnroll)
        SecondaryAction(stringResource(R.string.settings_packs), onPacks)
        OutlinedButton(
            onClick = { confirmDelete = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_delete_all)) }
        // Debug screen is hidden behind 5 taps on the version.
        Text(
            stringResource(R.string.settings_version, versionName, versionCode),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clickable {
                taps++
                if (taps >= DEBUG_TAPS) {
                    taps = 0
                    Toast.makeText(context, unlockedText, Toast.LENGTH_SHORT).show()
                    onOpenDebug()
                }
            },
        )
        SecondaryAction(stringResource(R.string.action_back), onBack)
    }
}

fun languageName(lang: Lang): Int = when (lang) {
    Lang.ENGLISH -> R.string.lang_en
    Lang.HINDI -> R.string.lang_hi
    Lang.TAMIL -> R.string.lang_ta
    Lang.KANNADA -> R.string.lang_kn
}
