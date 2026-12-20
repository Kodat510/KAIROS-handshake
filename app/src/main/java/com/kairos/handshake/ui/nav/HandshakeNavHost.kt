package com.kairos.handshake.ui.nav

import android.os.Process
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kairos.handshake.deal.DealEvent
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
import com.kairos.handshake.ui.screens.PacksScreen
import com.kairos.handshake.ui.screens.SettingsScreen
import com.kairos.handshake.ui.screens.SetupScreen
import com.kairos.handshake.ui.screens.TableScreen

@Composable
fun HandshakeNavHost(container: AppContainer) {
    val nav = rememberNavController()
    val activity = LocalActivity.current
    val back: () -> Unit = { nav.popBackStack() }
    val afterPacks = { if (container.identity.hasIdentity) Routes.HOME else Routes.ONBOARDING }
    // First run shows the packs screen once, so a lite install explains what is missing and how to get it.
    val firstScreen = { if (container.firstRunPacksSeen) afterPacks() else Routes.PACKS }
    val start = remember { if (container.installer.needed()) Routes.SETUP else firstScreen() }

    val openDeal by container.openDeal.collectAsStateWithLifecycle()
    fun showCard(id: String) {
        if (container.identity.hasIdentity) nav.navigate(Routes.dealCard(id)) { launchSingleTop = true }
    }
    LaunchedEffect(openDeal) {
        openDeal?.let { showCard(it); container.openDeal.value = null }
    }
    // A card made here or sent by the other person opens at once, with the DEAL haptic.
    LaunchedEffect(Unit) {
        container.dealEvents.collect { if (it is DealEvent.Arrived) showCard(it.card.deal.id) }
    }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.SETUP) {
            SetupScreen(container.installer) {
                nav.navigate(firstScreen()) { popUpTo(Routes.SETUP) { inclusive = true } }
            }
        }
        composable(Routes.PACKS) {
            PacksScreen(container) {
                if (!container.firstRunPacksSeen) {
                    container.firstRunPacksSeen = true
                    nav.navigate(afterPacks()) { popUpTo(Routes.PACKS) { inclusive = true } }
                } else {
                    nav.popBackStack()
                }
            }
        }
        composable(Routes.ONBOARDING) {
            OnboardingScreen(container.identity, onContinue = { nav.navigate(Routes.ENROLL) })
        }
        composable(Routes.ENROLL) {
            EnrollScreen(
                container = container,
                // From Settings: back to it. From first run: on to the table.
                onContinue = { if (!nav.popBackStack(Routes.SETTINGS, inclusive = false)) nav.navigate(Routes.TABLE) },
                onBack = back,
            )
        }
        composable(Routes.TABLE) {
            TableScreen(
                table = container.table,
                settings = container.linkSettings,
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
                container = container,
                onStart = { nav.navigate(Routes.LISTEN) },
                onTable = { nav.navigate(Routes.TABLE) },
                onDeal = { showCard(it) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onPacks = { nav.navigate(Routes.PACKS) },
                speechReady = container.speechReady(),
            )
        }
        composable(Routes.LISTEN) {
            ListenScreen(container.listen, onEnroll = { nav.navigate(Routes.ENROLL) }, onBack = back)
        }
        composable(Routes.DEAL_CARD) { entry ->
            DealCardScreen(container, entry.arguments?.getString("dealId").orEmpty(), onDone = back)
        }
        composable(Routes.SETTINGS) {
            val language by container.language.collectAsStateWithLifecycle()
            SettingsScreen(
                versionName = container.versionName,
                versionCode = container.versionCode,
                language = language,
                packReady = { container.speechReady(it) },
                onLanguage = container::setLanguage,
                onEnroll = { nav.navigate(Routes.ENROLL) },
                onPacks = { nav.navigate(Routes.PACKS) },
                onOpenDebug = { nav.navigate(Routes.DEBUG) },
                onDeleteAll = {
                    container.scope.launch {
                        container.deleteAll()
                        withContext(Dispatchers.Main) {
                            activity?.finishAndRemoveTask()
                            Process.killProcess(Process.myPid())
                        }
                    }
                },
                onBack = back,
            )
        }
        composable(Routes.DEBUG) { DebugScreen(container = container, onBack = back) }
    }
}
