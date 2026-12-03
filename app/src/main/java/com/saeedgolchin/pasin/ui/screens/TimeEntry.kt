package com.saeedgolchin.pasin.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

private fun two(n:Int)=n.toString().padStart(2,'0')
private fun displayHour(hour:Int,is24:Boolean)=if(is24)hour else (hour%12).let{if(it==0)12 else it}
private fun absoluteHour(hour:Int,is24:Boolean,pm:Boolean)=if(is24)hour else hour%12+if(pm)12 else 0
private fun t(fa:Boolean,en:String,local:String)=if(fa)local else en

@Composable
internal fun DigitalTimeEditor(
    hour:Int, minute:Int, is24:Boolean, fa:Boolean,
    onChange:(Int,Int)->Unit, onValidityChange:(Boolean)->Unit
) {
    var wheel by remember { mutableStateOf(true) }
    var openKeyboard by remember { mutableStateOf(false) }
    var pm by remember(is24){mutableStateOf(hour>=12)}
    val colors=MaterialTheme.colorScheme
    val keyboard=LocalSoftwareKeyboardController.current
    val focus=LocalFocusManager.current
    Column(Modifier.fillMaxWidth().padding(top=6.dp,bottom=0.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellWidth=when { !is24 && maxWidth<270.dp->70.dp;maxWidth<230.dp->82.dp;else->94.dp }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                if(wheel) {
                    val currentChange by rememberUpdatedState(onChange)
                    WheelNumber(displayHour(hour,is24),if(is24)0 else 1,if(is24)23 else 12,t(fa,"Hour","ساعت"),cellWidth) {
                        currentChange(absoluteHour(it,is24,pm),minute)
                    }
                    Text(":",fontSize=34.sp,fontWeight=FontWeight.Light,modifier=Modifier.padding(horizontal=7.dp).padding(bottom=18.dp))
                    WheelNumber(minute,0,59,t(fa,"Minute","دقیقه"),cellWidth) { currentChange(hour,it) }
                    LaunchedEffect(Unit){onValidityChange(true)}
                } else {
                    val hourFocus=remember{FocusRequester()}
                    val minuteFocus=remember{FocusRequester()}
                    LaunchedEffect(Unit) {
                        if(openKeyboard) {
                            hourFocus.requestFocus()
                            keyboard?.show()
                            openKeyboard=false
                        }
                    }
                    var h by remember(is24){mutableStateOf(TextFieldValue(two(displayHour(hour,is24))))}
                    var m by remember(is24){mutableStateOf(TextFieldValue(two(minute)))}
                    var hFocused by remember{mutableStateOf(false)}
                    var mFocused by remember{mutableStateOf(false)}
                    val hv=h.text.toIntOrNull()
                    val mv=m.text.toIntOrNull()
                    val hOk=hv!=null && hv in (if(is24)0..23 else 1..12)
                    val mOk=mv!=null && mv in 0..59
                    LaunchedEffect(h.text,m.text,pm) {
                        onValidityChange(hOk&&mOk)
                        if(hOk&&mOk)onChange(absoluteHour(hv!!,is24,pm),mv!!)
                    }
                    fun normalize(v:TextFieldValue):TextFieldValue {
                        val digits=v.text.mapNotNull{it.digitToIntOrNull()?.toString()}.joinToString("").take(2)
                        return if(digits==v.text)v else TextFieldValue(digits,TextRange(digits.length))
                    }
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        NumberInput(h,{value->
                            h=normalize(value)
                            val n=h.text.toIntOrNull()
                            if(hFocused&&h.text.length==2&&n!=null&&n in (if(is24)0..23 else 1..12))minuteFocus.requestFocus()
                        },hOk,hFocused,t(fa,"Hour","ساعت"),hourFocus,cellWidth,ImeAction.Next,{minuteFocus.requestFocus()}) {
                            if(it&&!hFocused)h=h.copy(selection=TextRange(0,h.text.length))
                            else if(!it&&hFocused&&hOk)h=TextFieldValue(two(hv!!))
                            hFocused=it
                        }
                        Text(t(fa,"Hour","ساعت"),fontSize=11.sp,color=colors.onSurfaceVariant)
                    }
                    Text(":",fontSize=34.sp,fontWeight=FontWeight.Light,modifier=Modifier.padding(horizontal=9.dp).padding(bottom=15.dp))
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        NumberInput(m,{m=normalize(it)},mOk,mFocused,t(fa,"Minute","دقیقه"),minuteFocus,cellWidth,ImeAction.Done,{focus.clearFocus();keyboard?.hide()}) {
                            if(it&&!mFocused)m=m.copy(selection=TextRange(0,m.text.length))
                            else if(!it&&mFocused&&mOk)m=TextFieldValue(two(mv!!))
                            mFocused=it
                        }
                        Text(t(fa,"Minute","دقیقه"),fontSize=11.sp,color=colors.onSurfaceVariant)
                    }
                }
                if(!is24) Column(Modifier.padding(start=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    listOf(false,true).forEach { isPm ->
                        Box(Modifier.clip(CircleShape).background(if(pm==isPm)colors.primary else colors.surfaceVariant)
                            .clickable{
                                pm=isPm
                                if(wheel)onChange(absoluteHour(displayHour(hour,false),false,pm),minute)
                            }.padding(horizontal=10.dp,vertical=9.dp),contentAlignment=Alignment.Center){
                            Text(if(isPm)"PM" else "AM",fontSize=11.sp,color=if(pm==isPm)colors.onPrimary else colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        }
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            IconButton(onClick={
                focus.clearFocus();keyboard?.hide();openKeyboard=wheel;wheel=!wheel
            },modifier=Modifier.align(Alignment.CenterEnd).size(48.dp)) {
                Icon(if(wheel)Icons.Rounded.Keyboard else Icons.Rounded.UnfoldMore,
                    if(wheel)t(fa,"Type time","ورود عددی")else t(fa,"Scroll time","انتخاب اسکرولی"),
                    modifier=Modifier.size(18.dp),tint=colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun NumberInput(value:TextFieldValue,onChange:(TextFieldValue)->Unit,valid:Boolean,focused:Boolean,label:String,
    requester:FocusRequester,width:Dp,ime:ImeAction,onDone:()->Unit,onFocus:(Boolean)->Unit) {
    val c=MaterialTheme.colorScheme
    BasicTextField(value=value,onValueChange=onChange,singleLine=true,
        modifier=Modifier.width(width).height(76.dp).clip(RoundedCornerShape(16.dp))
            .background(c.surfaceVariant).focusRequester(requester).onFocusChanged{onFocus(it.isFocused)}
            .semantics{contentDescription=label},
        textStyle=TextStyle(color=if(valid)c.onSurface else c.error,fontSize=43.sp,fontWeight=FontWeight.Light,textAlign=TextAlign.Center,fontFeatureSettings="tnum"),
        cursorBrush=SolidColor(c.primary),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number,imeAction=ime),
        keyboardActions=KeyboardActions(onNext={onDone()},onDone={onDone()}),
        decorationBox={inner->
            Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                inner()
                if(focused)Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.7f).height(2.dp).background(if(valid)c.primary else c.error))
            }
        })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WheelNumber(value:Int,min:Int,max:Int,label:String,width:Dp,onChange:(Int)->Unit) {
    val c=MaterialTheme.colorScheme
    val count=max-min+1
    val state=rememberLazyListState(count*50+(value-min)-1)
    val currentChange by rememberUpdatedState(onChange)
    val selected by remember {
        derivedStateOf {
            val info=state.layoutInfo
            val center=(info.viewportStartOffset+info.viewportEndOffset)/2
            info.visibleItemsInfo.minByOrNull{abs(it.offset+it.size/2-center)}?.index ?: (state.firstVisibleItemIndex+1)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow{selected%count+min}.distinctUntilChanged().collect{currentChange(it)}
    }
    val scope=rememberCoroutineScope()
    Column(horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.width(width).height(144.dp).clip(RoundedCornerShape(16.dp)).semantics{contentDescription=label}) {
            Box(Modifier.align(Alignment.Center).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceVariant))
            LazyColumn(state=state,flingBehavior=rememberSnapFlingBehavior(lazyListState=state),
                modifier=Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
                items(count*100) { index ->
                    Box(Modifier.fillMaxWidth().height(48.dp).clickable{
                        currentChange(index%count+min)
                        scope.launch{state.animateScrollToItem((index-1).coerceAtLeast(0))}
                    },contentAlignment=Alignment.Center) {
                        Text(two(index%count+min),fontSize=if(index==selected)35.sp else 25.sp,fontWeight=FontWeight.Light,
                            color=if(index==selected)c.onSurface else c.onSurfaceVariant.copy(alpha=.52f))
                    }
                }
            }
        }
        Text(label,fontSize=11.sp,color=c.onSurfaceVariant)
    }
}
