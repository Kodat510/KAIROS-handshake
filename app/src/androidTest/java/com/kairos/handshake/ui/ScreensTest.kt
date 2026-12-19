package com.kairos.handshake.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kairos.handshake.AppContainer
import com.kairos.handshake.HandshakeApp
import com.kairos.handshake.R
import com.kairos.handshake.deal.CardStatus
import com.kairos.handshake.ui.screens.DealCardScreen
import com.kairos.handshake.ui.screens.OnboardingScreen
import com.kairos.handshake.ui.screens.PacksScreen
import com.kairos.handshake.ui.screens.TableScreen
import com.kairos.handshake.ui.theme.HandshakeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose UI tests on the emulator: onboarding, table, deal card and packs screens. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val container: AppContainer = (context.applicationContext as HandshakeApp).container
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    @Test fun onboardingNeedsANameBeforeContinue() {
        rule.setContent { HandshakeTheme { OnboardingScreen(container.identity) {} } }
        rule.onNodeWithText(text(R.string.tagline)).assertIsDisplayed()
        if (container.identity.name.isNullOrBlank()) {
            rule.onNodeWithText(text(R.string.action_continue)).assertIsNotEnabled()
            rule.onNodeWithText(text(R.string.onboarding_name_label)).performTextInput("Arun")
        }
        rule.onNodeWithText(text(R.string.action_continue)).assertIsEnabled()
    }

    @Test fun tableShowsReadyToLinkAndStartTable() {
        rule.setContent { HandshakeTheme { TableScreen(container.table, container.linkSettings, container.identity.deviceId) {} } }
        rule.onNodeWithText(text(R.string.table_intro)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.table_start)).performScrollTo().assertIsDisplayed()
    }

    @Test fun dealCardShowsTheHeroAndAsksToWhomWithoutATable() {
        rule.runOnIdle {
            container.deals.propose("bring the charger", null, false, "I will bring the charger", container.identity.deviceId, null)
        }
        val card = container.deals.cards.value.first()
        assertEquals(CardStatus.NEEDS_RECEIVER, card.status)
        rule.setContent { HandshakeTheme { DealCardScreen(container, card.deal.id) {} } }
        rule.onNodeWithText("bring the charger").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.deal_to_whom)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.deal_discard)).performClick()
        rule.runOnIdle { assertEquals(null, container.deals.cards.value.firstOrNull { it.deal.id == card.deal.id }) }
    }

    @Test fun packsScreenListsEveryPack() {
        rule.setContent { HandshakeTheme { PacksScreen(container) {} } }
        listOf(R.string.pack_core, R.string.pack_en, R.string.pack_hi, R.string.pack_ta, R.string.pack_kn, R.string.pack_llm).forEach {
            rule.onNodeWithText(text(it)).performScrollTo().assertIsDisplayed()
        }
        rule.onNodeWithText(text(R.string.packs_import)).performScrollTo().assertIsDisplayed()
    }
}
