package com.saeedgolchin.pasin

import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.app.Instrumentation
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.saeedgolchin.pasin.alarm.*
import com.saeedgolchin.pasin.model.AlarmItem
import com.saeedgolchin.pasin.model.AlarmGroup
import com.saeedgolchin.pasin.ui.locale.AppLanguage
import com.saeedgolchin.pasin.data.AlarmBackup
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.*
import java.time.LocalDateTime

class PasinSmokeInstrumentation:Instrumentation() {
    private var mode:String?=null
    override fun onCreate(arguments:Bundle?) { super.onCreate(arguments);mode=arguments?.getString("mode");start() }
    private fun management() {
        val app=targetContext.applicationContext as PasinApp
        val result=Bundle()
        val ids=mutableListOf<Long>()
        val groups=mutableListOf<Long>()
        var ringId=0L
        var success=false
        val backup=File(app.cacheDir,"pasin-management-test.json")
        try {
            runBlocking(Dispatchers.IO) {
                val db=app.database
                val dao=db.alarmDao()
                val unique="Pasin QA "+System.currentTimeMillis()
                val now=LocalDateTime.now()
                val upcoming=dao.getAll().filter{it.enabled}.mapNotNull{AlarmScheduler.nextTriggerMillisForAlarm(it)}+
                    db.snoozeDao().getAll().map{it.triggerAt}
                check(upcoming.none{it in System.currentTimeMillis()..(System.currentTimeMillis()+90000)}){"Existing alarm due soon"}
                check(AlarmRingService.current.value==null){"Existing alarm is ringing"}
                val gid=db.alarmGroupDao().insert(AlarmGroup(name=unique))
                groups.add(gid)
                val future=now.plusHours(3)
                val source=AlarmItem(hour=future.hour,minute=future.minute,alarmGroupId=gid,label=unique,
                    repeatDaysCsv="1,2,3,4,5,6,7",wakeCheck=true,stopMethod="tap",soundUri=AlarmSounds.RANDOM,
                    randomSoundsCsv="pasin:classic,pasin:piano",enabled=true)
                val id=dao.insert(source);ids.add(id)
                val a=source.copy(id=id)
                check(AlarmScheduler.scheduleAlarm(app,a))
                val resume=LocalDate.now().plusDays(3).toEpochDay()
                AlarmScheduler.cancelAlarm(app,id)
                dao.update(a.copy(pauseUntilEpochDay=resume,exceptionDaysCsv=resume.toString()))
                val paused=dao.getById(id)!!
                check(AlarmScheduler.scheduleAlarm(app,paused))
                val actual=AlarmScheduler.nextTriggerMillisForAlarm(paused)!!
                check(Instant.ofEpochMilli(actual).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()==resume+1)
                result.putBoolean("vacationAndExceptions",true)
                AlarmScheduler.cancelAlarm(app,id)
                dao.update(a.copy(enabled=false))
                // Back up via an actual file provider, then validate the selected data without modifying existing user alarms.
                AlarmBackup.export(app,Uri.fromFile(backup))
                val data=AlarmBackup.read(app,Uri.fromFile(backup))
                check(data.alarms.any{it.label==unique&&it.wakeCheck&&it.stopMethod=="tap"&&it.randomSounds().size==2})
                check(data.groups.any{it.name==unique})
                result.putBoolean("backupRoundTrip",true)
                val restored=AlarmBackup.restore(app,AlarmBackup.Data(listOf(AlarmGroup(1,unique+" Restore")),
                    listOf(a.copy(id=0,alarmGroupId=1,label=unique+" Restore")),JSONObject()),false)
                val restoredGroup=db.alarmGroupDao().getAll().single{it.name==unique+" Restore"}
                groups.add(restoredGroup.id)
                val restoredAlarm=dao.getAll().single{it.label==unique+" Restore"}
                ids.add(restoredAlarm.id)
                check(restored.added==1&&!restoredAlarm.enabled&&restoredAlarm.alarmGroupId==restoredGroup.id)
                result.putBoolean("backupRestoreDisabled",true)
                // A shortened test deadline uses the same production pending-intent and notification code.
                ringId=id
                val alarm=dao.getById(id)!!
                val start1=System.currentTimeMillis()-360000L+20000L
                val deadline1=start1+360000L
                check(WakeCheck.start(app,alarm,start1))
                WakeCheck.confirm(app,id,deadline1)
                withTimeout(7000){while(WakeCheck.active(app,id,deadline1))delay(100)}
                withTimeout(3000){while(AlarmJournal.entries(app).none{it.id==id&&it.status=="wake_confirmed"})delay(100)}
                result.putBoolean("wakeConfirmationCancelsRepeat",true)
                val start2=System.currentTimeMillis()-360000L+8000L
                check(WakeCheck.start(app,alarm,start2))
                withTimeout(25000){while(AlarmRingService.current.value?.id!=id)delay(100)}
                check(AlarmRingService.current.value?.wakeCheck==false)
                check(AlarmRingService.current.value?.stopMethod=="tap")
                check(AlarmRingService.current.value?.sound in listOf("pasin:classic","pasin:piano"))
                app.startService(Intent(app,AlarmRingService::class.java).setAction(AlarmRingService.ACTION_STOP))
                withTimeout(7000){while(AlarmRingService.current.value?.id==id)delay(100)}
                check(AlarmJournal.entries(app).any{it.id==id&&it.status=="wake_recheck"})
                result.putBoolean("wakeDeadlineRingsAgain",true)
                result.putBoolean("randomSoundAndStopMethodPropagated",true)
                result.putString("result","PASS")
                success=true
            }
        }catch(e:Throwable){result.putString("error",e.toString());Log.e("PasinSmoke","Management test failed",e)}
        finally {
            runBlocking(Dispatchers.IO) {
                if(ringId>0&&AlarmRingService.current.value?.id==ringId){
                    app.startService(Intent(app,AlarmRingService::class.java).setAction(AlarmRingService.ACTION_STOP))
                    withTimeoutOrNull(4000){while(AlarmRingService.current.value?.id==ringId)delay(100)}
                }
                for(id in ids){AlarmScheduler.cancelAlarm(app,id);app.database.alarmDao().deleteById(id)}
                for(g in groups){app.database.alarmDao().ungroup(g);app.database.alarmGroupDao().delete(g)}
                backup.delete()
                AlarmScheduler.restoreAll(app)
            }
            finish(if(success)Activity.RESULT_OK else Activity.RESULT_CANCELED,result)
        }
    }
    /** Check the payload that SystemUI receives, including its public lock-screen version.
     *  The OEM still controls the actual collapsed notification height and visible actions. */
    private fun assertNativeNotification(n:Notification,label:String,actionCount:Int,fa:Boolean,ringing:Boolean) {
        check(n.category==Notification.CATEGORY_ALARM){"Alarm category missing"}
        check(n.visibility==Notification.VISIBILITY_PUBLIC){"Public visibility missing"}
        val compact=CompactAlarmNotification.supported(targetContext) && (!ringing || n.contentView!=null)
        if(!compact)check(n.contentView==null && n.headsUpContentView==null && n.bigContentView==null){"Stock devices should use native layout"}
        else check(n.contentView!=null){"OEM inline action missing"}
        check(n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()==label){"Label missing"}
        check(n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.isNotBlank()==true){"Title missing"}
        check(!n.extras.getBoolean(Notification.EXTRA_SHOW_WHEN)){"Redundant notification timestamp"}
        val expected=if(fa)"خاموش"else "Turn off"
        check(n.actions?.size==actionCount){"Incorrect action count"}
        check(n.actions[0].title.toString()==expected){"Turn off missing"}
        val public=n.publicVersion?:error("Public notification missing")
        if(!compact)check(public.contentView==null && public.headsUpContentView==null && public.bigContentView==null){"Custom public layout on stock device"}
        else check(public.contentView!=null){"OEM public inline action missing"}
        check(public.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()==label){"Public label missing"}
        check(public.actions?.size==actionCount && public.actions[0].title.toString()==expected){"Public Turn off missing"}
        check(n.contentIntent!=null){"Notification cannot open app"}
        if(ringing){
            check(n.flags and Notification.FLAG_ONGOING_EVENT != 0){"Ringing notification not ongoing"}
            // Android may strip FSI when special access is denied. Sound and actions
            // must still work in that case, so don't assert it is granted by the OS.
        }else check(n.fullScreenIntent==null){"Advance notification must not launch full screen"}
    }

    private fun restoreAndStaleAdvance() {
        val app=targetContext.applicationContext as PasinApp
        val nm=app.getSystemService(NotificationManager::class.java)
        val result=Bundle()
        val ids=mutableListOf<Long>()
        var success=false
        try {
            runBlocking(Dispatchers.IO) {
                val dao=app.database.alarmDao()
                val original=LocalDateTime.now().plusMinutes(3)
                val label="Pasin restore QA "+System.currentTimeMillis()
                val a=AlarmItem(hour=original.hour,minute=original.minute,label=label,
                    dateEpochDay=original.toLocalDate().toEpochDay(),explicitDate=true,advanceMinutes=5)
                val id=dao.insert(a);ids.add(id)
                val row=a.copy(id=id)
                check(AlarmScheduler.scheduleAlarm(app,row))
                val old=withTimeout(6000){
                    while(nm.activeNotifications.none{it.tag=="pasin-upcoming-$id"})delay(100)
                    nm.activeNotifications.single{it.tag=="pasin-upcoming-$id"}.notification.actions[0].actionIntent
                }
                // Restore from the saved schedule after cancellation; do not mutate unrelated alarms.
                AlarmScheduler.cancelAlarm(app,id)
                AlarmScheduler.restoreAll(app)
                withTimeout(6000){while(nm.activeNotifications.none{it.tag=="pasin-upcoming-$id"})delay(100)}
                check(dao.getById(id)?.enabled==true)
                result.putBoolean("scheduleRestoredFromDatabase",true)
                // Editing the next date must invalidate an old notification, not stop the edited alarm.
                AlarmScheduler.cancelAlarm(app,id)
                val later=original.plusHours(2)
                val edited=row.copy(hour=later.hour,minute=later.minute,dateEpochDay=later.toLocalDate().toEpochDay())
                dao.update(edited)
                check(AlarmScheduler.scheduleAlarm(app,edited))
                // Cancellation of a stale PendingIntent is itself a successful invalidation.
                runCatching{old.send()}
                delay(700)
                check(dao.getById(id)?.enabled==true){"Stale action disabled edited alarm"}
                check(AlarmScheduler.nextTriggerMillisForAlarm(dao.getById(id)!!)==AlarmScheduler.nextTriggerMillisForAlarm(edited))
                result.putBoolean("staleAdvanceCannotCancelEditedAlarm",true)
                result.putString("result","PASS")
                success=true
            }
        } catch(e:Throwable){result.putString("error",e.toString());Log.e("PasinSmoke","Restore test failed",e)}
        finally{
            runBlocking(Dispatchers.IO){for(id in ids){AlarmScheduler.cancelAlarm(app,id);app.database.alarmDao().deleteById(id)}}
            finish(if(success)Activity.RESULT_OK else Activity.RESULT_CANCELED,result)
        }
    }

    private fun upcomingNotification() {
        val app=targetContext.applicationContext as PasinApp
        val nm=app.getSystemService(android.app.NotificationManager::class.java)
        val result=Bundle()
        val ids=mutableListOf<Long>()
        var success=false
        try {
            runBlocking(Dispatchers.IO) {
                val dao=app.database.alarmDao()
                val next=LocalDateTime.now().plusMinutes(3)
                for(repeating in listOf(false,true)) {
                    val a=AlarmItem(hour=next.hour,minute=next.minute,
                        label="Pasin upcoming QA",dateEpochDay=next.toLocalDate().toEpochDay(),
                        repeatDaysCsv=if(repeating)"1,2,3,4,5,6,7"else "",
                        explicitDate=!repeating,advanceMinutes=5)
                    val id=dao.insert(a);ids.add(id)
                    check(AlarmScheduler.scheduleAlarm(app,a.copy(id=id)))
                    val tag="pasin-upcoming-$id"
                    val n=withTimeout(6000) {
                        var found=nm.activeNotifications.firstOrNull{it.tag==tag}
                        while(found==null){delay(100);found=nm.activeNotifications.firstOrNull{it.tag==tag}}
                        found.notification
                    }
                    assertNativeNotification(n,a.label,1,app.preferences.getLanguage()==AppLanguage.FA,false)
                    runOnMainSync {
                        val density=app.resources.displayMetrics.density
                        for(headsUp in listOf(false,true)) {
                            val parent=android.widget.FrameLayout(app)
                            val view=CompactAlarmNotification.view(app,"Alarm · 20:59","Test Alarm","Turn off",n.actions[0].actionIntent,headsUp)
                                .apply(app,parent)
                            val w=(320*density).toInt()
                            parent.addView(view)
                            parent.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,android.view.View.MeasureSpec.EXACTLY),
                                android.view.View.MeasureSpec.makeMeasureSpec((48*density).toInt(),android.view.View.MeasureSpec.AT_MOST))
                            parent.layout(0,0,parent.measuredWidth,parent.measuredHeight)
                            val button=view.findViewById<android.view.View>(R.id.upcoming_turn_off)
                            check(view.measuredHeight<=((if(headsUp)26 else 32)*density).toInt()+1){"Notification too tall"}
                            val titleView=view.findViewById<android.widget.TextView>(R.id.upcoming_time)
                            check(titleView.maxLines==1){"Multi-line title risks clipping"}
                            check(titleView.top>=0 && titleView.bottom<=view.measuredHeight){"Title outside layout"}
                            check(button.measuredWidth>0 && button.measuredHeight>0 && button.hasOnClickListeners()){"Inline action missing"}
                            check(button.left>=0 && button.right<=view.measuredWidth && button.bottom<=view.measuredHeight){"Inline action clipped"}
                            if(!headsUp)check(button.performClick()){"Inline action did not dispatch"}
                        }
                    }
                    result.putBoolean("compactLayoutWithin48Dp",true)
                    withTimeout(7000) {
                        while(true) {
                            val row=dao.getById(id)?:error("Alarm disappeared")
                            val skipped=if(repeating)row.enabled&&row.skipEpochDay==next.toLocalDate().toEpochDay() else !row.enabled
                            if(skipped&&nm.activeNotifications.none{it.tag==tag})break
                            delay(100)
                        }
                    }
                    result.putBoolean(if(repeating)"repeatPreservedAndOccurrenceSkipped"else "oneTimeTurnedOff",true)
                }
                result.putBoolean("nativeAndPublicActions",true)
                result.putString("result","PASS")
                success=true
            }
        }catch(e:Throwable){result.putString("error",e.toString());Log.e("PasinSmoke","Upcoming test failed",e)}
        finally{
            runBlocking(Dispatchers.IO){for(id in ids){AlarmScheduler.cancelAlarm(app,id);app.database.alarmDao().deleteById(id)}}
            finish(if(success)Activity.RESULT_OK else Activity.RESULT_CANCELED,result)
        }
    }
    private fun updateFeedChecks() {
        val result=Bundle()
        try {
            val pkg=targetContext.packageName
            val endpoint="https://updates.example.org/pasin/releases.json"
            fun offer(code:Long,channel:String="myket",url:String="https://updates.example.org/pasin.apk",packageName:String=pkg) =
                org.json.JSONObject().put("package",packageName).put("channels",
                    org.json.JSONObject().put(channel,org.json.JSONObject().put("versionCode",code).put("versionName","2.0").put("url",url)))
            val source=com.saeedgolchin.pasin.ui.screens.UpdateStore.MYKET
            val available=com.saeedgolchin.pasin.ui.screens.UpdateState.AVAILABLE
            val current=com.saeedgolchin.pasin.ui.screens.UpdateState.CURRENT
            val unknown=com.saeedgolchin.pasin.ui.screens.UpdateState.UNKNOWN
            fun parse(json:org.json.JSONObject,store:com.saeedgolchin.pasin.ui.screens.UpdateStore?=source)=
                com.saeedgolchin.pasin.ui.screens.parseUpdateFeed(json,pkg,22L,store,endpoint)
            check(parse(offer(23)).state==available)
            check(parse(offer(22)).state==current)
            check(parse(offer(21)).state==current)
            check(parse(offer(23,"bazaar")).state==unknown)
            check(parse(offer(23,packageName="other.app")).state==unknown)
            check(parse(offer(23,"direct"),null).state==available)
            check(parse(offer(23,"direct","http://updates.example.org/pasin.apk"),null).state==unknown)
            check(parse(offer(23,"direct","https://other.example.org/pasin.apk"),null).state==unknown)
            result.putBoolean("newVersionOnly",true)
            result.putBoolean("storeIsolation",true)
            result.putBoolean("rejectInvalidDirectUrl",true)
            result.putString("result","PASS")
            finish(Activity.RESULT_OK,result)
        }catch(e:Throwable){
            result.putString("error",e.toString());finish(Activity.RESULT_CANCELED,result)
        }
    }

    /** Visual-only notification preview on an emulator. Exercises the actual RemoteViews
     * in stock SystemUI; it does not pretend to emulate HyperOS or ring a real alarm. */
    private fun visualNotification() {
        val app=targetContext.applicationContext as PasinApp
        val nm=app.getSystemService(NotificationManager::class.java)
        val result=Bundle()
        val tag="pasin-visual-qa"
        val id=17061
        var ok=false
        try {
            check(Build.HARDWARE.contains("ranchu")||Build.MODEL.startsWith("sdk_gphone")){"Emulator only"}
            val open=PendingIntent.getActivity(app,17061,Intent(app,MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            fun builder(compact:Boolean)=androidx.core.app.NotificationCompat.Builder(app,PasinApp.ALARM_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Alarm · 21:15")
                .setContentText("Pasin Ring Test").setShowWhen(false)
                .setCategory(androidx.core.app.NotificationCompat.CATEGORY_ALARM)
                .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(0,"Turn off",open).setContentIntent(open).apply {
                    if(compact){
                        setStyle(androidx.core.app.NotificationCompat.DecoratedCustomViewStyle())
                        setCustomContentView(CompactAlarmNotification.view(app,"Alarm · 21:15","Pasin Ring Test","Turn off",open))
                        setCustomHeadsUpContentView(CompactAlarmNotification.view(app,"Alarm · 21:15","Pasin Ring Test","Turn off",open,true))
                    }
                }
            fun shell(cmd:String){android.os.ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(cmd)).use{it.readBytes()}}
            fun screenshot(name:String){
                val bmp=uiAutomation.takeScreenshot()?:error("Screenshot unavailable")
                val file=File(app.getExternalFilesDir(null),name)
                file.outputStream().use{bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
                bmp.recycle()
                result.putString(name,file.absolutePath)
            }
            shell("input keyevent KEYCODE_HOME")
            shell("cmd statusbar collapse")
            for(compact in listOf(false,true)){
                val n=builder(compact).setPublicVersion(builder(compact).build()).build()
                nm.notify(tag,id,n)
                SystemClock.sleep(900)
                screenshot(if(compact)"qa-compact-heads.png"else "qa-native-heads.png")
                shell("cmd statusbar expand-notifications")
                SystemClock.sleep(700)
                screenshot(if(compact)"qa-compact-shade.png"else "qa-native-shade.png")
                nm.cancel(tag,id)
                shell("cmd statusbar collapse")
                SystemClock.sleep(500)
            }
            result.putString("result","PASS");ok=true
        }catch(e:Throwable){result.putString("error",e.toString())}
        finally{nm.cancel(tag,id);finish(if(ok)Activity.RESULT_OK else Activity.RESULT_CANCELED,result)}
    }

    override fun onStart() {
        if(mode=="management"){management();return}
        if(mode=="upcoming"){upcomingNotification();return}
        if(mode=="restore"){restoreAndStaleAdvance();return}
        if(mode=="updates"){updateFeedChecks();return}
        if(mode=="visual"){visualNotification();return}
        val result=Bundle()
        var id=0L
        var resultCode=Activity.RESULT_CANCELED
        val app=targetContext.applicationContext as PasinApp
        try {
            runBlocking(Dispatchers.IO) {
                val db=app.database
                val current=System.currentTimeMillis()
                AlarmScheduler.restoreAll(app)
                check(AlarmRingService.current.value==null){"Existing alarm is ringing"}
                val upcoming=db.alarmDao().getAll().filter{it.enabled}.mapNotNull{AlarmScheduler.nextTriggerMillisForAlarm(it)}+
                    db.taskDao().getAll().mapNotNull{AlarmScheduler.nextTriggerMillisForTask(it)}+db.snoozeDao().getAll().map{it.triggerAt}
                check(upcoming.none{it in current..(current+90000)}){"Existing alarm due soon; no test performed"}
                val pm=app.getSystemService(PowerManager::class.java)
                val km=app.getSystemService(KeyguardManager::class.java)
                result.putBoolean("lockedBefore",km.isKeyguardLocked)
                result.putBoolean("secureLockConfigured",km.isDeviceSecure)
                val nm=app.getSystemService(NotificationManager::class.java)
                val fsi=Build.VERSION.SDK_INT<34 || nm.canUseFullScreenIntent()
                result.putBoolean("fullScreenPermission",fsi)
                result.putString("device",Build.MANUFACTURER+" "+Build.MODEL)
                result.putInt("sdk",Build.VERSION.SDK_INT)
                result.putBoolean("interactiveBefore",pm.isInteractive)
                check(!pm.isInteractive){"Screen is not asleep; no locked alarm test performed"}
                val am=app.getSystemService(AudioManager::class.java)
                result.putString("systemAlarmVolume","${am.getStreamVolume(AudioManager.STREAM_ALARM)}/${am.getStreamMaxVolume(AudioManager.STREAM_ALARM)}")
                // Prepare every bundled source using the real media framework.
                AlarmSounds.builtIn.forEach { sound ->
                    val uri=AlarmSounds.candidates(app,sound.key).first()
                    val mp=AlarmSounds.open(app,uri,.4f,false)
                    check(mp!=null){"Invalid bundled sound: ${sound.key}"}
                    check(mp.duration>0){"Empty bundled sound: ${sound.key}"}
                    mp.release()
                }
                result.putInt("bundledSoundsPrepared",AlarmSounds.builtIn.size)
                val next=LocalDateTime.now().plusMinutes(2)
                val alarm=AlarmItem(hour=next.hour,minute=next.minute,label="Pasin audio test",dateEpochDay=next.toLocalDate().toEpochDay(),
                    autoDeleteOnce=false,soundUri=AlarmSounds.DEFAULT,gradualVolume=false,ringMinutes=1)
                id=db.alarmDao().insert(alarm)
                check(AlarmScheduler.scheduleAlarm(app,alarm.copy(id=id))){"Alarm scheduling failed"}
                // Move only this temporary test PendingIntent forward so the device test finishes promptly.
                val trigger=System.currentTimeMillis()+8000L
                val intent=Intent(app,AlarmReceiver::class.java).setData(Uri.parse("pasin://alarm/regular/alarm/$id"))
                    .putExtra(AlarmScheduler.EXTRA_KIND,AlarmScheduler.KIND_ALARM)
                    .putExtra(AlarmScheduler.EXTRA_ITEM_ID,id)
                    .putExtra(AlarmScheduler.EXTRA_IS_SNOOZE,false)
                    .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT,trigger)
                val pending=PendingIntent.getBroadcast(app,0,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val show=PendingIntent.getActivity(app,100,Intent(app,MainActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                AlarmJournal.plan(app,id,false,trigger,alarm.label)
                app.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(trigger,show),pending)
                withTimeout(25000) { while(AlarmRingService.current.value?.id!=id)delay(150) }
                result.putBoolean("alarmDelivered",true)
                check(AlarmRingService.current.value?.title==alarm.label){"Alarm label lost"}
                result.putBoolean("alarmLabelPreserved",true)
                delay(1800)
                val active=am.activePlaybackConfigurations.any { it.audioAttributes.usage==AudioAttributes.USAGE_ALARM }
                result.putBoolean("alarmAudioActive",active)
                result.putBoolean("lockedDuring",km.isKeyguardLocked)
                result.putBoolean("screenOnDuring",pm.isInteractive)
                result.putBoolean("alarmScreenFocusRecorded",AlarmJournal.entries(app).any{it.id==id&&it.status in setOf("ring_screen_locked","ring_screen_visible")})
                val received=AlarmJournal.entries(app).first{it.id==id&&it.status=="received"&&it.scheduled==trigger}
                result.putLong("deliveryDelayMs",received.at-trigger)
                val n=withTimeout(5000) {
                    var found=nm.activeNotifications.firstOrNull{it.id==9001}
                    while(found==null){delay(100);found=nm.activeNotifications.firstOrNull{it.id==9001}}
                    found.notification
                }
                assertNativeNotification(n,alarm.label,2,app.preferences.getLanguage()==AppLanguage.FA,true)
                result.putBoolean("ringingNativePublicActions",true)
                if(fsi && result.getBoolean("screenOnDuring")) {
                    check(result.getBoolean("alarmScreenFocusRecorded")){"Screen woke but alarm activity not observed"}
                }
                check(active){"Alarm media playback not active"}
                // Simulate screen going off again while the alarm is still ringing.
                // Restricted to test emulator; never power off a real user's screen.
                if(Build.MODEL.startsWith("sdk_gphone") || Build.HARDWARE.contains("ranchu")) {
                    uiAutomation.executeShellCommand("input keyevent KEYCODE_SLEEP").use { fd ->
                        android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use{it.readBytes()}
                    }
                    delay(2000)
                    check(AlarmRingService.current.value?.id==id){"Screen-off event dismissed the alarm"}
                    check(am.activePlaybackConfigurations.any{it.audioAttributes.usage==AudioAttributes.USAGE_ALARM}){"Audio stopped on screen-off"}
                    result.putBoolean("screenOffDoesNotStopRing",true)
                }
                // Dispatch the same PendingIntent exposed by the lock-screen action.
                n.actions[0].actionIntent.send()
                withTimeout(6000){while(AlarmRingService.current.value?.id==id)delay(100)}
                val retained=db.alarmDao().getById(id)
                check(retained!=null && !retained.enabled && retained.label==alarm.label){"One-time alarm was not retained"}
                result.putBoolean("turnOffNotificationActionWorks",true)
                result.putBoolean("oneTimeAlarmRetained",true)
                val events=AlarmJournal.entries(app).filter{it.id==id}
                check(events.any{it.status=="received"}&&events.any{it.status=="ring_started"}&&events.any{it.status=="stopped"}){"Journal missing delivery events"}
                result.putBoolean("journalRecorded",true)
                result.putString("result","PASS")
            }
            resultCode=Activity.RESULT_OK
        } catch(e:Throwable) {
            result.putString("error",e.toString());Log.e("PasinSmoke","Smoke test failed",e)
            resultCode=Activity.RESULT_CANCELED
        } finally {
            if(id>0)runBlocking(Dispatchers.IO) {
                if(AlarmRingService.current.value?.id==id) {
                    app.startService(Intent(app,AlarmRingService::class.java).setAction(AlarmRingService.ACTION_STOP))
                    withTimeoutOrNull(4000){while(AlarmRingService.current.value?.id==id)delay(100)}
                }
                AlarmScheduler.cancelAlarm(app,id)
                app.database.alarmDao().deleteById(id)
                AlarmScheduler.restoreAll(app)
            }
            finish(resultCode,result)
        }
    }
}
