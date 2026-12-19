package com.kairos.handshake.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kairos.handshake.BuildConfig
import com.kairos.handshake.R
import com.kairos.handshake.link.LinkLog
import com.kairos.handshake.link.LogLine
import com.kairos.handshake.link.RadioMode
import com.kairos.handshake.ui.theme.MonoSmall

/** The newest [maxLines] log lines with timestamps, and a button that copies the whole log. */
@Composable
fun LinkLogView(title: String, log: List<LogLine>, radio: RadioMode, maxLines: Int = Int.MAX_VALUE) {
    val context = LocalContext.current
    val copied = stringResource(R.string.log_copied)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        OutlinedButton(
            onClick = {
                copy(context, LinkLog.export(logHeader(radio), log))
                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
            },
            enabled = log.isNotEmpty(),
        ) { Text(stringResource(R.string.log_copy)) }
        log.take(maxLines).forEach { Text(LinkLog.line(it), style = MonoSmall) }
    }
}

/** Which build, Android version, phone model and radio mode produced a log. No personal data. */
fun logHeader(radio: RadioMode): List<String> = listOf(
    "Handshake ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), built ${BuildConfig.BUILD_TIME}",
    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}",
    "Radio: ${radio.name}",
)

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)
        .setPrimaryClip(ClipData.newPlainText("Handshake link log", text))
}
