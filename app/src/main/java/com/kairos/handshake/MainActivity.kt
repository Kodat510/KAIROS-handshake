package com.kairos.handshake

import android.content.Intent
import android.os.Bundle
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.kairos.handshake.remind.Notifier
import kotlinx.coroutines.launch
import com.kairos.handshake.ui.nav.HandshakeNavHost
import com.kairos.handshake.ui.theme.HandshakeTheme

class MainActivity : ComponentActivity() {
    private val container get() = (application as HandshakeApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is dark only, so system bar icons are always light, whatever the phone's theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (savedInstanceState == null) openFrom(intent)
        // Debug builds: `adb shell am start -n com.kairos.handshake/.MainActivity --ez selftest true`.
        if (BuildConfig.DEBUG && intent?.getBooleanExtra("selftest", false) == true) {
            container.scope.launch { container.selfTest.run() }
        }
        setContent {
            HandshakeTheme {
                HandshakeNavHost(container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    /** A tap on a deal or reminder notification opens that card. */
    private fun openFrom(intent: Intent?) {
        intent?.getStringExtra(Notifier.EXTRA_DEAL_ID)?.let { container.openDeal.value = it }
    }
}
