package com.saeedgolchin.pasin.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saeedgolchin.pasin.PasinApp
import com.saeedgolchin.pasin.data.AlarmBackup
import com.saeedgolchin.pasin.ui.locale.AppLanguage
import com.saeedgolchin.pasin.ui.locale.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackupSheet(fa:Boolean,viewModel:PasinViewModel,onDismiss:()->Unit) {
    val context=LocalContext.current
    val app=context.applicationContext as PasinApp
    val scope=rememberCoroutineScope()
    val c=MaterialTheme.colorScheme
    var pending by remember{mutableStateOf<AlarmBackup.Data?>(null)}
    var enable by remember{mutableStateOf(false)}
    var restoreSettings by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(AlarmBackup.MIME)){uri->
        if(uri!=null)scope.launch{
            busy=true
            val result=withContext(Dispatchers.IO){runCatching{AlarmBackup.export(app,uri)}}
            message=if(result.isSuccess)tr(fa,"Backup saved","نسخه پشتیبان ذخیره شد")else tr(fa,"Unable to save backup","ذخیره نسخه پشتیبان ممکن نشد")
            busy=false
        }
    }
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{
            busy=true
            val result=withContext(Dispatchers.IO){runCatching{AlarmBackup.read(app,uri)}}
            pending=result.getOrNull();enable=false;restoreSettings=false
            if(result.isFailure)message=tr(fa,"Invalid or unsupported Pasin backup","فایل پشتیبان پسین معتبر نیست")
            busy=false
        }
    }
    pending?.let{data->
        AlertDialog(onDismissRequest={pending=null},title={Text(tr(fa,"Restore alarms?","بازیابی آلارم‌ها؟"))},
            text={Column {
                Text(tr(fa,"${data.alarms.size} alarms, ${data.groups.size} groups","${data.alarms.size} آلارم، ${data.groups.size} گروه"))
                Text(tr(fa,"Existing alarms are kept. Identical copies are skipped. Custom audio files use Morning Melody.",
                    "آلارم‌های فعلی حفظ می‌شوند و موارد کاملاً تکراری وارد نمی‌شوند. صدای فایل‌های شخصی به ملودی صبح تغییر می‌کند."),
                    fontSize=12.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=10.dp))
                ToggleRow(tr(fa,"Enable imported active alarms","آلارم‌های فعال فایل روشن شوند"),enable){enable=it}
                ToggleRow(tr(fa,"Restore app preferences","بازیابی تنظیمات برنامه"),restoreSettings){restoreSettings=it}
                Text(tr(fa,"Past one-time alarms remain off.","آلارم‌های یک‌باره گذشته خاموش می‌مانند."),fontSize=11.sp,color=c.onSurfaceVariant)
            }},
            confirmButton={TextButton(onClick={
                val activate=enable;val settings=restoreSettings;pending=null
                scope.launch{
                    busy=true
                    val result=withContext(Dispatchers.IO){runCatching{AlarmBackup.restore(app,data,activate)}}
                    if(result.isSuccess&&settings){
                        val p=data.settings
                        if(p.has("language"))viewModel.setLanguage(AppLanguage.fromCode(p.optString("language")))
                        if(p.has("theme"))viewModel.setThemeMode(AppThemeMode.fromCode(p.optString("theme")))
                        if(p.has("is24"))viewModel.set24Hour(p.optBoolean("is24",true))
                        p.optString("defaultSound").takeIf{key->key in setOf(com.saeedgolchin.pasin.alarm.AlarmSounds.SYSTEM,com.saeedgolchin.pasin.alarm.AlarmSounds.DAILY)||
                            com.saeedgolchin.pasin.alarm.AlarmSounds.builtIn.any{it.key==key}}?.let(viewModel::setDefaultSound)
                        p.optString("volumeKeyAction").takeIf{it in setOf("none","stop","snooze")}?.let{app.preferences.setVolumeKeyAction(it)}
                    }
                    message=result.getOrNull()?.let{tr(fa,"Added ${it.added} · skipped ${it.skipped} · active ${it.scheduled}",
                        "${it.added} اضافه شد · ${it.skipped} تکراری · ${it.scheduled} فعال")}
                        ?:tr(fa,"Restore failed","بازیابی ناموفق بود")
                    busy=false
                }
            }){Text(tr(fa,"Restore","بازیابی"))}},
            dismissButton={TextButton(onClick={pending=null}){Text(tr(fa,"Cancel","لغو"))}})
    }
    ModalBottomSheet(onDismissRequest={if(!busy)onDismiss()},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp),containerColor=c.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=24.dp).padding(bottom=24.dp)) {
            Text(tr(fa,"Backup and restore","پشتیبان‌گیری و بازیابی"),fontSize=20.sp,fontWeight=FontWeight.Medium)
            Text(tr(fa,"Save alarms, groups and app preferences to a file. History, temporary reminders and audio files are not included.",
                "آلارم‌ها، گروه‌ها و تنظیمات برنامه در فایل ذخیره می‌شوند. تاریخچه، یادآورهای موقت و فایل‌های صوتی شامل نمی‌شوند."),
                fontSize=12.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=12.dp))
            Button(onClick={export.launch("Pasin-${LocalDate.now()}.json")},enabled=!busy,modifier=Modifier.fillMaxWidth().heightIn(min=50.dp)) {
                Icon(Icons.Rounded.FileDownload,null,Modifier.size(20.dp));Spacer(Modifier.width(10.dp));Text(tr(fa,"Save backup","ذخیره پشتیبان"))
            }
            OutlinedButton(onClick={import.launch(arrayOf("application/json","text/plain","application/octet-stream"))},enabled=!busy,
                modifier=Modifier.fillMaxWidth().heightIn(min=50.dp)) {
                Icon(Icons.Rounded.FileUpload,null,Modifier.size(20.dp));Spacer(Modifier.width(10.dp));Text(tr(fa,"Restore from file","بازیابی از فایل"))
            }
            if(busy)LinearProgressIndicator(modifier=Modifier.fillMaxWidth().padding(vertical=10.dp))
            if(message.isNotEmpty())Text(message,fontSize=13.sp,modifier=Modifier.padding(vertical=10.dp))
        }
    }
}
