package com.saeedgolchin.pasin.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.saeedgolchin.pasin.PasinApp
import com.saeedgolchin.pasin.alarm.AlarmScheduler
import com.saeedgolchin.pasin.alarm.AlarmSounds
import com.saeedgolchin.pasin.model.AlarmGroup
import com.saeedgolchin.pasin.model.AlarmItem
import com.saeedgolchin.pasin.widget.PasinWidget
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

object AlarmBackup {
    const val MIME="application/json"
    private const val MAX_BYTES=2_000_000
    private const val MAX_ALARMS=500
    private val dateRange=LocalDate.of(1970,1,1).toEpochDay()..LocalDate.of(2300,12,31).toEpochDay()
    data class Data(val groups:List<AlarmGroup>,val alarms:List<AlarmItem>,val settings:JSONObject)
    data class ImportResult(val added:Int,val skipped:Int,val scheduled:Int,val fallbackSounds:Int)
    private fun JSONObject.longOrNull(key:String):Long?=if(isNull(key))null else getLong(key)
    private fun JSONObject.intOrNull(key:String):Int?=if(isNull(key))null else getInt(key)
    private fun JSONObject.putNullable(key:String,value:Any?):JSONObject=put(key,value?:JSONObject.NULL)
    private fun date(value:Long?):Long?=value?.also{require(it in dateRange){"Invalid date"}}
    private fun inRange(value:Int,range:IntRange):Int=value.also{require(it in range){"Invalid value"}}
    private fun soundKey(key:String?):String? {
        if(key==null || key in setOf(AlarmSounds.SILENT,AlarmSounds.SYSTEM,AlarmSounds.DAILY,AlarmSounds.RANDOM) ||
            AlarmSounds.builtIn.any{it.key==key})return key
        return AlarmSounds.DEFAULT
    }
    private fun encodeAlarm(a:AlarmItem)=JSONObject().apply {
        put("hour",a.hour);put("minute",a.minute);put("label",a.label);put("repeatDaysCsv",a.repeatDaysCsv)
        put("enabled",a.enabled);put("autoDeleteOnce",a.autoDeleteOnce);put("snoozeMinutes",a.snoozeMinutes)
        putNullable("soundUri",a.soundUri);put("vibration",a.vibration);put("gradualVolume",a.gradualVolume)
        put("volumePercent",a.volumePercent);put("ringMinutes",a.ringMinutes);putNullable("dateEpochDay",a.dateEpochDay)
        putNullable("skipEpochDay",a.skipEpochDay);put("snoozeLimit",a.snoozeLimit);put("advanceMinutes",a.advanceMinutes)
        put("explicitDate",a.explicitDate);put("repeatMode",a.repeatMode);putNullable("repeatAnchorEpochDay",a.repeatAnchorEpochDay)
        put("cycleOnDays",a.cycleOnDays);put("cycleOffDays",a.cycleOffDays)
        putNullable("overrideEpochDay",a.overrideEpochDay);putNullable("overrideMinuteOfDay",a.overrideMinuteOfDay)
        putNullable("lastOccurrenceEpochDay",a.lastOccurrenceEpochDay);put("flexibleSnooze",a.flexibleSnooze)
        put("speakLabel",a.speakLabel);put("alarmGroupId",a.alarmGroupId);putNullable("pauseUntilEpochDay",a.pauseUntilEpochDay)
        put("exceptionDaysCsv",a.exceptionDaysCsv);put("randomSoundsCsv",a.randomSoundsCsv)
        put("wakeCheck",a.wakeCheck);put("stopMethod",a.stopMethod)
    }
    private fun decodeAlarm(o:JSONObject):AlarmItem {
        val mode=o.optString("repeatMode","weekly")
        require(mode in setOf("weekly","cycle","monthly"))
        val anchor=date(o.longOrNull("repeatAnchorEpochDay"))
        require(mode=="weekly"||anchor!=null)
        val days=o.optString("repeatDaysCsv").split(",").filter{it.isNotBlank()}.map{inRange(it.toInt(),1..7)}.distinct()
        val excluded=o.optString("exceptionDaysCsv").split(",").filter{it.isNotBlank()}.map{date(it.toLong())!!}.distinct()
        require(excluded.size<=366)
        val stop=o.optString("stopMethod","slide")
        require(stop in setOf("slide","tap","hold","math","memory","shake"))
        val random=o.optString("randomSoundsCsv").split(",").filter{key->AlarmSounds.builtIn.any{it.key==key}}.distinct()
        val overrideDay=date(o.longOrNull("overrideEpochDay"))
        val overrideMinute=o.intOrNull("overrideMinuteOfDay")?.let{inRange(it,0..1439)}
        require((overrideDay==null)==(overrideMinute==null))
        val label=o.optString("label")
        require(label.length<=500)
        val rawSound=if(o.isNull("soundUri"))AlarmSounds.CLASSIC else o.getString("soundUri").take(2048)
        return AlarmItem(hour=inRange(o.getInt("hour"),0..23),minute=inRange(o.getInt("minute"),0..59),
            label=label,repeatDaysCsv=days.joinToString(","),enabled=o.optBoolean("enabled",false),autoDeleteOnce=o.optBoolean("autoDeleteOnce"),
            snoozeMinutes=inRange(o.optInt("snoozeMinutes",5),0..120),soundUri=rawSound,
            vibration=o.optBoolean("vibration",true),gradualVolume=o.optBoolean("gradualVolume",true),
            volumePercent=inRange(o.optInt("volumePercent",100),0..100),ringMinutes=inRange(o.optInt("ringMinutes",5),0..30),
            dateEpochDay=date(o.longOrNull("dateEpochDay")),skipEpochDay=date(o.longOrNull("skipEpochDay")),
            snoozeLimit=inRange(o.optInt("snoozeLimit",5),-1..20),advanceMinutes=inRange(o.optInt("advanceMinutes",5),0..120),
            explicitDate=o.optBoolean("explicitDate"),repeatMode=mode,repeatAnchorEpochDay=anchor,
            cycleOnDays=inRange(o.optInt("cycleOnDays",1),1..365),cycleOffDays=inRange(o.optInt("cycleOffDays",1),1..365),
            overrideEpochDay=overrideDay,overrideMinuteOfDay=overrideMinute,lastOccurrenceEpochDay=date(o.longOrNull("lastOccurrenceEpochDay")),
            flexibleSnooze=o.optBoolean("flexibleSnooze"),speakLabel=o.optBoolean("speakLabel"),
            alarmGroupId=o.optLong("alarmGroupId",0).also{require(it>=0)},
            pauseUntilEpochDay=date(o.longOrNull("pauseUntilEpochDay")),exceptionDaysCsv=excluded.joinToString(","),
            randomSoundsCsv=random.joinToString(","),wakeCheck=o.optBoolean("wakeCheck"),stopMethod=stop)
    }
    suspend fun export(app:PasinApp,uri:Uri) {
        val snapshot=app.database.withTransaction{app.database.alarmGroupDao().getAll() to app.database.alarmDao().getAll()}
        val groups=JSONArray().apply{snapshot.first.forEach{put(JSONObject().put("id",it.id).put("name",it.name))}}
        val alarms=JSONArray().apply{snapshot.second.forEach{put(encodeAlarm(it))}}
        val p=app.preferences
        val root=JSONObject().put("format","pasin-alarms").put("version",1).put("groups",groups).put("alarms",alarms)
            .put("settings",JSONObject().put("language",p.getLanguage().code).put("theme",p.getThemeMode().code)
                .put("is24",p.get24Hour()).put("volumeKeyAction",p.getVolumeKeyAction()).put("defaultSound",soundKey(p.getDefaultSound())?:AlarmSounds.DEFAULT))
        app.contentResolver.openOutputStream(uri,"wt")?.use{it.write(root.toString(2).toByteArray(Charsets.UTF_8))}
            ?:error("Unable to write file")
    }
    fun read(context:Context,uri:Uri):Data {
        val bytes=context.contentResolver.openInputStream(uri)?.use { input->
            val out=java.io.ByteArrayOutputStream()
            val buffer=ByteArray(8192)
            while(true){val n=input.read(buffer);if(n<0)break;require(out.size()+n<=MAX_BYTES){"File too large"};out.write(buffer,0,n)}
            out.toByteArray()
        }?:error("Unable to open file")
        val root=JSONObject(bytes.toString(Charsets.UTF_8))
        require(root.getString("format")=="pasin-alarms"&&root.getInt("version")==1){"Unsupported backup"}
        val groupArray=root.getJSONArray("groups");val alarmArray=root.getJSONArray("alarms")
        require(groupArray.length()<=100&&alarmArray.length()<=MAX_ALARMS){"Backup too large"}
        val groups=(0 until groupArray.length()).map{i->
            val g=groupArray.getJSONObject(i)
            AlarmGroup(g.getLong("id").also{require(it>0)},g.getString("name").trim().also{require(it.isNotBlank()&&it.length<=40)})
        }
        require(groups.map{it.id}.distinct().size==groups.size)
        val alarms=(0 until alarmArray.length()).map{decodeAlarm(alarmArray.getJSONObject(it))}
        require(alarms.all{a->a.alarmGroupId==0L||groups.any{it.id==a.alarmGroupId}})
        return Data(groups,alarms,root.optJSONObject("settings")?:JSONObject())
    }
    suspend fun restore(app:PasinApp,data:Data,enable:Boolean):ImportResult {
        val db=app.database
        val now=LocalDateTime.now()
        var skipped=0;var fallback=0;var scheduled=0
        val inserted=db.withTransaction {
            val groups=db.alarmGroupDao().getAll().toMutableList()
            val mapping=data.groups.associate{g->
                val existing=groups.firstOrNull{it.name.equals(g.name,true)}
                val id=existing?.id?:db.alarmGroupDao().insert(AlarmGroup(name=g.name)).also{groups.add(AlarmGroup(it,g.name))}
                g.id to id
            }
            val existing=db.alarmDao().getAll().toMutableList()
            fun signature(a:AlarmItem)=a.copy(id=0,enabled=false,lastOccurrenceEpochDay=null,skipEpochDay=null,
                overrideEpochDay=null,overrideMinuteOfDay=null,pauseUntilEpochDay=null)
            buildList {
                for(raw in data.alarms) {
                    val sound=soundKey(raw.soundUri)
                    val candidate=raw.copy(id=0,enabled=false,alarmGroupId=mapping[raw.alarmGroupId]?:0,
                        soundUri=sound,overrideEpochDay=null,overrideMinuteOfDay=null,lastOccurrenceEpochDay=null,
                        skipEpochDay=null,pauseUntilEpochDay=raw.pauseUntilEpochDay?.takeIf{it>now.toLocalDate().toEpochDay()})
                    if(existing.any{signature(it)==signature(candidate)}){skipped++;continue}
                    if(sound!=raw.soundUri)fallback++
                    val shouldEnable=enable&&raw.enabled&&AlarmScheduler.canScheduleExact(app)&&
                        AlarmScheduler.nextTriggerMillisForAlarm(candidate,now)!=null
                    val saved=candidate.copy(enabled=shouldEnable)
                    val id=db.alarmDao().insert(saved)
                    add(saved.copy(id=id));existing.add(saved)
                }
            }
        }
        for(a in inserted)if(a.enabled) {
            if(AlarmScheduler.scheduleAlarm(app,a))scheduled++ else db.alarmDao().update(a.copy(enabled=false))
        }
        PasinWidget.refresh(app)
        return ImportResult(inserted.size,skipped,scheduled,fallback)
    }
}
