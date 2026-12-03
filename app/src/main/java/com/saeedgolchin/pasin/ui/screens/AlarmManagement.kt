package com.saeedgolchin.pasin.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saeedgolchin.pasin.alarm.AlarmSounds
import com.saeedgolchin.pasin.model.AlarmGroup
import com.saeedgolchin.pasin.model.AlarmItem
import java.time.*

internal fun seriesDates(hour:Int,minute:Int,count:Int,gap:Int,now:LocalDateTime):List<LocalDateTime> {
    require(hour in 0..23 && minute in 0..59 && count in 2..10 && gap in 1..60)
    var first=now.toLocalDate().atTime(hour,minute)
    if(!first.isAfter(now))first=first.plusDays(1)
    return List(count){first.plusMinutes(it.toLong()*gap)}
}

internal fun stopMethodLabel(key:String,fa:Boolean)=when(key) {
    "tap"->tr(fa,"Tap","یک لمس")
    "hold"->tr(fa,"Hold","نگه داشتن")
    "math"->tr(fa,"Simple math","حل سؤال ریاضی")
    "memory"->tr(fa,"Memory","حافظه")
    "shake"->tr(fa,"Shake phone","تکان دادن گوشی")
    else->tr(fa,"Slide","کشیدن دکمه")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManagementSheet(title:String,fa:Boolean,onDismiss:()->Unit,content:@Composable ColumnScope.()->Unit) {
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp),containerColor=MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=24.dp).padding(bottom=24.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onDismiss){Icon(Icons.Rounded.Close,tr(fa,"Close","بستن"),Modifier.size(20.dp))}
                Text(title,Modifier.weight(1f),fontSize=18.sp,fontWeight=FontWeight.Medium)
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickAlarmSheet(fa:Boolean,onDismiss:()->Unit,onQuick:(Int)->Unit,onSeries:()->Unit) {
    val c=MaterialTheme.colorScheme
    ManagementSheet(tr(fa,"Quick alarm","آلارم سریع"),fa,onDismiss) {
        Text(tr(fa,"Ring in…","چند دقیقه دیگر زنگ بزند؟"),fontSize=14.sp,color=c.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        for(pair in listOf(listOf(5,15),listOf(30,60))) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                pair.forEach{n->
                    Surface(onClick={onQuick(n)},modifier=Modifier.weight(1f),shape=RoundedCornerShape(16.dp),color=c.surfaceVariant) {
                        Column(Modifier.padding(vertical=15.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(n.toString(),fontSize=30.sp,fontWeight=FontWeight.Light)
                            Text(tr(fa,"min","دقیقه"),fontSize=12.sp,color=c.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        HorizontalDivider(color=c.outlineVariant)
        Row(Modifier.fillMaxWidth().clickable(onClick=onSeries).padding(vertical=16.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(Icons.Rounded.Layers,null,Modifier.size(23.dp),tint=c.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(tr(fa,"Several alarms","چند آلارم پشت سر هم"),fontSize=15.sp)
                Text(tr(fa,"Choose number and interval","تعداد و فاصله زنگ‌ها را انتخاب کنید"),fontSize=12.sp,color=c.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight,null,Modifier.size(18.dp),tint=c.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SeriesSheet(fa:Boolean,is24:Boolean,groups:List<AlarmGroup>,onDismiss:()->Unit,
    onCreate:(Int,Int,Int,Int,Long,String,Boolean)->Unit) {
    val now=remember{LocalDateTime.now()}
    var hour by remember{mutableIntStateOf(now.plusMinutes(5).hour)}
    var minute by remember{mutableIntStateOf(now.plusMinutes(5).minute)}
    var count by remember{mutableIntStateOf(3)}
    var gap by remember{mutableIntStateOf(5)}
    var group by remember{mutableLongStateOf(-1)}
    var name by remember{mutableStateOf("")}
    var daily by remember{mutableStateOf(false)}
    var valid by remember{mutableStateOf(true)}
    var chooseGroup by remember{mutableStateOf(false)}
    val dates=seriesDates(hour,minute,count,gap,now)
    val c=MaterialTheme.colorScheme
    if(chooseGroup)ChoiceDialog(tr(fa,"Group","گروه"),
        listOf("-1" to tr(fa,"New group","گروه جدید"),"0" to tr(fa,"No group","بدون گروه"))+groups.map{it.id.toString() to it.name},
        group.toString(),{chooseGroup=false},{group=it.toLong();chooseGroup=false})
    ManagementSheet(tr(fa,"Several alarms","چند آلارم پشت سر هم"),fa,onDismiss) {
        Text(tr(fa,"First alarm","اولین زنگ"),fontSize=13.sp,color=c.onSurfaceVariant)
        DigitalTimeEditor(hour,minute,is24,fa,onChange={h,m->hour=h;minute=m},onValidityChange={valid=it})
        Text(tr(fa,"How many alarms?","چند بار زنگ بزند؟"),fontSize=14.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf(2,3,5,10).forEach{n->FilterChip(count==n,{count=n},{Text(n.toString())},modifier=Modifier.weight(1f))}
        }
        Spacer(Modifier.height(8.dp))
        Text(tr(fa,"Minutes between alarms","فاصله زنگ‌ها (دقیقه)"),fontSize=14.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf(1,3,5,10).forEach{n->FilterChip(gap==n,{gap=n},{Text(n.toString())},modifier=Modifier.weight(1f))}
        }
        Surface(color=c.surfaceVariant,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().padding(vertical=10.dp)) {
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                dates.forEachIndexed{i,d->
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Alarm,null,Modifier.size(17.dp),tint=c.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text(timeText(d.hour,d.minute,is24),Modifier.weight(1f),fontSize=18.sp,fontWeight=FontWeight.Light)
                        if(i==0||d.toLocalDate()!=dates[i-1].toLocalDate())Text(localDateText(d.toLocalDate().toEpochDay(),fa),fontSize=11.sp,color=c.onSurfaceVariant)
                    }
                }
            }
        }
        PlainField(name,{name=it.take(80)},tr(fa,"Label (optional)","عنوان (اختیاری)"))
        ToggleRow(tr(fa,"Repeat every day","هر روز تکرار شود"),daily){daily=it}
        OptionRow(tr(fa,"Group","گروه"),when(group){-1L->tr(fa,"New group","گروه جدید");0L->tr(fa,"None","بدون گروه");else->groups.firstOrNull{it.id==group}?.name?:"—"}){chooseGroup=true}
        Spacer(Modifier.height(18.dp))
        Button(onClick={onCreate(hour,minute,count,gap,group,name,daily)},enabled=valid,modifier=Modifier.fillMaxWidth().heightIn(min=50.dp)) {
            Text(tr(fa,"Create $count alarms","ساخت $count آلارم"))
        }
    }
}

@Composable
internal fun GroupChoiceDialog(fa:Boolean,groups:List<AlarmGroup>,selected:Long,onDismiss:()->Unit,onNew:(String,(Long)->Unit)->Unit,onSelect:(Long)->Unit) {
    var create by remember{mutableStateOf(false)}
    var name by remember{mutableStateOf("")}
    if(create) AlertDialog(onDismissRequest={create=false},title={Text(tr(fa,"New group","گروه جدید"))},
        text={PlainField(name,{name=it.take(40)},tr(fa,"Group name","نام گروه"))},
        confirmButton={TextButton(enabled=name.isNotBlank(),onClick={onNew(name){onSelect(it)}}){Text(tr(fa,"Save","ذخیره"))}},
        dismissButton={TextButton(onClick={create=false}){Text(tr(fa,"Back","بازگشت"))}})
    else ChoiceDialog(tr(fa,"Group","گروه"),listOf("0" to tr(fa,"No group","بدون گروه"))+
        groups.map{it.id.toString() to it.name}+listOf("-1" to tr(fa,"+ New group","+ گروه جدید")),
        selected.toString(),onDismiss,{if(it=="-1")create=true else onSelect(it.toLong())})
}

@Composable
internal fun AlarmGroupsSheet(fa:Boolean,groups:List<AlarmGroup>,alarms:List<AlarmItem>,onDismiss:()->Unit,
    onSave:(String,Long)->Unit,onDelete:(Long)->Unit,onToggle:(Long,Boolean)->Unit) {
    val c=MaterialTheme.colorScheme
    var edit by remember{mutableStateOf<AlarmGroup?>(null)}
    var remove by remember{mutableStateOf<AlarmGroup?>(null)}
    edit?.let{g->
        var name by remember(g){mutableStateOf(g.name)}
        AlertDialog(onDismissRequest={edit=null},title={Text(if(g.id==0L)tr(fa,"New group","گروه جدید")else tr(fa,"Group name","نام گروه"))},
            text={PlainField(name,{name=it.take(40)},tr(fa,"Name","نام"))},
            confirmButton={TextButton(enabled=name.isNotBlank(),onClick={onSave(name,g.id);edit=null}){Text(tr(fa,"Save","ذخیره"))}},
            dismissButton={
                if(g.id>0)TextButton(onClick={edit=null;remove=g}){Text(tr(fa,"Remove group","حذف گروه"),color=c.error)}
                else TextButton(onClick={edit=null}){Text(tr(fa,"Cancel","لغو"))}
            })
    }
    remove?.let{g->AlertDialog(onDismissRequest={remove=null},title={Text(tr(fa,"Remove group?","گروه حذف شود؟"))},
        text={Text(tr(fa,"Alarms will be kept.","آلارم‌ها حذف نمی‌شوند."))},
        confirmButton={TextButton(onClick={onDelete(g.id);remove=null}){Text(tr(fa,"Remove","حذف"),color=c.error)}},
        dismissButton={TextButton(onClick={remove=null}){Text(tr(fa,"Cancel","لغو"))}})}
    ManagementSheet(tr(fa,"Alarm groups","گروه‌های آلارم"),fa,onDismiss) {
        Text(tr(fa,"Turn alarms on or off together. Add alarms to a group from More options, or select several alarms.",
            "آلارم‌ها را یکجا روشن یا خاموش کنید. از تنظیمات بیشتر هر آلارم یا با انتخاب چند آلارم، آن‌ها را به گروه اضافه کنید."),
            fontSize=12.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(bottom=12.dp))
        groups.forEach{g->
            val members=alarms.filter{it.alarmGroupId==g.id}
            Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable{edit=g}.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Rounded.FolderOpen,null,Modifier.size(22.dp),tint=c.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)){
                        Text(g.name,fontSize=15.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(tr(fa,"${members.size} alarms","${members.size} آلارم"),fontSize=12.sp,color=c.onSurfaceVariant)
                    }
                }
                Switch(members.any{it.enabled},{onToggle(g.id,it)},enabled=members.isNotEmpty())
            }
            HorizontalDivider(color=c.outlineVariant)
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick={edit=AlarmGroup(name="")},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
            Icon(Icons.Rounded.Add,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(tr(fa,"New group","گروه جدید"))
        }
    }
}

@Composable
internal fun VacationSheet(fa:Boolean,groups:List<AlarmGroup>,paused:List<AlarmItem>,onDismiss:()->Unit,onPause:(Long?,Long)->Unit,onEnd:()->Unit) {
    val context=LocalContext.current
    val today=LocalDate.now().toEpochDay()
    var until by remember{mutableLongStateOf(today+3)}
    var group by remember{mutableLongStateOf(0)}
    var choose by remember{mutableStateOf(false)}
    val c=MaterialTheme.colorScheme
    if(choose)ChoiceDialog(tr(fa,"Which alarms?","کدام آلارم‌ها؟"),
        listOf("0" to tr(fa,"All alarms","همه آلارم‌ها"))+groups.map{it.id.toString() to it.name},group.toString(),{choose=false},{group=it.toLong();choose=false})
    ManagementSheet(tr(fa,"Temporary pause","توقف موقت"),fa,onDismiss) {
        Column(Modifier.fillMaxWidth().padding(vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.EventBusy,null,Modifier.size(40.dp),tint=c.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text(tr(fa,"Take a break","چند روز زنگ نزند؟"),fontSize=21.sp,fontWeight=FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Text(tr(fa,"Repeating alarms resume automatically. One-time alarms that pass during the break are skipped.",
                "آلارم‌های تکراری خودکار برمی‌گردند. آلارم‌های یک‌باره‌ای که موعدشان در این مدت بگذرد، رد می‌شوند."),
                fontSize=12.sp,color=c.onSurfaceVariant)
        }
        OptionRow(tr(fa,"Which alarms?","کدام آلارم‌ها؟"),if(group==0L)tr(fa,"All alarms","همه آلارم‌ها")else groups.firstOrNull{it.id==group}?.name?:"—"){choose=true}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf(1L,3L,7L).forEach{days->FilterChip(until==today+days,{until=today+days},{Text(tr(fa,"$days days","$days روز"))},modifier=Modifier.weight(1f))}
        }
        OptionRow(tr(fa,"Resume on","شروع دوباره از"),LocalDate.ofEpochDay(until).toString()){
            datePick(context,until){if(it>today)until=it}
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick={onPause(group.takeIf{it>0},until)},enabled=until>today,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){
            Text(tr(fa,"Pause until this date","توقف تا این تاریخ"))
        }
        if(paused.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(tr(fa,"${paused.size} alarms currently paused","${paused.size} آلارم در توقف موقت"),fontSize=12.sp,color=c.onSurfaceVariant)
            OutlinedButton(onClick=onEnd,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(tr(fa,"End all pauses","پایان توقف همه"))}
        }
    }
}

@Composable
internal fun ExceptionDatesDialog(fa:Boolean,original:Set<Long>,onDismiss:()->Unit,onSave:(Set<Long>)->Unit) {
    val context=LocalContext.current
    var days by remember{mutableStateOf(original)}
    val c=MaterialTheme.colorScheme
    AlertDialog(onDismissRequest=onDismiss,title={Text(tr(fa,"Exception dates","روزهای استثنا"))},
        text={Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState())) {
            Text(tr(fa,"The alarm will not ring on these dates.","آلارم در این تاریخ‌ها زنگ نمی‌زند."),fontSize=13.sp,color=c.onSurfaceVariant)
            days.sorted().forEach{d->
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(LocalDate.ofEpochDay(d).toString(),Modifier.weight(1f))
                    IconButton(onClick={days=days-d}){Icon(Icons.Rounded.Close,tr(fa,"Remove date","حذف تاریخ"),Modifier.size(18.dp))}
                }
            }
            TextButton(enabled=days.size<366,onClick={datePick(context,LocalDate.now().toEpochDay()){days=days+it}}) {
                Icon(Icons.Rounded.Add,null,Modifier.size(17.dp));Spacer(Modifier.width(8.dp));Text(tr(fa,"Add date","افزودن تاریخ"))
            }
        }},
        confirmButton={TextButton(onClick={onSave(days)}){Text(tr(fa,"Save","ذخیره"))}},
        dismissButton={TextButton(onClick=onDismiss){Text(tr(fa,"Cancel","لغو"))}})
}

@Composable
internal fun RandomSoundsDialog(fa:Boolean,original:Set<String>,onDismiss:()->Unit,onSave:(Set<String>)->Unit) {
    var selected by remember{mutableStateOf(original.filter{key->AlarmSounds.builtIn.any{it.key==key}}.toSet().ifEmpty{setOf(AlarmSounds.DEFAULT)})}
    AlertDialog(onDismissRequest=onDismiss,title={Text(tr(fa,"Random sounds","صداهای تصادفی"))},
        text={Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState())) {
            Text(tr(fa,"One selected sound plays at random each time.","هر نوبت یکی از صداهای انتخابی پخش می‌شود."),fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
            AlarmSounds.builtIn.forEach{sound->
                val active=sound.key in selected
                fun change(){selected=if(active)selected-sound.key else selected+sound.key}
                Row(Modifier.fillMaxWidth().clickable{change()},verticalAlignment=Alignment.CenterVertically) {
                    Text(if(fa)sound.fa else sound.en,Modifier.weight(1f),fontSize=14.sp)
                    Checkbox(active,{change()})
                }
            }
        }},
        confirmButton={TextButton(enabled=selected.isNotEmpty(),onClick={onSave(selected)}){Text(tr(fa,"Save","ذخیره"))}},
        dismissButton={TextButton(onClick=onDismiss){Text(tr(fa,"Cancel","لغو"))}})
}
