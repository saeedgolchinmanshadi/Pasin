package com.saeedgolchin.pasin

import com.saeedgolchin.pasin.alarm.AlarmDeviceProfile
import com.saeedgolchin.pasin.alarm.AlarmDeviceProfile.*
import org.junit.Assert.*
import org.junit.Test

class AlarmDeviceProfileTest {
    @Test fun xiaomiAliases() {
        for(name in listOf("Xiaomi","Redmi","POCO","Black Shark"))
            assertEquals(XIAOMI,AlarmDeviceProfile.detect("unknown",name))
    }
    @Test fun samsung() { assertEquals(SAMSUNG,AlarmDeviceProfile.detect("SAMSUNG","samsung")) }
    @Test fun huaweiAndHonor() {
        for(name in listOf("Huawei","HONOR"))assertEquals(HUAWEI,AlarmDeviceProfile.detect(name,null))
    }
    @Test fun colorOsAliases() {
        for(name in listOf("OPPO","realme","OnePlus","OPLUS"))assertEquals(COLOROS,AlarmDeviceProfile.detect(name,null))
    }
    @Test fun vivoAliases() {
        for(name in listOf("vivo","iQOO"))assertEquals(VIVO,AlarmDeviceProfile.detect(null,name))
    }
    @Test fun transsionAliases() {
        for(name in listOf("TECNO","Infinix","itel","Transsion"))assertEquals(TRANSSION,AlarmDeviceProfile.detect(name,null))
    }
    @Test fun otherVendorProfiles() {
        for((name,expected) in listOf("ASUS" to ASUS,"ROG" to ASUS,"Meizu" to MEIZU,
            "Motorola" to LENOVO,"Lenovo" to LENOVO,"Sony" to SONY))assertEquals(expected,AlarmDeviceProfile.detect(name,null))
    }
    @Test fun stockProfiles() {
        for(name in listOf("Google","Pixel","Nothing","Nokia","HMD","Fairphone","AOSP"))
            assertEquals(STOCK,AlarmDeviceProfile.detect(name,null))
    }
    @Test fun unrecognizedGetsManualFallback() {
        assertEquals(OTHER,AlarmDeviceProfile.detect("unknown brand",null))
        assertEquals(OTHER,AlarmDeviceProfile.detect(null,null))
        assertTrue(OTHER.vendorReview)
        assertFalse(STOCK.vendorReview)
    }
    @Test fun brandCanOverrideGenericManufacturer() {
        assertEquals(XIAOMI,AlarmDeviceProfile.detect("Android","POCO"))
        assertEquals(COLOROS,AlarmDeviceProfile.detect("Android"," OnePlus "))
    }
}
