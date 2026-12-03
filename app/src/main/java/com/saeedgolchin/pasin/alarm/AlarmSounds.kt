package com.saeedgolchin.pasin.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.PowerManager
import android.util.Log
import com.saeedgolchin.pasin.R

object AlarmSounds {
    const val SILENT = "pasin:silent"
    const val SYSTEM = "pasin:system"
    const val RANDOM = "pasin:random"
    const val DAILY = "pasin:daily"
    const val DEFAULT = "pasin:morning"
    const val CLASSIC = "pasin:classic"
    data class Sound(val key: String, val en: String, val fa: String, val res: Int)
    val builtIn = listOf(
        Sound(DEFAULT,"Morning Melody","ملودی صبح",R.raw.alarm_morning),
        Sound("pasin:dawn","Dawn","سپیده‌دم",R.raw.alarm_dawn),
        Sound("pasin:rain","Rain","باران",R.raw.alarm_rain),
        Sound("pasin:forest","Forest","جنگل",R.raw.alarm_forest),
        Sound("pasin:ocean","Ocean","دریا",R.raw.alarm_ocean),
        Sound("pasin:piano","Piano","پیانو",R.raw.alarm_piano),
        Sound("pasin:zen","Zen","آرامش",R.raw.alarm_zen),
        Sound(CLASSIC,"Classic","کلاسیک",R.raw.alarm_classic),
        Sound("pasin:digital","Digital","دیجیتال",R.raw.alarm_digital),
        Sound("pasin:deep_sleep","Deep Sleep","خواب سنگین",R.raw.alarm_deep_sleep),
        Sound("pasin:birds","Morning Birds","پرندگان صبحگاهی",R.raw.alarm_birds),
        Sound("pasin:waterfall","Waterfall","آبشار",R.raw.alarm_waterfall),
        Sound("pasin:daydream","Daydream","رویای روز",R.raw.alarm_daydream),
        Sound("pasin:fireflies","Fireflies","کرم شب‌تاب",R.raw.alarm_fireflies),
        Sound("pasin:bell","Bell","زنگوله",R.raw.alarm_bell),
        Sound("pasin:strong","Strong Beep","زنگ قوی",R.raw.alarm_strong)
    )
    fun title(context: Context, key: String?, fa: Boolean): String {
        val value = key ?: DEFAULT
        if (value == SILENT) return if (fa) "فقط لرزش" else "Vibration only"
        if (value == RANDOM) return if (fa) "تصادفی" else "Random"
        if (value == DAILY) return if (fa) "طبیعت روزانه" else "Daily nature"
        if (value == SYSTEM) return if (fa) "صدای گوشی" else "System alarm"
        builtIn.find { it.key == value }?.let { return if(fa) it.fa else it.en }
        val uri=Uri.parse(value)
        if(uri.scheme=="content")runCatching {
            context.contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { cursor ->
                if(cursor.moveToFirst())cursor.getString(0)?.takeIf{it.isNotBlank()}?.let{return it}
            }
        }
        return runCatching { RingtoneManager.getRingtone(context,uri)?.getTitle(context) }
            .getOrNull() ?: if(fa)"صدای انتخابی" else "Custom sound"
    }
    fun choose(key:String?,selected:List<String>):String? {
        if(key!=RANDOM)return key
        val valid=selected.filter{candidate->builtIn.any{it.key==candidate}}.distinct()
        return valid.randomOrNull()?:DEFAULT
    }
    fun attributes(): AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    fun candidates(context: Context, key: String?): List<Uri> {
        val value=key ?: DEFAULT
        if(value==SILENT) return emptyList()
        fun builtin(k:String)=builtIn.find{it.key==k}?.let{Uri.parse("android.resource://${context.packageName}/${it.res}")}
        val selected=when(value) {
            SYSTEM -> runCatching{RingtoneManager.getActualDefaultRingtoneUri(context,RingtoneManager.TYPE_ALARM)}.getOrNull()
            RANDOM -> builtin(builtIn.random().key)
            DAILY -> builtin(listOf("pasin:dawn","pasin:rain","pasin:forest","pasin:ocean","pasin:zen","pasin:dawn","pasin:forest")[java.time.LocalDate.now().dayOfWeek.ordinal])
            else -> builtin(value) ?: if(value.startsWith("content:")||value.startsWith("android.resource:")||value.startsWith("file:")) Uri.parse(value) else null
        }
        // Dynamic OEM ringtones may need the manufacturer's own sound engine; never rely solely on them.
        return listOfNotNull(selected?.takeUnless{it.toString().contains("miui_week_ringtone") || it.toString().contains("miui_weather_ringtone") || it.toString().contains("dynamic_alarm_speech")},builtin(if(value==DEFAULT)CLASSIC else DEFAULT),builtin(CLASSIC)).distinct()
    }
    fun open(context:Context,uri:Uri,volume:Float,loop:Boolean):MediaPlayer? {
        val mp=MediaPlayer()
        return try {
            mp.setAudioAttributes(attributes())
            if(loop)mp.setWakeMode(context,PowerManager.PARTIAL_WAKE_LOCK)
            mp.setDataSource(context,uri)
            mp.isLooping=loop
            mp.setVolume(volume,volume)
            mp.prepare()
            mp
        } catch(e:Exception) {
            Log.w("PasinAudio","Unable to prepare alarm source",e)
            mp.release();null
        }
    }
}
