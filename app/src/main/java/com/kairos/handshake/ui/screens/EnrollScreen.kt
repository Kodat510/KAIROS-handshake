package com.kairos.handshake.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kairos.handshake.R

@Composable
fun EnrollScreen(onContinue: () -> Unit, onBack: () -> Unit) {
    ScreenScaffold(title = stringResource(R.string.screen_enroll)) {
        PlaceholderNote()
        PrimaryAction(stringResource(R.string.action_continue), onClick = onContinue)
        SecondaryAction(stringResource(R.string.action_back), onBack)
    }
}
