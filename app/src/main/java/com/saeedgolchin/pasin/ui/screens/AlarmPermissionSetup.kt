package com.saeedgolchin.pasin.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.saeedgolchin.pasin.alarm.AlarmDeviceProfile

internal fun alarmDeviceProfile()=AlarmDeviceProfile.detect(Build.MANUFACTURER,Build.BRAND)
internal fun isXiaomiDevice()=alarmDeviceProfile()==AlarmDeviceProfile.XIAOMI
internal fun backgroundRestricted(context:Context)=Build.VERSION.SDK_INT>=28 &&
    context.getSystemService(ActivityManager::class.java).isBackgroundRestricted

internal fun appInfoIntent(context:Context)=Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:${context.packageName}"))

/** User-initiated settings navigation, with a public Android fallback on every device. */
internal fun openAlarmSetting(context:Context,intent:Intent) {
    if(runCatching{context.startActivity(intent)}.isSuccess)return
    if(runCatching{context.startActivity(appInfoIntent(context))}.isSuccess)return
    if(runCatching{context.startActivity(Intent(Settings.ACTION_SETTINGS))}.isSuccess)return
    val fa=(context.applicationContext as PasinApp).preferences.getLanguage()==com.saeedgolchin.pasin.ui.locale.AppLanguage.FA
    Toast.makeText(context,tr(fa,"Open Pasin in phone settings","پسین را در تنظیمات گوشی باز کنید"),Toast.LENGTH_LONG).show()
}

internal fun openVendorAlarmSettings(context:Context,profile:AlarmDeviceProfile) {
    when(profile) {
        AlarmDeviceProfile.XIAOMI->openAlarmSetting(context,Intent("miui.intent.action.APP_PERM_EDITOR")
            .setPackage("com.miui.securitycenter").putExtra("extra_pkgname",context.packageName))
        // Documented Samsung Device Care deep link; older builds fall back to app info.
        AlarmDeviceProfile.SAMSUNG->openAlarmSetting(context,Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY")
            .setPackage("com.samsung.android.lool").putExtra("activity_type",2))
        else->openAlarmSetting(context,appInfoIntent(context))
    }
}

internal fun vendorAlarmInstructions(profile:AlarmDeviceProfile,fa:Boolean):String=when(profile) {
    AlarmDeviceProfile.XIAOMI->tr(fa,
        "Other permissions: allow Show on Lock screen and Open new windows while running in the background. In App info, turn on Background autostart and set Battery saver to No restrictions.",
        "در Other permissions، نمایش روی صفحه قفل و باز کردن پنجره در پس‌زمینه را مجاز کنید. در اطلاعات برنامه، Background autostart را روشن و Battery saver را روی No restrictions بگذارید.")
    AlarmDeviceProfile.SAMSUNG->tr(fa,
        "Settings → Battery → Background usage limits → Never auto sleeping apps: add Pasin. Remove it from Sleeping and Deep sleeping apps. In App info → Battery, select Unrestricted if available.",
        "تنظیمات ← Battery ← Background usage limits ← Never auto sleeping apps: پسین را اضافه کنید. آن را از Sleeping و Deep sleeping apps خارج کنید. در اطلاعات برنامه ← Battery، در صورت وجود Unrestricted را انتخاب کنید.")
    AlarmDeviceProfile.HUAWEI->tr(fa,
        "Settings → Battery → App launch: turn off automatic management for Pasin; allow Auto-launch, Secondary launch and Run in background. On devices that support Android apps, check lock-screen notifications too.",
        "تنظیمات ← Battery ← App launch: مدیریت خودکار پسین را خاموش و Auto-launch، Secondary launch و Run in background را فعال کنید. اعلان صفحه قفل را نیز بررسی کنید.")
    AlarmDeviceProfile.COLOROS->tr(fa,
        "In App info → Battery usage, allow background activity and Auto launch if present. In Battery settings, check app power management for Pasin. Allow lock-screen notifications.",
        "در اطلاعات برنامه ← Battery usage، اجرای پس‌زمینه و Auto launch را در صورت وجود مجاز کنید. در تنظیمات باتری، مدیریت مصرف پسین و اعلان صفحه قفل را بررسی کنید.")
    AlarmDeviceProfile.VIVO->tr(fa,
        "In iManager or Apps settings, check Autostart for Pasin. In Battery → Background power consumption management, allow Pasin to run in the background.",
        "در iManager یا تنظیمات برنامه‌ها، Autostart پسین را بررسی کنید. در Battery ← Background power consumption management اجرای پس‌زمینه پسین را مجاز کنید.")
    AlarmDeviceProfile.TRANSSION->tr(fa,
        "If available, open Phone Master or app power management: allow auto-start and background running for Pasin. In app notifications, allow lock-screen alerts.",
        "در صورت وجود Phone Master یا مدیریت مصرف برنامه‌ها، اجرای خودکار و پس‌زمینه پسین را مجاز کنید. اعلان صفحه قفل را نیز فعال کنید.")
    AlarmDeviceProfile.ASUS->tr(fa,
        "If available, check Mobile Manager / Auto-start Manager and allow Pasin. Check Battery and app notifications for background and lock-screen restrictions.",
        "در صورت وجود Mobile Manager یا Auto-start Manager، اجرای پسین را مجاز کنید. محدودیت باتری، پس‌زمینه و اعلان صفحه قفل را بررسی کنید.")
    AlarmDeviceProfile.MEIZU->tr(fa,
        "If available, check Security / Power management and allow Pasin to start automatically and run in the background. Allow lock-screen notifications.",
        "در صورت وجود Security یا Power management، اجرای خودکار و پس‌زمینه پسین را مجاز و اعلان صفحه قفل را فعال کنید.")
    AlarmDeviceProfile.LENOVO->tr(fa,
        "In App info → Battery, check background usage. If your device has Auto-start or a separate battery manager, allow Pasin there as well.",
        "در اطلاعات برنامه ← Battery، اجرای پس‌زمینه را بررسی کنید. اگر گوشی تنظیم اجرای خودکار یا مدیریت باتری جداگانه دارد، پسین را در آن مجاز کنید.")
    AlarmDeviceProfile.SONY->tr(fa,
        "Check Battery / STAMINA mode exclusions and App info → Battery. If Pasin is restricted, allow its background activity. Check lock-screen notifications.",
        "استثناهای Battery یا STAMINA و اطلاعات برنامه ← Battery را بررسی کنید. اگر پسین محدود است، اجرای پس‌زمینه و اعلان صفحه قفل را مجاز کنید.")
    else->tr(fa,
        "In App info, check Battery and Notifications. Allow background activity and lock-screen notifications. If your phone has a separate Auto-start setting, allow Pasin there.",
        "در اطلاعات برنامه، باتری و اعلان‌ها را بررسی کنید. اجرای پس‌زمینه و اعلان صفحه قفل را مجاز کنید. اگر گوشی تنظیم اجرای خودکار جداگانه دارد، پسین را در آن مجاز کنید.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlarmPermissionSetup(fa:Boolean,exact:Boolean,notification:Boolean,fullScreen:Boolean,
    channel:Boolean,battery:Boolean,restricted:Boolean,upcoming:Boolean,volume:Int,vendorReviewed:Boolean,
    onVendorReviewed:(Boolean)->Unit,onDismiss:()->Unit,onRequestExact:()->Unit,onRequestNotifications:()->Unit,
    onTest:()->Unit,onDetails:()->Unit) {
    val context=LocalContext.current
    val c=MaterialTheme.colorScheme
    val profile=alarmDeviceProfile()
    val ready=exact&&notification&&fullScreen&&channel&&!restricted&&volume>0
    var showAll by remember { mutableStateOf(false) }
    var showPhone by remember { mutableStateOf(profile.vendorReview&&!vendorReviewed) }
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),
        containerColor=c.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=24.dp).padding(bottom=24.dp)) {
            Text(tr(fa,"Show alarms on lock screen","نمایش آلارم روی صفحه قفل"),fontSize=20.sp,fontWeight=FontWeight.Medium)
            Text("${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}",
                fontSize=12.sp,color=c.onSurfaceVariant)
            Text(tr(fa,"Only change the settings that need attention. Your phone must allow the alarm to appear over the lock screen.",
                "فقط گزینه‌هایی را که نیاز به بررسی دارند تغییر دهید. گوشی باید اجازه نمایش آلارم روی صفحه قفل را بدهد."),
                fontSize=13.sp,lineHeight=20.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp))
            if(ready&&!showAll)Row(Modifier.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle,null,Modifier.size(20.dp),tint=c.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(tr(fa,"Android checks passed","بررسی‌های اندروید موفق بود"),fontSize=13.sp,color=c.onSurfaceVariant)
            }
            DisclosureRow(tr(fa,"All permission settings","همه مجوزها"),showAll,{showAll=!showAll},fa,Icons.Rounded.Security)
            RevealSection(showAll||!notification) { PermissionRow(fa,tr(fa,"Notifications","اعلان‌ها"),notification){onRequestNotifications()} }
            if(Build.VERSION.SDK_INT>=34) RevealSection(showAll||!fullScreen) {
                PermissionRow(fa,tr(fa,"Full-screen alarms","آلارم تمام‌صفحه"),fullScreen){
                    openAlarmSetting(context,Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:${context.packageName}")))
                }
            }
            RevealSection(showAll||!exact) { PermissionRow(fa,tr(fa,"Exact alarms","آلارم دقیق"),exact){onRequestExact()} }
            RevealSection(showAll||!channel) { PermissionRow(fa,tr(fa,"Ringing notification","اعلان هنگام زنگ"),channel){
                openAlarmSetting(context,Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID,PasinApp.ALARM_CHANNEL_ID))
            } }
            RevealSection(showAll||!upcoming) { PermissionRow(fa,tr(fa,"Upcoming notification","اعلان پیش از زنگ"),upcoming,optional=true){
                openAlarmSetting(context,Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID,PasinApp.ADVANCE_CHANNEL_ID))
            } }
            if(Build.VERSION.SDK_INT>=28) RevealSection(showAll||restricted) { PermissionRow(fa,tr(fa,"Background activity","اجرای پس‌زمینه"),!restricted){
                openAlarmSetting(context,appInfoIntent(context))
            } }
            RevealSection(showAll) { PermissionRow(fa,tr(fa,"Battery optimization","بهینه‌سازی باتری"),battery,optional=true){
                openAlarmSetting(context,Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } }
            RevealSection(showAll||volume==0) { PermissionRow(fa,tr(fa,"Alarm volume","صدای آلارم"),volume>0){
                openAlarmSetting(context,Intent(Settings.ACTION_SOUND_SETTINGS))
            } }
            DisclosureRow(tr(fa,"Phone-specific settings","تنظیمات مخصوص گوشی"),showPhone,{showPhone=!showPhone},fa,Icons.Rounded.Smartphone)
            RevealSection(showPhone) {
            PermissionRow(fa,if(profile==AlarmDeviceProfile.XIAOMI)tr(fa,"Xiaomi lock screen","صفحه قفل شیائومی")else profile.label,
                null){openVendorAlarmSettings(context,profile)}
            Text(vendorAlarmInstructions(profile,fa),fontSize=12.sp,lineHeight=19.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp))
            Text(tr(fa,"Menu names vary by model. Android cannot read or grant these manufacturer switches automatically.",
                "نام گزینه‌ها بسته به مدل گوشی متفاوت است. اندروید نمی‌تواند وضعیت این مجوزهای سازنده را خودکار بخواند یا فعال کند."),
                fontSize=11.sp,lineHeight=17.sp,color=c.onSurfaceVariant)
            if(profile.vendorReview)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Checkbox(checked=vendorReviewed,onCheckedChange=onVendorReviewed)
                Text(tr(fa,"I checked my phone settings","تنظیمات گوشی را بررسی کردم"),fontSize=12.sp)
            }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick=onTest,enabled=exact,modifier=Modifier.fillMaxWidth().heightIn(min=50.dp)){
                Text(if(ready)tr(fa,"Test on lock screen","تست روی صفحه قفل")else tr(fa,"Test anyway","تست با تنظیمات فعلی"))
            }
            Text(tr(fa,"A real alarm is scheduled in 1–2 minutes. Lock your phone after starting. If full-screen access is blocked, sound and notification are tested instead.",
                "یک آلارم واقعی تا ۱–۲ دقیقه دیگر تنظیم می‌شود. بعد از شروع گوشی را قفل کنید. اگر نمایش تمام‌صفحه مسدود باشد، صدا و اعلان بررسی می‌شوند."),
                fontSize=11.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=8.dp))
            if(showAll)Text(tr(fa,"Force stop cancels alarms on some Android versions. After restarting your phone, unlock it once to restore alarms.",
                "توقف اجباری در بعضی نسخه‌های اندروید آلارم‌ها را لغو می‌کند. پس از روشن کردن مجدد گوشی، یک بار قفل آن را باز کنید تا آلارم‌ها بازیابی شوند."),
                fontSize=11.sp,color=c.onSurfaceVariant,modifier=Modifier.padding(vertical=6.dp))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(onClick=onDetails){Text(tr(fa,"Alarm health","سلامت آلارم"))}
                TextButton(onClick=onDismiss){Text(tr(fa,"Done","تمام"))}
            }
        }
    }
}

@Composable
private fun PermissionRow(fa:Boolean,title:String,allowed:Boolean?,optional:Boolean=false,onClick:()->Unit){
    val c=MaterialTheme.colorScheme
    val warning=allowed==false&&!optional
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically){
        Icon(when(allowed){true->Icons.Rounded.CheckCircle;false->if(optional)Icons.Rounded.Info else Icons.Rounded.ErrorOutline;null->Icons.Rounded.Info},
            null,Modifier.size(21.dp),tint=if(warning)c.error else c.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)){
            Text(title,fontSize=14.sp)
            Text(when(allowed){true->tr(fa,"Allowed","مجاز");false->if(optional)tr(fa,"Optional review","بررسی اختیاری")else tr(fa,"Needs permission","نیاز به مجوز");null->tr(fa,"Check manually","بررسی دستی")},
                fontSize=11.sp,color=if(warning)c.error else c.onSurfaceVariant)
        }
        if(allowed!=true)TextButton(onClick=onClick){Text(if(allowed==null||optional)tr(fa,"Open","باز کردن")else tr(fa,"Fix","فعال کنید"))}
    }
    HorizontalDivider(color=c.outlineVariant,thickness=.5.dp)
}
