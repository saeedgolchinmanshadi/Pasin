package com.saeedgolchin.pasin.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrivacySheet(fa:Boolean,onDismiss:()->Unit){
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.surface){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=24.dp).padding(bottom=32.dp)){
            Text(tr(fa,"Privacy","حریم خصوصی"),fontSize=20.sp,fontWeight=FontWeight.Medium)
            val sections=listOf(
                tr(fa,"Offline by design","کاملاً آفلاین") to tr(fa,"Pasin does not require an account, collect analytics, show ads or send alarm data to a server. Optional update checks contact the app store or publisher version feed.","پسین حساب کاربری، تحلیل رفتار یا تبلیغات ندارد و اطلاعات آلارم‌ها را به سرور ارسال نمی‌کند. بررسی نسخه جدید از فروشگاه یا نشانی نسخه‌های ناشر انجام می‌شود."),
                tr(fa,"On your device","اطلاعات روی دستگاه") to tr(fa,"Alarm times, labels, groups, preferences and recent alarm events are stored locally. Alarm labels may be visible on your lock screen. You can delete alarms or clear the history at any time.","ساعت، عنوان، گروه، تنظیمات و رویدادهای اخیر آلارم روی دستگاه ذخیره می‌شوند. عنوان آلارم ممکن است در صفحه قفل دیده شود. هر زمان می‌توانید آلارم‌ها یا تاریخچه را حذف کنید."),
                tr(fa,"Your chosen sounds","صداهای انتخابی شما") to tr(fa,"The system file picker grants access only to the audio file you choose. Pasin does not scan your storage. Optional voice labels use an available offline speech engine on your phone.","فقط فایل صوتی انتخابی شما از طریق انتخابگر سیستم در دسترس پسین است؛ حافظه دستگاه اسکن نمی‌شود. خواندن اختیاری عنوان از موتور گفتار آفلاین موجود روی گوشی استفاده می‌کند."),
                tr(fa,"Permissions","مجوزها") to tr(fa,"Exact alarms, notifications, vibration, wake lock, boot restoration, full-screen alarm and audio playback permissions are used to deliver alarms. The optional shake-to-stop action uses the motion sensor only while its alarm screen is open.","مجوز آلارم دقیق، اعلان، لرزش، بیدار نگه‌داشتن دستگاه، بازیابی بعد از روشن شدن، نمایش تمام‌صفحه و پخش صدا برای اجرای آلارم استفاده می‌شوند. حسگر حرکت فقط در صفحه زنگ دارای گزینه تکان‌دادن فعال است."),
                tr(fa,"Backup and deletion","پشتیبان و حذف") to tr(fa,"Automatic app backup is disabled. Manual backups are saved only to a location you select. Deleting app data removes local information; manually exported files remain in the selected location until you delete them.","پشتیبان‌گیری خودکار برنامه غیرفعال است. پشتیبان دستی تنها در محل انتخابی شما ذخیره می‌شود. پاک کردن داده‌های برنامه اطلاعات محلی را حذف می‌کند؛ فایل‌های خروجی دستی تا زمانی که خودتان حذف کنید باقی می‌مانند.")
            )
            for((title,body) in sections){
                Spacer(Modifier.height(18.dp))
                Text(title,fontSize=15.sp,fontWeight=FontWeight.Medium)
                Text(body,fontSize=13.sp,lineHeight=20.sp,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=6.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("Pasin · "+installedVersion(androidx.compose.ui.platform.LocalContext.current),fontSize=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
