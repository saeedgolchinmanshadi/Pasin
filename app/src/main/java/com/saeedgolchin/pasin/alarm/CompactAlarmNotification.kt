package com.saeedgolchin.pasin.alarm

import android.app.PendingIntent
import android.content.Context
import android.content.res.Configuration
import android.widget.RemoteViews
import android.os.Build
import androidx.core.app.NotificationCompat
import com.saeedgolchin.pasin.R

/** Single-line compact action for Xiaomi's collapsed lock-screen card.
 * Never apply custom content to an unlocked ringing alarm: OEM heads-up clipping
 * has been observed there, so standard SystemUI controls take precedence. */
internal object CompactAlarmNotification {
    fun supported(context:Context):Boolean =
        AlarmDeviceProfile.detect(Build.MANUFACTURER,Build.BRAND)==AlarmDeviceProfile.XIAOMI &&
        context.resources.configuration.fontScale<=1.2f &&
        context.resources.configuration.orientation!=Configuration.ORIENTATION_LANDSCAPE &&
        context.resources.configuration.screenWidthDp>=320

    fun view(context:Context,title:String,label:String,actionLabel:String,action:PendingIntent,headsUp:Boolean=false):RemoteViews =
        RemoteViews(context.packageName,if(headsUp)R.layout.pasin_heads_up_notification else R.layout.pasin_upcoming_notification).apply {
            setTextViewText(R.id.upcoming_time,if(label.isBlank()||title==label)title else "$title · $label")
            setTextViewText(R.id.upcoming_turn_off,actionLabel)
            setContentDescription(R.id.upcoming_turn_off,actionLabel)
            setOnClickPendingIntent(R.id.upcoming_turn_off,action)
        }

    fun apply(builder:NotificationCompat.Builder,context:Context,title:String,label:String,actionLabel:String,
              action:PendingIntent,ringing:Boolean,screenExpected:Boolean=false) {
        if(!supported(context)||(ringing&&!screenExpected))return
        builder.setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(view(context,title,label,actionLabel,action))
        if(ringing)builder.setCustomHeadsUpContentView(view(context,title,label,actionLabel,action,headsUp=true))
    }
}
