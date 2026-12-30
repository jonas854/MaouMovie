package com.jonas.maomovie

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.staticCompositionLocalOf

/** `true` quando o app está rodando em Android TV / Google TV / leanback. */
val LocalIsTelevision = staticCompositionLocalOf { false }

/**
 * Detecção de ambiente TV:
 * - `Configuration.UI_MODE_TYPE_TELEVISION`;
 * - feature `android.software.leanback` / `android.software.leanback_only` / TV;
 * - tela grande (>= 600dp) sem touchscreen/faketouch.
 */
fun isTelevisionDevice(context: Context): Boolean {
    val pm = context.packageManager
    val config = context.resources.configuration
    val uiModeTv = (config.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
        Configuration.UI_MODE_TYPE_TELEVISION
    val leanback = runCatching {
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            pm.hasSystemFeature("android.software.leanback_only") ||
            pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
    }.getOrDefault(false)
    val hasTouch = runCatching {
        pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) ||
            pm.hasSystemFeature(PackageManager.FEATURE_FAKETOUCH)
    }.getOrDefault(true)
    val largeScreen = config.smallestScreenWidthDp >= 600
    val result = uiModeTv || leanback || (largeScreen && !hasTouch)
    // Loga os sinais apenas em debug para facilitar o diagnóstico via logcat.
    DebugLog.d(
        "Tv",
        "tv_detect uiModeTv=$uiModeTv leanback=$leanback large=$largeScreen " +
            "touch=$hasTouch -> isTv=$result",
    )
    return result
}
