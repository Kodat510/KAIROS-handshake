package com.kairos.handshake.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kairos.handshake.R

@Composable
fun OnboardingScreen(onContinue: () -> Unit) {
    ScreenScaffold(title = stringResource(R.string.app_name)) {
        Text(
            stringResource(R.string.tagline),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        PlaceholderNote()
        PrimaryAction(stringResource(R.string.action_continue), onContinue)
    }
}
