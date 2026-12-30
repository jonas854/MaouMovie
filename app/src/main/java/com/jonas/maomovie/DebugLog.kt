package com.jonas.maomovie

import android.util.Log
import java.net.URL

/**
 * Logs de diagnóstico para `adb logcat` (somente em builds debug; em release
 * ficam desligados e são removidos pelo R8 via `proguard-rules.pro`).
 *
 * Tags estáveis (filtráveis por prefixo):
 *   MaouMovieApp, MaouMovieTv, MaouMoviePlayer, MaouMovieSource,
 *   MaouMovieUpdate, MaouMovieBackup, MaouMovieCache
 *
 * Nunca registre URLs completas, tokens ou dados pessoais aqui: use [hostOf]
 * quando precisar identificar a origem.
 */
object DebugLog {
    const val TAG_PREFIX = "MaouMovie"
    val enabled: Boolean get() = BuildConfig.DEBUG

    fun d(category: String, message: String) {
        if (!enabled) return
        runCatching { Log.d(TAG_PREFIX + category, message) }
    }

    fun i(category: String, message: String) {
        if (!enabled) return
        runCatching { Log.i(TAG_PREFIX + category, message) }
    }

    fun w(category: String, message: String) {
        if (!enabled) return
        runCatching { Log.w(TAG_PREFIX + category, message) }
    }

    fun hostOf(url: String): String =
        runCatching { URL(url).host.lowercase() }.getOrDefault("?")
}
