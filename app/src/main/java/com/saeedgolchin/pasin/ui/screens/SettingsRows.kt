package com.saeedgolchin.pasin.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SettingsLink(label:String,value:String="",icon:ImageVector?=null,onClick:()->Unit) {
    val c=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onClick).heightIn(min=48.dp).padding(vertical=9.dp),
        verticalAlignment=Alignment.CenterVertically) {
        if(icon!=null){Icon(icon,null,Modifier.size(20.dp),tint=c.onSurfaceVariant);Spacer(Modifier.width(13.dp))}
        Text(label,Modifier.weight(1f),fontSize=14.sp)
        if(value.isNotBlank()){Spacer(Modifier.width(8.dp));Text(value,fontSize=12.sp,color=c.onSurfaceVariant,
            maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.widthIn(max=140.dp))}
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight,null,Modifier.size(18.dp),tint=c.onSurfaceVariant)
    }
    HorizontalDivider(thickness=.5.dp,color=c.outlineVariant)
}

@Composable
internal fun DisclosureRow(label:String,expanded:Boolean,onToggle:()->Unit,fa:Boolean,icon:ImageVector?=null,value:String="") {
    val c=MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if(expanded)180f else 0f,tween(220,easing=FastOutSlowInEasing),label="disclosure")
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onToggle)
        .semantics{stateDescription=if(expanded)tr(fa,"Expanded","باز")else tr(fa,"Collapsed","بسته")}
        .heightIn(min=48.dp).padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
        if(icon!=null){Icon(icon,null,Modifier.size(20.dp),tint=c.onSurfaceVariant);Spacer(Modifier.width(13.dp))}
        Text(label,Modifier.weight(1f),fontSize=14.sp,fontWeight=if(expanded)FontWeight.Medium else FontWeight.Normal)
        if(value.isNotBlank()){Text(value,fontSize=12.sp,color=c.onSurfaceVariant);Spacer(Modifier.width(8.dp))}
        Icon(Icons.Rounded.ExpandMore,null,Modifier.size(20.dp).rotate(rotation),tint=c.onSurfaceVariant)
    }
    HorizontalDivider(thickness=.5.dp,color=c.outlineVariant)
}

@Composable
internal fun RevealSection(expanded:Boolean,content:@Composable ColumnScope.()->Unit) {
    AnimatedVisibility(visible=expanded,
        enter=expandVertically(tween(250,easing=FastOutSlowInEasing),expandFrom=Alignment.Top)+fadeIn(tween(160)),
        exit=shrinkVertically(tween(220,easing=FastOutSlowInEasing),shrinkTowards=Alignment.Top)+fadeOut(tween(120))) {
        Column(Modifier.fillMaxWidth(),content=content)
    }
}
