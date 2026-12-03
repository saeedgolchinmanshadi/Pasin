package com.saeedgolchin.pasin.alarm

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
internal fun ExtraStopControl(method:String,fa:Boolean,onStop:()->Unit) {
    val context=LocalContext.current
    val c=MaterialTheme.colorScheme
    val stop by rememberUpdatedState(onStop)
    val title=if(fa)"خاموش کردن"else "Turn off"
    var fallback by remember(method){mutableStateOf(false)}
    if(fallback) AlertDialog(onDismissRequest={fallback=false},title={Text(title)},
        text={Text(if(fa)"زنگ بدون انجام تمرین خاموش شود؟"else "Stop without completing the challenge?")},
        confirmButton={TextButton(onClick={fallback=false;stop()}){Text(title)}},
        dismissButton={TextButton(onClick={fallback=false}){Text(if(fa)"لغو"else "Cancel")}})
    when(method) {
        "tap"->Button(onClick=onStop,modifier=Modifier.fillMaxWidth().height(64.dp),shape=RoundedCornerShape(32.dp)) {
            Icon(Icons.Rounded.AlarmOff,null,Modifier.size(24.dp));Spacer(Modifier.width(10.dp));Text(title,fontSize=18.sp)
        }
        "hold"-> {
            var progress by remember{mutableFloatStateOf(0f)}
            val hint=if(fa)"۲ ثانیه نگه دارید"else "Hold for 2 seconds"
            Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(32.dp)).background(c.primaryContainer)
                .semantics{contentDescription=hint;onClick(label=hint){fallback=true;true}}
                .pointerInput(Unit) {
                    detectTapGestures(onPress={
                        coroutineScope {
                            val start=SystemClock.elapsedRealtime()
                            val job=launch {
                                while(true) {
                                    progress=((SystemClock.elapsedRealtime()-start)/2000f).coerceIn(0f,1f)
                                    if(progress>=1f){stop();break}
                                    delay(30)
                                }
                            }
                            tryAwaitRelease()
                            job.cancel()
                            progress=0f
                        }
                    })
                }) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(c.primary.copy(alpha=.18f)))
                Text(hint,Modifier.align(Alignment.Center),fontSize=16.sp,fontWeight=FontWeight.Medium)
            }
        }
        "math"-> {
            val a=remember{Random.nextInt(2,10)}
            val b=remember{Random.nextInt(2,10)}
            val choices=remember{listOf(a+b,a+b+1,a+b-1).shuffled()}
            var incorrect by remember{mutableStateOf(false)}
            Text(if(fa)"جواب درست را لمس کنید"else "Tap the correct answer",fontSize=13.sp,color=c.onSurfaceVariant)
            Text("$a + $b = ?",fontSize=28.sp,fontWeight=FontWeight.Light,modifier=Modifier.padding(vertical=8.dp))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                choices.forEach{n->OutlinedButton(onClick={if(n==a+b)stop() else incorrect=true},
                    modifier=Modifier.weight(1f).heightIn(min=52.dp)){Text(n.toString(),fontSize=20.sp)}}
            }
            if(incorrect)Text(if(fa)"دوباره امتحان کنید"else "Try again",fontSize=12.sp,color=c.error)
        }
        "memory"-> {
            val target=remember{(1..9).shuffled().take(3)}
            var shown by remember{mutableStateOf(true)}
            var entered by remember{mutableStateOf(emptyList<Int>())}
            var wrong by remember{mutableStateOf(false)}
            LaunchedEffect(shown){if(shown){delay(2500);shown=false}}
            Text(if(shown){if(fa)"این سه عدد را به خاطر بسپارید"else "Remember these three numbers"}
                else if(fa)"عددها را به همان ترتیب لمس کنید"else "Tap the numbers in order",fontSize=13.sp,color=c.onSurfaceVariant)
            if(shown)Text(target.joinToString("   "),fontSize=30.sp,modifier=Modifier.padding(20.dp))
            else {
                Text(entered.joinToString("   ")+ "   •".repeat(3-entered.size),fontSize=22.sp,modifier=Modifier.padding(6.dp))
                for(row in (1..9).chunked(3))Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    row.forEach{n->OutlinedButton(onClick={
                        if(entered.size>=target.size)return@OutlinedButton
                        if(n==target[entered.size]){
                            entered=entered+n;wrong=false
                            if(entered.size==3)stop()
                        }else {entered=emptyList();wrong=true;shown=true}
                    },modifier=Modifier.weight(1f).heightIn(min=46.dp)){Text(n.toString(),fontSize=18.sp)}}
                }
            }
            if(wrong)Text(if(fa)"دوباره نگاه کنید"else "Try again",fontSize=12.sp,color=c.error)
        }
        "shake"-> {
            val manager=remember{context.getSystemService(Context.SENSOR_SERVICE) as SensorManager}
            val sensor=remember{manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)}
            var count by remember{mutableIntStateOf(0)}
            var available by remember{mutableStateOf(sensor!=null)}
            DisposableEffect(sensor) {
                val listener=object:SensorEventListener {
                    var previous=0L
                    override fun onAccuracyChanged(s:Sensor?,accuracy:Int){}
                    override fun onSensorChanged(event:SensorEvent) {
                        val (x,y,z)=event.values
                        val force=sqrt(x*x+y*y+z*z)/SensorManager.GRAVITY_EARTH
                        val now=SystemClock.elapsedRealtime()
                        if(force>1.8f&&now-previous>400&&count<5){previous=now;count++;if(count==5)stop()}
                    }
                }
                if(sensor!=null)available=manager.registerListener(listener,sensor,SensorManager.SENSOR_DELAY_GAME)
                onDispose{manager.unregisterListener(listener)}
            }
            if(available) {
                Icon(Icons.Rounded.Vibration,null,Modifier.size(35.dp),tint=c.onSurfaceVariant)
                Text(if(fa)"گوشی را ۵ بار تکان دهید"else "Shake your phone 5 times",fontSize=14.sp)
                Text("$count / 5",fontSize=28.sp,fontWeight=FontWeight.Light)
                LinearProgressIndicator(progress={count/5f},modifier=Modifier.fillMaxWidth().padding(vertical=10.dp))
            } else Text(if(fa)"حسگر حرکت در دسترس نیست"else "Motion sensor unavailable",fontSize=14.sp,color=c.onSurfaceVariant)
        }
    }
    if(method!="tap")TextButton(onClick={fallback=true}) {
        Text(if(fa)"توقف بدون تمرین"else "Stop without challenge",fontSize=12.sp,color=c.onSurfaceVariant)
    }
}
