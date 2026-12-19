package com.kairos.handshake.link

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How Nearby may use the radios. Both modes never disrupt the phone's Wi-Fi.
 * - [AUTO]: Bluetooth to find and connect; Nearby may move a link to Wi-Fi only without disrupting Wi-Fi.
 * - [BLUETOOTH_ONLY]: Nearby's low-power options: Bluetooth Low Energy only, no upgrade to Wi-Fi.
 */
enum class RadioMode { AUTO, BLUETOOTH_ONLY }

/** The radio mode, kept on the phone. Applied the next time a table starts, is joined or a radio test runs. */
class LinkSettings(context: Context) {
    private val prefs = context.getSharedPreferences("link", Context.MODE_PRIVATE)
    private val _radio = MutableStateFlow(
        runCatching { RadioMode.valueOf(prefs.getString(KEY_RADIO, null).orEmpty()) }.getOrDefault(DEFAULT),
    )
    val radio: StateFlow<RadioMode> = _radio.asStateFlow()

    fun setRadio(mode: RadioMode) {
        prefs.edit { putString(KEY_RADIO, mode.name) }
        _radio.value = mode
    }

    private companion object {
        const val KEY_RADIO = "radio"
        val DEFAULT = RadioMode.AUTO
    }
}
