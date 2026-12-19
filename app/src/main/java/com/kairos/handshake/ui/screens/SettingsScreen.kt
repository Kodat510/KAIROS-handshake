package com.kairos.handshake.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.kairos.handshake.R

private const val DEBUG_TAPS = 5

@Composable
fun SettingsScreen(versionName: String, versionCode: Int, onEnroll: () -> Unit, onPacks: () -> Unit, onOpenDebug: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val unlockedText = stringResource(R.string.debug_unlocked)
    var taps by remember { mutableIntStateOf(0) }

    ScreenScaffold(title = stringResource(R.string.screen_settings)) {
        SecondaryAction(stringResource(R.string.settings_enroll_again), onEnroll)
        SecondaryAction(stringResource(R.string.settings_packs), onPacks)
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
