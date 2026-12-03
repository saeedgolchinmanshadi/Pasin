package com.saeedgolchin.pasin.alarm

import java.util.Locale

/** Classifies vendor settings, not the availability or grant state of private permissions. */
enum class AlarmDeviceProfile(val label:String,val vendorReview:Boolean) {
    XIAOMI("Xiaomi / Redmi / POCO",true),
    SAMSUNG("Samsung",true),
    HUAWEI("Huawei / Honor",true),
    COLOROS("OPPO / realme / OnePlus",true),
    VIVO("vivo / iQOO",true),
    TRANSSION("TECNO / Infinix / itel",true),
    ASUS("ASUS",true),
    MEIZU("Meizu",true),
    LENOVO("Motorola / Lenovo",true),
    SONY("Sony",true),
    STOCK("Android",false),
    OTHER("Android",true);

    companion object {
        fun detect(manufacturer:String?,brand:String?):AlarmDeviceProfile {
            val names=listOfNotNull(manufacturer,brand).map{it.trim().lowercase(Locale.ROOT)}
            fun matches(vararg keys:String)=names.any{n->keys.any{k->n==k||n.startsWith("$k ")||n.startsWith("$k-")}}
            return when {
                matches("xiaomi","redmi","poco","blackshark","black shark")->XIAOMI
                matches("samsung")->SAMSUNG
                matches("huawei","honor")->HUAWEI
                matches("oppo","realme","oneplus","oplus")->COLOROS
                matches("vivo","iqoo")->VIVO
                matches("tecno","infinix","itel","transsion")->TRANSSION
                matches("asus","rog")->ASUS
                matches("meizu")->MEIZU
                matches("motorola","lenovo")->LENOVO
                matches("sony","sony ericsson")->SONY
                matches("google","pixel","nothing","hmd","nokia","fairphone","aosp","android")->STOCK
                else->OTHER
            }
        }
    }
}
