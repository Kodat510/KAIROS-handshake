package com.kairos.handshake.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kairos.handshake.HandshakeApp
import com.kairos.handshake.R
import com.kairos.handshake.data.DealStatus
import com.kairos.handshake.haptics.Pattern
import kotlinx.coroutines.launch

/** A reminder alarm, or the phone restarting (alarms are lost on reboot, so they are set again). */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as HandshakeApp).container
        val pending = goAsync()
        container.scope.launch {
            try {
                when (intent.action) {
                    Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                        container.database.deals().open().forEach(container.reminders::schedule)
                    ReminderScheduler.ACTION -> {
                        val id = intent.getStringExtra(Notifier.EXTRA_DEAL_ID) ?: return@launch
                        val deal = container.database.deals().get(id) ?: return@launch
                        if (deal.status != DealStatus.SIGNED) return@launch
                        val me = container.identity.deviceId
                        val other = container.nameOf(if (deal.ownerId == me) deal.receiverId else deal.ownerId)
                        val early = intent.getBooleanExtra(ReminderScheduler.EXTRA_EARLY, false)
                        val title = when {
                            deal.ownerId == me -> context.getString(R.string.remind_you, deal.item, other)
                            else -> context.getString(R.string.remind_them, other, deal.item)
                        }
                        val text = context.getString(if (early) R.string.remind_in_hour else R.string.remind_now)
                        container.notifier.show(Notifier.CHANNEL_REMIND, "remind-$id", title, text, id)
                        container.haptics.play(Pattern.REMIND)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
