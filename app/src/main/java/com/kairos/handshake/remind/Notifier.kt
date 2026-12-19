package com.kairos.handshake.remind

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kairos.handshake.MainActivity
import com.kairos.handshake.R

/** Deal and reminder notifications. Vibration comes from our own haptic patterns, not the channel. */
class Notifier(private val context: Context) {
    init {
        val manager = context.getSystemService(NotificationManager::class.java)
        listOf(
            NotificationChannel(CHANNEL_DEALS, context.getString(R.string.channel_deals), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CHANNEL_REMIND, context.getString(R.string.channel_remind), NotificationManager.IMPORTANCE_HIGH),
        ).forEach {
            it.enableVibration(false)
            manager.createNotificationChannel(it)
        }
    }

    fun show(channel: String, key: String, title: String, text: String, dealId: String?) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (android.os.Build.VERSION.SDK_INT >= 33 && !granted) return
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_DEAL_ID, dealId)
        val pending = PendingIntent.getActivity(
            context, key.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(if (channel == CHANNEL_REMIND) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_MESSAGE)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(key, 0, notification) }
    }

    fun cancel(key: String) = NotificationManagerCompat.from(context).cancel(key, 0)

    companion object {
        const val CHANNEL_DEALS = "deals"
        const val CHANNEL_REMIND = "reminders"
        const val EXTRA_DEAL_ID = "dealId"
    }
}
