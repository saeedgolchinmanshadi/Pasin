package com.saeedgolchin.pasin.alarm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A bounded, device-local delivery journal. A missed event means no delivery was observed. */
object AlarmJournal {
    data class Entry(val id:Long,val label:String,val status:String,val at:Long,val scheduled:Long)
    private const val GRACE=120_000L
    private const val LIMIT=200
    private fun prefs(c:Context)=c.applicationContext.getSharedPreferences("alarm_journal",Context.MODE_PRIVATE)
    private fun pendingKey(id:Long,snooze:Boolean)="pending:$id:$snooze"
    private fun parse(s:String?)=runCatching{JSONObject(s?:"{}")}.getOrElse{JSONObject()}
    private fun array(s:String?)=runCatching{JSONArray(s?:"[]")}.getOrElse{JSONArray()}
    @Synchronized fun event(c:Context,id:Long,label:String,status:String,scheduled:Long,at:Long=System.currentTimeMillis()) {
        if(id<=0)return
        val p=prefs(c)
        val old=array(p.getString("history",null))
        val e=JSONObject().put("id",id).put("label",label).put("status",status).put("at",at).put("scheduled",scheduled)
        val list=JSONArray().put(e)
        for(i in 0 until minOf(old.length(),LIMIT-1))list.put(old.optJSONObject(i))
        p.edit().putString("history",list.toString()).commit()
    }
    @Synchronized fun plan(c:Context,id:Long,snooze:Boolean,trigger:Long,label:String) {
        prefs(c).edit().putString(pendingKey(id,snooze),JSONObject()
            .put("trigger",trigger).put("label",label).put("id",id).toString()).commit()
    }
    @Synchronized fun cancel(c:Context,id:Long,snooze:Boolean) {
        prefs(c).edit().remove(pendingKey(id,snooze)).commit()
    }
    @Synchronized fun receive(c:Context,id:Long,snooze:Boolean,trigger:Long,label:String):Boolean {
        val p=prefs(c)
        val planned=parse(p.getString(pendingKey(id,snooze),null)).optLong("trigger",-1)
        if(planned>0 && planned!=trigger)return false
        if(entries(c).any{it.id==id && it.scheduled==trigger && it.status=="received"})return false
        event(c,id,label,"received",trigger)
        cancel(c,id,snooze)
        return true
    }
    @Synchronized fun recentDue(c:Context,id:Long,snooze:Boolean):Long? {
        val t=parse(prefs(c).getString(pendingKey(id,snooze),null)).optLong("trigger",-1)
        val elapsed=System.currentTimeMillis()-t
        return t.takeIf{it>0 && elapsed in 0..GRACE}
    }
    @Synchronized fun reconcile(c:Context,clockChanged:Boolean=false) {
        val p=prefs(c)
        for((key,value) in p.all) {
            if(!key.startsWith("pending:"))continue
            val data=parse(value as? String)
            val t=data.optLong("trigger",-1)
            if(clockChanged || t<=0) p.edit().remove(key).commit()
            else if(System.currentTimeMillis()-t>GRACE) {
                event(c,data.optLong("id"),data.optString("label"),"unconfirmed",t)
                p.edit().remove(key).commit()
            }
        }
    }
    @Synchronized fun entries(c:Context):List<Entry> {
        val a=array(prefs(c).getString("history",null))
        return (0 until a.length()).mapNotNull{ i ->
            a.optJSONObject(i)?.let{Entry(it.optLong("id"),it.optString("label"),it.optString("status"),it.optLong("at"),it.optLong("scheduled"))}
        }
    }
    @Synchronized fun clear(c:Context) { prefs(c).edit().remove("history").commit() }
}
