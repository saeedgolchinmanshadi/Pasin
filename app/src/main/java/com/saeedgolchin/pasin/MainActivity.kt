package com.saeedgolchin.pasin

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.lifecycleScope
import com.saeedgolchin.pasin.alarm.AlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import com.saeedgolchin.pasin.ui.theme.applyPasinSystemBars
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import com.saeedgolchin.pasin.ui.locale.AppThemeMode
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saeedgolchin.pasin.ui.locale.AppLanguage
import com.saeedgolchin.pasin.ui.screens.PasinScreen
import com.saeedgolchin.pasin.ui.screens.PasinViewModel
import com.saeedgolchin.pasin.ui.theme.PasinTheme

class MainActivity : ComponentActivity() {

    private val notificationRequestFinished=mutableStateOf(false)
    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { notificationRequestFinished.value=true }

    private fun requestNotifications(fromUser:Boolean=false) {
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            if(fromUser && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                openNotificationSettings()
            } else notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            notificationRequestFinished.value=true
            if(fromUser)openNotificationSettings()
        }
    }

    private fun openNotificationSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName)) }
    }

    private var lastExactPermission:Boolean?=null
    private var lastNotificationPermission:Boolean?=null

    override fun onResume() {
        super.onResume()
        val exact=AlarmScheduler.canScheduleExact(this)
        val notifications=getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
        val restore=(lastExactPermission==false&&exact)||(lastNotificationPermission==false&&notifications)
        lastExactPermission=exact
        lastNotificationPermission=notifications
        if(restore)lifecycleScope.launch(Dispatchers.IO){AlarmScheduler.restoreAll(applicationContext)}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyPasinSystemBars(window, (applicationContext as PasinApp).preferences.getThemeMode())

        requestNotifications()

        lifecycleScope.launch(Dispatchers.IO) { AlarmScheduler.restoreAll(applicationContext) }

        setContent {
            val vm: PasinViewModel = viewModel()
            val language by vm.language.collectAsState()
            val themeMode by vm.themeMode.collectAsState()
            val layoutDirection = if (language == AppLanguage.FA) LayoutDirection.Rtl else LayoutDirection.Ltr

            SideEffect { applyPasinSystemBars(window, themeMode) }
            PasinTheme(themeMode = themeMode) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    PasinScreen(
                        viewModel = vm,
                        permissionSetupReady=notificationRequestFinished.value,
                        onRequestNotifications={requestNotifications(true)},
                        onRequestExactAlarmSettings = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                try {
                                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                                } catch (_: Exception) {
                                    com.saeedgolchin.pasin.ui.screens.openAlarmSetting(this@MainActivity,
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName")))
                                }
                            }
                        }
                    )
                }
                }
            }
        }
    }
}
