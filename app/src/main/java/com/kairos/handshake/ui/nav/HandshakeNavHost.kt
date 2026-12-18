package com.kairos.handshake.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.kairos.handshake.AppContainer
import com.kairos.handshake.ui.screens.DealCardScreen
import com.kairos.handshake.ui.screens.DebugScreen
import com.kairos.handshake.ui.screens.EnrollScreen
import com.kairos.handshake.ui.screens.HomeScreen
import com.kairos.handshake.ui.screens.ListenScreen
import com.kairos.handshake.ui.screens.OnboardingScreen
import com.kairos.handshake.ui.screens.SettingsScreen
import com.kairos.handshake.ui.screens.TableScreen

@Composable
fun HandshakeNavHost(container: AppContainer) {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }
    val start = remember { if (container.identity.hasIdentity) Routes.HOME else Routes.ONBOARDING }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(container.identity, onContinue = { nav.navigate(Routes.ENROLL) })
        }
        composable(Routes.ENROLL) {
            EnrollScreen(onContinue = { nav.navigate(Routes.TABLE) }, onBack = back)
        }
        composable(Routes.TABLE) {
            TableScreen(
                table = container.table,
                myId = container.identity.deviceId,
                onContinue = {
                    // From Home: go back to it. From first run: Home becomes the only screen.
                    if (!nav.popBackStack(Routes.HOME, inclusive = false)) {
                        nav.navigate(Routes.HOME) {
                            popUpTo(nav.graph.id) { inclusive = true }
                        }
                    }
                },
            )
        }
        composable(Routes.HOME) {
            HomeScreen(
                table = container.table,
                onStart = { nav.navigate(Routes.LISTEN) },
                onTable = { nav.navigate(Routes.TABLE) },
                onSampleDeal = { nav.navigate(Routes.DEAL_CARD) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.LISTEN) { ListenScreen(onStop = back) }
        composable(Routes.DEAL_CARD) { DealCardScreen(onDone = back) }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                versionName = container.versionName,
                onOpenDebug = { nav.navigate(Routes.DEBUG) },
                onBack = back,
            )
        }
        composable(Routes.DEBUG) { DebugScreen(container = container, onBack = back) }
    }
}
