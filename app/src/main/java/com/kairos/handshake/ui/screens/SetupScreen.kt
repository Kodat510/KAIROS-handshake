package com.kairos.handshake.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.kairos.handshake.ModelInstaller
import com.kairos.handshake.R

private const val MB = 1024L * 1024L

/** First run of a release build: copies the bundled models into app storage, with progress. */
@Composable
fun SetupScreen(installer: ModelInstaller, onDone: () -> Unit) {
    var done by remember { mutableLongStateOf(0L) }
    var total by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        error = null
        try {
            installer.install { d, t ->
                done = d
                total = t
            }
            onDone()
        } catch (e: java.io.IOException) {
            error = e.message ?: e.javaClass.simpleName
        }
    }

    ScreenScaffold(title = stringResource(R.string.setup_title)) {
        Text(stringResource(R.string.setup_body), style = MaterialTheme.typography.bodyLarge)
        val failed = error
        if (failed == null) {
            if (total > 0) {
                LinearProgressIndicator(progress = { (done.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.setup_progress, (done / MB).toInt(), (total / MB).toInt()))
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.setup_progress_unknown, (done / MB).toInt()))
            }
        } else {
            Text(stringResource(R.string.setup_failed, failed), color = MaterialTheme.colorScheme.error)
            PrimaryAction(stringResource(R.string.action_retry)) { attempt++ }
        }
    }
}
