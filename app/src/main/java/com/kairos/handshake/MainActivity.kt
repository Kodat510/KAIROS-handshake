package com.kairos.handshake

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.kairos.handshake.ui.nav.HandshakeNavHost
import com.kairos.handshake.ui.theme.HandshakeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as HandshakeApp).container
        setContent {
            HandshakeTheme {
                HandshakeNavHost(container)
            }
        }
    }
}
