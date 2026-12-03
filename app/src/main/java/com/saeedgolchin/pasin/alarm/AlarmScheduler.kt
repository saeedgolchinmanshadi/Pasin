package com.saeedgolchin.pasin.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import android.Manifest
import android.content.pm.PackageManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.saeedgolchin.pasin.MainActivity
import com.saeedgolchin.pasin.PasinApp
import com.saeedgolchin.pasin.model.AlarmItem
import com.saeedgolchin.pasin.model.TaskItem
import com.saeedgolchin.pasin.model.SnoozeItem
import com.saeedgolchin.pasin.ui.locale.AppLanguage
import com.saeedgolchin.pasin.ui.locale.stringsFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.Instant

object AlarmScheduler {
    private val restoreMutex=Mutex()
    private fun manager(context: Context) = context.getSystemService(AlarmManager::class.java)
    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || manager(context).canScheduleExactAlarms()

    fun nextTriggerMillisForAlarm(alarm: AlarmItem, now: LocalDateTime = LocalDateTime.now()): Long? {
        val time = LocalTime.of(alarm.hour, alarm.minute)
        val zone = ZoneId.systemDefault()
        if (!alarm.isRepeating()) {
            val date = alarm.dateEpochDay?.let(LocalDate::ofEpochDay)
                ?: if (now.toLocalTime().isBefore(time)) now.toLocalDate() else now.toLocalDate().plusDays(1)
            if(alarm.isExcludedDate(date.toEpochDay()))return null
            val candidate = date.atTime(time)
            return if (candidate.isAfter(now)) candidate.atZone(zone).toInstant().toEpochMilli() else null
        }
        val today=now.toLocalDate()
        val anchor=alarm.repeatAnchorEpochDay?.let(LocalDate::ofEpochDay)
        val initial=if(anchor!=null)maxOf(today,anchor)else today
        val start=maxOf(initial,alarm.pauseUntilEpochDay?.let(LocalDate::ofEpochDay)?:today)
        val excluded=alarm.exceptionDays()
        val searchDays=735L*(excluded.count{it>=start.toEpochDay()}.coerceAtMost(366)+1)
        for (offset in 0L..searchDays) {
            val date = start.plusDays(offset)
            val day=date.toEpochDay()
            if (day == alarm.skipEpochDay || day==alarm.lastOccurrenceEpochDay || day in excluded || !alarm.matchesRepeatDate(date)) continue
            val minute=alarm.overrideMinuteOfDay
            val occurrenceTime=if(day==alarm.overrideEpochDay && minute!=null && minute in 0..1439)
                LocalTime.of(minute/60,minute%60)else time
            val candidate = date.atTime(occurrenceTime)
            if (candidate.isAfter(now)) return candidate.atZone(zone).toInstant().toEpochMilli()
        }
        return null
    }

    fun withNextTime(alarm:AlarmItem,hour:Int,minute:Int,now:LocalDateTime=LocalDateTime.now()):AlarmItem? {
        if(!alarm.isRepeating() || hour !in 0..23 || minute !in 0..59)return null
        val regular=alarm.withoutOverride()
        val date=nextOverrideDate(alarm,now)?:return null
        if(!date.atTime(hour,minute).isAfter(now))return null
        return regular.copy(overrideEpochDay=date.toEpochDay(),overrideMinuteOfDay=hour*60+minute)
    }

    fun nextOverrideDate(alarm:AlarmItem,now:LocalDateTime=LocalDateTime.now()):LocalDate? {
        if(!alarm.isRepeating())return null
        val next=nextTriggerMillisForAlarm(alarm,now)?:return null
        return Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    fun consumeOccurrence(alarm:AlarmItem,trigger:Long):AlarmItem {
        if(!alarm.isRepeating())return alarm.copy(enabled=false)
        val day=Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        return (if(alarm.overrideEpochDay==day)alarm.withoutOverride()else alarm).copy(lastOccurrenceEpochDay=day)
    }

    fun nextTriggerMillisForTask(task: TaskItem, now: LocalDateTime = LocalDateTime.now()): Long? {
        if (task.paused || task.archived) return null
        val h = task.scheduledHour ?: return null
        val m = task.scheduledMinute ?: return null
        val time = LocalTime.of(h, m)
        if(!task.isHabit) {
            if(task.isDone())return null
            val date=task.reminderDate()?.let(LocalDate::ofEpochDay) ?: return null
            val candidate=date.atTime(time)
            return if(candidate.isAfter(now))candidate.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() else null
        }
        val start = LocalDate.ofEpochDay(task.startDateEpochDay)
        val end = start.plusDays((task.totalDays.coerceAtLeast(1) - 1).toLong())
        var date = maxOf(start, now.toLocalDate())
        while (!date.isAfter(end)) {
            val day = date.toEpochDay()
            val candidate = date.atTime(time)
            if (task.isActiveOn(day) && day !in task.completedDays() && candidate.isAfter(now))
                return candidate.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            date = date.plusDays(1)
        }
        return null
    }

    private fun receiverIntent(context: Context, kind: String, id: Long, snooze: Boolean) =
        Intent(context, AlarmReceiver::class.java).apply {
            data = Uri.parse("pasin://alarm/" + (if (snooze) "snooze" else "regular") + "/$kind/$id")
            putExtra(EXTRA_KIND, kind)
            putExtra(EXTRA_ITEM_ID, id)
            putExtra(EXTRA_IS_SNOOZE, snooze)
        }

    private fun schedule(context: Context, kind: String, id: Long, trigger: Long, snooze: Boolean = false): Boolean {
        if (!canScheduleExact(context) || (!PasinApp.TASKS_ENABLED && kind==KIND_TASK)) return false
        val intent = receiverIntent(context, kind, id, snooze).putExtra(EXTRA_TRIGGER_AT, trigger)
        val pending = PendingIntent.getBroadcast(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val show = PendingIntent.getActivity(context, 100, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return try {
            manager(context).setAlarmClock(AlarmManager.AlarmClockInfo(trigger, show), pending)
            Log.i("PasinAlarm", "Scheduled kind=$kind id=$id snooze=$snooze at=${Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault())}")
            true
        } catch (e: SecurityException) {
            Log.w("Pasin", "Exact alarm permission unavailable", e)
            false
        }
    }

    fun cancel(context: Context, kind: String, id: Long, snooze: Boolean = false) {
        PendingIntent.getBroadcast(context, 0, receiverIntent(context, kind, id, snooze),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            manager(context).cancel(it)
            it.cancel()
        }
    }

    private fun cancelLegacy(context: Context, kind: String, id: Long) {
        val code = ((if (kind == KIND_ALARM) 10_000 else 100_000) + id % 80_000).toInt()
        PendingIntent.getBroadcast(context, code, Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            manager(context).cancel(it)
            it.cancel()
        }
    }

    private fun advanceIntent(context: Context, id: Long, action: String) =
        Intent(context, AlarmReceiver::class.java).setAction(action)
            .setData(Uri.parse("pasin://alarm/advance/$action/$id"))
            .putExtra(EXTRA_ITEM_ID, id)

    private fun clearAdvance(context: Context, id: Long) {
        PendingIntent.getBroadcast(context,0,advanceIntent(context,id,ACTION_ADVANCE),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
                manager(context).cancel(it); it.cancel()
            }
        context.getSystemService(NotificationManager::class.java).cancel("pasin-upcoming-$id", 1)
    }

    private fun scheduleAdvance(context: Context, alarm: AlarmItem, trigger: Long) {
        if(alarm.advanceMinutes <= 0 || !canScheduleExact(context)) return
        val advanceAt = trigger - alarm.advanceMinutes * 60_000L
        val intent=advanceIntent(context,alarm.id,ACTION_ADVANCE).putExtra(EXTRA_TRIGGER_AT,trigger)
        val pending=PendingIntent.getBroadcast(context,0,intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            // This silent notification must not replace the real alarm in the system's next-alarm indicator.
            if(advanceAt>System.currentTimeMillis())
                manager(context).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,advanceAt,pending)
            else if(trigger>System.currentTimeMillis()) showAdvance(context,alarm,trigger)
        } catch(e:SecurityException) { Log.w("Pasin","Advance alarm unavailable",e) }
    }

    private fun showAdvance(context: Context, alarm: AlarmItem, trigger: Long) {
        if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) return
        val prefs=(context.applicationContext as PasinApp).preferences
        val fa=prefs.getLanguage()==AppLanguage.FA
        val strings=stringsFor(prefs.getLanguage())
        val skip=PendingIntent.getBroadcast(context,0,advanceIntent(context,alarm.id,ACTION_SKIP)
            .putExtra(EXTRA_TRIGGER_AT,trigger),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open=PendingIntent.getActivity(context,100,Intent(context,MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val time=Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault()).toLocalTime().format(
            java.time.format.DateTimeFormatter.ofPattern(if(prefs.get24Hour())"HH:mm" else "h:mm a",java.util.Locale.ENGLISH))
        val title=if(fa)"آلارم پیش رو · $time" else "Upcoming alarm · $time"
        val label=alarm.label.ifBlank{strings.defaultAlarmTitle}
        val stopLabel=if(fa)"خاموش"else "Turn off"
        fun advanceBuilder()=NotificationCompat.Builder(context,PasinApp.ADVANCE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(label)
            .setContentIntent(open).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM).setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter((trigger-System.currentTimeMillis()).coerceAtLeast(1L))
            .addAction(0,stopLabel,skip)
            .apply { CompactAlarmNotification.apply(this,context,title,label,stopLabel,skip,false) }
        val notification=advanceBuilder().setPublicVersion(advanceBuilder().build()).build()
        context.getSystemService(NotificationManager::class.java).notify("pasin-upcoming-${alarm.id}",1,notification)
    }

    suspend fun handleAdvance(context: Context,intent: Intent) {
        val db=(context.applicationContext as PasinApp).database
        val id=intent.getLongExtra(EXTRA_ITEM_ID,-1)
        val trigger=intent.getLongExtra(EXTRA_TRIGGER_AT,-1)
        val alarm=db.alarmDao().getById(id) ?: return
        if(!alarm.enabled || trigger<=System.currentTimeMillis() || nextTriggerMillisForAlarm(alarm)!=trigger || alarm.advanceMinutes<=0) return
        if(intent.action==ACTION_SKIP) {
            val updated=if(!alarm.isRepeating()) alarm.copy(enabled=false)
            else alarm.withoutOverride().copy(skipEpochDay=Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay())
            AlarmJournal.event(context,id,alarm.label,"skipped",trigger)
            cancelAlarm(context,id)
            db.alarmDao().update(updated)
            scheduleAlarm(context,updated)
        } else showAdvance(context,alarm,trigger)
    }

    fun scheduleAlarm(context: Context, alarm: AlarmItem): Boolean {
        clearAdvance(context,alarm.id)
        cancel(context, KIND_ALARM, alarm.id)
        cancelLegacy(context, KIND_ALARM, alarm.id)
        if (!alarm.enabled) {
            AlarmJournal.cancel(context,alarm.id,false)
            com.saeedgolchin.pasin.widget.PasinWidget.refresh(context)
            return false
        }
        val trigger = nextTriggerMillisForAlarm(alarm) ?: run {
            AlarmJournal.cancel(context,alarm.id,false)
            com.saeedgolchin.pasin.widget.PasinWidget.refresh(context)
            return false
        }
        val scheduled=schedule(context, KIND_ALARM, alarm.id, trigger)
        if(scheduled) {
            AlarmJournal.plan(context,alarm.id,false,trigger,alarm.label)
            scheduleAdvance(context,alarm,trigger)
        } else {
            AlarmJournal.cancel(context,alarm.id,false)
            AlarmJournal.event(context,alarm.id,alarm.label,"schedule_failed",trigger)
        }
        com.saeedgolchin.pasin.widget.PasinWidget.refresh(context)
        return scheduled
    }

    fun scheduleTask(context: Context, task: TaskItem): Boolean {
        cancel(context, KIND_TASK, task.id)
        cancelLegacy(context, KIND_TASK, task.id)
        val trigger = nextTriggerMillisForTask(task) ?: return false
        return schedule(context, KIND_TASK, task.id, trigger)
    }

    suspend fun cancelAlarm(context: Context, alarmId: Long) {
        WakeCheck.cancel(context,alarmId)
        AlarmJournal.cancel(context,alarmId,false)
        clearAdvance(context,alarmId)
        cancel(context, KIND_ALARM, alarmId)
        cancelLegacy(context, KIND_ALARM, alarmId)
        cancelSnooze(context, KIND_ALARM, alarmId)
    }

    suspend fun cancelTask(context: Context, taskId: Long) {
        cancel(context, KIND_TASK, taskId)
        cancelLegacy(context, KIND_TASK, taskId)
        cancelSnooze(context, KIND_TASK, taskId)
    }

    suspend fun cancelSnooze(context: Context, kind: String, id: Long) {
        if(kind==KIND_ALARM)AlarmJournal.cancel(context,id,true)
        cancel(context, kind, id, true)
        (context.applicationContext as PasinApp).database.snoozeDao().delete(kind, id)
    }

    suspend fun scheduleSnooze(context: Context, kind: String, id: Long, minutes: Int, count: Int = 1): Boolean {
        if(minutes<=0)return false
        return scheduleSnoozeAt(context,kind,id,System.currentTimeMillis()+minutes*60_000L,count)
    }

    suspend fun scheduleSnoozeAt(context:Context,kind:String,id:Long,trigger:Long,count:Int):Boolean {
        val now=System.currentTimeMillis()
        if(id<=0 || trigger<=now || trigger>now+24*60*60_000L || !canScheduleExact(context))return false
        val db=(context.applicationContext as PasinApp).database
        val alarm=if(kind==KIND_ALARM)db.alarmDao().getById(id)?:return false else null
        if(alarm?.isExcludedDate(Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay())==true)return false
        val regular=alarm?.takeIf{it.enabled}?.let{nextTriggerMillisForAlarm(it)}
        if(regular!=null && trigger>=regular)return false
        db.snoozeDao().upsert(SnoozeItem(kind,id,trigger,count))
        if(schedule(context,kind,id,trigger,true)) {
            if(alarm!=null)AlarmJournal.plan(context,id,true,trigger,alarm.label)
            com.saeedgolchin.pasin.widget.PasinWidget.refresh(context)
            return true
        }
        db.snoozeDao().delete(kind,id)
        return false
    }

    suspend fun restoreAll(context: Context, clockChanged:Boolean=false) = restoreMutex.withLock {
        AlarmJournal.reconcile(context,clockChanged)
        if(!canScheduleExact(context)) {
            Log.w("PasinAlarm","Restore deferred: exact alarm access unavailable")
            return@withLock
        }
        val db = (context.applicationContext as PasinApp).database
        val snoozes = db.snoozeDao().getAll()
        val today = LocalDate.now()
        db.alarmDao().getAll().forEach { old ->
            var alarm = old
            if (alarm.enabled && !alarm.isRepeating() && alarm.dateEpochDay == null) {
                val date = if (LocalTime.now().isBefore(LocalTime.of(alarm.hour, alarm.minute))) today else today.plusDays(1)
                alarm = alarm.copy(dateEpochDay = date.toEpochDay())
                db.alarmDao().update(alarm)
            }
            val pending=if(clockChanged)null else AlarmJournal.recentDue(context,alarm.id,false)
            if(alarm.enabled && pending!=null) {
                schedule(context,KIND_ALARM,alarm.id,pending)
                return@forEach
            }
            val changedDay=alarm.overrideEpochDay
            val changedMinute=alarm.overrideMinuteOfDay
            if(changedDay!=null && changedMinute!=null &&
                !LocalDate.ofEpochDay(changedDay).atTime(changedMinute/60,changedMinute%60).isAfter(LocalDateTime.now())) {
                alarm=alarm.withoutOverride().copy(lastOccurrenceEpochDay=changedDay)
                db.alarmDao().update(alarm)
            }
            if (alarm.enabled && nextTriggerMillisForAlarm(alarm) == null && !(alarm.isPaused() && alarm.dateEpochDay?.let{it>=today.toEpochDay()}==true)) {
                alarm = alarm.copy(enabled = false)
                db.alarmDao().update(alarm)
            }
            scheduleAlarm(context, alarm)
        }
        db.taskDao().getAll().forEach {
            if(PasinApp.TASKS_ENABLED)scheduleTask(context,it)else cancelTask(context,it.id)
        }
        snoozes.forEach { item ->
            if(!PasinApp.TASKS_ENABLED && item.kind==KIND_TASK)cancelSnooze(context,item.kind,item.itemId)
            else if (item.triggerAt > System.currentTimeMillis() || (!clockChanged && AlarmJournal.recentDue(context,item.itemId,true)==item.triggerAt)) {
                if(schedule(context,item.kind,item.itemId,item.triggerAt,true) && item.kind==KIND_ALARM) {
                    val alarm=db.alarmDao().getById(item.itemId)
                    if(alarm!=null)AlarmJournal.plan(context,item.itemId,true,item.triggerAt,alarm.label)
                }
            } else db.snoozeDao().delete(item.kind,item.itemId)
        }
        WakeCheck.restore(context)
        com.saeedgolchin.pasin.widget.PasinWidget.refresh(context)
    }

    const val ACTION_ADVANCE = "com.saeedgolchin.pasin.ADVANCE"
    const val ACTION_SKIP = "com.saeedgolchin.pasin.SKIP_ADVANCE"
    const val EXTRA_SNOOZE_COUNT = "extra_snooze_count"
    const val EXTRA_SNOOZE_LIMIT = "extra_snooze_limit"
    const val EXTRA_KIND = "extra_kind"
    const val EXTRA_ITEM_ID = "extra_item_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_TIME_TEXT = "extra_time_text"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_TRIGGER_AT = "extra_trigger_at"
    const val EXTRA_SOUND = "extra_sound"
    const val EXTRA_VIBRATION = "extra_vibration"
    const val EXTRA_GRADUAL = "extra_gradual"
    const val EXTRA_VOLUME = "extra_volume"
    const val EXTRA_WAKE_CHECK = "extra_wake_check"
    const val EXTRA_STOP_METHOD = "extra_stop_method"
    const val EXTRA_FLEXIBLE_SNOOZE = "extra_flexible_snooze"
    const val EXTRA_SPEAK_LABEL = "extra_speak_label"
    const val EXTRA_RING_MINUTES = "extra_ring_minutes"
    const val KIND_ALARM = "alarm"
    const val KIND_TASK = "task"
}

fun DayOfWeek.toPasinDayCode(): Int = when (this) {
    DayOfWeek.SATURDAY -> 1
    DayOfWeek.SUNDAY -> 2
    DayOfWeek.MONDAY -> 3
    DayOfWeek.TUESDAY -> 4
    DayOfWeek.WEDNESDAY -> 5
    DayOfWeek.THURSDAY -> 6
    DayOfWeek.FRIDAY -> 7
}

fun formatRemainingText(targetMillis: Long, nowMillis: Long = System.currentTimeMillis(), language: AppLanguage = AppLanguage.EN): String {
    val s = stringsFor(language)
    val diffMinutes = ((targetMillis - nowMillis).coerceAtLeast(0L)) / 60_000L
    val hours = diffMinutes / 60L
    val mins = diffMinutes % 60L
    return when {
        hours == 0L && mins == 0L -> s.remainingLessThanMinute
        hours == 0L -> s.remainingMinutesOnly(mins)
        mins == 0L -> s.remainingHoursOnly(hours)
        else -> s.remainingHoursAndMinutes(hours, mins)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as PasinApp
                val db = app.database
                if(WakeCheck.actions(intent.action)){WakeCheck.handle(context,intent);return@launch}
                if(intent.action==AlarmScheduler.ACTION_ADVANCE || intent.action==AlarmScheduler.ACTION_SKIP) {
                    AlarmScheduler.handleAdvance(context,intent);return@launch
                }
                val kind = intent.getStringExtra(AlarmScheduler.EXTRA_KIND) ?: return@launch
                val id = intent.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID, -1)
                val snoozed = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
                val trigger = intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT, -1)
                if (id <= 0 || trigger <= 0 || (!PasinApp.TASKS_ENABLED && kind==AlarmScheduler.KIND_TASK)) return@launch
                Log.i("PasinAlarm", "Received kind=$kind id=$id snooze=$snoozed delayMs=${System.currentTimeMillis()-trigger}")
                var snoozeCount=0
                if (snoozed) {
                    val entry=db.snoozeDao().get(kind,id) ?: return@launch
                    if(entry.triggerAt!=trigger) return@launch
                    snoozeCount=entry.count
                    db.snoozeDao().delete(kind,id)
                }
                val strings = stringsFor(app.preferences.getLanguage())
                val service = Intent(context, AlarmRingService::class.java)
                    .putExtra(AlarmScheduler.EXTRA_KIND, kind)
                    .putExtra(AlarmScheduler.EXTRA_ITEM_ID, id)
                    .putExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT,snoozeCount)
                if (kind == AlarmScheduler.KIND_ALARM) {
                    val alarm = db.alarmDao().getById(id) ?: return@launch
                    if (!snoozed && !alarm.enabled) return@launch
                    if(alarm.isExcludedDate(Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()) || alarm.isPaused())return@launch
                    if(!snoozed) context.getSystemService(NotificationManager::class.java).cancel("pasin-upcoming-$id",1)
                    if(!AlarmJournal.receive(context,id,snoozed,trigger,alarm.label))return@launch
                    if(!snoozed) {
                        WakeCheck.cancel(context,id)
                        val updated=AlarmScheduler.consumeOccurrence(alarm,trigger)
                        db.alarmDao().update(updated)
                        AlarmScheduler.scheduleAlarm(context,updated)
                    }
                    val fired=Instant.ofEpochMilli(trigger).atZone(ZoneId.systemDefault())
                    service.putExtra(AlarmScheduler.EXTRA_TITLE, alarm.label.ifBlank { strings.defaultAlarmTitle })
                        .putExtra(AlarmScheduler.EXTRA_TIME_TEXT, String.format(java.util.Locale.ENGLISH,"%02d:%02d",fired.hour,fired.minute))
                        .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT,trigger)
                        .putExtra(AlarmScheduler.EXTRA_FLEXIBLE_SNOOZE,alarm.flexibleSnooze)
                        .putExtra(AlarmScheduler.EXTRA_SPEAK_LABEL,alarm.speakLabel && alarm.label.isNotBlank())
                        .putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, alarm.snoozeMinutes)
                        .putExtra(AlarmScheduler.EXTRA_SNOOZE_LIMIT, alarm.snoozeLimit)
                        .putExtra(AlarmScheduler.EXTRA_SOUND, AlarmSounds.choose(alarm.soundUri,alarm.randomSounds()))
                        .putExtra(AlarmScheduler.EXTRA_WAKE_CHECK,alarm.wakeCheck)
                        .putExtra(AlarmScheduler.EXTRA_STOP_METHOD,alarm.stopMethod)
                        .putExtra(AlarmScheduler.EXTRA_VIBRATION, alarm.vibration)
                        .putExtra(AlarmScheduler.EXTRA_GRADUAL, alarm.gradualVolume)
                        .putExtra(AlarmScheduler.EXTRA_VOLUME, alarm.volumePercent)
                        .putExtra(AlarmScheduler.EXTRA_RING_MINUTES, alarm.ringMinutes)
                } else if (kind == AlarmScheduler.KIND_TASK) {
                    val task = db.taskDao().getById(id) ?: return@launch
                    val day = LocalDate.now().toEpochDay()
                    if (!snoozed) AlarmScheduler.scheduleTask(context, task)
                    if (!task.isActiveOn(day) || task.isDone(day)) return@launch
                    service.putExtra(AlarmScheduler.EXTRA_TITLE, task.title)
                        .putExtra(AlarmScheduler.EXTRA_TIME_TEXT, task.formattedTime() ?: "")
                        .putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, 5)
                } else return@launch
                com.saeedgolchin.pasin.widget.PasinWidget.refresh(context)
                context.startForegroundService(service)
            } catch (e: Exception) {
                Log.e("Pasin", "Unable to deliver alarm", e)
            } finally { result.finish() }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { AlarmScheduler.restoreAll(context, intent.action==Intent.ACTION_TIME_CHANGED || intent.action==Intent.ACTION_TIMEZONE_CHANGED) }
            catch (e: Exception) { Log.e("Pasin", "Unable to restore alarms", e) }
            finally { result.finish() }
        }
    }
}
