package com.saeedgolchin.pasin.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saeedgolchin.pasin.model.TaskItem
import java.time.LocalDateTime

// Uniform 24-unit outline icons, independent of the platform's filled icon styles.
internal object TodoGlyph {
    private fun icon(name:String,path:String,filled:Boolean=false)=ImageVector.Builder(
        name=name,defaultWidth=24.dp,defaultHeight=24.dp,viewportWidth=24f,viewportHeight=24f
    ).addPath(pathData=PathParser().parsePathString(path).toNodes(),
        fill=if(filled)SolidColor(Color.Black)else null,
        stroke=SolidColor(Color.Black),strokeLineWidth=1.65f,
        strokeLineCap=StrokeCap.Round,strokeLineJoin=StrokeJoin.Round).build()

    val Check=icon("Check","M5 12 L9.5 16.5 L19 7")
    val Star=icon("Star","M12 3.5 L14.7 9 L20.8 9.9 L16.4 14.2 L17.5 20.3 L12 17.4 L6.5 20.3 L7.6 14.2 L3.2 9.9 L9.3 9 Z")
    val StarFilled=icon("Star selected","M12 3.5 L14.7 9 L20.8 9.9 L16.4 14.2 L17.5 20.3 L12 17.4 L6.5 20.3 L7.6 14.2 L3.2 9.9 L9.3 9 Z",true)
    val Calendar=icon("Calendar","M5 5 H19 Q21 5 21 7 V19 Q21 21 19 21 H5 Q3 21 3 19 V7 Q3 5 5 5 Z M7 3 V7 M17 3 V7 M3 10 H21")
    val Bell=icon("Bell","M18 8 A6 6 0 0 0 6 8 C6 15 3 15 3 17 H21 C21 15 18 15 18 8 M10 21 H14")
    val Repeat=icon("Repeat","M4 10 V8 Q4 5 7 5 H20 M17 2 L20 5 L17 8 M20 14 V16 Q20 19 17 19 H4 M7 16 L4 19 L7 22")
    val Sun=icon("Sun","M12 3 V5 M12 19 V21 M3 12 H5 M19 12 H21 M5.6 5.6 L7 7 M17 17 L18.4 18.4 M18.4 5.6 L17 7 M7 17 L5.6 18.4 M12 7 A5 5 0 1 1 12 17 A5 5 0 1 1 12 7")
    val Steps=icon("Steps","M3 6 L5 8 L8 4 M11 6 H21 M3 12 L5 14 L8 10 M11 12 H21 M3 18 L5 20 L8 16 M11 18 H21")
    val Note=icon("Note","M5 3 H15 L20 8 V19 Q20 21 18 21 H6 Q4 21 4 19 V5 Q4 3 5 3 M14 3 V9 H20 M8 13 H16 M8 17 H14")
    val List=icon("List","M8 6 H21 M8 12 H21 M8 18 H21 M3 6 H3.1 M3 12 H3.1 M3 18 H3.1")
    val Folder=icon("Folder","M3 7 V5 Q3 3 5 3 H10 L12 6 H19 Q21 6 21 8 V19 Q21 21 19 21 H5 Q3 21 3 19 Z")
    val Archive=icon("Archive","M4 9 V19 Q4 21 6 21 H18 Q20 21 20 19 V9 M3 3 H21 V9 H3 Z M10 13 H14")
    val Lock=icon("Lock","M7 10 V7 A5 5 0 0 1 17 7 V10 M6 10 H18 Q20 10 20 12 V19 Q20 21 18 21 H6 Q4 21 4 19 V12 Q4 10 6 10 M12 14 V17")
    val Pause=icon("Pause","M9 5 V19 M15 5 V19")
    val Sort=icon("Sort","M4 6 H20 M4 12 H15 M4 18 H9")
    val Search=icon("Search","M10.5 3.5 A7 7 0 1 1 10.5 17.5 A7 7 0 1 1 10.5 3.5 M16 16 L21 21")
    val ChevronDown=icon("Chevron down","M6 9 L12 15 L18 9")
    val Chevron=icon("Chevron","M9 6 L15 12 L9 18")
    val Plus=icon("Plus","M12 5 V19 M5 12 H19")
    val Close=icon("Close","M6 6 L18 18 M18 6 L6 18")
    val More=icon("More","M5 12 H5.1 M12 12 H12.1 M19 12 H19.1")
    val Sliders=icon("Sliders","M4 7 H9 M13 7 H20 M4 17 H14 M18 17 H20 M9 4 V10 M18 14 V20")
    val Progress=icon("Progress","M4 19 H20 M6 15 V19 M12 10 V19 M18 5 V19")

    fun forView(view:String)=when(view) {
        "today"->Sun; "important"->Star; "planned"->Calendar; "completed"->Check; "archived"->Archive
        else->if(view.startsWith("list:"))Folder else List
    }
}

@Composable
internal fun TaskRoundCheck(checked:Boolean,enabled:Boolean,onToggle:()->Unit,modifier:Modifier=Modifier) {
    val c=MaterialTheme.colorScheme
    Box(modifier.size(44.dp).toggleable(value=checked,enabled=enabled,role=Role.Checkbox,onValueChange={onToggle()}),
        contentAlignment=Alignment.Center) {
        Box(Modifier.size(23.dp).clip(CircleShape)
            .background(if(checked)c.primary else Color.Transparent)
            .border(1.5.dp,if(checked)c.primary else c.onSurfaceVariant.copy(alpha=if(enabled).60f else .30f),CircleShape),
            contentAlignment=Alignment.Center) {
            if(checked)Icon(TodoGlyph.Check,null,Modifier.size(15.dp),tint=c.onPrimary)
            else if(!enabled)Icon(TodoGlyph.Lock,null,Modifier.size(12.dp),tint=c.onSurfaceVariant)
        }
    }
}

private data class Meta(val icon:ImageVector,val text:String,val warn:Boolean=false)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodoCard(task:TaskItem,today:Long,now:LocalDateTime,fa:Boolean,is24:Boolean,listName:String?,
    onEdit:()->Unit,onToggle:()->Unit,onImportant:()->Unit,
    connectAbove:Boolean=false,connectBelow:Boolean=false,showDivider:Boolean=false) {
    val c=MaterialTheme.colorScheme
    val done=task.isDone(today)
    val steps=task.steps()
    val overdue=!done && task.dueEpochDay!=null && task.dueEpochDay<today
    val items=buildList {
        if(task.isHabit) add(Meta(TodoGlyph.Progress,tr(fa,"${task.completedCount()}/${task.totalDays} days","${task.completedCount()}/${task.totalDays} روز")))
        else task.dueEpochDay?.let{add(Meta(TodoGlyph.Calendar,localDateText(it,fa),overdue))}
        if(task.hasTime()) {
            val day=if(task.isHabit || task.reminderDate()==task.dueEpochDay)"" else task.reminderDate()?.let{localDateText(it,fa)+" "}?:""
            add(Meta(TodoGlyph.Bell,day+timeText(task.scheduledHour!!,task.scheduledMinute!!,is24)))
        }
        if(steps.isNotEmpty())add(Meta(TodoGlyph.Steps,"${steps.count{it.done}}/${steps.size}"))
        if(task.paused)add(Meta(TodoGlyph.Pause,tr(fa,"Paused","متوقف")))
        if(task.repeatRule!="none")add(Meta(TodoGlyph.Repeat,tr(fa,"Repeat","تکرار")))
        if(task.myDayEpochDay==today)add(Meta(TodoGlyph.Sun,tr(fa,"My Day","روز من")))
        if(!listName.isNullOrBlank())add(Meta(TodoGlyph.Folder,listName))
        if(task.notes.isNotBlank())add(Meta(TodoGlyph.Note,tr(fa,"Note","یادداشت")))
    }
    val rail=c.onSurface.copy(alpha=.15f)
    val quiet=c.onSurfaceVariant.copy(alpha=if(done).65f else 1f)
    Column(Modifier.fillMaxWidth().drawBehind {
        // Connect the centers of the completion controls, respecting RTL.
        val x=if(layoutDirection==LayoutDirection.Ltr)22.dp.toPx() else size.width-22.dp.toPx()
        val center=31.dp.toPx()
        val gap=12.dp.toPx()
        if(connectAbove)drawLine(rail,Offset(x,0f),Offset(x,center-gap),strokeWidth=1.dp.toPx())
        if(connectBelow)drawLine(rail,Offset(x,center+gap),Offset(x,size.height),strokeWidth=1.dp.toPx())
    }) {
        Row(Modifier.fillMaxWidth().padding(top=9.dp,bottom=18.dp),verticalAlignment=Alignment.Top) {
            TaskRoundCheck(done,task.canToggleCompletion(now),onToggle)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).clickable(onClick=onEdit).padding(top=9.dp,bottom=4.dp),
                verticalArrangement=Arrangement.spacedBy(9.dp)) {
                Text(task.title,fontSize=19.sp,lineHeight=25.sp,fontWeight=FontWeight.Medium,
                    color=if(done)c.onSurfaceVariant else c.onSurface,
                    textDecoration=if(done)TextDecoration.LineThrough else TextDecoration.None,
                    maxLines=3,overflow=TextOverflow.Ellipsis)
                if(items.isNotEmpty()) FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),
                    verticalArrangement=Arrangement.spacedBy(6.dp),maxItemsInEachRow=3) {
                    items.take(5).forEach { m ->
                        val tint=if(m.warn)c.error else quiet
                        Row(Modifier.clip(CircleShape)
                            .background(c.surfaceVariant.copy(alpha=if(done).55f else 1f))
                            .padding(horizontal=9.dp,vertical=5.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            Icon(m.icon,null,Modifier.size(13.dp),tint=tint)
                            Text(m.text,fontSize=12.sp,lineHeight=16.sp,color=tint,maxLines=1,overflow=TextOverflow.Ellipsis,
                                modifier=Modifier.widthIn(max=140.dp))
                        }
                    }
                    if(items.size>5)Text("+${items.size-5}",fontSize=11.sp,color=quiet,modifier=Modifier.padding(top=6.dp))
                }
            }
            IconButton(onClick=onImportant,modifier=Modifier.size(44.dp)) {
                Icon(if(task.important)TodoGlyph.StarFilled else TodoGlyph.Star,tr(fa,"Important","مهم"),
                    Modifier.size(21.dp),tint=if(task.important&&!done)c.onSurface else quiet)
            }
        }
        if(showDivider)HorizontalDivider(Modifier.padding(start=54.dp),thickness=.65.dp,color=c.onSurface.copy(alpha=.10f))
    }
}

@Composable
internal fun TodoTimelineSection(title:String,connectAbove:Boolean,connectBelow:Boolean) {
    val c=MaterialTheme.colorScheme
    val rail=c.onSurface.copy(alpha=.15f)
    Row(Modifier.fillMaxWidth().height(49.dp).drawBehind {
        val x=if(layoutDirection==LayoutDirection.Ltr)22.dp.toPx() else size.width-22.dp.toPx()
        val center=size.height/2
        if(connectAbove)drawLine(rail,Offset(x,0f),Offset(x,center),strokeWidth=1.dp.toPx())
        if(connectBelow)drawLine(rail,Offset(x,center),Offset(x,size.height),strokeWidth=1.dp.toPx())
        drawCircle(c.onSurfaceVariant.copy(alpha=.50f),radius=4.dp.toPx(),center=Offset(x,center))
    }.padding(start=54.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(title,fontSize=12.sp,fontWeight=FontWeight.Medium,color=c.onSurfaceVariant)
        HorizontalDivider(Modifier.weight(1f),thickness=.65.dp,color=c.onSurface.copy(alpha=.13f))
    }
}

@Composable
internal fun TaskOptionRow(icon:ImageVector,label:String,value:String,onClick:()->Unit) {
    val c=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick=onClick)
        .heightIn(min=48.dp).padding(horizontal=8.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
        Icon(icon,null,Modifier.size(20.dp),tint=c.onSurfaceVariant)
        Spacer(Modifier.width(13.dp))
        Text(label,Modifier.weight(1f),fontSize=14.sp,fontWeight=FontWeight.Normal)
        Spacer(Modifier.width(8.dp))
        Text(value,fontSize=12.sp,color=c.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.widthIn(max=124.dp))
    }
}
