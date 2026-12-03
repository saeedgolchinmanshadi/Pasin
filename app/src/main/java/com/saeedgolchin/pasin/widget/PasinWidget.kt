package com.saeedgolchin.pasin.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.saeedgolchin.pasin.MainActivity
import com.saeedgolchin.pasin.PasinApp
import com.saeedgolchin.pasin.R
import com.saeedgolchin.pasin.alarm.AlarmScheduler
import com.saeedgolchin.pasin.ui.locale.AppLanguage
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter

class PasinWidget:AppWidgetProvider() {
    companion object {
        private const val REFRESH="com.saeedgolchin.pasin.WIDGET_REFRESH"
        fun refresh(context:Context) {
            val manager=AppWidgetManager.getInstance(context)
            if(manager.getAppWidgetIds(ComponentName(context,PasinWidget::class.java)).isNotEmpty())
                context.sendBroadcast(Intent(context,PasinWidget::class.java).setAction(REFRESH))
        }
    }
    override fun onReceive(context:Context,intent:Intent) {
        if(intent.action==REFRESH || intent.action==AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            val pending=goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try{render(context.applicationContext)}finally{pending.finish()}
            }
        }else super.onReceive(context,intent)
    }
    private suspend fun render(context:Context) {
        val app=context as PasinApp
        val manager=AppWidgetManager.getInstance(context)
        val ids=manager.getAppWidgetIds(ComponentName(context,PasinWidget::class.java))
        if(ids.isEmpty())return
        val now=System.currentTimeMillis()
        val alarms=app.database.alarmDao().getAll().associateBy{it.id}
        val regular=alarms.values.filter{it.enabled}.mapNotNull{a->
            AlarmScheduler.nextTriggerMillisForAlarm(a)?.let{it to a.label}
        }
        val snoozes=app.database.snoozeDao().getAll().filter{it.kind==AlarmScheduler.KIND_ALARM && it.triggerAt>now}
            .mapNotNull{entry->alarms[entry.itemId]?.let{entry.triggerAt to it.label}}
        val next=(regular+snoozes).minByOrNull{it.first}
        val fa=app.preferences.getLanguage()==AppLanguage.FA
        val views=RemoteViews(context.packageName,R.layout.pasin_widget)
        views.setTextViewText(R.id.widget_caption,if(fa)"آلارم بعدی"else "NEXT ALARM")
        if(next==null) {
            views.setTextViewText(R.id.widget_time,"—")
            views.setTextViewText(R.id.widget_detail,if(fa)"آلارم فعالی نیست"else "No active alarms")
        }else {
            val date=Instant.ofEpochMilli(next.first).atZone(ZoneId.systemDefault()).toLocalDateTime()
            val formatter=DateTimeFormatter.ofPattern(if(app.preferences.get24Hour())"HH:mm"else "h:mm a",java.util.Locale.ENGLISH)
            views.setTextViewText(R.id.widget_time,date.format(formatter))
            val day=when(date.toLocalDate()) {
                LocalDate.now()->if(fa)"امروز"else "Today"
                LocalDate.now().plusDays(1)->if(fa)"فردا"else "Tomorrow"
                else->date.format(DateTimeFormatter.ofPattern("MMM d",java.util.Locale.ENGLISH))
            }
            views.setTextViewText(R.id.widget_detail,listOf(day,next.second).filter{it.isNotBlank()}.joinToString(" · "))
        }
        views.setOnClickPendingIntent(R.id.widget_root,PendingIntent.getActivity(context,9823,
            Intent(context,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        manager.updateAppWidget(ids,views)
    }
}
