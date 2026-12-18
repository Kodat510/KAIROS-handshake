package com.kairos.handshake.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.kairos.handshake.R
import com.kairos.handshake.identity.IdentityStore
import com.kairos.handshake.identity.LocalIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OnboardingScreen(identity: IdentityStore, onContinue: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(identity.name.orEmpty()) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    ScreenScaffold(title = stringResource(R.string.app_name)) {
        Text(
            stringResource(R.string.tagline),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(LocalIdentity.MAX_NAME_LENGTH) },
            label = { Text(stringResource(R.string.onboarding_name_label)) },
            supportingText = { Text(stringResource(R.string.onboarding_name_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        PrimaryAction(
            label = stringResource(if (creating) R.string.onboarding_creating_key else R.string.action_continue),
            enabled = IdentityStore.isValidName(name) && !creating,
        ) {
            creating = true
            scope.launch {
                withContext(Dispatchers.Default) { identity.create(name) }
                creating = false
                onContinue()
            }
        }
    }
}
