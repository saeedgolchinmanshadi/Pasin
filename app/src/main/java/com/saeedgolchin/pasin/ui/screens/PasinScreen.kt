package com.saeedgolchin.pasin.ui.screens

import android.app.Application
import android.app.DatePickerDialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.PowerManager
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.room.withTransaction
import androidx.lifecycle.viewModelScope
import androidx.core.app.NotificationManagerCompat
import com.saeedgolchin.pasin.PasinApp
import com.saeedgolchin.pasin.R
import com.saeedgolchin.pasin.alarm.*
import com.saeedgolchin.pasin.model.AlarmItem
import com.saeedgolchin.pasin.model.AlarmGroup
import com.saeedgolchin.pasin.model.TaskItem
import com.saeedgolchin.pasin.model.TodoList
import com.saeedgolchin.pasin.model.TaskStep
import com.saeedgolchin.pasin.model.matchesTodoView
import com.saeedgolchin.pasin.ui.locale.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter

class PasinViewModel(app: Application) : AndroidViewModel(app) {
    private val pasinApp = app as PasinApp
    private val db = pasinApp.database
    private val prefs = pasinApp.preferences
    private val alarmDao = db.alarmDao()
    private val groupDao=db.alarmGroupDao()
    val alarmGroups=groupDao.observe().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    private val taskDao = db.taskDao()
    private val listDao = db.todoListDao()
    private val _language = MutableStateFlow(prefs.getLanguage())
    val language = _language.asStateFlow()
    private val _themeMode = MutableStateFlow(prefs.getThemeMode())
    val themeMode = _themeMode.asStateFlow()
    private val _defaultSound=MutableStateFlow(prefs.getDefaultSound())
    val defaultSound=_defaultSound.asStateFlow()
    fun setDefaultSound(value:String){prefs.setDefaultSound(value);_defaultSound.value=prefs.getDefaultSound()}
    private val _is24 = MutableStateFlow(prefs.get24Hour())
    val is24 = _is24.asStateFlow()
    val alarms = alarmDao.observeAlarms().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val tasks = taskDao.observeTasks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val todoLists = listDao.observeLists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val snoozes = db.snoozeDao().observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun setLanguage(value: AppLanguage) { prefs.setLanguage(value); _language.value = value; com.saeedgolchin.pasin.widget.PasinWidget.refresh(pasinApp) }
    fun setThemeMode(value: AppThemeMode) { prefs.setThemeMode(value); _themeMode.value = value }
    fun set24Hour(value: Boolean) { prefs.set24Hour(value); _is24.value = value; com.saeedgolchin.pasin.widget.PasinWidget.refresh(pasinApp) }
    fun saveAlarm(value: AlarmItem) {
        viewModelScope.launch {
            val now = LocalDateTime.now()
            val item = value.copy(label = value.label.trim(), enabled = true).prepareForScheduling(now)
            if (AlarmScheduler.nextTriggerMillisForAlarm(item, now) == null && !item.isPaused()) {
                Toast.makeText(pasinApp, tr(_language.value==AppLanguage.FA, "Choose a future alarm time", "زمانی در آینده انتخاب کنید"), Toast.LENGTH_LONG).show()
                return@launch
            }
            val id = if (item.id == 0L) alarmDao.insert(item) else { AlarmScheduler.cancelAlarm(pasinApp, item.id); alarmDao.update(item); item.id }
            if (!AlarmScheduler.scheduleAlarm(pasinApp, item.copy(id = id)) && !item.isPaused()) {
                alarmDao.update(item.copy(id = id, enabled = false))
                com.saeedgolchin.pasin.widget.PasinWidget.refresh(pasinApp)
                Toast.makeText(pasinApp, tr(_language.value==AppLanguage.FA, "Alarm not scheduled. Check permissions.", "آلارم ثبت نشد؛ مجوزها را بررسی کنید"), Toast.LENGTH_LONG).show()
            }
        }
    }
    fun testLockScreen() {
        val date=LocalDateTime.now().plusMinutes(1).plusSeconds(59).withSecond(0).withNano(0)
        val title=tr(_language.value==AppLanguage.FA,"Lock-screen test","تست صفحه قفل")
        saveAlarm(AlarmItem(hour=date.hour,minute=date.minute,label=title,autoDeleteOnce=true,
            dateEpochDay=date.toLocalDate().toEpochDay(),explicitDate=true,advanceMinutes=0,ringMinutes=1,
            soundUri=prefs.getDefaultSound(),wakeCheck=false))
        Toast.makeText(pasinApp,tr(_language.value==AppLanguage.FA,"Test in 1–2 minutes. Lock your screen now.","تست تا ۱–۲ دقیقه دیگر؛ اکنون گوشی را قفل کنید."),Toast.LENGTH_LONG).show()
    }

    fun quickAlarm(minutes: Int) {
        val date = LocalDateTime.now().plusMinutes(minutes.toLong()).plusSeconds(59).withSecond(0).withNano(0)
        saveAlarm(AlarmItem(hour = date.hour, minute = date.minute, autoDeleteOnce = false,
            dateEpochDay = date.toLocalDate().toEpochDay(), advanceMinutes = 5,soundUri=prefs.getDefaultSound()))
    }
    fun toggleAlarm(alarm:AlarmItem,enabled:Boolean) {
        viewModelScope.launch { setAlarmEnabled(alarm.id,enabled) }
    }
    private suspend fun setAlarmEnabled(id:Long,enabled:Boolean) {
        val alarm=alarmDao.getById(id)?:return
        if(alarm.enabled==enabled)return
        val now=LocalDateTime.now()
        val expired=alarm.dateEpochDay!=null &&
            AlarmScheduler.nextTriggerMillisForAlarm(alarm.copy(pauseUntilEpochDay=null,exceptionDaysCsv=""),now)==null
        val base=alarm.copy(enabled=enabled,skipEpochDay=null)
        val updated=if(enabled) {
            (if(expired)base.copy(dateEpochDay=null,explicitDate=false)else base).prepareForScheduling(now)
        }else base
        AlarmScheduler.cancelAlarm(pasinApp,id)
        alarmDao.update(updated)
        if(enabled && !AlarmScheduler.scheduleAlarm(pasinApp,updated) && !updated.isPaused()) {
            alarmDao.update(updated.copy(enabled=false))
            notifyFailure()
        }
        com.saeedgolchin.pasin.widget.PasinWidget.refresh(pasinApp)
    }
    private fun notifyFailure() {
        Toast.makeText(pasinApp,tr(_language.value==AppLanguage.FA,"Some alarms could not be scheduled. Check permissions.","برخی آلارم‌ها ثبت نشدند؛ مجوزها را بررسی کنید"),Toast.LENGTH_LONG).show()
    }
    fun saveAlarmGroup(name:String,id:Long=0,onSaved:(Long)->Unit={}) {
        val clean=name.trim().take(40)
        if(clean.isEmpty())return
        viewModelScope.launch {
            val existing=groupDao.getAll().firstOrNull{it.name.equals(clean,true)}
            if(existing!=null && existing.id!=id) {onSaved(existing.id);return@launch}
            val saved=if(id>0){groupDao.update(AlarmGroup(id,clean));id}else groupDao.insert(AlarmGroup(name=clean))
            onSaved(saved)
        }
    }
    fun deleteAlarmGroup(id:Long) {
        viewModelScope.launch {db.withTransaction {alarmDao.ungroup(id);groupDao.delete(id)}}
    }
    fun assignGroup(ids:Set<Long>,groupId:Long) {
        viewModelScope.launch {
            if(groupId!=0L && groupDao.getAll().none{it.id==groupId})return@launch
            db.withTransaction {ids.forEach{id->alarmDao.getById(id)?.let{alarmDao.update(it.copy(alarmGroupId=groupId))}}}
        }
    }
    fun toggleGroup(id:Long,enabled:Boolean) {
        viewModelScope.launch {alarmDao.getAll().filter{it.alarmGroupId==id}.forEach{setAlarmEnabled(it.id,enabled)}}
    }
    fun pauseAlarms(groupId:Long?,until:Long) {
        viewModelScope.launch {
            val today=LocalDate.now().toEpochDay()
            if(until<=today)return@launch
            for(alarm in alarmDao.getAll().filter{groupId==null||it.alarmGroupId==groupId}) {
                AlarmScheduler.cancelAlarm(pasinApp,alarm.id)
                val updated=alarm.copy(pauseUntilEpochDay=until)
                alarmDao.update(updated)
                if(updated.enabled && AlarmScheduler.nextTriggerMillisForAlarm(updated)!=null && !AlarmScheduler.scheduleAlarm(pasinApp,updated))notifyFailure()
            }
            com.saeedgolchin.pasin.widget.PasinWidget.refresh(pasinApp)
        }
    }
    fun endPause() {
        viewModelScope.launch {
            for(alarm in alarmDao.getAll().filter{it.pauseUntilEpochDay!=null}) {
                AlarmScheduler.cancelAlarm(pasinApp,alarm.id)
                val updated=alarm.copy(pauseUntilEpochDay=null)
                if(updated.enabled && AlarmScheduler.nextTriggerMillisForAlarm(updated)==null) {
                    alarmDao.update(updated.copy(enabled=false))
                }else {
                    alarmDao.update(updated)
                    if(updated.enabled && !AlarmScheduler.scheduleAlarm(pasinApp,updated)) {
                        alarmDao.update(updated.copy(enabled=false));notifyFailure()
                    }
                }
            }
            com.saeedgolchin.pasin.widget.PasinWidget.refresh(pasinApp)
        }
    }
    fun createSeries(hour:Int,minute:Int,count:Int,gap:Int,groupId:Long,label:String,repeatDaily:Boolean) {
        viewModelScope.launch {
            if(!AlarmScheduler.canScheduleExact(pasinApp)){notifyFailure();return@launch}
            val times=seriesDates(hour,minute,count,gap,LocalDateTime.now())
            val group=if(groupId==-1L)groupDao.insert(AlarmGroup(name=label.trim().ifBlank{tr(_language.value==AppLanguage.FA,"Alarm series","آلارم‌های متوالی")}.take(40)))else groupId
            val inserted=db.withTransaction {
                times.map{t->
                    val alarm=AlarmItem(hour=t.hour,minute=t.minute,label=label.trim(),alarmGroupId=group.coerceAtLeast(0),
                        dateEpochDay=if(repeatDaily)null else t.toLocalDate().toEpochDay(),explicitDate=!repeatDaily,
                        repeatDaysCsv=if(repeatDaily)"1,2,3,4,5,6,7"else "",
                        repeatAnchorEpochDay=if(repeatDaily)t.toLocalDate().toEpochDay()else null,advanceMinutes=5,soundUri=prefs.getDefaultSound())
                    alarm.copy(id=alarmDao.insert(alarm))
                }
            }
            var failed=false
            for(a in inserted)if(!AlarmScheduler.scheduleAlarm(pasinApp,a)){alarmDao.update(a.copy(enabled=false));failed=true}
            if(failed)notifyFailure()
            com.saeedgolchin.pasin.widget.PasinWidget.refresh(pasinApp)
        }
    }
    fun skipNext(alarm: AlarmItem) {
        viewModelScope.launch {
            val next = AlarmScheduler.nextTriggerMillisForAlarm(alarm) ?: return@launch
            val date = Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).toLocalDate()
            val updated = alarm.withoutOverride().copy(skipEpochDay = date.toEpochDay())
            AlarmJournal.event(pasinApp,alarm.id,alarm.label,"skipped",next)
            AlarmJournal.cancel(pasinApp,alarm.id,false)
            alarmDao.update(updated)
            AlarmScheduler.scheduleAlarm(pasinApp, updated)
        }
    }
    fun unskip(alarm: AlarmItem) {
        viewModelScope.launch {
            val updated = alarm.copy(skipEpochDay = null)
            alarmDao.update(updated); AlarmScheduler.scheduleAlarm(pasinApp, updated)
        }
    }
    fun cancelSnooze(kind: String, id: Long) {
        viewModelScope.launch {
            AlarmScheduler.cancelSnooze(pasinApp, kind, id)
            if (kind == AlarmScheduler.KIND_ALARM) {
                val a = alarmDao.getById(id)
                if (a != null && a.shouldAutoDeleteAfterStop()) alarmDao.delete(a)
            }
            com.saeedgolchin.pasin.widget.PasinWidget.refresh(pasinApp)
        }
    }
    fun deleteAlarms(ids: Set<Long>) {
        viewModelScope.launch {
            ids.forEach { id ->
                AlarmScheduler.cancelAlarm(pasinApp,id)
                alarmDao.deleteById(id)
            }
            com.saeedgolchin.pasin.widget.PasinWidget.refresh(pasinApp)
        }
    }
    fun deleteAlarm(alarm: AlarmItem) = deleteAlarms(setOf(alarm.id))
    fun saveTask(task: TaskItem) {
        if(task.title.isBlank()) return
        viewModelScope.launch {
            val item = task.copy(title=task.title.trim(), notes=task.notes.trim())
            val old = if(item.id>0)taskDao.getById(item.id) else null
            val id = if(old==null) taskDao.insert(item) else {taskDao.update(item);item.id}
            val target = item.copy(id=id)
            val now = LocalDateTime.now()
            val next = AlarmScheduler.nextTriggerMillisForTask(target,now)
            val oldNext = old?.let{AlarmScheduler.nextTriggerMillisForTask(it,now)}
            val changesSchedule = old==null || next!=oldNext || old.paused!=target.paused ||
                old.archived!=target.archived || old.isDone()!=target.isDone()
            if(changesSchedule) {
                AlarmScheduler.cancelTask(pasinApp,id)
                if(next!=null && !AlarmScheduler.scheduleTask(pasinApp,target))
                    Toast.makeText(pasinApp,tr(_language.value==AppLanguage.FA,"Task saved, but reminder permission is missing.","تسک ذخیره شد؛ مجوز یادآور فعال نیست."),Toast.LENGTH_LONG).show()
            }
        }
    }
    fun toggleTaskToday(task: TaskItem) {
        viewModelScope.launch {
            val current=taskDao.getById(task.id) ?: return@launch
            val updated=current.toggleCompletion()
            if(updated==current)return@launch
            AlarmScheduler.cancelTask(pasinApp,current.id)
            taskDao.update(updated)
            if(AlarmScheduler.nextTriggerMillisForTask(updated)!=null && !AlarmScheduler.scheduleTask(pasinApp,updated))
                Toast.makeText(pasinApp,tr(_language.value==AppLanguage.FA,"Reminder not scheduled","یادآور ثبت نشد"),Toast.LENGTH_LONG).show()
        }
    }
    fun toggleImportant(task: TaskItem) {
        viewModelScope.launch {
            val current=taskDao.getById(task.id) ?: return@launch
            taskDao.update(current.copy(important=!current.important))
        }
    }
    fun skipTaskToday(task: TaskItem) {
        val day=LocalDate.now().toEpochDay()
        if(!task.isHabit||!task.isActiveOn(day)||task.isDone(day))return
        saveTask(task.copy(skippedDaysCsv=(task.skippedDays()+day).sorted().joinToString(",")))
    }
    fun saveList(list:TodoList, onSaved:(Long)->Unit) {
        val name=list.name.trim()
        if(name.isEmpty())return
        viewModelScope.launch {
            if(todoLists.value.any{it.id!=list.id && it.name.equals(name,true)}) {
                Toast.makeText(pasinApp,tr(_language.value==AppLanguage.FA,"List already exists","این لیست وجود دارد"),Toast.LENGTH_SHORT).show()
                return@launch
            }
            val item=list.copy(name=name)
            val id=if(item.id==0L)listDao.insert(item) else {listDao.update(item);item.id}
            onSaved(id)
        }
    }
    fun deleteList(list:TodoList) {
        viewModelScope.launch {
            db.withTransaction { taskDao.moveToInbox(list.id); listDao.delete(list) }
        }
    }

    fun deleteTask(task: TaskItem) {
        viewModelScope.launch { AlarmScheduler.cancelTask(pasinApp, task.id); taskDao.delete(task) }
    }
}

private fun nextDate(h: Int, m: Int): Long {
    val now = LocalDateTime.now()
    return (if (now.toLocalTime().isBefore(LocalTime.of(h,m))) now.toLocalDate() else now.toLocalDate().plusDays(1)).toEpochDay()
}
internal fun tr(fa: Boolean, en: String, persian: String) = if (fa) persian else en
internal fun timeText(hour: Int, min: Int, is24: Boolean): String =
    LocalTime.of(hour, min).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", java.util.Locale.ENGLISH))
internal fun localDateText(day: Long, fa: Boolean): String {
    val date = LocalDate.ofEpochDay(day)
    return when (date) {
        LocalDate.now() -> tr(fa,"Today","امروز")
        LocalDate.now().plusDays(1) -> tr(fa,"Tomorrow","فردا")
        else -> date.toString()
    }
}
internal fun datePick(context: Context, initial: Long, min: Boolean = true, onSelect: (Long) -> Unit) {
    val date = LocalDate.ofEpochDay(initial)
    val theme = if ((context.applicationContext as PasinApp).preferences.getThemeMode() == AppThemeMode.DARK) R.style.Theme_Pasin_Dialog_Dark else R.style.Theme_Pasin_Dialog_Light
    DatePickerDialog(context, theme, { _, y, m, d -> onSelect(LocalDate.of(y,m+1,d).toEpochDay()) },
        date.year, date.monthValue-1, date.dayOfMonth).apply {
        if (min) datePicker.minDate = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.show()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PasinScreen(viewModel: PasinViewModel, permissionSetupReady:Boolean=true,onRequestNotifications:()->Unit={},onRequestExactAlarmSettings: () -> Unit) {
    val context = LocalContext.current
    val language by viewModel.language.collectAsState()
    val theme by viewModel.themeMode.collectAsState()
    val is24 by viewModel.is24.collectAsState()
    val defaultSound by viewModel.defaultSound.collectAsState()
    val alarms by viewModel.alarms.collectAsState()
    val groups by viewModel.alarmGroups.collectAsState()
    val allSnoozes by viewModel.snoozes.collectAsState()
    val snoozes=allSnoozes.filter{it.kind==AlarmScheduler.KIND_ALARM}
    val fa = language == AppLanguage.FA
    val strings = stringsFor(language)
    val colors = MaterialTheme.colorScheme
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val selecting=selectedIds.isNotEmpty()
    var deleteSelection by remember { mutableStateOf(false) }
    var quickDialog by remember { mutableStateOf(false) }
    var seriesDialog by remember { mutableStateOf(false) }
    var groupScreen by remember { mutableStateOf(false) }
    var vacationScreen by remember { mutableStateOf(false) }
    var assignGroupDialog by remember { mutableStateOf(false) }
    var expandedGroups by remember { mutableStateOf(emptySet<Long>()) }
    BackHandler(enabled=selecting) { selectedIds=emptySet() }
    fun selectAlarm(id:Long) {
        selectedIds=if(id in selectedIds)selectedIds-id else selectedIds+id
    }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var exact by remember { mutableStateOf(AlarmScheduler.canScheduleExact(context)) }
    var notification by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val notificationManager=remember{context.getSystemService(NotificationManager::class.java)}
    fun ringChannelReady()=(notificationManager.getNotificationChannel(PasinApp.ALARM_CHANNEL_ID)?.importance?:0)>=NotificationManager.IMPORTANCE_HIGH
    fun upcomingChannelReady()=(notificationManager.getNotificationChannel(PasinApp.ADVANCE_CHANNEL_ID)?.importance?:0)>NotificationManager.IMPORTANCE_NONE
    var ringChannel by remember { mutableStateOf(ringChannelReady()) }
    var upcomingChannel by remember { mutableStateOf(upcomingChannelReady()) }
    var fullScreen by remember { mutableStateOf(Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()) }
    var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }
    var settings by remember { mutableStateOf(false) }
    var showReliability by remember { mutableStateOf(false) }
    var setupPermissions by remember { mutableStateOf(false) }
    val setupPrefs=remember{context.getSharedPreferences("alarm_setup",Context.MODE_PRIVATE)}
    val deviceProfile=alarmDeviceProfile()
    val vendorReviewKey="vendor_review_v2_"+deviceProfile.name
    var vendorReviewed by remember { mutableStateOf(setupPrefs.getBoolean(vendorReviewKey,false)) }
    var restricted by remember { mutableStateOf(backgroundRestricted(context)) }
    LaunchedEffect(permissionSetupReady) {
        if(permissionSetupReady && !setupPrefs.getBoolean("lock_screen_guide_seen_v2",false)) {
            if(deviceProfile.vendorReview || !notification || !exact || !fullScreen || !ringChannel || restricted) {
                setupPermissions=true
            }
            setupPrefs.edit().putBoolean("lock_screen_guide_seen_v2",true).apply()
        }
    }
    var showHistory by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var showDefaultSound by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var moreSettings by remember { mutableStateOf(false) }
    var updateOffer by remember { mutableStateOf(UpdateOffer()) }
    var updateCheck by remember { mutableIntStateOf(0) }
    LaunchedEffect(settings,updateCheck) {
        if(settings||updateCheck==0){
            updateOffer=UpdateOffer(UpdateState.CHECKING)
            updateOffer=checkForUpdate(context)
        }
    }
    val appVersion=remember(context){installedVersion(context)}
    var physicalKeysDialog by remember { mutableStateOf(false) }
    var keyAction by remember { mutableStateOf((context.applicationContext as PasinApp).preferences.getVolumeKeyAction()) }
    val audioManager = remember { context.getSystemService(AudioManager::class.java) }
    var systemAlarmVolume by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_ALARM)) }
    val maxAlarmVolume=audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
    var draggingVolume by remember { mutableStateOf(false) }
    var batteryAllowed by remember { mutableStateOf(context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)) }
    var confirmDelete by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            exact = AlarmScheduler.canScheduleExact(context)
            notification = NotificationManagerCompat.from(context).areNotificationsEnabled()
            ringChannel=ringChannelReady()
            upcomingChannel=upcomingChannelReady()
            fullScreen = Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            if(!draggingVolume) systemAlarmVolume=audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            batteryAllowed=context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
            restricted=backgroundRestricted(context)
            delay(1000)
        }
    }
    val today = now.toLocalDate().toEpochDay()
    val paused=alarms.filter{it.isPaused(today)}
    val activeGroupIds=groups.map{it.id}.toSet()
    val alarmRows=buildList<Any> {
        for(g in groups) {
            val members=alarms.filter{it.alarmGroupId==g.id}
            if(members.isNotEmpty()){
                add(g)
                if(selecting||g.id in expandedGroups)addAll(members)
            }
        }
        addAll(alarms.filter{it.alarmGroupId !in activeGroupIds})
    }
    LaunchedEffect(alarms) { selectedIds=selectedIds.intersect(alarms.map{it.id}.toSet()) }
    val next = (alarms.filter { it.enabled }.mapNotNull { AlarmScheduler.nextTriggerMillisForAlarm(it, now) } +
        snoozes.map { it.triggerAt }.filter { it > System.currentTimeMillis() }).minOrNull()
    val alarmCard = if(theme == AppThemeMode.DARK) Color(0xFF171717) else Color(0xFFFAFAFA)
    val quietText = if(theme == AppThemeMode.DARK) Color(0xFFA3A3A3) else Color(0xFF737373)
    val mutedText = if(theme == AppThemeMode.DARK) Color(0xFF777777) else Color(0xFF919191)
    val offText = if(theme == AppThemeMode.DARK) Color(0xFF686868) else Color(0xFFAAAAAA)
    val cardShape = RoundedCornerShape(24.dp)
    val startTest = {
        context.startForegroundService(Intent(context,AlarmRingService::class.java)
            .putExtra(AlarmScheduler.EXTRA_TITLE,strings.defaultTestAlarmTitle)
            .putExtra(AlarmScheduler.EXTRA_SOUND,defaultSound)
            .putExtra(AlarmScheduler.EXTRA_RING_MINUTES,1))
        Unit
    }
    Scaffold(
        containerColor = colors.background,
        topBar = {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start=24.dp,end=24.dp,top=18.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                if(selecting) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        IconButton(onClick={selectedIds=emptySet()}) { Icon(Icons.Rounded.Close,tr(fa,"Cancel selection","لغو انتخاب")) }
                        Text(tr(fa,"${selectedIds.size} selected","${selectedIds.size} مورد انتخاب شد"),
                            modifier=Modifier.weight(1f),fontSize=18.sp,fontWeight=FontWeight.Medium,textAlign=TextAlign.Center)
                        IconButton(onClick={selectedIds=if(selectedIds.size==alarms.size)emptySet()else alarms.map{it.id}.toSet()}) {
                            Icon(Icons.Rounded.DoneAll,tr(fa,"Select all","انتخاب همه"),modifier=Modifier.size(21.dp))
                        }
                    }
                } else {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(strings.tabAlarms,fontSize=20.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
                    Box(Modifier.clip(CircleShape).background(colors.surfaceVariant)
                        .border(1.dp,colors.outlineVariant,CircleShape).clickable(onClick=startTest)
                        .heightIn(min=30.dp).padding(horizontal=11.dp,vertical=6.dp),contentAlignment=Alignment.Center) {
                        Text(strings.testRing,fontSize=11.sp,fontWeight=FontWeight.Medium,color=quietText)
                    }
                    IconButton(onClick={showReliability=false;settings=true},modifier=Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Settings,tr(fa,"Settings","تنظیمات"),modifier=Modifier.size(17.dp),tint=quietText)
                    }
                }
                Spacer(Modifier.height(20.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(timeText(now.hour,now.minute,is24),fontSize=50.sp,fontWeight=FontWeight.ExtraLight,
                        lineHeight=60.sp,letterSpacing=1.3.sp,color=colors.onSurface,
                        style=androidx.compose.ui.text.TextStyle(fontFeatureSettings="tnum"))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if(next!=null) {
                        val target = Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault())
                        tr(fa,"Next alarm: ","زنگ بعدی: ") + localDateText(target.toLocalDate().toEpochDay(),fa) +
                            " " + timeText(target.hour,target.minute,is24) + " · " + formatRemainingText(next,language=language)
                    }
                    else tr(fa,"No active alarms","آلارم فعالی وجود ندارد"),
                    fontSize=12.sp,color=mutedText,textAlign=TextAlign.Center,maxLines=2)
                if(!exact || !notification || !fullScreen || !ringChannel || restricted || systemAlarmVolume==0 || (deviceProfile.vendorReview&&!vendorReviewed)) {
                    Text(tr(fa,"Check alarm health","سلامت آلارم را بررسی کنید"),fontSize=11.sp,color=colors.error,
                        modifier=Modifier.clickable{setupPermissions=true}.padding(top=8.dp))
                }
                }
                Spacer(Modifier.height(26.dp))
            }
        },
        bottomBar = {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(top=12.dp,bottom=24.dp),
                contentAlignment=Alignment.Center) {
                if(selecting) {
                    Row(horizontalArrangement=Arrangement.spacedBy(24.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable{assignGroupDialog=true}.padding(horizontal=16.dp,vertical=5.dp),
                            horizontalAlignment=Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.FolderOpen,null,modifier=Modifier.size(24.dp))
                            Text(tr(fa,"Group","گروه"),fontSize=12.sp)
                        }
                        Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable{deleteSelection=true}.padding(horizontal=16.dp,vertical=5.dp),
                            horizontalAlignment=Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.DeleteOutline,null,modifier=Modifier.size(24.dp))
                            Text(strings.deleteDesc,fontSize=12.sp)
                        }
                    }
                } else {
                    FloatingActionButton(onClick={
                        val time=now.plusMinutes(5)
                        editingAlarm=AlarmItem(hour=time.hour,minute=time.minute,autoDeleteOnce=false,advanceMinutes=5,soundUri=defaultSound)
                    },modifier=Modifier.size(56.dp),shape=CircleShape,
                        elevation=FloatingActionButtonDefaults.elevation(3.dp,1.dp,3.dp,3.dp),
                        containerColor=colors.primary,contentColor=colors.onPrimary) {
                        Icon(Icons.Rounded.Add,strings.addContentDesc,modifier=Modifier.size(26.dp))
                    }
                    IconButton(onClick={quickDialog=true},modifier=Modifier.align(Alignment.CenterEnd).padding(end=24.dp)) {
                        Icon(Icons.Rounded.Timer,tr(fa,"Quick alarm","آلارم سریع"),modifier=Modifier.size(21.dp),tint=quietText)
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding),contentPadding=PaddingValues(start=24.dp,end=24.dp,top=6.dp,bottom=12.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if(!selecting) items(snoozes,key={"snooze-${it.kind}-${it.itemId}"}) { entry ->
                    Surface(shape=cardShape,color=alarmCard,border=BorderStroke(1.dp,colors.outlineVariant)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                            val t=Instant.ofEpochMilli(entry.triggerAt).atZone(ZoneId.systemDefault())
                            Column(Modifier.weight(1f)) {
                                Text(timeText(t.hour,t.minute,is24),fontSize=28.sp,fontWeight=FontWeight.Light)
                                val label=alarms.firstOrNull{it.id==entry.itemId}?.label
                                Text(tr(fa,"Snoozed","به تعویق افتاده")+
                                    if(label.isNullOrBlank())""else " · "+label.trim(),fontSize=11.sp,color=quietText,maxLines=2,overflow=TextOverflow.Ellipsis)
                            }
                            TextButton(onClick={viewModel.cancelSnooze(entry.kind,entry.itemId)}){Text(tr(fa,"Cancel","لغو"))}
                        }
                    }
                }
                if(alarms.isEmpty()&&snoozes.isEmpty()) item {
                    EmptyLine(tr(fa,"No alarms yet","هیچ آلارمی تنظیم نشده است"),"")
                }
                if(!selecting && paused.isNotEmpty()) item(key="vacation") {
                    Surface(color=colors.surfaceVariant,shape=RoundedCornerShape(16.dp)) {
                        Row(Modifier.fillMaxWidth().clickable{vacationScreen=true}.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Rounded.EventBusy,null,Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tr(fa,"Temporarily paused","توقف موقت"),fontSize=14.sp,fontWeight=FontWeight.Medium)
                                Text(tr(fa,"${paused.size} alarms · Resume ","${paused.size} آلارم · شروع دوباره ")+
                                    localDateText(paused.minOf{it.pauseUntilEpochDay!!},fa),fontSize=11.sp,color=quietText)
                            }
                            Icon(Icons.Rounded.ChevronRight,null,Modifier.size(18.dp),tint=quietText)
                        }
                    }
                }
                items(alarmRows,key={row->if(row is AlarmGroup)"group-${row.id}"else "alarm-${(row as AlarmItem).id}"}) { row ->
                    if(row is AlarmGroup) {
                        val members=alarms.filter{it.alarmGroupId==row.id}
                        val expanded=selecting||row.id in expandedGroups
                        val enabled=members.any{it.enabled}
                        val first=members.filter{it.enabled}.mapNotNull{AlarmScheduler.nextTriggerMillisForAlarm(it,now)}.minOrNull()
                        val display=first?.let{Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())}
                        val earliest=members.minWithOrNull(compareBy<AlarmItem>{it.hour}.thenBy{it.minute})
                        Surface(shape=cardShape,color=alarmCard,border=BorderStroke(1.dp,colors.outlineVariant)) {
                            Row(Modifier.fillMaxWidth().combinedClickable(
                                onClick={
                                    if(selecting) {
                                        val ids=members.map{it.id}.toSet()
                                        selectedIds=if(selectedIds.containsAll(ids))selectedIds-ids else selectedIds+ids
                                    }else expandedGroups=if(expanded)expandedGroups-row.id else expandedGroups+row.id
                                },onLongClick={selectedIds=selectedIds+members.map{it.id}}).padding(16.dp),
                                verticalAlignment=Alignment.CenterVertically) {
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.FolderOpen,null,Modifier.size(17.dp),tint=quietText)
                                        Text(row.name,fontSize=14.sp,fontWeight=FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f,fill=false))
                                        Icon(if(expanded)Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,null,Modifier.size(17.dp),tint=quietText)
                                    }
                                    Text(if(display!=null)timeText(display.hour,display.minute,is24)else earliest?.let{timeText(it.hour,it.minute,is24)}?:"—",
                                        fontSize=30.sp,fontWeight=FontWeight.Light,color=if(enabled)colors.onSurface else offText)
                                    Text(tr(fa,"${members.count{it.enabled}} of ${members.size} active","${members.count{it.enabled}} از ${members.size} فعال")+
                                        if(members.all{it.isPaused(today)})tr(fa," · Paused"," · متوقف")else "",
                                        fontSize=11.sp,color=quietText)
                                }
                                if(selecting)TaskRoundCheck(selectedIds.containsAll(members.map{it.id}),true,{
                                    val ids=members.map{it.id}.toSet()
                                    selectedIds=if(selectedIds.containsAll(ids))selectedIds-ids else selectedIds+ids
                                })else MinimalSwitch(enabled,{viewModel.toggleGroup(row.id,it)})
                            }
                        }
                    } else {
                    val a=row as AlarmItem
                    val chosen=a.id in selectedIds
                    Surface(modifier=if(a.alarmGroupId in activeGroupIds)Modifier.padding(start=18.dp)else Modifier,
                        shape=cardShape,color=if(chosen)colors.surfaceVariant else if(a.enabled)alarmCard else colors.background,
                        border=BorderStroke(1.dp,if(a.enabled||chosen)colors.outlineVariant else colors.outlineVariant.copy(alpha=.45f))) {
                        Row(Modifier.fillMaxWidth().heightIn(min=74.dp).combinedClickable(
                            onClick={if(selecting)selectAlarm(a.id)else editingAlarm=a},
                            onLongClick={selectAlarm(a.id)})
                            .padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(timeText(a.hour,a.minute,is24),fontSize=30.sp,lineHeight=36.sp,
                                        fontWeight=FontWeight.Light,letterSpacing=(-.7).sp,
                                        color=if(a.enabled)colors.onSurface else offText,
                                        style=androidx.compose.ui.text.TextStyle(fontFeatureSettings="tnum"))
                                }
                                val days=a.repeatDays()
                                val repeat=when {
                                    a.repeatMode!="weekly" && a.isRepeating() -> advancedRepeatLabel(a,fa)
                                    !a.isRepeating() -> {
                                        val date=a.dateEpochDay?.let{LocalDate.ofEpochDay(it)}
                                        val once=if(a.autoDeleteOnce)tr(fa,"Once (auto-delete)","یک‌بار (حذف خودکار)")else tr(fa,"Once","فقط یک‌بار")
                                        if(a.enabled && date!=null) once+" · "+localDateText(date.toEpochDay(),fa) else once
                                    }
                                    days.size==7 -> strings.everyDayLabel
                                    days==setOf(1,2,3,4,5) -> tr(fa,"Workdays (Sat–Wed)","روزهای کاری (شنبه تا چهارشنبه)")
                                    days==setOf(3,4,5,6,7) -> tr(fa,"Workdays (Mon–Fri)","دوشنبه تا جمعه")
                                    days==setOf(1,2) -> tr(fa,"Weekend (Sat–Sun)","شنبه و یکشنبه")
                                    days==setOf(6,7) -> tr(fa,"Weekend (Thu–Fri)","پنج‌شنبه و جمعه")
                                    else -> days.sorted().mapNotNull{strings.dayNames[it]}.joinToString(if(fa)"، " else ", ")
                                }
                                val metadata=buildString {
                                    append(repeat)
                                    if(a.isPaused(today))append(tr(fa," · Paused"," · متوقف"))
                                    if(a.label.isNotBlank()){append(" · ");append(a.label.trim())}
                                }
                                Text(metadata,fontSize=11.sp,color=if(a.enabled)mutedText else offText,maxLines=2,overflow=TextOverflow.Ellipsis)
                                if(a.enabled && a.overrideEpochDay!=null && a.overrideMinuteOfDay!=null &&
                                    a.overrideEpochDay>=today) Text(tr(fa,"Next only","فقط نوبت بعدی")+" · "+
                                        localDateText(a.overrideEpochDay,fa)+" "+timeText(a.overrideMinuteOfDay/60,a.overrideMinuteOfDay%60,is24),
                                        fontSize=11.sp,color=quietText,maxLines=1,overflow=TextOverflow.Ellipsis)
                                if(a.skipEpochDay!=null&&a.skipEpochDay>=today) Text(tr(fa,"Next occurrence skipped","نوبت بعدی رد شده"),fontSize=10.sp,color=mutedText)
                            }
                            Spacer(Modifier.width(6.dp))
                            if(selecting) TaskRoundCheck(chosen,true,{selectAlarm(a.id)})
                            else MinimalSwitch(a.enabled,{viewModel.toggleAlarm(a,it)})
                        }
                    }
                    }
                }
        }
    }
    if(quickDialog) QuickAlarmSheet(fa,onDismiss={quickDialog=false},
        onQuick={quickDialog=false;viewModel.quickAlarm(it)},onSeries={quickDialog=false;seriesDialog=true})
    if(seriesDialog) SeriesSheet(fa,is24,groups,onDismiss={seriesDialog=false},onCreate={h,m,n,g,group,label,daily->
        viewModel.createSeries(h,m,n,g,group,label,daily);seriesDialog=false
    })
    if(groupScreen) AlarmGroupsSheet(fa,groups,alarms,onDismiss={groupScreen=false},onSave={name,id->viewModel.saveAlarmGroup(name,id)},
        onDelete=viewModel::deleteAlarmGroup,onToggle=viewModel::toggleGroup)
    if(vacationScreen) VacationSheet(fa,groups,paused,onDismiss={vacationScreen=false},onPause={g,day->
        viewModel.pauseAlarms(g,day);vacationScreen=false
    },onEnd={viewModel.endPause();vacationScreen=false})
    if(assignGroupDialog) GroupChoiceDialog(fa,groups,0,onDismiss={assignGroupDialog=false},onNew={name,done->viewModel.saveAlarmGroup(name,onSaved=done)},
        onSelect={id->viewModel.assignGroup(selectedIds,id);selectedIds=emptySet();assignGroupDialog=false})
    if(deleteSelection) AlertDialog(onDismissRequest={deleteSelection=false},
        title={Text(tr(fa,"Delete ${selectedIds.size} alarms?","حذف ${selectedIds.size} آلارم؟"))},
        confirmButton={TextButton(onClick={
            viewModel.deleteAlarms(selectedIds.toSet());selectedIds=emptySet();deleteSelection=false
        }){Text(strings.deleteDesc,color=colors.error)}},
        dismissButton={TextButton(onClick={deleteSelection=false}){Text(tr(fa,"Cancel","لغو"))}})
    editingAlarm?.let { alarm ->
        AlarmSheet(alarm,fa,is24,strings,groups,onNewGroup={name,done->viewModel.saveAlarmGroup(name,onSaved=done)},onDismiss={editingAlarm=null},
            onSave={viewModel.saveAlarm(it);editingAlarm=null},
            onSkip={if(alarm.skipEpochDay != null && alarm.skipEpochDay>=today) viewModel.unskip(alarm) else viewModel.skipNext(alarm); editingAlarm=null})
    }
    confirmDelete?.let { action ->
        AlertDialog(onDismissRequest={confirmDelete=null}, title={Text(tr(fa,"Delete this item?","حذف شود؟"))},
            confirmButton={TextButton(onClick={action();confirmDelete=null}){Text(strings.deleteDesc,color=colors.error)}},
            dismissButton={TextButton(onClick={confirmDelete=null}){Text(tr(fa,"Cancel","لغو"))}})
    }
    if(physicalKeysDialog) ChoiceDialog(tr(fa,"Volume buttons","دکمه‌های صدا"),
        listOf("none" to tr(fa,"No action (normal volume)","بدون عملکرد (تنظیم صدا)"),
            "snooze" to tr(fa,"Snooze","تعویق"),"stop" to tr(fa,"Stop alarm","خاموش کردن آلارم")),
        keyAction,onDismiss={physicalKeysDialog=false},onSelect={
            keyAction=it;(context.applicationContext as PasinApp).preferences.setVolumeKeyAction(it);physicalKeysDialog=false
        })
    if(setupPermissions) AlarmPermissionSetup(fa,exact,notification,fullScreen,ringChannel,batteryAllowed,
        restricted=restricted,upcoming=upcomingChannel,volume=systemAlarmVolume,vendorReviewed=vendorReviewed,
        onVendorReviewed={vendorReviewed=it;setupPrefs.edit().putBoolean(vendorReviewKey,it).apply()},
        onDismiss={setupPermissions=false},onRequestExact=onRequestExactAlarmSettings,
        onRequestNotifications=onRequestNotifications,onTest={
            setupPermissions=false;settings=false;viewModel.testLockScreen()
        },onDetails={setupPermissions=false;showReliability=true;settings=true})
    if(showDefaultSound) DefaultSoundPicker(fa,defaultSound,onDismiss={showDefaultSound=false},onSelect={viewModel.setDefaultSound(it);showDefaultSound=false})
    if(showPrivacy) PrivacySheet(fa,onDismiss={showPrivacy=false})
    if(showBackup) BackupSheet(fa,viewModel,onDismiss={showBackup=false})
    if(showHistory) AlarmHistorySheet(fa,is24,onDismiss={showHistory=false})
    if(settings) ModalBottomSheet(onDismissRequest={settings=false},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=24.dp).padding(bottom=24.dp)) {
            Text(tr(fa,"Settings","تنظیمات"),fontSize=20.sp,fontWeight=FontWeight.Medium)
            Spacer(Modifier.height(14.dp))
            AlarmOptionRow(Icons.Rounded.FolderOpen,tr(fa,"Alarm groups","گروه‌های آلارم"),if(groups.isEmpty())tr(fa,"Optional","اختیاری")else groups.size.toString()){settings=false;groupScreen=true}
            AlarmOptionRow(Icons.Rounded.EventBusy,tr(fa,"Temporary pause","توقف موقت"),if(paused.isEmpty())tr(fa,"Off","خاموش")else tr(fa,"Active","فعال")){settings=false;vacationScreen=true}
            Spacer(Modifier.height(8.dp))
            SettingsLink(tr(fa,"Language","زبان"),if(fa) "فارسی" else "English",Icons.Rounded.Language) { viewModel.setLanguage(if(fa) AppLanguage.EN else AppLanguage.FA) }
            SettingsLink(tr(fa,"Appearance","ظاهر"),if(theme==AppThemeMode.DARK) tr(fa,"Dark","تیره") else tr(fa,"Light","روشن"),Icons.Rounded.Palette) { viewModel.setThemeMode(if(theme==AppThemeMode.DARK) AppThemeMode.LIGHT else AppThemeMode.DARK) }
            Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Rounded.Schedule,null,Modifier.size(20.dp),tint=colors.onSurfaceVariant);Spacer(Modifier.width(13.dp));Column(Modifier.weight(1f)){ToggleRow(tr(fa,"24-hour format","ساعت ۲۴ ساعته"),is24,viewModel::set24Hour)}}
            SettingsLink(tr(fa,"Default alarm sound","صدای پیش‌فرض آلارم"),AlarmSounds.title(context,defaultSound,fa),Icons.Rounded.MusicNote){showDefaultSound=true}
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Rounded.VolumeUp,null,Modifier.size(20.dp),tint=colors.onSurfaceVariant);Spacer(Modifier.width(13.dp));Text(tr(fa,"Alarm volume","صدای سیستمی آلارم")+" · "+(systemAlarmVolume*100/maxAlarmVolume)+"%",fontSize=13.sp)}
            if(systemAlarmVolume*100/maxAlarmVolume<30) Text(tr(fa,"Alarm volume is low","صدای سیستمی آلارم کم است"),color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=11.sp)
            Slider(value=systemAlarmVolume.toFloat(),onValueChange={draggingVolume=true;systemAlarmVolume=it.toInt()},
                onValueChangeFinished={
                    runCatching { audioManager.setStreamVolume(AudioManager.STREAM_ALARM,systemAlarmVolume,0) }
                    systemAlarmVolume=audioManager.getStreamVolume(AudioManager.STREAM_ALARM);draggingVolume=false
                },valueRange=0f..maxAlarmVolume.toFloat(),steps=(maxAlarmVolume-1).coerceAtLeast(0))
            SettingsLink(tr(fa,"Volume buttons","دکمه‌های صدا"),when(keyAction) {
                "snooze" -> tr(fa,"Snooze","تعویق")
                "stop" -> tr(fa,"Stop","توقف")
                else -> tr(fa,"No action","بدون عملکرد")
            },Icons.Rounded.SwapVert){physicalKeysDialog=true}
            Spacer(Modifier.height(14.dp))
            val healthy=exact&&notification&&fullScreen&&ringChannel&&!restricted&&systemAlarmVolume>0&&(!deviceProfile.vendorReview||vendorReviewed)
            DisclosureRow(tr(fa,"Alarm health","سلامت آلارم"),showReliability,{showReliability=!showReliability},fa,Icons.Rounded.FavoriteBorder,if(healthy)tr(fa,"Ready","آماده")else tr(fa,"Review","بررسی"))
            RevealSection(showReliability) {
            OptionRow(tr(fa,"Set up lock-screen alarms","راه‌اندازی آلارم روی صفحه قفل"),"›"){settings=false;setupPermissions=true}
            Text(tr(fa,"Checks available Android settings, not a guarantee of delivery. Test with the screen locked.",
                "تنظیمات قابل بررسی اندروید را نشان می‌دهد، نه تضمین اجرا. با صفحه قفل امتحان کنید."),
                fontSize=11.sp,color=colors.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp))
            Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(tr(fa,"Alarm volume","صدای آلارم"),Modifier.weight(1f),fontSize=14.sp)
                Text("${systemAlarmVolume*100/maxAlarmVolume}%",fontSize=13.sp,color=colors.onSurfaceVariant)
            }
            OptionRow(tr(fa,"Exact alarms","آلارم دقیق"),if(exact) tr(fa,"Allowed","مجاز") else tr(fa,"Enable","فعال کنید")){if(!exact) onRequestExactAlarmSettings()}
            OptionRow(tr(fa,"Notifications","اعلان‌ها"),if(notification) tr(fa,"Allowed","مجاز") else tr(fa,"Enable","فعال کنید")) {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName))
            }
            OptionRow(tr(fa,"Ringing notification","اعلان هنگام زنگ"),if(ringChannel)tr(fa,"High priority","اولویت بالا")else tr(fa,"Review","بررسی")) {
                runCatching { context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID,PasinApp.ALARM_CHANNEL_ID)) }
            }
            OptionRow(tr(fa,"Upcoming notification","اعلان پیش از زنگ"),if(upcomingChannel)tr(fa,"Allowed","مجاز")else tr(fa,"Enable","فعال کنید")) {
                runCatching { context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID,PasinApp.ADVANCE_CHANNEL_ID)) }
            }
            if(Build.VERSION.SDK_INT>=34) OptionRow(tr(fa,"Full-screen alarms","آلارم تمام‌صفحه"),if(fullScreen) tr(fa,"Allowed","مجاز") else tr(fa,"Enable","فعال کنید")) {
                openAlarmSetting(context,Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,Uri.parse("package:${context.packageName}")))
            }
            OptionRow(tr(fa,"Phone-specific settings","تنظیمات مخصوص گوشی"),deviceProfile.label) {
                settings=false;setupPermissions=true
            }
            OptionRow(tr(fa,"Background activity","اجرای پس‌زمینه"),if(restricted)tr(fa,"Restricted","محدود")else tr(fa,"Not restricted","بدون محدودیت ثبت‌شده")){
                openAlarmSetting(context,appInfoIntent(context))
            }
            OptionRow(tr(fa,"Battery optimization","بهینه‌سازی باتری"),if(batteryAllowed)tr(fa,"Unrestricted","بدون محدودیت")else tr(fa,"Optional review","بررسی اختیاری")) {
                openAlarmSetting(context,Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            OptionRow(tr(fa,"Test on lock screen","تست صفحه قفل"),tr(fa,"1–2 min","۱–۲ دقیقه")) {
                if(exact){settings=false;viewModel.testLockScreen()}else onRequestExactAlarmSettings()
            }
            Text(tr(fa,"Lock the phone after scheduling this test. If the screen does not open, check Alarm history for delivery and screen events.",
                "بعد از تنظیم تست، گوشی را قفل کنید. اگر صفحه باز نشد، رویدادهای اجرا و نمایش را در تاریخچه بررسی کنید."),
                fontSize=11.sp,color=colors.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp))
            }
            SettingsLink(tr(fa,"Alarm history","تاریخچه آلارم"),icon=Icons.Rounded.History) { settings=false;showHistory=true }
            DisclosureRow(tr(fa,"More settings","تنظیمات بیشتر"),moreSettings,{moreSettings=!moreSettings},fa,Icons.Rounded.Settings)
            RevealSection(moreSettings) {
                Column(Modifier.padding(vertical=4.dp).clip(RoundedCornerShape(14.dp)).background(colors.surfaceVariant.copy(alpha=.45f)).padding(horizontal=12.dp)) {
                    SettingsLink(tr(fa,"Backup and restore","پشتیبان‌گیری و بازیابی"),icon=Icons.Rounded.Backup){settings=false;showBackup=true}
                    SettingsLink(tr(fa,"Privacy","حریم خصوصی"),icon=Icons.Rounded.VerifiedUser){showPrivacy=true}
                    SettingsLink(strings.testRing,icon=Icons.Rounded.NotificationsActive) {
                        settings=false
                        context.startForegroundService(Intent(context,AlarmRingService::class.java)
                            .putExtra(AlarmScheduler.EXTRA_TITLE,strings.defaultTestAlarmTitle)
                            .putExtra(AlarmScheduler.EXTRA_SOUND,defaultSound)
                            .putExtra(AlarmScheduler.EXTRA_RING_MINUTES,1))
                    }
                }
            }
            RevealSection(updateOffer.state==UpdateState.AVAILABLE) {
                Row(Modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr(fa,"New version available","نسخه جدید موجود است"),fontSize=14.sp)
                        updateOffer.version?.let{Text(it,fontSize=12.sp,color=colors.onSurfaceVariant)}
                    }
                    Button(onClick={launchUpdate(context,updateOffer,fa)}){Text(tr(fa,"Update","به‌روزرسانی"))}
                }
            }
            Row(Modifier.fillMaxWidth().padding(top=14.dp,bottom=4.dp),
                horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                Text("Pasin · "+appVersion,fontSize=11.sp,color=colors.onSurfaceVariant)
                if(updateOffer.state==UpdateState.CHECKING) {
                    Spacer(Modifier.width(10.dp));CircularProgressIndicator(Modifier.size(12.dp),strokeWidth=1.5.dp)
                } else IconButton(onClick={updateCheck++},modifier=Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Refresh,tr(fa,"Check for updates","بررسی به‌روزرسانی"),Modifier.size(16.dp),tint=colors.onSurfaceVariant)
                }
            }
            if(updateOffer.state==UpdateState.CURRENT || updateOffer.state==UpdateState.UNKNOWN)
                Text(if(updateOffer.state==UpdateState.CURRENT)tr(fa,"Up to date","به‌روز")else tr(fa,"Update check unavailable","بررسی به‌روزرسانی در دسترس نیست"),
                    fontSize=11.sp,color=colors.onSurfaceVariant,modifier=Modifier.fillMaxWidth(),textAlign=TextAlign.Center)

        }
    }
}

@Composable
private fun EmptyLine(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(top=64.dp,bottom=32.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(title,fontSize=14.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
private fun MinimalSwitch(checked:Boolean,onChange:(Boolean)->Unit) {
    val colors=MaterialTheme.colorScheme
    val interactions=remember{MutableInteractionSource()}
    Box(Modifier.size(width=48.dp,height=48.dp).clip(CircleShape)
        .toggleable(value=checked,role=Role.Switch,interactionSource=interactions,indication=null,onValueChange=onChange),
        contentAlignment=Alignment.Center) {
        Box(Modifier.size(width=44.dp,height=24.dp).clip(CircleShape)
            .background(if(checked)colors.primary else colors.outlineVariant)
            .padding(3.dp)) {
            Box(Modifier.align(if(checked)Alignment.CenterEnd else Alignment.CenterStart)
                .size(18.dp).clip(CircleShape).background(if(checked)colors.onPrimary else colors.background))
        }
    }
}
@Composable
internal fun OptionRow(label:String,value:String,onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).heightIn(min=48.dp).padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize=14.sp)
        Spacer(Modifier.width(8.dp))
        Text(value,fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.widthIn(max=140.dp))
    }
    HorizontalDivider(thickness=0.5.dp,color=MaterialTheme.colorScheme.outlineVariant)
}
@Composable
internal fun ToggleRow(label:String,checked:Boolean,onChange:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize=14.sp)
        MinimalSwitch(checked,onChange)
    }
    HorizontalDivider(thickness=0.5.dp,color=MaterialTheme.colorScheme.outlineVariant)
}
@Composable
internal fun PlainField(value:String,onChange:(String)->Unit,hint:String, numeric:Boolean=false) {
    TextField(value,onChange,modifier=Modifier.fillMaxWidth(),singleLine=true,
        placeholder={Text(hint,fontSize=14.sp)},textStyle=androidx.compose.ui.text.TextStyle(fontSize=16.sp),
        keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=if(numeric)androidx.compose.ui.text.input.KeyboardType.Number else androidx.compose.ui.text.input.KeyboardType.Text),
        colors=TextFieldDefaults.colors(focusedContainerColor=Color.Transparent,unfocusedContainerColor=Color.Transparent,
            focusedIndicatorColor=MaterialTheme.colorScheme.primary,unfocusedIndicatorColor=MaterialTheme.colorScheme.outlineVariant))
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmSheet(initial:AlarmItem,fa:Boolean,is24:Boolean,s:PasinStrings,groups:List<AlarmGroup>,onNewGroup:(String,(Long)->Unit)->Unit,onDismiss:()->Unit,onSave:(AlarmItem)->Unit,onSkip:()->Unit) {
    val context=LocalContext.current
    var item by remember(initial) {
        mutableStateOf(
            if (!initial.isRepeating() && (!initial.explicitDate ||
                    AlarmScheduler.nextTriggerMillisForAlarm(initial)==null))
                initial.copy(dateEpochDay=null, explicitDate=false)
            else initial
        )
    }
    var advanced by remember { mutableStateOf(false) }
    var customDays by remember { mutableStateOf<Set<Int>?>(null) }
    var repeatEditor by remember { mutableStateOf(false) }
    var nextTimeEditor by remember { mutableStateOf(false) }
    var groupChoice by remember { mutableStateOf(false) }
    var exceptionEditor by remember { mutableStateOf(false) }
    var randomEditor by remember { mutableStateOf(false) }
    var timeEntryValid by remember { mutableStateOf(true) }
    var sheetNow by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while(true) { sheetNow = LocalDateTime.now(); delay(1000L) } }
    val soundName=remember(item.soundUri,fa){AlarmSounds.title(context,item.soundUri,fa)}
    var showSounds by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf<String?>(null) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if(result.resultCode==android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri=result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if(uri!=null) item=item.copy(soundUri=if(uri==RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))AlarmSounds.SYSTEM else uri.toString())
        }
    }
    val musicPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) {
            val granted=runCatching { context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess
            if(granted) {
                val player=AlarmSounds.open(context,uri,.5f,false)
                if(player!=null) { player.release();item=item.copy(soundUri=uri.toString()) }
                else Toast.makeText(context,tr(fa,"Cannot play this audio file","این فایل صوتی قابل پخش نیست"),Toast.LENGTH_SHORT).show()
            } else Toast.makeText(context,tr(fa,"Cannot retain access to this file","دسترسی دائمی به فایل ممکن نیست"),Toast.LENGTH_SHORT).show()
        }
    }
    val snoozeOptions=listOf(0,1,5,10,15,20,25,30,45,60,90,120)
    val limitOptions=listOf(1,2,3,5,10,-1)
    val durationOptions=listOf(0,1,3,5,10,15,20,25,30)
    val advanceOptions=listOf(0,5,10,15,30,60,120)
    fun minutes(value:Int,off:String)=if(value==0)off else "$value "+tr(fa,"min","دقیقه")
    fun chooseDays(days:Set<Int>) {
        item=item.withoutOverride().copy(repeatDaysCsv=days.sorted().joinToString(","),repeatMode="weekly",repeatAnchorEpochDay=null,dateEpochDay=null,skipEpochDay=null,lastOccurrenceEpochDay=null,explicitDate=false)
    }
    val workdays=if(fa)setOf(1,2,3,4,5)else setOf(3,4,5,6,7)
    val weekend=(1..7).toSet()-workdays
    val repeatChoices=listOf("once" to tr(fa,"Once","یک‌بار"),"daily" to tr(fa,"Every day","هر روز"),
        "work" to tr(fa,"Workdays","روزهای کاری"),"weekend" to tr(fa,"Weekend","آخر هفته"),"custom" to tr(fa,"Custom","سفارشی"),"advanced" to tr(fa,"Advanced repeat","تکرار پیشرفته"))
    val repeatKey=if(item.repeatMode!="weekly"&&item.isRepeating())"advanced" else when(item.repeatDays()) {
        emptySet<Int>()->"once"
        (1..7).toSet()->"daily"
        workdays->"work"
        weekend->"weekend"
        else->"custom"
    }
    val repeatLabel=if(repeatKey=="advanced")advancedRepeatLabel(item,fa) else if(repeatKey=="custom")item.repeatDays().sorted().mapNotNull{s.dayNames[it]}.joinToString(", ")
        else repeatChoices.first{it.first==repeatKey}.second
    customDays?.let { days ->
        AlertDialog(onDismissRequest={customDays=null},title={Text(tr(fa,"Repeat on","تکرار در"))},
            text={Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                s.dayShortLabels.forEach { (code,label)->
                    val active=code in days
                    Box(Modifier.size(31.dp).clip(CircleShape)
                        .background(if(active)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable{customDays=if(active)days-code else days+code},contentAlignment=Alignment.Center) {
                        Text(label,fontSize=12.sp,color=if(active)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }},
            confirmButton={TextButton(enabled=days.isNotEmpty(),onClick={chooseDays(days);customDays=null}){Text(tr(fa,"Save","ذخیره"))}},
            dismissButton={TextButton(onClick={customDays=null}){Text(tr(fa,"Cancel","لغو"))}})
    }
    if(repeatEditor) AdvancedRepeatDialog(item,fa,{repeatEditor=false}) {
        item=it; repeatEditor=false
    }
    if(nextTimeEditor) {
        val date=AlarmScheduler.nextOverrideDate(item,sheetNow)
        if(date!=null) {
            val m=item.overrideMinuteOfDay ?: (item.hour*60+item.minute)
            var h by remember { mutableIntStateOf(m/60) }
            var minute by remember { mutableIntStateOf(m%60) }
            var ok by remember { mutableStateOf(true) }
            val changed=AlarmScheduler.withNextTime(item,h,minute,sheetNow)
            AlertDialog(onDismissRequest={nextTimeEditor=false},
                title={Text(tr(fa,"Next occurrence only","فقط نوبت بعدی"))},
                text={Column {
                    Text(localDateText(date.toEpochDay(),fa),fontSize=13.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    DigitalTimeEditor(h,minute,is24,fa,onChange={hh,mm->h=hh;minute=mm},onValidityChange={ok=it})
                    Text(tr(fa,"The regular time stays unchanged.","ساعت اصلی آلارم تغییر نمی‌کند."),fontSize=12.sp)
                }},
                confirmButton={TextButton(enabled=ok&&changed!=null,onClick={changed?.let{item=it};nextTimeEditor=false}){Text(tr(fa,"Apply","اعمال"))}},
                dismissButton={TextButton(onClick={item=item.withoutOverride();nextTimeEditor=false}){Text(tr(fa,"Use regular time","ساعت اصلی"))}})
        }
    }
    if(groupChoice) GroupChoiceDialog(fa,groups,item.alarmGroupId,{groupChoice=false},onNewGroup){id->item=item.copy(alarmGroupId=id);groupChoice=false}
    if(exceptionEditor) ExceptionDatesDialog(fa,item.exceptionDays(),{exceptionEditor=false}) { days->
        item=item.copy(exceptionDaysCsv=days.sorted().joinToString(","));exceptionEditor=false
    }
    if(randomEditor) RandomSoundsDialog(fa,item.randomSounds().toSet(),{randomEditor=false}) { sounds->
        item=item.copy(soundUri=AlarmSounds.RANDOM,randomSoundsCsv=sounds.joinToString(","));randomEditor=false
    }
    if(showSounds) SoundDialog(fa,item.soundUri,item.volumePercent,onDismiss={showSounds=false},
        onChoose={key->showSounds=false;if(key==AlarmSounds.RANDOM)randomEditor=true else item=item.copy(soundUri=key,vibration=if(key==AlarmSounds.SILENT)true else item.vibration)},
        onSystemPicker={showSounds=false;picker.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,false))},
        onMusicPicker={showSounds=false;musicPicker.launch(arrayOf("audio/*"))})
    when(choice) {
        "repeat"->ChoiceDialog(tr(fa,"Repeat","تکرار"),repeatChoices+(if(item.isRepeating())listOf("exceptions" to tr(fa,"Exception dates","روزهای استثنا"))else emptyList()),repeatKey,{choice=null},{
            choice=null
            when(it) {
                "once"->chooseDays(emptySet())
                "daily"->chooseDays((1..7).toSet())
                "work"->chooseDays(workdays)
                "weekend"->chooseDays(weekend)
                "custom"->customDays=item.repeatDays()
                "advanced"->repeatEditor=true
                "exceptions"->exceptionEditor=true
            }
        })
        "date"->ChoiceDialog(tr(fa,"Alarm date","تاریخ آلارم"),
            listOf("auto" to tr(fa,"Next occurrence (automatic)","نوبت بعدی (خودکار)"),
                "fixed" to tr(fa,"Choose a date","انتخاب تاریخ مشخص")),
            if(item.explicitDate)"fixed" else "auto",{choice=null},{
                choice=null
                if(it=="auto") item=item.copy(dateEpochDay=null,explicitDate=false)
                else datePick(context,maxOf(item.dateEpochDay?:item.nextOccurrenceDate(sheetNow),sheetNow.toLocalDate().toEpochDay())) { day ->
                    item=item.copy(dateEpochDay=day,explicitDate=true)
                }
            })
        "stopMethod"->ChoiceDialog(tr(fa,"Stop method","روش خاموش کردن"),listOf("slide","tap","hold","math","memory","shake").map{it to stopMethodLabel(it,fa)},item.stopMethod,{choice=null},{item=item.copy(stopMethod=it);choice=null})
        "snooze"->ChoiceDialog(tr(fa,"Snooze interval","فاصله تعویق"),snoozeOptions.map{it.toString() to minutes(it,tr(fa,"Off","خاموش"))},
            item.snoozeMinutes.toString(),{choice=null},{item=item.copy(snoozeMinutes=it.toInt());choice=null})
        "limit"->ChoiceDialog(tr(fa,"Snooze repeats","تعداد دفعات تعویق"),limitOptions.map{it.toString() to if(it<0)tr(fa,"Unlimited","نامحدود")else it.toString()},
            item.snoozeLimit.toString(),{choice=null},{item=item.copy(snoozeLimit=it.toInt());choice=null})
        "duration"->ChoiceDialog(tr(fa,"Stop ringing after","توقف خودکار زنگ"),durationOptions.map{it.toString() to minutes(it,tr(fa,"Never","هرگز"))},
            item.ringMinutes.toString(),{choice=null},{item=item.copy(ringMinutes=it.toInt());choice=null})
        "advance"->ChoiceDialog(tr(fa,"Notify before ringing","اعلان قبل از زنگ"),advanceOptions.map{it.toString() to minutes(it,tr(fa,"Off","خاموش"))},
            item.advanceMinutes.toString(),{choice=null},{item=item.copy(advanceMinutes=it.toInt());choice=null})
    }
    val exact=AlarmScheduler.canScheduleExact(context)
    val previewItem=item.prepareForScheduling(sheetNow)
    val valid=timeEntryValid&&(AlarmScheduler.nextTriggerMillisForAlarm(previewItem,sheetNow)!=null||item.isPaused())
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=24.dp).padding(bottom=16.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onDismiss){Icon(Icons.Rounded.Close,tr(fa,"Close","بستن"),modifier=Modifier.size(20.dp))}
                Text(if(item.id==0L) s.newAlarmTitle else tr(fa,"Edit alarm","ویرایش آلارم"),
                    modifier=Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.Medium)
                IconButton(onClick={onSave(item)},enabled=exact&&valid) {
                    Icon(Icons.Rounded.Check,tr(fa,"Save","ذخیره"),modifier=Modifier.size(24.dp))
                }
            }
            DigitalTimeEditor(item.hour,item.minute,is24,fa,
                onChange={h,m->item=item.withEditedTime(h,m)},onValidityChange={timeEntryValid=it})
            val c=MaterialTheme.colorScheme
            TextField(item.label,{item=item.copy(label=it)},modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)),
                leadingIcon={Icon(Icons.Rounded.Edit,null,modifier=Modifier.size(18.dp),tint=c.onSurfaceVariant)},
                placeholder={Text(tr(fa,"Add a label","افزودن عنوان"),fontSize=14.sp)},
                singleLine=true,textStyle=androidx.compose.ui.text.TextStyle(fontSize=15.sp),
                colors=TextFieldDefaults.colors(focusedContainerColor=c.surfaceVariant,unfocusedContainerColor=c.surfaceVariant,
                    focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent))
            Spacer(Modifier.height(8.dp))
            AlarmOptionRow(TodoGlyph.Repeat,tr(fa,"Repeat","تکرار"),repeatLabel){choice="repeat"}
            if(!item.isRepeating()) {
                val date=previewItem.dateEpochDay?:item.nextOccurrenceDate(sheetNow)
                AlarmOptionRow(TodoGlyph.Calendar,tr(fa,"Date","تاریخ"),localDateText(date,fa)){choice="date"}
            }
            AlarmOptionRow(Icons.Rounded.MusicNote,tr(fa,"Sound","صدا"),soundName){showSounds=true}
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Rounded.Vibration,null,modifier=Modifier.size(19.dp),tint=c.onSurfaceVariant)
                Spacer(Modifier.width(13.dp))
                Text(tr(fa,"Vibration","لرزش"),Modifier.weight(1f),fontSize=14.sp)
                if(item.soundUri==AlarmSounds.SILENT)Text(tr(fa,"On","روشن"),fontSize=12.sp,color=c.onSurfaceVariant)
                else MinimalSwitch(item.vibration){item=item.copy(vibration=it)}
            }
            HorizontalDivider(thickness=.5.dp,color=c.outlineVariant)
            DisclosureRow(tr(fa,"More options","تنظیمات بیشتر"),advanced,{advanced=!advanced},fa,TodoGlyph.Sliders)
            RevealSection(advanced) {
                OptionRow(tr(fa,"Alarm group","گروه آلارم"),groups.firstOrNull{it.id==item.alarmGroupId}?.name?:tr(fa,"None","بدون گروه")){groupChoice=true}
                if(item.id>0)OptionRow(tr(fa,"Duplicate alarm","ساخت کپی"),"›"){item=item.duplicate();advanced=false}
                ToggleRow(tr(fa,"Wake-up check","بررسی بیداری"),item.wakeCheck){item=item.copy(wakeCheck=it)}
                if(item.wakeCheck)Text(tr(fa,"A check 5 minutes after stopping; rings again if not confirmed.","۵ دقیقه بعد از توقف، بیداری را بررسی می‌کند؛ اگر تأیید نکنید دوباره زنگ می‌زند."),
                    fontSize=11.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=6.dp))
                OptionRow(tr(fa,"Stop method","روش خاموش کردن"),stopMethodLabel(item.stopMethod,fa)){choice="stopMethod"}
                if(item.stopMethod in setOf("hold","math","memory","shake"))Text(
                    tr(fa,"Emergency stop is always available.","توقف بدون تمرین همیشه در دسترس است."),
                    fontSize=11.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=5.dp))
                if(!item.isRepeating()) ToggleRow(tr(fa,"Delete after ringing","حذف بعد از زنگ خوردن"),item.autoDeleteOnce){item=item.copy(autoDeleteOnce=it)}
                if(item.id>0&&initial.enabled&&initial.isRepeating()) OptionRow(
                    if(initial.skipEpochDay!=null&&initial.skipEpochDay>=LocalDate.now().toEpochDay())tr(fa,"Restore next alarm","بازگردانی نوبت بعدی")else tr(fa,"Skip next alarm","رد کردن نوبت بعدی"),"›",onSkip)
                if(item.id>0&&item.isRepeating()) OptionRow(tr(fa,"Next occurrence only","فقط نوبت بعدی"),
                    item.overrideMinuteOfDay?.let{timeText(it/60,it%60,is24)}?:tr(fa,"Regular time","ساعت اصلی")){nextTimeEditor=true}
                OptionRow(tr(fa,"Snooze","تعویق"),minutes(item.snoozeMinutes,tr(fa,"Off","خاموش"))){choice="snooze"}
                if(item.snoozeMinutes>0)ToggleRow(tr(fa,"Flexible snooze","تعویق انعطاف‌پذیر"),item.flexibleSnooze){item=item.copy(flexibleSnooze=it)}
                ToggleRow(tr(fa,"Read label aloud","خواندن صوتی عنوان"),item.speakLabel){item=item.copy(speakLabel=it)}
                if(item.speakLabel)Text(tr(fa,"Uses an installed offline voice, when available.","در صورت وجود از صدای آفلاین نصب‌شده استفاده می‌کند."),
                    fontSize=11.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=6.dp))
                if(item.snoozeMinutes>0)OptionRow(tr(fa,"Snooze repeats","تعداد دفعات تعویق"),if(item.snoozeLimit<0)tr(fa,"Unlimited","نامحدود")else item.snoozeLimit.toString()){choice="limit"}
                if(item.soundUri!=AlarmSounds.SILENT) {
                    ToggleRow(tr(fa,"Gradual volume","افزایش تدریجی صدا"),item.gradualVolume){item=item.copy(gradualVolume=it)}
                    Text(tr(fa,"Volume","شدت صدا")+" · ${item.volumePercent}%",fontSize=13.sp,modifier=Modifier.padding(top=10.dp))
                    Slider(value=item.volumePercent.toFloat().coerceIn(10f,100f),onValueChange={item=item.copy(volumePercent=it.toInt())},valueRange=10f..100f)
                }
                OptionRow(tr(fa,"Ring duration","مدت زنگ"),minutes(item.ringMinutes,tr(fa,"Never","هرگز"))){choice="duration"}
                OptionRow(tr(fa,"Notify before ringing","اعلان قبل از زنگ"),minutes(item.advanceMinutes,tr(fa,"Off","خاموش"))){choice="advance"}
            }
            if(!valid) Text(tr(fa,"Choose a future time","زمانی در آینده انتخاب کنید"),color=MaterialTheme.colorScheme.error,fontSize=12.sp)
            if(!exact) Text(s.exactAlarmWarning,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
            Spacer(Modifier.height(12.dp))
        }
    }
}


@Composable
private fun AlarmOptionRow(icon:androidx.compose.ui.graphics.vector.ImageVector,label:String,value:String,onClick:()->Unit) {
    val c=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).heightIn(min=48.dp).padding(vertical=9.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,modifier=Modifier.size(19.dp),tint=c.onSurfaceVariant)
        Spacer(Modifier.width(13.dp))
        Text(label,Modifier.weight(1f),fontSize=14.sp)
        Text(value,fontSize=12.sp,color=c.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.widthIn(max=140.dp))
        Spacer(Modifier.width(8.dp))
        Icon(TodoGlyph.Chevron,null,Modifier.size(14.dp),tint=c.onSurfaceVariant.copy(alpha=.65f))
    }
    HorizontalDivider(thickness=.5.dp,color=c.outlineVariant)
}

@Composable
internal fun ChoiceDialog(title:String,options:List<Pair<String,String>>,selected:String,onDismiss:()->Unit,onSelect:(String)->Unit) {
    AlertDialog(onDismissRequest=onDismiss,title={Text(title,fontSize=18.sp)},text={
        Column(Modifier.fillMaxWidth().heightIn(max=420.dp).verticalScroll(rememberScrollState())) {
            options.forEach{(key,label)->
                Row(Modifier.fillMaxWidth().selectable(selected==key,role=Role.RadioButton,onClick={onSelect(key)}).padding(vertical=13.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(label,Modifier.weight(1f),fontSize=14.sp)
                    if(selected==key)Icon(Icons.Rounded.Check,null,modifier=Modifier.size(18.dp))
                }
            }
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("OK")}})
}
