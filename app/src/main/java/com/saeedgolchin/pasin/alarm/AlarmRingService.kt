package com.saeedgolchin.pasin.alarm

import android.app.PendingIntent
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.media.AudioManager
import android.media.AudioFocusRequest
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import java.util.Locale
import android.util.Log
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.saeedgolchin.pasin.PasinApp
import com.saeedgolchin.pasin.ui.locale.stringsFor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RingSession(
    val kind: String, val id: Long, val title: String, val time: String,
    val snooze: Int, val sound: String?, val vibration: Boolean,
    val gradual: Boolean, val volume: Int, val duration: Int,
    val snoozeCount: Int = 0, val snoozeLimit: Int = 5,
    val flexibleSnooze:Boolean=false, val speakLabel:Boolean=false, val scheduledAt:Long=0L,
    val wakeCheck:Boolean=false,val stopMethod:String="slide"
) {
    val canSnooze: Boolean get() = id>0 && snooze>0 && (snoozeLimit<0 || snoozeCount<snoozeLimit)
}

class AlarmRingService : Service() {
    companion object {
        const val ACTION_STOP = "com.saeedgolchin.pasin.STOP_RING"
        const val ACTION_SNOOZE = "com.saeedgolchin.pasin.SNOOZE_RING"
        const val EXTRA_SNOOZE_UNTIL = "extra_snooze_until"
        private val _current = MutableStateFlow<RingSession?>(null)
        val current = _current.asStateFlow()
        private const val NOTIFICATION_ID = 9001
        @Volatile private var observedSession:Pair<Long,Long>?=null
        fun recordScreenObserved(id:Long,scheduled:Long){observedSession=id to scheduled}
    }
    private val queue = ArrayDeque<RingSession>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var completing = false
    private var focus: AudioFocusRequest? = null
    private var fallback: ToneGenerator? = null
    private var speech: TextToSpeech? = null
    private var ringingWakeLock:PowerManager.WakeLock?=null
    private var screenExpected=false
    private val screenCheck=Runnable {
        val ring=_current.value
        if(ring!=null && screenExpected && observedSession!=(ring.id to ring.scheduledAt) && ring.id>0)scope.launch(Dispatchers.IO){
            AlarmJournal.event(applicationContext,ring.id,ring.title,"ring_screen_not_observed",ring.scheduledAt)
        }
    }


    private val fallbackPulse = object : Runnable {
        override fun run() {
            fallback?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 450)
            if(fallback!=null) handler.postDelayed(this,850)
        }
    }
    // Power/screen-off broadcasts cannot distinguish a user's press from an automatic
    // display timeout. Only explicit controls or actual volume key events can stop a ring.
    private var step = 0
    private var gain = 1f
    private val fade = object : Runnable {
        override fun run() {
            step = (step + 1).coerceAtMost(20)
            runCatching { player?.setVolume(gain * step / 20f, gain * step / 20f) }
            if (step < 20) handler.postDelayed(this, 750)
        }
    }
    private val timeout = Runnable { complete(false,reason="timeout") }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if(intent?.action in setOf(ACTION_STOP,ACTION_SNOOZE) && intent?.hasExtra(AlarmScheduler.EXTRA_ITEM_ID)==true) {
            val current=_current.value
            if(current==null || current.id!=intent.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID,Long.MIN_VALUE) ||
                current.scheduledAt!=intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT,Long.MIN_VALUE)) return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_STOP -> { complete(false); return START_NOT_STICKY }
            ACTION_SNOOZE -> {
                val until=intent.getLongExtra(EXTRA_SNOOZE_UNTIL,0L)
                complete(true,if(until>0L)until else null)
                return START_NOT_STICKY
            }
        }
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        val s = stringsFor((applicationContext as PasinApp).preferences.getLanguage())
        val ring = RingSession(
            intent.getStringExtra(AlarmScheduler.EXTRA_KIND) ?: AlarmScheduler.KIND_ALARM,
            intent.getLongExtra(AlarmScheduler.EXTRA_ITEM_ID, -1L),
            intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) ?: s.defaultAlarmTitle,
            intent.getStringExtra(AlarmScheduler.EXTRA_TIME_TEXT) ?: "",
            intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, 5),
            intent.getStringExtra(AlarmScheduler.EXTRA_SOUND),
            intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATION, true),
            intent.getBooleanExtra(AlarmScheduler.EXTRA_GRADUAL, true),
            intent.getIntExtra(AlarmScheduler.EXTRA_VOLUME, 100),
            intent.getIntExtra(AlarmScheduler.EXTRA_RING_MINUTES, 5),
            intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_COUNT,0),
            intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_LIMIT,5),
            intent.getBooleanExtra(AlarmScheduler.EXTRA_FLEXIBLE_SNOOZE,false),
            intent.getBooleanExtra(AlarmScheduler.EXTRA_SPEAK_LABEL,false),
            intent.getLongExtra(AlarmScheduler.EXTRA_TRIGGER_AT,0L),
            intent.getBooleanExtra(AlarmScheduler.EXTRA_WAKE_CHECK,false),
            intent.getStringExtra(AlarmScheduler.EXTRA_STOP_METHOD)?:"slide"
        )
        if (_current.value == null) show(ring)
        else if (_current.value?.let { it.kind != ring.kind || it.id != ring.id } == true &&
            queue.none { it.kind == ring.kind && it.id == ring.id }) queue.addLast(ring)
        return START_NOT_STICKY
    }

    private fun show(ring: RingSession) {
        observedSession=null
        _current.value = ring
        val app = applicationContext as PasinApp
        val s = stringsFor(app.preferences.getLanguage())
        val fa = app.preferences.getLanguage() == com.saeedgolchin.pasin.ui.locale.AppLanguage.FA
        val kindLabel = if(ring.kind==AlarmScheduler.KIND_TASK)s.ringKindTask else s.ringKindAlarm
        val ringTime = ring.time.ifBlank {
            java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern(
                if(app.preferences.get24Hour())"HH:mm" else "h:mm a",Locale.ENGLISH))
        }
        val message = ring.title.trim().ifBlank { kindLabel }
        val notificationTitle = "$kindLabel · $ringTime"
        val canFullScreen = Build.VERSION.SDK_INT < 34 ||
            getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        val notifications=getSystemService(NotificationManager::class.java)
        val importance=notifications.getNotificationChannel(PasinApp.ALARM_CHANNEL_ID)?.importance?:NotificationManager.IMPORTANCE_NONE
        val locked=getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val power=getSystemService(PowerManager::class.java)
        screenExpected=locked||!power.isInteractive
        val immediateTest=ring.id<=0 && !screenExpected
        Log.i("PasinAlarm","Ring notification: fullScreenAllowed=$canFullScreen importance=$importance notifications=${notifications.areNotificationsEnabled()} locked=$locked")
        val open = Intent(this, AlarmRingActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // The system sends this explicit, immutable pending intent for a user-scheduled
        // alarm. Opt in only on the permitted full-screen alarm path on API 35+.
        val options=if(Build.VERSION.SDK_INT>=35 && canFullScreen)ActivityOptions.makeBasic()
            .setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
            else null
        val content = PendingIntent.getActivity(this, 9001, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,options)
        fun action(name: String, code: Int) = PendingIntent.getService(this, code,
            Intent(this, AlarmRingService::class.java).setAction(name)
                .setData(Uri.parse("pasin://ring/${ring.id}/${ring.scheduledAt}/$name"))
                .putExtra(AlarmScheduler.EXTRA_ITEM_ID,ring.id)
                .putExtra(AlarmScheduler.EXTRA_TRIGGER_AT,ring.scheduledAt),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stopAction=action(ACTION_STOP,9002)
        val stopLabel=if(fa)"خاموش"else "Turn off"
        // Use the system template on every OEM to avoid clipped or duplicated headers.
        fun notificationBuilder() = NotificationCompat.Builder(this, PasinApp.ALARM_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(notificationTitle)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(content)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0,stopLabel,stopAction)
            .apply {
                if(ring.canSnooze) addAction(0,s.snoozeFormat(ring.snooze),action(ACTION_SNOOZE,9003))
                if(immediateTest)setSilent(true)
                CompactAlarmNotification.apply(this,this@AlarmRingService,notificationTitle,message,stopLabel,stopAction,true,screenExpected)
            }
        val builder = notificationBuilder()
            .setPublicVersion(notificationBuilder().build())
            .apply { if(!immediateTest)setFullScreenIntent(content,true) }
        startForeground(NOTIFICATION_ID, builder.build())
        startSound(ring)
        // Keep CPU available for vibration-only and fallback playback too. MediaPlayer
        // has its own wake lock. This lock is bounded and exists only while ringing.
        runCatching {
            ringingWakeLock=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Pasin:alarm-ring").apply {
                setReferenceCounted(false)
                acquire((if(ring.duration>0)ring.duration.coerceIn(1,30)*60_000L else 30*60_000L)+10_000L)
            }
        }.onFailure{Log.w("PasinAlarm","Ring wake lock unavailable",it)}
        handler.removeCallbacks(screenCheck)
        if(screenExpected)handler.postDelayed(screenCheck,8000L)
        if(ring.kind==AlarmScheduler.KIND_ALARM && ring.id>0)scope.launch(Dispatchers.IO) {
            AlarmJournal.event(applicationContext,ring.id,ring.title,"ring_started",ring.scheduledAt)
            if(!canFullScreen || !notifications.areNotificationsEnabled() || importance<NotificationManager.IMPORTANCE_HIGH)
                AlarmJournal.event(applicationContext,ring.id,ring.title,"ring_screen_permission",ring.scheduledAt)
        }
        if(ring.speakLabel && ring.sound!=AlarmSounds.SILENT) speakOffline(ring)
        if(ring.duration>0) handler.postDelayed(timeout, ring.duration.coerceIn(1, 30) * 60_000L)
        // The notification remains the entry point when background activity launches are restricted.
        if(immediateTest || (canFullScreen && notifications.areNotificationsEnabled() && importance>=NotificationManager.IMPORTANCE_HIGH))
            runCatching { startActivity(open) }.onFailure { Log.w("PasinAlarm","Ring activity launch unavailable",it) }
    }

    private fun complete(snooze: Boolean,until:Long?=null,reason:String="stopped") {
        val ring = _current.value ?: return
        if (completing || (snooze && !ring.canSnooze) || (until!=null && !ring.flexibleSnooze)) return
        completing = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val db = (applicationContext as PasinApp).database
                    val success=if (snooze) {
                        WakeCheck.cancel(applicationContext,ring.id)
                        if(until!=null)AlarmScheduler.scheduleSnoozeAt(applicationContext,ring.kind,ring.id,until,ring.snoozeCount+1)
                        else AlarmScheduler.scheduleSnooze(applicationContext, ring.kind, ring.id, ring.snooze, ring.snoozeCount+1)
                    } else {
                        if (ring.kind == AlarmScheduler.KIND_ALARM && ring.id > 0) {
                            AlarmScheduler.cancelSnooze(applicationContext, ring.kind, ring.id)
                            val alarm = db.alarmDao().getById(ring.id)
                            val checkStarted=alarm!=null && ring.wakeCheck && reason=="stopped" && WakeCheck.start(applicationContext,alarm)
                            if(alarm!=null && ring.wakeCheck && reason=="stopped" && !checkStarted)
                                AlarmJournal.event(applicationContext,ring.id,ring.title,"wake_check_failed",ring.scheduledAt)
                            if (alarm != null && alarm.shouldAutoDeleteAfterStop() && !checkStarted)
                                db.alarmDao().delete(alarm)
                        }
                        true
                    }
                    if(success && ring.kind==AlarmScheduler.KIND_ALARM && ring.id>0)
                        AlarmJournal.event(applicationContext,ring.id,ring.title,if(snooze)"snoozed"else reason,ring.scheduledAt)
                    com.saeedgolchin.pasin.widget.PasinWidget.refresh(applicationContext)
                    success
                } catch (e: Exception) {
                    Log.e("PasinAlarm","Unable to complete alarm",e)
                    !snooze
                }
            }
            completing = false
            if (!ok) {
                val fa=(applicationContext as PasinApp).preferences.getLanguage()==com.saeedgolchin.pasin.ui.locale.AppLanguage.FA
                android.widget.Toast.makeText(this@AlarmRingService,
                    if(fa)"تعویق ممکن نیست؛ زمان دیگری پیش از آلارم بعدی انتخاب کنید"else "Snooze unavailable. Choose a time before the next alarm.",
                    android.widget.Toast.LENGTH_LONG).show()
                return@launch
            }
            stopSound()
            if (queue.isNotEmpty()) show(queue.removeFirst())
            else {
                _current.value = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun startSound(ring: RingSession) {
        stopSound()
        gain = ring.volume.coerceIn(10,100)/100f
        step = if(ring.gradual) 7 else 20
        if(ring.sound!=AlarmSounds.SILENT) {
            val am=getSystemService(AudioManager::class.java)
            val request=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(AlarmSounds.attributes()).setOnAudioFocusChangeListener { }.build()
            if(am.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED)focus=request
            val candidates=AlarmSounds.candidates(this,ring.sound)
            fun playFrom(index:Int) {
                if(_current.value!=ring) return
                for(i in index until candidates.size) {
                    val mp=AlarmSounds.open(this,candidates[i],gain*step/20f,true) ?: continue
                    try {
                        mp.setOnErrorListener { failed,what,extra ->
                            Log.w("PasinAudio","Playback failed: $what/$extra")
                            if(player==failed){player=null;runCatching{failed.release()};playFrom(i+1)}
                            true
                        }
                        mp.start();player=mp
                        Log.i("PasinAudio","Alarm playback started; stream=${am.getStreamVolume(AudioManager.STREAM_ALARM)}/${am.getStreamMaxVolume(AudioManager.STREAM_ALARM)} sourceIndex=$i")
                        if(ring.gradual) {handler.removeCallbacks(fade);handler.postDelayed(fade,750)}
                        return
                    } catch(e:Exception) { Log.w("PasinAudio","Unable to start sound",e);mp.release() }
                }
                // Independent audio path when all media sources fail.
                runCatching { fallback=ToneGenerator(AudioManager.STREAM_ALARM,(gain*100).toInt());handler.post(fallbackPulse) }
                    .onFailure { Log.e("PasinAudio","Audio fallback failed",it) }
            }
            playFrom(0)
        }
        if (ring.vibration || ring.sound==AlarmSounds.SILENT) {
            vibrator = if (Build.VERSION.SDK_INT >= 31)
                getSystemService(VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
            vibrator?.takeIf { it.hasVibrator() }?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 450, 650, 450, 1200), 0))
        }
    }

    private fun speakOffline(ring:RingSession) {
        speech=TextToSpeech(applicationContext) { status ->
            handler.post {
                val engine=speech ?: return@post
                if(status!=TextToSpeech.SUCCESS || _current.value!=ring)return@post
                val language=if(ring.title.any{it in '\u0600'..'\u06ff'})"fa"else "en"
                val voice=runCatching{engine.voices?.firstOrNull{
                    it.locale.language==language && !it.isNetworkConnectionRequired &&
                        !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                }}.getOrNull()
                if(voice!=null) {
                    runCatching {
                        engine.voice=voice
                        engine.setAudioAttributes(AlarmSounds.attributes())
                        engine.speak(ring.title.take(300),TextToSpeech.QUEUE_FLUSH,null,"pasin-label-${ring.id}")
                    }
                }
            }
        }
    }

    private fun stopSound() {
        speech?.let{it.stop();it.shutdown()};speech=null
        handler.removeCallbacks(screenCheck)
        ringingWakeLock?.let{if(it.isHeld)runCatching{it.release()}};ringingWakeLock=null
        handler.removeCallbacks(fade)
        handler.removeCallbacks(timeout)
        handler.removeCallbacks(fallbackPulse)
        fallback?.let{it.stopTone();it.release()};fallback=null
        focus?.let{getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it)};focus=null
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        vibrator?.cancel()
        vibrator = null
    }
    override fun onDestroy() {
        stopSound()
        scope.cancel()
        _current.value = null
        super.onDestroy()
    }
}
