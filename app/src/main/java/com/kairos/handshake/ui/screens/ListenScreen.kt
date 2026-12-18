package com.kairos.handshake.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kairos.handshake.R

@Composable
fun ListenScreen(onStop: () -> Unit) {
    ScreenScaffold(title = stringResource(R.string.screen_listen)) {
        PlaceholderNote()
        PrimaryAction(stringResource(R.string.action_stop), onClick = onStop)
    }
}
