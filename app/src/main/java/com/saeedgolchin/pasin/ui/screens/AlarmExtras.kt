package com.saeedgolchin.pasin.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saeedgolchin.pasin.model.AlarmItem
import com.saeedgolchin.pasin.alarm.AlarmJournal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.*
import java.time.format.DateTimeFormatter

internal fun advancedRepeatLabel(item:AlarmItem,fa:Boolean):String=when(item.repeatMode) {
    "monthly" -> tr(fa,"Monthly","ماهانه")
    "cycle" -> if(item.cycleOnDays==1)tr(fa,"Every ${item.cycleOffDays+1} days","هر ${item.cycleOffDays+1} روز")
        else tr(fa,"${item.cycleOnDays} on / ${item.cycleOffDays} off","${item.cycleOnDays} روز فعال / ${item.cycleOffDays} روز استراحت")
    else -> tr(fa,"Advanced","پیشرفته")
}

@Composable
internal fun AdvancedRepeatDialog(item:AlarmItem,fa:Boolean,onDismiss:()->Unit,onApply:(AlarmItem)->Unit) {
    val context=LocalContext.current
    var mode by remember { mutableStateOf(if(item.repeatMode=="monthly")"monthly" else "cycle") }
    var on by remember { mutableStateOf(if(item.repeatMode=="cycle")item.cycleOnDays.toString()else "1") }
    var off by remember { mutableStateOf(if(item.repeatMode=="cycle")item.cycleOffDays.toString()else "1") }
    var anchor by remember { mutableLongStateOf(item.repeatAnchorEpochDay?:item.nextOccurrenceDate()) }
    val onDays=on.toIntOrNull()?.takeIf{it in 1..365}
    val offDays=off.toIntOrNull()?.takeIf{it in 1..365}
    AlertDialog(onDismissRequest=onDismiss,title={Text(tr(fa,"Advanced repeat","تکرار پیشرفته"))},
        text={Column {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(mode=="cycle",{mode="cycle"},{Text(tr(fa,"Cycle","چرخه"))})
                FilterChip(mode=="monthly",{mode="monthly"},{Text(tr(fa,"Monthly","ماهانه"))})
            }
            if(mode=="cycle") {
                Text(tr(fa,"Every other day: 1 on, 1 off. Shift work: choose your own cycle.",
                    "یک روز در میان: ۱ روز فعال، ۱ روز استراحت. برای شیفت کاری چرخه دلخواه را انتخاب کنید."),
                    fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(tr(fa,"Days on","روز فعال"),fontSize=12.sp)
                        PlainField(on,{on=it.filter{ch->ch.isDigit()}.take(3)}, "1",true)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(tr(fa,"Days off","روز استراحت"),fontSize=12.sp)
                        PlainField(off,{off=it.filter{ch->ch.isDigit()}.take(3)}, "1",true)
                    }
                }
            } else Text(tr(fa,"Repeats on the selected day each month, or the last day of shorter months.",
                "هر ماه در روز انتخاب‌شده یا آخرین روز ماه‌های کوتاه‌تر زنگ می‌زند."),
                fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp))
            OptionRow(tr(fa,"Start date","تاریخ شروع"),LocalDate.ofEpochDay(anchor).toString()){
                datePick(context,anchor,min=false){anchor=it}
            }
        }},
        confirmButton={TextButton(enabled=mode=="monthly"||(onDays!=null&&offDays!=null),onClick={
            onApply(item.withoutOverride().copy(repeatMode=mode,repeatAnchorEpochDay=anchor,
                cycleOnDays=onDays?:1,cycleOffDays=offDays?:1,repeatDaysCsv="",dateEpochDay=null,
                explicitDate=false,skipEpochDay=null,lastOccurrenceEpochDay=null))
        }){Text(tr(fa,"Apply","اعمال"))}},
        dismissButton={TextButton(onClick=onDismiss){Text(tr(fa,"Cancel","لغو"))}})
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlarmHistorySheet(fa:Boolean,is24:Boolean,onDismiss:()->Unit) {
    val context=LocalContext.current
    var rows by remember { mutableStateOf(emptyList<AlarmJournal.Entry>()) }
    var clearConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO){AlarmJournal.reconcile(context)}
        while(true) {
            rows=withContext(Dispatchers.IO){AlarmJournal.entries(context)}
            delay(1000)
        }
    }
    val c=MaterialTheme.colorScheme
    fun date(millis:Long):String {
        val d=Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDateTime()
        return d.format(DateTimeFormatter.ofPattern(if(is24)"MMM d · HH:mm"else "MMM d · h:mm a",java.util.Locale.ENGLISH))
    }
    fun status(key:String)=when(key) {
        "received"->tr(fa,"Delivered to app","دریافت در برنامه")
        "ring_screen_not_observed"->tr(fa,"Alarm screen not observed","نمایش صفحه زنگ ثبت نشد")
        "ring_screen_permission"->tr(fa,"Check full-screen alarm settings","مجوز نمایش آلارم را بررسی کنید")
        "ring_screen_locked"->tr(fa,"Alarm screen shown while locked","صفحه زنگ روی قفل نمایش داده شد")
        "ring_screen_visible"->tr(fa,"Alarm screen shown","صفحه زنگ نمایش داده شد")
        "ring_started"->tr(fa,"Ring started","شروع زنگ")
        "stopped"->tr(fa,"Stopped","متوقف شد")
        "snoozed"->tr(fa,"Snoozed","به تعویق افتاد")
        "timeout"->tr(fa,"Auto-stopped","توقف خودکار")
        "skipped"->tr(fa,"Skipped","رد شد")
        "unconfirmed"->tr(fa,"Delivery not recorded","اجرای ثبت‌نشده")
        "wake_check_scheduled"->tr(fa,"Wake-up check scheduled","بررسی بیداری تنظیم شد")
        "wake_confirmed"->tr(fa,"Wake-up confirmed","بیداری تأیید شد")
        "wake_recheck"->tr(fa,"Wake-up alarm","زنگ بررسی بیداری")
        "wake_check_expired"->tr(fa,"Wake-up check expired","بررسی بیداری منقضی شد")
        "wake_check_failed"->tr(fa,"Wake-up check unavailable","بررسی بیداری در دسترس نبود")
        "schedule_failed"->tr(fa,"Scheduling failed","خطای زمان‌بندی")
        else->key
    }
    if(clearConfirm)AlertDialog(onDismissRequest={clearConfirm=false},
        title={Text(tr(fa,"Clear history?","پاک کردن تاریخچه؟"))},
        confirmButton={TextButton(onClick={AlarmJournal.clear(context);rows=emptyList();clearConfirm=false}){Text(tr(fa,"Clear","پاک کردن"))}},
        dismissButton={TextButton(onClick={clearConfirm=false}){Text(tr(fa,"Cancel","لغو"))}})
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=c.surface,shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal=24.dp).padding(bottom=24.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(tr(fa,"Alarm history","تاریخچه آلارم"),Modifier.weight(1f),fontSize=20.sp,fontWeight=FontWeight.Medium)
                if(rows.isNotEmpty())TextButton(onClick={clearConfirm=true}){Text(tr(fa,"Clear","پاک کردن"),fontSize=12.sp)}
            }
            Text(tr(fa,"Last 200 events · stored only on this device","آخرین ۲۰۰ رویداد · فقط روی این دستگاه"),fontSize=12.sp,color=c.onSurfaceVariant)
            Text(tr(fa,"Unrecorded delivery is not proof that the alarm did not ring.","ثبت‌نشدن اجرا، دلیل قطعی زنگ نخوردن نیست."),fontSize=11.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp))
            if(rows.isEmpty())Text(tr(fa,"No events yet","هنوز رویدادی ثبت نشده"),fontSize=14.sp,modifier=Modifier.padding(vertical=28.dp))
            else LazyColumn(Modifier.fillMaxWidth().heightIn(max=450.dp)) {
                items(rows) { row ->
                    val warning=row.status in setOf("unconfirmed","schedule_failed","ring_screen_not_observed","ring_screen_permission")
                    Row(Modifier.fillMaxWidth().padding(vertical=11.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(row.label.ifBlank{tr(fa,"Alarm","آلارم")},fontSize=14.sp,maxLines=1)
                            Text(status(row.status),fontSize=12.sp,color=if(warning)c.error else c.onSurfaceVariant)
                        }
                        Text(date(if(row.status=="unconfirmed")row.scheduled else row.at),fontSize=11.sp,color=c.onSurfaceVariant)
                    }
                    HorizontalDivider(thickness=.5.dp,color=c.outlineVariant)
                }
            }
        }
    }
}
