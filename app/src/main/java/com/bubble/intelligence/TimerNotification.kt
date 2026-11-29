package com.bubble.intelligence

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

internal object TimerNotification {
    private const val CHANNEL = "bubble_timers"
    private const val ID = 744

    fun post(context: Context, czech: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Bubble Timer", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val finished = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.bubble_icon)
            .setContentTitle(if (czech) "Bubble · Časovač" else "Bubble · Timer")
            .setContentText(if (czech) "Čas vypršel" else "Time is up")
            .setContentIntent(open).setAutoCancel(true).build()
        manager.notify(ID, finished)
    }

    fun clear(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID)
    }
}
