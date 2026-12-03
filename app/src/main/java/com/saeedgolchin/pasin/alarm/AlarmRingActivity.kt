package com.saeedgolchin.pasin.alarm

import android.content.Intent
import android.app.TimePickerDialog
import android.app.KeyguardManager
import android.util.Log
import androidx.lifecycle.lifecycleScope
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.view.KeyEvent
import android.media.AudioManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saeedgolchin.pasin.PasinApp
import com.saeedgolchin.pasin.ui.locale.AppLanguage
import com.saeedgolchin.pasin.ui.locale.PasinStrings
import com.saeedgolchin.pasin.ui.locale.stringsFor
import com.saeedgolchin.pasin.ui.theme.PasinTheme
import com.saeedgolchin.pasin.ui.theme.applyPasinSystemBars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

class AlarmRingActivity : ComponentActivity() {
    private var recordedScreen:Pair<Long,Long>?=null

    override fun onWindowFocusChanged(hasFocus:Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if(!hasFocus)return
        val ring=AlarmRingService.current.value?:return
        val key=ring.id to ring.scheduledAt
        if(recordedScreen==key)return
        recordedScreen=key
        AlarmRingService.recordScreenObserved(ring.id,ring.scheduledAt)
        val locked=getSystemService(KeyguardManager::class.java).isKeyguardLocked
        Log.i("PasinAlarm","Alarm screen visible; keyguardLocked=$locked")
        if(ring.id>0)lifecycleScope.launch(Dispatchers.IO) {
            AlarmJournal.event(applicationContext,ring.id,ring.title,if(locked)"ring_screen_locked"else "ring_screen_visible",ring.scheduledAt)
        }
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream=AudioManager.STREAM_ALARM
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val app = applicationContext as PasinApp
        val language = app.preferences.getLanguage()
        val themeMode = app.preferences.getThemeMode()
        applyPasinSystemBars(window, themeMode)
        val strings = stringsFor(language)
        val layoutDirection = if (language == AppLanguage.FA) LayoutDirection.Rtl else LayoutDirection.Ltr

        setContent {
            val ring by AlarmRingService.current.collectAsState()
            LaunchedEffect(ring) { if (ring == null) finish() }
            PasinTheme(themeMode = themeMode) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    ring?.let { session ->
                        AlarmRingScreen(
                            strings = strings,
                            kind = session.kind,
                            title = session.title,
                            timeText = session.time,
                            snoozeMinutes = if (session.canSnooze) session.snooze else 0,
                            is24 = app.preferences.get24Hour(),
                            fa = language==AppLanguage.FA,
                            stopMethod=session.stopMethod,
                            flexible = session.flexibleSnooze && session.canSnooze,
                            onSnoozeUntil = { until ->
                                startService(Intent(this,AlarmRingService::class.java).setAction(AlarmRingService.ACTION_SNOOZE)
                                    .putExtra(AlarmRingService.EXTRA_SNOOZE_UNTIL,until))
                            },
                            onSnooze = {
                                startService(Intent(this, AlarmRingService::class.java).setAction(AlarmRingService.ACTION_SNOOZE))
                            },
                            onDismiss = {
                                startService(Intent(this, AlarmRingService::class.java).setAction(AlarmRingService.ACTION_STOP))
                            }
                        )
                    }
                }
            }
        }
    }
    override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean {
        if(keyCode==KeyEvent.KEYCODE_VOLUME_UP||keyCode==KeyEvent.KEYCODE_VOLUME_DOWN||keyCode==KeyEvent.KEYCODE_VOLUME_MUTE) {
            val ring=AlarmRingService.current.value
            val action=(applicationContext as PasinApp).preferences.getVolumeKeyAction()
            if(ring!=null && action!="none") {
                if(event.repeatCount==0) {
                    val command=if(action=="stop")AlarmRingService.ACTION_STOP else if(ring.canSnooze)AlarmRingService.ACTION_SNOOZE else null
                    command?.let{startService(Intent(this,AlarmRingService::class.java).setAction(it))}
                }
                return true
            }
        }
        return super.onKeyDown(keyCode,event)
    }

}

@Composable
private fun AlarmRingScreen(
    strings: PasinStrings,
    kind: String,
    title: String,
    timeText: String,
    snoozeMinutes: Int,
    is24: Boolean,
    fa:Boolean,
    stopMethod:String,
    flexible:Boolean,
    onSnoozeUntil:(Long)->Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    val context=LocalContext.current
    var showSnooze by remember(title,timeText){mutableStateOf(false)}
    if(showSnooze) {
        AlertDialog(onDismissRequest={showSnooze=false},
            title={Text(if(fa)"مدت تعویق"else "Snooze until")},
            text={Column {
                for(minutes in listOf(5,15,30,60,120)) {
                    TextButton(onClick={showSnooze=false;onSnoozeUntil(System.currentTimeMillis()+minutes*60_000L)},
                        modifier=Modifier.fillMaxWidth()) {
                        Text(if(fa)"$minutes دقیقه"else "$minutes min")
                    }
                }
                TextButton(onClick={
                    showSnooze=false
                    val n=LocalDateTime.now().plusMinutes(15)
                    TimePickerDialog(context,{_,h,m->
                        val now=LocalDateTime.now()
                        var target=now.toLocalDate().atTime(h,m)
                        if(!target.isAfter(now))target=target.plusDays(1)
                        onSnoozeUntil(target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                    },n.hour,n.minute,is24).show()
                },modifier=Modifier.fillMaxWidth()){Text(if(fa)"ساعت دلخواه (۲۴ ساعت آینده)"else "Choose time (next 24 hours)")}
            }},
            confirmButton={TextButton(onClick={showSnooze=false}){Text(if(fa)"لغو"else "Cancel")}})
    }
    var nowText by remember { mutableStateOf(LocalTime.now().formatWithColon(is24)) }
    LaunchedEffect(Unit) {
        while (true) {
            nowText = LocalTime.now().formatWithColon(is24)
            delay(1000L)
        }
    }

    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Alarm,
                    contentDescription = null,
                    tint = colors.onSurface,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (kind == AlarmScheduler.KIND_TASK) strings.ringKindTask else strings.ringKindAlarm,
                fontSize = 14.sp,
                color = colors.onSurfaceVariant
            )
        }

        Column(Modifier.fillMaxWidth().padding(vertical=12.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = nowText,
                    fontSize = 68.sp,
                    fontWeight = FontWeight.Light,
                    color = colors.onSurface,
                    textAlign = TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
            }
            Spacer(Modifier.height(18.dp))
            // The alarm label is the primary message, visible immediately below the clock.
            Text(
                text = title,
                modifier = Modifier.fillMaxWidth().heightIn(max=160.dp)
                    .verticalScroll(rememberScrollState()),
                fontSize = 28.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = colors.onSurface
            )
            if(timeText.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${strings.setTimePrefix}: $timeText",
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max=420.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if(stopMethod in setOf("tap","hold","math","memory","shake"))ExtraStopControl(stopMethod,fa,onDismiss)
            else SlideToStopControl(strings = strings, onDismiss = onDismiss)

            Spacer(modifier = Modifier.height(16.dp))

            if (snoozeMinutes > 0) OutlinedButton(
                onClick = onSnooze,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSurface)
            ) {
                Icon(imageVector = Icons.Rounded.Snooze, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.snoozeFormat(snoozeMinutes),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if(flexible)TextButton(onClick={showSnooze=true}) {
                Text(if(fa)"زمان دیگر"else "Other time",fontSize=12.sp,color=colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SlideToStopControl(strings: PasinStrings, onDismiss: () -> Unit) {
    val density = LocalDensity.current
    val trackWidthDp = 280.dp
    val thumbSizeDp = 56.dp
    val paddingDp = 4.dp
    val maxOffsetPx = with(density) { (trackWidthDp - thumbSizeDp - paddingDp * 2).toPx().coerceAtLeast(1f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val colors = MaterialTheme.colorScheme

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .semantics { onClick(label = strings.releaseToStop) { onDismiss(); true } }
                .width(trackWidthDp)
                .height(64.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(colors.primaryContainer)
                .padding(paddingDp)
        ) {
            Text(
                text = if (dragOffsetPx >= maxOffsetPx * 0.78f) strings.releaseToStop else strings.slideToStop,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                modifier = Modifier.align(Alignment.Center)
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
                    .size(thumbSizeDp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.primary)
                    .pointerInput(maxOffsetPx) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (dragOffsetPx >= maxOffsetPx * 0.78f) {
                                    dragOffsetPx = maxOffsetPx
                                    onDismiss()
                                } else {
                                    dragOffsetPx = 0f
                                }
                            },
                            onDragCancel = { dragOffsetPx = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxOffsetPx)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

private fun LocalTime.formatWithColon(is24: Boolean): String = format(java.time.format.DateTimeFormatter.ofPattern(if(is24) "HH:mm" else "h:mm a", java.util.Locale.ENGLISH))
