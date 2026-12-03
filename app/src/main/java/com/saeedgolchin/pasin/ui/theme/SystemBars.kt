package com.saeedgolchin.pasin.ui.theme

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.Window
import androidx.core.view.WindowCompat
import com.saeedgolchin.pasin.ui.locale.AppThemeMode

@Suppress("DEPRECATION")
fun applyPasinSystemBars(window: Window, mode: AppThemeMode) {
    val light = mode == AppThemeMode.LIGHT
    val background = if (light) Color.WHITE else Color.rgb(10, 10, 10)
    // Let the same app surface paint behind both system bars.
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.setBackgroundDrawable(ColorDrawable(background))
    window.statusBarColor = Color.TRANSPARENT
    window.navigationBarColor = if (Build.VERSION.SDK_INT < 27 && light) Color.BLACK else Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
    }
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = light
        isAppearanceLightNavigationBars = light
    }
}
