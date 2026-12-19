package com.kairos.handshake.ui.nav

object Routes {
    const val SETUP = "setup"
    const val ONBOARDING = "onboarding"
    const val ENROLL = "enroll"
    const val TABLE = "table"
    const val HOME = "home"
    const val LISTEN = "listen"
    const val DEAL_CARD = "deal_card/{dealId}"

    fun dealCard(id: String) = "deal_card/$id"
    const val SETTINGS = "settings"
    const val DEBUG = "debug"
    const val PACKS = "packs"
}
