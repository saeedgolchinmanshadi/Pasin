package com.saeedgolchin.pasin

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.saeedgolchin.pasin.data.PasinDatabase
import com.saeedgolchin.pasin.ui.locale.PasinPreferences
import com.saeedgolchin.pasin.ui.locale.stringsFor

class PasinApp : Application() {
    val database: PasinDatabase by lazy { PasinDatabase.getInstance(this) }
    val preferences: PasinPreferences by lazy { PasinPreferences(this) }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val s = stringsFor(preferences.getLanguage())
            val channel = NotificationChannel(
                ALARM_CHANNEL_ID,
                s.channelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = s.channelDesc
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
            manager.createNotificationChannel(NotificationChannel(ADVANCE_CHANNEL_ID,
                if(preferences.getLanguage()==com.saeedgolchin.pasin.ui.locale.AppLanguage.FA)"آلارم پیش رو" else "Upcoming alarms",
                NotificationManager.IMPORTANCE_LOW).apply {
                    setSound(null,null)
                    enableVibration(false)
                    lockscreenVisibility=android.app.Notification.VISIBILITY_PUBLIC
                })
        }
    }

    companion object {
        const val TASKS_ENABLED = false
        const val ADVANCE_CHANNEL_ID = "pasin_upcoming_v1"
        const val ALARM_CHANNEL_ID = "pasin_alarm_ring_v2"
    }
}
