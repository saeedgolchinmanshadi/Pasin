package com.saeedgolchin.pasin.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saeedgolchin.pasin.model.TaskItem
import com.saeedgolchin.pasin.model.TaskStep
import com.saeedgolchin.pasin.model.TodoList
import com.saeedgolchin.pasin.ui.locale.PasinStrings
import java.time.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskSheet(initial:TaskItem,fa:Boolean,is24:Boolean,s:PasinStrings,lists:List<TodoList>,
    onDismiss:()->Unit,onSave:(TaskItem)->Unit,onSkip:()->Unit,onDelete:()->Unit) {
    val context=LocalContext.current
    val colors=MaterialTheme.colorScheme
    val today=LocalDate.now().toEpochDay()
    var item by remember(initial){mutableStateOf(initial)}
    var habit by remember(initial){mutableStateOf(initial.isHabit)}
    var duration by remember(initial){mutableStateOf(if(initial.isHabit)initial.totalDays.toString() else "40")}
    var steps by remember(initial){mutableStateOf(initial.steps())}
    var stepDraft by remember{mutableStateOf("")}
    var openSteps by remember{mutableStateOf(initial.steps().isNotEmpty())}
    var openNotes by remember{mutableStateOf(initial.notes.isNotBlank())}
    var more by remember{mutableStateOf(false)}
    var menu by remember{mutableStateOf(false)}
    var choice by remember{mutableStateOf<String?>(null)}
    var reminderDialog by remember{mutableStateOf(false)}
    var reminderDate by remember{mutableLongStateOf(initial.reminderDate()?:today)}
    var reminderHour by remember{mutableIntStateOf(initial.scheduledHour?:LocalDateTime.now().plusMinutes(5).hour)}
    var reminderMinute by remember{mutableIntStateOf(initial.scheduledMinute?:LocalDateTime.now().plusMinutes(5).minute)}
    var reminderValid by remember{mutableStateOf(true)}
    var customRepeat by remember{mutableStateOf(false)}
    var repeatDays by remember{mutableStateOf(item.repeatInterval.toString())}
    val repeatOptions=listOf("none" to tr(fa,"Never","بدون تکرار"),"daily" to tr(fa,"Daily","روزانه"),
        "weekdays" to tr(fa,"Weekdays (Mon–Fri)","دوشنبه تا جمعه"),"weekly" to tr(fa,"Weekly","هفتگی"),
        "monthly" to tr(fa,"Monthly","ماهانه"),"yearly" to tr(fa,"Yearly","سالانه"),"custom" to tr(fa,"Custom interval","فاصله دلخواه"))
    fun setRepeat(rule:String,interval:Int=item.repeatInterval) {
        item=item.copy(repeatRule=rule,repeatInterval=interval,
            dueEpochDay=if(rule!="none")item.dueEpochDay?:item.reminderDate()?:today else item.dueEpochDay)
    }
    fun showReminder() {
        val n=LocalDateTime.now().plusMinutes(5)
        reminderDate=if(habit)today else item.reminderDate()?:n.toLocalDate().toEpochDay()
        reminderHour=item.scheduledHour?:n.hour
        reminderMinute=item.scheduledMinute?:n.minute
        reminderValid=true;reminderDialog=true
    }
    fun removeReminder(){item=item.copy(scheduledHour=null,scheduledMinute=null,reminderEpochDay=null,lockBeforeTime=false)}
    val canSave=item.title.isNotBlank()&&(!habit || (duration.toIntOrNull()?:0) in 2..3650)
    when(choice) {
        "list"->ChoiceDialog(tr(fa,"Move to list","انتقال به لیست"),listOf("0" to tr(fa,"Tasks","تسک‌ها"))+lists.map{it.id.toString() to it.name},
            item.listId.toString(),{choice=null},{item=item.copy(listId=it.toLong());choice=null})
        "due"->ChoiceDialog(tr(fa,"Due date","موعد انجام"),listOf("today" to tr(fa,"Today","امروز"),
            "tomorrow" to tr(fa,"Tomorrow","فردا"),"week" to tr(fa,"Next week","هفته بعد"),
            "pick" to tr(fa,"Choose date","انتخاب تاریخ"),"none" to tr(fa,"No due date","بدون موعد")),
            when(item.dueEpochDay){null->"none";today->"today";today+1->"tomorrow";today+7->"week";else->"pick"},
            {choice=null},{v->
                choice=null
                if(v=="pick")datePick(context,item.dueEpochDay?:today,false){item=item.copy(dueEpochDay=it)}
                else item=item.copy(dueEpochDay=when(v){"today"->today;"tomorrow"->today+1;"week"->today+7;else->null},
                    repeatRule=if(v=="none")"none" else item.repeatRule)
            })
        "repeat"->ChoiceDialog(tr(fa,"Repeat","تکرار"),repeatOptions,item.repeatRule,{choice=null},{
            choice=null
            if(it=="custom")customRepeat=true else setRepeat(it,1)
        })
    }
    if(customRepeat)AlertDialog(onDismissRequest={customRepeat=false},title={Text(tr(fa,"Repeat every N days","تکرار هر چند روز"))},
        text={PlainField(repeatDays,{repeatDays=it.filter(Char::isDigit).take(4)},tr(fa,"Days","روز"),true)},
        confirmButton={TextButton(enabled=(repeatDays.toIntOrNull()?:0) in 1..3650,onClick={setRepeat("custom",repeatDays.toInt());customRepeat=false}){Text(tr(fa,"Save","ذخیره"))}},
        dismissButton={TextButton(onClick={customRepeat=false}){Text(tr(fa,"Cancel","لغو"))}})
    if(reminderDialog) {
        val future=habit || LocalDate.ofEpochDay(reminderDate).atTime(reminderHour,reminderMinute).isAfter(LocalDateTime.now())
        AlertDialog(onDismissRequest={reminderDialog=false},title={Text(tr(fa,"Reminder","یادآور"))},
            text={
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if(!habit)OptionRow(tr(fa,"Date","تاریخ"),localDateText(reminderDate,fa)){
                        datePick(context,maxOf(reminderDate,today)){reminderDate=it}
                    }
                    DigitalTimeEditor(reminderHour,reminderMinute,is24,fa,{h,m->reminderHour=h;reminderMinute=m},{reminderValid=it})
                    if(!future)Text(tr(fa,"Choose a future time","زمانی در آینده انتخاب کنید"),fontSize=12.sp,color=colors.error)
                }
            },
            confirmButton={TextButton(enabled=reminderValid&&future,onClick={
                item=item.copy(scheduledHour=reminderHour,scheduledMinute=reminderMinute,
                    reminderEpochDay=if(habit)null else reminderDate);reminderDialog=false
            }){Text(tr(fa,"Save","ذخیره"))}},
            dismissButton={TextButton(onClick={reminderDialog=false}){Text(tr(fa,"Cancel","لغو"))}})
    }
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=colors.surface,shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=24.dp).padding(bottom=28.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onDismiss){Icon(TodoGlyph.Close,tr(fa,"Close","بستن"),modifier=Modifier.size(20.dp))}
                Text(if(initial.id==0L)tr(fa,"New task","تسک جدید")else tr(fa,"Edit task","ویرایش تسک"),
                    modifier=Modifier.weight(1f),fontSize=17.sp,fontWeight=FontWeight.Medium)
                if(initial.id>0)Box {
                    IconButton(onClick={menu=true}){Icon(TodoGlyph.More,tr(fa,"More","بیشتر"))}
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                        if(habit&&initial.isActiveOn(today)&&!initial.isDone(today))
                            DropdownMenuItem(text={Text(tr(fa,"Skip today","رد کردن امروز"))},onClick={menu=false;onSkip()})
                        DropdownMenuItem(text={Text(s.deleteDesc,color=colors.error)},onClick={menu=false;onDelete()})
                    }
                }
                IconButton(onClick={
                    val savedSteps=if(stepDraft.isNotBlank())steps+TaskStep(stepDraft.trim()) else steps
                    val saved=item.copy(totalDays=if(habit)duration.toIntOrNull()?.coerceIn(2,3650)?:40 else 1,
                        stepsData=TaskStep.encode(savedSteps),repeatRule=if(habit)"none" else item.repeatRule,
                        dueEpochDay=if(habit)null else item.dueEpochDay,
                        reminderEpochDay=if(habit)null else item.reminderEpochDay,
                        lockBeforeTime=item.lockBeforeTime&&item.hasTime())
                    onSave(saved)
                },enabled=canSave){Icon(TodoGlyph.Check,tr(fa,"Save","ذخیره"))}
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)){PlainField(item.title,{item=item.copy(title=it)},tr(fa,"What do you need to do?","چه کاری باید انجام بدهی؟"))}
                IconButton(onClick={item=item.copy(important=!item.important)}) {
                    Icon(if(item.important)TodoGlyph.StarFilled else TodoGlyph.Star,tr(fa,"Important","مهم"),modifier=Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            if(initial.id==0L)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf(false to tr(fa,"Task","تسک"),true to tr(fa,"Daily habit","عادت روزانه")).forEach{(h,label)->
                    FilterChip(selected=habit==h,onClick={
                        habit=h
                        if(h)item=item.copy(repeatRule="none",dueEpochDay=null,reminderEpochDay=null,completedEpochDay=null)
                        else item=item.copy(reminderEpochDay=if(item.hasTime())today else null)
                    },label={Text(label,fontSize=12.sp)},shape=CircleShape,colors=FilterChipDefaults.filterChipColors(selectedContainerColor=colors.primary,selectedLabelColor=colors.onPrimary))
                }
            }
            TaskOptionRow(TodoGlyph.Sun,tr(fa,"My Day","روز من"),
                if(item.myDayEpochDay==today)tr(fa,"Added","اضافه شد")else tr(fa,"Add","افزودن")) {
                item=item.copy(myDayEpochDay=if(item.myDayEpochDay==today)null else today)
            }
            TaskOptionRow(TodoGlyph.Folder,tr(fa,"List","لیست"),lists.firstOrNull{it.id==item.listId}?.name?:tr(fa,"Tasks","تسک‌ها")){choice="list"}
            if(habit) {
                PlainField(duration,{duration=it.filter(Char::isDigit).take(4)},tr(fa,"Number of days","تعداد روزها"),true)
                TaskOptionRow(TodoGlyph.Calendar,tr(fa,"Start date","تاریخ شروع"),localDateText(item.startDateEpochDay,fa)){
                    datePick(context,item.startDateEpochDay,false){item=item.copy(startDateEpochDay=it)}
                }
            } else {
                TaskOptionRow(TodoGlyph.Calendar,tr(fa,"Due date","موعد انجام"),item.dueEpochDay?.let{localDateText(it,fa)}?:tr(fa,"None","ندارد")){choice="due"}
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    TaskOptionRow(TodoGlyph.Bell,tr(fa,"Reminder","یادآور"),if(item.hasTime()){
                        (if(habit)"" else localDateText(item.reminderDate()?:today,fa)+" · ")+timeText(item.scheduledHour!!,item.scheduledMinute!!,is24)
                    }else tr(fa,"None","ندارد")){showReminder()}
                }
                if(item.hasTime())IconButton(onClick={removeReminder()},modifier=Modifier.size(36.dp)){Icon(TodoGlyph.Close,tr(fa,"Remove reminder","حذف یادآور"),modifier=Modifier.size(17.dp))}
            }
            if(!habit)TaskOptionRow(TodoGlyph.Repeat,tr(fa,"Repeat","تکرار"),
                if(item.repeatRule=="custom")tr(fa,"Every ${item.repeatInterval} days","هر ${item.repeatInterval} روز")
                else repeatOptions.firstOrNull{it.first==item.repeatRule}?.second?:tr(fa,"Never","بدون تکرار")){choice="repeat"}
            TaskOptionRow(TodoGlyph.Steps,tr(fa,"Steps","مراحل"),if(steps.isEmpty())"＋" else "${steps.count{it.done}}/${steps.size}"){openSteps=!openSteps}
            if(openSteps){
                steps.forEachIndexed{index,step->
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        TaskRoundCheck(step.done,true,{steps=steps.mapIndexed{i,x->if(i==index)x.copy(done=!x.done)else x}})
                        Text(step.title,Modifier.weight(1f),fontSize=14.sp,textDecoration=if(step.done)TextDecoration.LineThrough else TextDecoration.None)
                        IconButton(onClick={steps=steps.filterIndexed{i,_->i!=index}},modifier=Modifier.size(36.dp)){Icon(TodoGlyph.Close,tr(fa,"Remove step","حذف مرحله"),modifier=Modifier.size(16.dp))}
                    }
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)){PlainField(stepDraft,{stepDraft=it},tr(fa,"Add a step","افزودن مرحله"))}
                    IconButton(enabled=stepDraft.isNotBlank(),onClick={steps=steps+TaskStep(stepDraft.trim());stepDraft=""}){
                        Icon(TodoGlyph.Plus,tr(fa,"Add step","افزودن مرحله"))
                    }
                }
            }
            TaskOptionRow(TodoGlyph.Note,tr(fa,"Notes","یادداشت"),if(item.notes.isBlank())"＋" else "›"){openNotes=!openNotes}
            if(openNotes)TextField(item.notes,{item=item.copy(notes=it)},modifier=Modifier.fillMaxWidth(),minLines=3,
                placeholder={Text(tr(fa,"Add a note…","یادداشت بنویس…"),fontSize=13.sp)},
                colors=TextFieldDefaults.colors(focusedContainerColor=Color.Transparent,unfocusedContainerColor=Color.Transparent))
            TaskOptionRow(TodoGlyph.Sliders,tr(fa,"More options","تنظیمات بیشتر"),if(more)"−" else "›"){more=!more}
            if(more) {
                if(item.hasTime())ToggleRow(s.lockBeforeTimeSwitch,item.lockBeforeTime){item=item.copy(lockBeforeTime=it)}
                ToggleRow(tr(fa,"Pause reminders","توقف یادآورها"),item.paused){item=item.copy(paused=it)}
                if(initial.id>0)ToggleRow(tr(fa,"Archive","آرشیو"),item.archived){item=item.copy(archived=it)}
                if(habit&&initial.isHabit) {
                    Text(tr(fa,"Progress","پیشرفت")+" · ${initial.completedCount()}/${initial.totalDays}",fontSize=12.sp,color=colors.onSurfaceVariant,modifier=Modifier.padding(top=10.dp,bottom=6.dp))
                    LinearProgressIndicator(progress={(initial.completedCount().toFloat()/initial.totalDays).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth().height(3.dp).clip(CircleShape))
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
