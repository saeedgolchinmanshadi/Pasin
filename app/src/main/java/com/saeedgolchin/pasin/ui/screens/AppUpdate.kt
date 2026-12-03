package com.saeedgolchin.pasin.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.content.pm.PackageInfoCompat
import com.farsitel.bazaar.updater.BazaarUpdater
import com.farsitel.bazaar.updater.NewVersionState
import com.saeedgolchin.pasin.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal fun installedVersion(context:Context):String =
    runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName,0).versionName
    }.getOrNull().orEmpty().ifBlank{"—"}

internal enum class UpdateStore(val appId:String,val scheme:String,val site:String,val channel:String) {
    BAZAAR("com.farsitel.bazaar","bazaar","https://cafebazaar.ir/app/","bazaar"),
    MYKET("ir.mservices.market","myket","https://myket.ir/app/","myket"),
    PLAY("com.android.vending","market","https://play.google.com/store/apps/details?id=","play");
    fun detailUri(packageName:String)= "$scheme://details?id="+packageName
    fun webUri(packageName:String)=site+packageName
    companion object { fun fromInstaller(id:String?)=entries.firstOrNull{it.appId==id} }
}
internal enum class UpdateState { UNKNOWN, CHECKING, CURRENT, AVAILABLE }
internal data class UpdateOffer(val state:UpdateState=UpdateState.UNKNOWN,val store:UpdateStore?=null,
    val downloaded:Boolean=false,val version:String?=null,val url:String?=null)

internal fun installedStore(context:Context):UpdateStore? {
    val source=runCatching {
        if(Build.VERSION.SDK_INT>=30) context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(context.packageName)
        }
    }.getOrNull()
    return UpdateStore.fromInstaller(source)
}
private fun hasBazaar(context:Context)=runCatching{
    @Suppress("DEPRECATION")
    context.packageManager.getPackageInfo(UpdateStore.BAZAAR.appId,0)
}.isSuccess

/** An optional HTTPS feed is maintained by the publisher. Never infer availability
 * from the local build number or from a store page that may not be published yet. */
internal fun parseUpdateFeed(json:JSONObject,packageName:String,localCode:Long,store:UpdateStore?,feedUrl:String):UpdateOffer {
    if(json.optString("package")!=packageName)return UpdateOffer()
    val channel=json.optJSONObject("channels")?.optJSONObject(store?.channel?:"direct")?:return UpdateOffer()
    val code=channel.optLong("versionCode",-1)
    if(code<=0)return UpdateOffer()
    if(code<=localCode)return UpdateOffer(UpdateState.CURRENT,store)
    val version=channel.optString("versionName").takeIf{it.isNotBlank()}?:return UpdateOffer()
    val uri=channel.optString("url")
    if(store==null) {
        val link=runCatching{URL(uri)}.getOrNull()?:return UpdateOffer()
        val feed=runCatching{URL(feedUrl)}.getOrNull()?:return UpdateOffer()
        if(link.protocol!="https" || !link.host.equals(feed.host,true) || link.userInfo!=null || link.port!=feed.port)return UpdateOffer()
    }
    return UpdateOffer(UpdateState.AVAILABLE,store,version=version,url=if(store==null)uri else null)
}
private suspend fun publisherOffer(context:Context,store:UpdateStore?):UpdateOffer = withContext(Dispatchers.IO) {
    val endpoint=BuildConfig.PASIN_UPDATE_FEED_URL
    if(!endpoint.startsWith("https://"))return@withContext UpdateOffer()
    runCatching {
        val connection=URL(endpoint).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout=4000;connection.readTimeout=4000
            connection.instanceFollowRedirects=false
            connection.setRequestProperty("Accept","application/json")
            if(connection.responseCode!=200)return@runCatching UpdateOffer()
            val bytes=connection.inputStream.use{it.readNBytesCompat(32769)}
            if(bytes.size>32768)return@runCatching UpdateOffer()
            @Suppress("DEPRECATION")
            val local=PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName,0))
            parseUpdateFeed(JSONObject(bytes.toString(Charsets.UTF_8)),context.packageName,local,store,endpoint)
        }finally{connection.disconnect()}
    }.getOrDefault(UpdateOffer())
}
private fun java.io.InputStream.readNBytesCompat(max:Int):ByteArray {
    val out=java.io.ByteArrayOutputStream()
    val buffer=ByteArray(4096)
    while(out.size()<max){
        val n=read(buffer,0,minOf(buffer.size,max-out.size()))
        if(n<=0)break
        out.write(buffer,0,n)
    }
    return out.toByteArray()
}

internal suspend fun checkForUpdate(context:Context):UpdateOffer {
    val source=installedStore(context)
    // Never switch a store-managed install to another store automatically.
    if((source==UpdateStore.BAZAAR || source==null)&&hasBazaar(context)) {
        val offer=withTimeoutOrNull(7000L){
            suspendCancellableCoroutine<UpdateOffer>{ continuation ->
                runCatching{
                    BazaarUpdater.getNewVersionState(context){ result ->
                        val state=when(result.getState()){
                            NewVersionState.NEW_VERSION_AVAILABLE->UpdateOffer(UpdateState.AVAILABLE,UpdateStore.BAZAAR)
                            NewVersionState.NEW_VERSION_DOWNLOADED->UpdateOffer(UpdateState.AVAILABLE,UpdateStore.BAZAAR,downloaded=true)
                            NewVersionState.NO_NEW_VERSION->UpdateOffer(UpdateState.CURRENT,UpdateStore.BAZAAR)
                            else->UpdateOffer()
                        }
                        if(continuation.isActive)continuation.resume(state)
                    }
                }.onFailure{if(continuation.isActive)continuation.resume(UpdateOffer())}
            }
        }?:UpdateOffer()
        if(offer.state!=UpdateState.UNKNOWN)return offer
    }
    return publisherOffer(context,source)
}
internal fun launchUpdate(context:Context,offer:UpdateOffer,fa:Boolean) {
    if(offer.state!=UpdateState.AVAILABLE)return
    val error={Toast.makeText(context,tr(fa,"Update could not open","به‌روزرسانی باز نشد"),Toast.LENGTH_LONG).show()}
    if(offer.store==UpdateStore.BAZAAR && hasBazaar(context)) {
        runCatching {
            if(offer.downloaded)BazaarUpdater.installDownloadedUpdate(context){result->
                if(!result.isSuccess())runCatching{BazaarUpdater.updateApplication(context)}.onFailure{error()}
            } else BazaarUpdater.updateApplication(context)
        }.onFailure{error()}
        return
    }
    val store=offer.store
    if(store!=null){
        val pkg=context.packageName
        for(link in listOf(store.detailUri(pkg),"market://details?id=$pkg")) {
            if(runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(link)).setPackage(store.appId))}.isSuccess)return
        }
        if(runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(store.webUri(pkg))))}.isSuccess)return
    }else if(offer.url!=null && runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(offer.url)))}.isSuccess)return
    error()
}
