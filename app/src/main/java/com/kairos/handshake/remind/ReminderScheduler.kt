package com.kairos.handshake.remind

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.kairos.handshake.data.Deal
import java.time.LocalTime
import java.time.OffsetDateTime

/**
 * Reminders without the exact-alarm permission: [AlarmManager.setAndAllowWhileIdle] fires close to the
 * time and also in Doze (Android may delay it, more so on 12+). Times come from [times].
 */
class ReminderScheduler(private val context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun schedule(deal: Deal) {
        cancel(deal.id)
        times(deal.dueIso, clock()).forEach { (slot, at) ->
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(deal.id, slot))
        }
    }

    fun cancel(dealId: String) = repeat(SLOTS) { alarms.cancel(intent(dealId, it)) }

    private fun intent(dealId: String, slot: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        (dealId + slot).hashCode(),
        Intent(context, ReminderReceiver::class.java).setAction(ACTION).putExtra(Notifier.EXTRA_DEAL_ID, dealId)
            .putExtra(EXTRA_EARLY, slot == EARLY),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val ACTION = "com.kairos.handshake.REMIND"
        const val EXTRA_EARLY = "early"
        private const val SLOTS = 2
        private const val HOUR_MS = 60 * 60 * 1000L
        private val END_OF_DAY: LocalTime = LocalTime.of(21, 0)
        private val MORNING: LocalTime = LocalTime.of(9, 0)

        /**
         * Slot [EARLY]: one hour before a clock time. Slot [DUE]: the due time, or 9:00 that day when the
         * deal has a date only (the parser's end-of-day default). Times already past are skipped.
         */
        fun times(dueIso: String?, now: Long): Map<Int, Long> {
            val due = dueIso?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() } ?: return emptyMap()
            val clockTime = due.toLocalTime() != END_OF_DAY
            val at = (if (clockTime) due else due.with(MORNING)).toInstant().toEpochMilli()
            return buildMap {
                if (clockTime) put(EARLY, at - HOUR_MS)
                put(DUE, at)
            }.filterValues { it > now }
        }

        const val EARLY = 0
        const val DUE = 1
    }
}
