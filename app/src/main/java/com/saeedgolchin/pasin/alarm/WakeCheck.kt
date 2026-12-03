package com.saeedgolchin.pasin.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.NotificationChannel
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import com.saeedgolchin.pasin.PasinApp
import com.saeedgolchin.pasin.MainActivity
import com.saeedgolchin.pasin.model.AlarmItem
import com.saeedgolchin.pasin.ui.locale.AppLanguage
import com.saeedgolchin.pasin.ui.locale.stringsFor
import com.saeedgolchin.pasin.ui.theme.PasinTheme
import com.saeedgolchin.pasin.ui.theme.applyPasinSystemBars
import kotlinx.coroutines.delay
import java.time.*
import kotlin.math.max

/** Optional two-stage, one-shot wake check; never changes the regular alarm rule. */
object WakeCheck {
    const val PROMPT="com.saeedgolchin.pasin.WAKE_PROMPT"
    const val DEADLINE="com.saeedgolchin.pasin.WAKE_DEADLINE"
    const val CONFIRM="com.saeedgolchin.pasin.WAKE_CONFIRM"
    const val EXTRA_DEADLINE="wake_deadline"
    const val CHANNEL="pasin_wake_check_v1"
    private const val PROMPT_DELAY=300_000L
    private const val CONFIRM_WINDOW=60_000L
    private const val MAX_LATE=120_000L
    private fun prefs(c:Context)=c.applicationContext.getSharedPreferences("pasin_wake_checks",Context.MODE_PRIVATE)
    private fun key(id:Long)="check:$id"
    private fun manager(c:Context)=c.getSystemService(AlarmManager::class.java)
    fun active(c:Context,id:Long,deadline:Long)=deadline>0 && prefs(c).getLong(key(id),0)==deadline
    private fun intent(c:Context,id:Long,deadline:Long,action:String)=Intent(c,AlarmReceiver::class.java)
        .setAction(action).setData(Uri.parse("pasin://wake/$action/$id"))
        .putExtra(AlarmScheduler.EXTRA_ITEM_ID,id).putExtra(EXTRA_DEADLINE,deadline)
    private fun pending(c:Context,id:Long,d:Long,action:String,flags:Int=PendingIntent.FLAG_UPDATE_CURRENT)=
        PendingIntent.getBroadcast(c,0,intent(c,id,d,action),flags or PendingIntent.FLAG_IMMUTABLE)
    @Synchronized fun cancel(c:Context,id:Long) {
        prefs(c).edit().remove(key(id)).commit()
        for(action in listOf(PROMPT,DEADLINE,CONFIRM))pending(c,id,0,action,PendingIntent.FLAG_NO_CREATE)?.let{
            manager(c).cancel(it);it.cancel()
        }
        c.getSystemService(NotificationManager::class.java).cancel("pasin-wake-$id",1)
    }
    fun actions(action:String?)=action==PROMPT||action==DEADLINE||action==CONFIRM

    fun canPlan(alarm:AlarmItem,deadline:Long,now:LocalDateTime=LocalDateTime.now()):Boolean {
        if(!alarm.wakeCheck || alarm.isPaused(now.toLocalDate().toEpochDay()))return false
        val day=Instant.ofEpochMilli(deadline).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        if(alarm.isExcludedDate(day))return false
        val next=if(alarm.enabled)AlarmScheduler.nextTriggerMillisForAlarm(alarm,now)else null
        return next==null || next>deadline
    }
    @Synchronized fun start(c:Context,alarm:AlarmItem,now:Long=System.currentTimeMillis()):Boolean {
        val deadline=now+PROMPT_DELAY+CONFIRM_WINDOW
        if(!AlarmScheduler.canScheduleExact(c)||!canPlan(alarm,deadline))return false
        cancel(c,alarm.id)
        prefs(c).edit().putLong(key(alarm.id),deadline).commit()
        if(!schedule(c,alarm.id,deadline)){cancel(c,alarm.id);return false}
        AlarmJournal.event(c,alarm.id,alarm.label,"wake_check_scheduled",deadline)
        return true
    }
    private fun schedule(c:Context,id:Long,deadline:Long):Boolean=runCatching {
        val now=System.currentTimeMillis()
        if(deadline-CONFIRM_WINDOW>now)
            manager(c).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,deadline-CONFIRM_WINDOW,pending(c,id,deadline,PROMPT)!!)
        else if(deadline>now)showPrompt(c,id,deadline)
        val show=PendingIntent.getActivity(c,9330,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager(c).setAlarmClock(AlarmManager.AlarmClockInfo(max(now+100,deadline),show),pending(c,id,deadline,DEADLINE)!!)
        true
    }.getOrDefault(false)

    private fun showPrompt(c:Context,id:Long,deadline:Long) {
        if(!active(c,id,deadline)||deadline<=System.currentTimeMillis())return
        val app=c.applicationContext as PasinApp
        val fa=app.preferences.getLanguage()==AppLanguage.FA
        val nm=c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL,if(fa)"بررسی بیداری"else "Wake-up check",NotificationManager.IMPORTANCE_HIGH))
        val launch=Intent(c,WakeCheckActivity::class.java).setData(Uri.parse("pasin://wake/check/$id/$deadline"))
            .putExtra(AlarmScheduler.EXTRA_ITEM_ID,id).putExtra(EXTRA_DEADLINE,deadline)
        val open=PendingIntent.getActivity(c,0,launch,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification=NotificationCompat.Builder(c,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(if(fa)"بیدار شدی؟"else "Are you awake?")
            .setContentText(if(fa)"تأیید کنید تا دوباره زنگ نزند."else "Confirm to prevent another alarm.")
            .setContentIntent(open).setFullScreenIntent(open,true).setCategory(NotificationCompat.CATEGORY_ALARM).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true).setOnlyAlertOnce(true).setTimeoutAfter((deadline-System.currentTimeMillis()).coerceAtLeast(1))
            .addAction(0,if(fa)"بله، بیدارم"else "I'm awake",pending(c,id,deadline,CONFIRM)).build()
        runCatching{nm.notify("pasin-wake-$id",1,notification)}
    }
    suspend fun handle(c:Context,intent:Intent) {
        val id=intent.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID,-1)
        val deadline=intent.getLongExtra(EXTRA_DEADLINE,-1)
        if(!active(c,id,deadline))return
        val app=c.applicationContext as PasinApp
        val dao=app.database.alarmDao()
        val alarm=dao.getById(id) ?: run{cancel(c,id);return}
        when(intent.action) {
            CONFIRM->{
                if(!claim(c,id,deadline))return
                AlarmJournal.event(c,id,alarm.label,"wake_confirmed",deadline)
                if(alarm.shouldAutoDeleteAfterStop())dao.delete(alarm)
            }
            PROMPT->showPrompt(c,id,deadline)
            DEADLINE->{
                if(System.currentTimeMillis()+1000<deadline)return
                if(!claim(c,id,deadline))return
                if(System.currentTimeMillis()-deadline>MAX_LATE || !canPlan(alarm,deadline)) {
                    AlarmJournal.event(c,id,alarm.label,"wake_check_expired",deadline)
                    if(alarm.shouldAutoDeleteAfterStop())dao.delete(alarm)
                    return
                }
                AlarmJournal.event(c,id,alarm.label,"wake_recheck",deadline)
                val title=alarm.label.ifBlank{stringsFor(app.preferences.getLanguage()).defaultAlarmTitle}
                val t=Instant.ofEpochMilli(deadline).atZone(ZoneId.systemDefault())
                val ring=Intent(c,AlarmRingService::class.java)
                    .putExtra(AlarmScheduler.EXTRA_KIND,AlarmScheduler.KIND_ALARM)
                    .putExtra(AlarmScheduler.EXTRA_ITEM_ID,id)
                    .putExtra(AlarmScheduler.EXTRA_TITLE,title)
                    .putExtra(AlarmScheduler.EXTRA_TIME_TEXT,String.format(java.util.Locale.ENGLISH,"%02d:%02d",t.hour,t.minute))
                    .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT,deadline)
                    .putExtra(AlarmScheduler.EXTRA_SOUND,AlarmSounds.choose(alarm.soundUri,alarm.randomSounds()))
                    .putExtra(AlarmScheduler.EXTRA_VIBRATION,alarm.vibration)
                    .putExtra(AlarmScheduler.EXTRA_GRADUAL,alarm.gradualVolume)
                    .putExtra(AlarmScheduler.EXTRA_VOLUME,alarm.volumePercent)
                    .putExtra(AlarmScheduler.EXTRA_RING_MINUTES,alarm.ringMinutes)
                    .putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES,alarm.snoozeMinutes)
                    .putExtra(AlarmScheduler.EXTRA_SNOOZE_LIMIT,alarm.snoozeLimit)
                    .putExtra(AlarmScheduler.EXTRA_STOP_METHOD,alarm.stopMethod)
                    .putExtra(AlarmScheduler.EXTRA_FLEXIBLE_SNOOZE,alarm.flexibleSnooze)
                    .putExtra(AlarmScheduler.EXTRA_SPEAK_LABEL,alarm.speakLabel&&alarm.label.isNotBlank())
                    .putExtra(AlarmScheduler.EXTRA_WAKE_CHECK,false)
                c.startForegroundService(ring)
            }
        }
        com.saeedgolchin.pasin.widget.PasinWidget.refresh(c)
    }
    @Synchronized private fun claim(c:Context,id:Long,deadline:Long):Boolean {
        if(!active(c,id,deadline))return false
        cancel(c,id)
        return true
    }
    fun confirm(c:Context,id:Long,deadline:Long) { c.sendBroadcast(intent(c,id,deadline,CONFIRM)) }
    suspend fun restore(c:Context) {
        val dao=(c.applicationContext as PasinApp).database.alarmDao()
        for((k,v) in prefs(c).all) {
            if(!k.startsWith("check:"))continue
            val id=k.substringAfter("check:").toLongOrNull()?:continue
            val d=v as? Long?:continue
            val alarm=dao.getById(id)
            if(alarm==null || !canPlan(alarm,d) || System.currentTimeMillis()-d>MAX_LATE) {
                cancel(c,id)
                if(alarm?.shouldAutoDeleteAfterStop()==true)dao.delete(alarm)
            } else if(!schedule(c,id,d)) {
                AlarmJournal.event(c,id,alarm.label,"wake_check_failed",d)
                cancel(c,id)
            }
        }
    }
}

class WakeCheckActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true)}
        val app=applicationContext as PasinApp
        val id=intent.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID,-1)
        val deadline=intent.getLongExtra(WakeCheck.EXTRA_DEADLINE,-1)
        val fa=app.preferences.getLanguage()==AppLanguage.FA
        if(!WakeCheck.active(this,id,deadline)){finish();return}
        applyPasinSystemBars(window,app.preferences.getThemeMode())
        setContent {
            var seconds by remember{mutableLongStateOf(((deadline-System.currentTimeMillis())/1000).coerceAtLeast(0))}
            LaunchedEffect(Unit){
                while(WakeCheck.active(this@WakeCheckActivity,id,deadline)&&System.currentTimeMillis()<deadline) {
                    seconds=((deadline-System.currentTimeMillis()+999)/1000).coerceAtLeast(0)
                    delay(200)
                }
                finish()
            }
            PasinTheme(themeMode=app.preferences.getThemeMode()) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(28.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Icon(Icons.Rounded.WbSunny,null,Modifier.size(48.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(24.dp))
                    Text(if(fa)"بیدار شدی؟"else "Are you awake?",fontSize=28.sp,fontWeight=FontWeight.Medium)
                    Text(String.format(java.util.Locale.ENGLISH,"%02d:%02d",seconds/60,seconds%60),fontSize=54.sp,fontWeight=FontWeight.Light)
                    Spacer(Modifier.height(12.dp))
                    Text(if(fa)"اگر تأیید نکنی، دوباره زنگ می‌زند."else "Your alarm rings again if you don't confirm.",
                        fontSize=14.sp,textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(36.dp))
                    Button(onClick={WakeCheck.confirm(this@WakeCheckActivity,id,deadline);finish()},modifier=Modifier.fillMaxWidth().height(56.dp)){
                        Text(if(fa)"بله، بیدارم"else "I'm awake",fontSize=17.sp)
                    }
                }
            }
        }
    }
}
