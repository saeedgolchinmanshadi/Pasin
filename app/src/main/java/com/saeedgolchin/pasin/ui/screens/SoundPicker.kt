package com.saeedgolchin.pasin.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.saeedgolchin.pasin.alarm.AlarmRingService
import com.saeedgolchin.pasin.alarm.AlarmSounds

private data class SoundCategory(val id:String,val en:String,val fa:String,val keys:List<String>)
private val categories=listOf(
    SoundCategory("morning","Morning","صبحگاهی",listOf("pasin:morning","pasin:dawn","pasin:birds","pasin:piano")),
    SoundCategory("nature","Nature","طبیعت",listOf("pasin:birds","pasin:waterfall","pasin:rain","pasin:forest","pasin:ocean",AlarmSounds.DAILY)),
    SoundCategory("gentle","Gentle","ملایم",listOf("pasin:piano","pasin:zen","pasin:daydream","pasin:fireflies","pasin:dawn")),
    SoundCategory("strong","Strong","قوی",listOf("pasin:classic","pasin:digital","pasin:bell","pasin:strong","pasin:deep_sleep")),
    SoundCategory("mine","My sounds","صداهای من",emptyList()),
    SoundCategory("all","All ringtones","همه صداها",emptyList())
)

@Composable
internal fun SoundDialog(fa:Boolean,selected:String?,volume:Int,onDismiss:()->Unit,
    onChoose:(String)->Unit,onSystemPicker:()->Unit,onMusicPicker:()->Unit,allowSilentAndRandom:Boolean=true) {
    val context=LocalContext.current
    val owner=LocalLifecycleOwner.current
    val c=MaterialTheme.colorScheme
    val current=selected?:AlarmSounds.DEFAULT
    var category by remember{mutableStateOf<SoundCategory?>(null)}
    var playing by remember{mutableStateOf<String?>(null)}
    var player by remember{mutableStateOf<MediaPlayer?>(null)}
    val ringing by AlarmRingService.current.collectAsState()
    fun stop(){
        val p=player;player=null;playing=null
        p?.let{runCatching{it.release()}}
    }
    fun preview(key:String){
        if(playing==key){stop();return}
        stop()
        if(ringing!=null)return
        for(uri in AlarmSounds.candidates(context,key)){
            val mp=AlarmSounds.open(context,uri,volume.coerceIn(10,100)/100f,false)?:continue
            try {
                player=mp;playing=key
                mp.setOnCompletionListener{if(player==it)stop()}
                mp.setOnErrorListener{p,_,_->if(player==p)stop();true}
                mp.start();return
            } catch(_:Exception){stop()}
        }
        Toast.makeText(context,tr(fa,"Preview unavailable","پخش نمونه ممکن نیست"),Toast.LENGTH_SHORT).show()
    }
    fun back(){stop();if(category!=null)category=null else onDismiss()}
    LaunchedEffect(ringing){if(ringing!=null)stop()}
    DisposableEffect(owner){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP)stop()}
        owner.lifecycle.addObserver(observer)
        onDispose{owner.lifecycle.removeObserver(observer);stop()}
    }
    Dialog(onDismissRequest={back()},properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
        Surface(Modifier.fillMaxSize(),color=c.background){
            Column(Modifier.fillMaxSize().safeDrawingPadding()){
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick={back()}){Icon(Icons.AutoMirrored.Rounded.ArrowBack,tr(fa,"Back","بازگشت"))}
                    Spacer(Modifier.weight(1f))
                }
                val section=category
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp).padding(bottom=24.dp)){
                    Text(if(section==null)tr(fa,"Alarm sound","صدای آلارم")else if(fa)section.fa else section.en,
                        fontSize=28.sp,fontWeight=FontWeight.Medium,modifier=Modifier.padding(bottom=18.dp))
                    if(section==null) {
                        Row(Modifier.fillMaxWidth().padding(bottom=16.dp),verticalAlignment=Alignment.CenterVertically){
                            Icon(Icons.Rounded.MusicNote,null,tint=c.onSurfaceVariant,modifier=Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(AlarmSounds.title(context,current,fa),Modifier.weight(1f),fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                            if(current!=AlarmSounds.SILENT)IconButton(onClick={preview(current)}) {
                                Icon(if(playing==current)Icons.Rounded.Pause else Icons.Rounded.PlayArrow,tr(fa,"Preview current sound","پخش صدای فعلی"))
                            }
                        }
                        categories.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                pair.forEach{item->
                                    val active=current in item.keys || item.id=="mine"&&(current==AlarmSounds.SYSTEM||current.startsWith("content:")||current.startsWith("file:")) ||
                                        item.id=="all" && current in setOf(AlarmSounds.SILENT,AlarmSounds.RANDOM)
                                    SoundCard(item,fa,active,Modifier.weight(1f)){stop();category=item}
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    } else {
                        val options=when(section.id){
                            "all"->AlarmSounds.builtIn.map{it.key}+listOf(AlarmSounds.DAILY,AlarmSounds.SYSTEM)+
                                if(allowSilentAndRandom)listOf(AlarmSounds.RANDOM,AlarmSounds.SILENT)else emptyList()
                            "mine"->listOf(AlarmSounds.SYSTEM)+listOf(current).filter{it.startsWith("content:")||it.startsWith("file:")||it.startsWith("android.resource:")}
                            else->section.keys
                        }.distinct()
                        options.forEach{key->
                            val active=current==key
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if(active)c.surfaceVariant else Color.Transparent)
                                .selectable(selected=active,role=Role.RadioButton,onClick={stop();onChoose(key)})
                                .padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f).padding(vertical=11.dp)){
                                    Text(AlarmSounds.title(context,key,fa),fontSize=15.sp,color=c.onSurface,maxLines=2,overflow=TextOverflow.Ellipsis)
                                    if(key==AlarmSounds.DEFAULT)Text(tr(fa,"Recommended","پیشنهادی"),fontSize=11.sp,color=c.onSurfaceVariant)
                                }
                                if(active)Icon(Icons.Rounded.CheckCircle,tr(fa,"Selected","انتخاب شده"),modifier=Modifier.size(20.dp))
                                if(key!=AlarmSounds.SILENT)IconButton(onClick={preview(key)}){
                                    Icon(if(playing==key)Icons.Rounded.Pause else Icons.Rounded.PlayArrow,tr(fa,"Preview","پخش نمونه"),modifier=Modifier.size(24.dp))
                                }else Spacer(Modifier.size(48.dp))
                            }
                            HorizontalDivider(color=c.outlineVariant,thickness=.5.dp)
                        }
                        if(section.id in setOf("mine","all")){
                            Spacer(Modifier.height(12.dp))
                            SoundSourceRow(tr(fa,"Choose phone ringtone","انتخاب زنگ گوشی"),Icons.Rounded.Notifications){stop();onSystemPicker()}
                            SoundSourceRow(tr(fa,"Choose audio file","انتخاب فایل صوتی"),Icons.Rounded.AudioFile){stop();onMusicPicker()}
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SoundSourceRow(label:String,icon:androidx.compose.ui.graphics.vector.ImageVector,onClick:()->Unit){
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick=onClick).padding(horizontal=12.dp,vertical=15.dp),verticalAlignment=Alignment.CenterVertically){
        Icon(icon,null,modifier=Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label,Modifier.weight(1f),fontSize=15.sp)
        Icon(Icons.Rounded.ChevronRight,null,modifier=Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SoundCard(category:SoundCategory,fa:Boolean,active:Boolean,modifier:Modifier,onClick:()->Unit){
    val c=MaterialTheme.colorScheme
    val shape=RoundedCornerShape(20.dp)
    Box(modifier.aspectRatio(.88f).clip(shape).border(if(active)2.dp else 0.dp,if(active)c.primary else Color.Transparent,shape)
        .padding(if(active)4.dp else 0.dp).clip(RoundedCornerShape(if(active)16.dp else 20.dp))
        .clickable(onClick=onClick)){
        Canvas(Modifier.fillMaxSize()){paintScene(category.id)}
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Transparent,Color(0xB7000000)))))
        if(category.id in setOf("mine","all"))Icon(
            if(category.id=="mine")Icons.Rounded.LibraryMusic else Icons.Rounded.Notifications,
            null,tint=Color.White,modifier=Modifier.align(Alignment.Center).size(48.dp))
        if(active)Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(24.dp).clip(CircleShape).background(Color.White),contentAlignment=Alignment.Center){
            Icon(Icons.Rounded.Check,null,tint=Color(0xFF171717),modifier=Modifier.size(16.dp))
        }
        Text(if(fa)category.fa else category.en,color=Color.White,fontWeight=FontWeight.Medium,fontSize=17.sp,
            modifier=Modifier.align(Alignment.BottomStart).padding(14.dp),maxLines=2,overflow=TextOverflow.Ellipsis)
    }
}

private fun DrawScope.paintScene(id:String){
    val w=size.width;val h=size.height
    fun color(rgb:Long)=Color(rgb)
    fun hill(fill:Color,vararg pts:Pair<Float,Float>){
        val path=Path().apply{
            moveTo(0f,h)
            for((x,y) in pts)lineTo(x*w,y*h)
            lineTo(w,h);close()
        }
        drawPath(path,fill)
    }
    fun disc(x:Float,y:Float,r:Float,fill:Color)=drawCircle(fill,r*w,Offset(x*w,y*h))
    when(id){
        "morning"->{
            drawRect(Brush.verticalGradient(listOf(color(0xFF9D8FCE),color(0xFFF9B69F),color(0xFFFFDEAC))))
            disc(.66f,.43f,.16f,color(0xFFFFEDC1))
            hill(color(0xFFAD8091),0f to .57f,.17f to .47f,.36f to .58f,.57f to .51f,.82f to .57f,1f to .49f)
            hill(color(0xFFCF9290),0f to .68f,.18f to .54f,.41f to .67f,.68f to .59f,1f to .68f)
            drawRect(Brush.verticalGradient(listOf(color(0xFFFFC992),color(0xFFC9776D)),startY=h*.65f,endY=h),topLeft=Offset(0f,h*.65f),size=Size(w,h*.35f))
            for(i in 0..6){val y=(.68f+i*.045f)*h;val span=w*(.12f+i*.025f);drawLine(Color.White.copy(alpha=.28f),Offset(.66f*w-span,y),Offset(.66f*w+span,y),strokeWidth=2f)}
            hill(color(0xFF76556D),0f to .87f,.21f to .81f,.42f to .93f,.80f to .90f,1f to .78f)
        }
        "nature"->{
            drawRect(Brush.verticalGradient(listOf(color(0xFF79C6DF),color(0xFFD8F1D9),color(0xFF6FB0AB))))
            disc(.28f,.22f,.13f,color(0xFFEDFAE8))
            hill(color(0xFF7DA7B2),0f to .58f,.22f to .31f,.39f to .48f,.64f to .19f,.86f to .40f,1f to .29f)
            hill(color(0xFF3F7180),0f to .68f,.23f to .50f,.46f to .63f,.63f to .40f,.81f to .43f,1f to .36f)
            val water=Path().apply{moveTo(w*.68f,h*.41f);cubicTo(w*.67f,h*.55f,w*.73f,h*.65f,w*.57f,h*.76f);lineTo(w*.43f,h*.80f);cubicTo(w*.62f,h*.63f,w*.54f,h*.50f,w*.59f,h*.42f);close()}
            drawPath(water,Brush.verticalGradient(listOf(color(0xFFF0FFFC),color(0xFF9ADCE1))))
            hill(color(0xFF2D5C57),0f to .70f,.18f to .65f,.28f to .90f,.44f to .91f,1f to .78f)
            for(i in 0..6){val x=(i*.15f+.02f);val y=if(i%2==0).76f else .83f;disc(x,y,.10f,color(0xFF4E8871));disc(x+.025f,y-.04f,.07f,color(0xFF7AAA80))}
        }
        "gentle"->{
            drawRect(Brush.verticalGradient(listOf(color(0xFF403A72),color(0xFF8775B0),color(0xFFE9BCCE))))
            disc(.68f,.28f,.17f,color(0xFFF6E6CE))
            disc(.74f,.235f,.16f,color(0xFF665A98))
            for(i in 0..17){val x=((i*73+19)%100)/100f;val y=((i*37+7)%48)/100f;disc(x,y,.005f+(i%3)*.002f,Color.White.copy(alpha=.65f))}
            hill(color(0xFF65598C),0f to .68f,.25f to .47f,.46f to .65f,.79f to .48f,1f to .62f)
            hill(color(0xFF4B456B),0f to .81f,.24f to .64f,.52f to .82f,.83f to .62f,1f to .73f)
        }
        "strong"->{
            drawRect(Brush.verticalGradient(listOf(color(0xFFE4A76A),color(0xFFAF4C42),color(0xFF492B3C))))
            for(i in 4 downTo 1)drawCircle(Color.White.copy(alpha=.07f+i*.02f),w*.14f*i,Offset(w*.5f,h*.44f))
            val bell=Path().apply{moveTo(w*.26f,h*.57f);lineTo(w*.32f,h*.50f);cubicTo(w*.31f,h*.23f,w*.69f,h*.23f,w*.68f,h*.50f);lineTo(w*.74f,h*.57f);close()}
            drawPath(bell,color(0xFFFBE4BD));disc(.5f,.61f,.06f,color(0xFFFBE4BD));disc(.5f,.30f,.045f,color(0xFFFBE4BD))
            for(i in 0..1){drawLine(Color.White.copy(alpha=.7f),Offset(w*(.18f+i*.64f),h*.36f),Offset(w*(.1f+i*.80f),h*.25f),strokeWidth=w*.015f)}
        }
        "mine"->{
            drawRect(Brush.linearGradient(listOf(color(0xFF777D88),color(0xFF323943))))
            for(i in 0..8)drawLine(Color.White.copy(alpha=.07f),Offset(w*i/8f,0f),Offset(0f,h*i/8f),strokeWidth=w*.025f)
        }
        else->{
            drawRect(Brush.linearGradient(listOf(color(0xFF4F86BE),color(0xFF285A95))))
            drawCircle(Color.White.copy(alpha=.10f),w*.72f,Offset(w*.82f,h*.25f))
            drawCircle(Color.White.copy(alpha=.08f),w*.5f,Offset(w*.12f,h*.81f))
        }
    }
}

@Composable
internal fun DefaultSoundPicker(fa:Boolean,selected:String,onDismiss:()->Unit,onSelect:(String)->Unit){
    val context=LocalContext.current
    val phone=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){ result->
        if(result.resultCode==Activity.RESULT_OK){
            @Suppress("DEPRECATION")
            val uri=result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if(uri!=null)onSelect(if(uri==RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))AlarmSounds.SYSTEM else uri.toString())
        }
    }
    val file=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            val granted=runCatching{context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}.isSuccess
            val player=if(granted)AlarmSounds.open(context,uri,.5f,false)else null
            if(player!=null){player.release();onSelect(uri.toString())}
            else Toast.makeText(context,tr(fa,"Cannot use this audio file","این فایل صوتی قابل استفاده نیست"),Toast.LENGTH_LONG).show()
        }
    }
    SoundDialog(fa,selected,80,onDismiss,onChoose=onSelect,
        onSystemPicker={runCatching{phone.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,false))}.onFailure{
                Toast.makeText(context,tr(fa,"Phone ringtone picker unavailable","انتخاب زنگ گوشی در دسترس نیست"),Toast.LENGTH_SHORT).show()
            }},
        onMusicPicker={file.launch(arrayOf("audio/*"))},allowSilentAndRandom=false)
}
