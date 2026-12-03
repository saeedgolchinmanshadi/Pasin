package com.saeedgolchin.pasin
import com.saeedgolchin.pasin.ui.screens.UpdateStore
import org.junit.Assert.*
import org.junit.Test
class AppUpdateTest {
    private val id="com.saeedgolchin.pasin"
    @Test fun bazaarRoutes(){
        assertEquals("bazaar://details?id="+id,UpdateStore.BAZAAR.detailUri(id))
        assertEquals("https://cafebazaar.ir/app/"+id,UpdateStore.BAZAAR.webUri(id))
    }
    @Test fun myketRoutes(){
        assertEquals("myket://details?id="+id,UpdateStore.MYKET.detailUri(id))
        assertEquals("https://myket.ir/app/"+id,UpdateStore.MYKET.webUri(id))
    }
    @Test fun playRoutes(){
        assertEquals("market://details?id="+id,UpdateStore.PLAY.detailUri(id))
        assertEquals("https://play.google.com/store/apps/details?id="+id,UpdateStore.PLAY.webUri(id))
    }
    @Test fun installerSource(){
        assertEquals(UpdateStore.BAZAAR,UpdateStore.fromInstaller("com.farsitel.bazaar"))
        assertEquals(UpdateStore.MYKET,UpdateStore.fromInstaller("ir.mservices.market"))
        assertEquals(UpdateStore.PLAY,UpdateStore.fromInstaller("com.android.vending"))
        assertNull(UpdateStore.fromInstaller("com.android.packageinstaller"))
        assertNull(UpdateStore.fromInstaller(null))
    }
}
