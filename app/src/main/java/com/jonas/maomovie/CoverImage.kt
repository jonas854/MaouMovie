package com.jonas.maomovie

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

// Capa leve sem Coil: baixa o bitmap uma vez e guarda em memória (LRU com limite).
object CoverCache {
    private val cache = object : android.util.LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(url: String): Bitmap? = cache.get(url)
    fun put(url: String, bmp: Bitmap?) {
        if (bmp != null) cache.put(url, bmp)
    }
    fun clear() {
        cache.evictAll()
    }
}

/** Decodifica reduzindo a maior dimensão p/ [maxDim] (capa em tela cheia ~1200px basta). */
private fun decodeSampled(bytes: ByteArray, maxDim: Int = 1200): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    var w = bounds.outWidth
    var h = bounds.outHeight
    while (maxOf(w, h) / 2 >= maxDim) {
        w /= 2
        h /= 2
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

@Composable
fun CoverImage(url: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state = produceState<Bitmap?>(initialValue = url?.let { CoverCache.get(it) }, url) {
        if (url.isNullOrBlank()) {
            value = null
        } else {
            value = withContext(Dispatchers.IO) {
                CoverCache.get(url) ?: run {
                    val diskBytes = CacheStore.loadCoverBytes(context, url)
                    val diskBmp = diskBytes?.let { decodeSampled(it) }
                    val bmp = diskBmp ?: run {
                        val downloaded = runCatching {
                            val c = UrlPolicy.openHttpsConnection(
                                rawUrl = url,
                                allowedHosts = null,
                                resolveDns = true,
                                connectTimeoutMs = 10_000,
                                readTimeoutMs = 15_000,
                            ) { conn ->
                                conn.setRequestProperty(
                                    "User-Agent",
                                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:109.0) Gecko/20100101 Firefox/121.0",
                                )
                            }
                            try {
                                val declared = c.contentLengthLong
                                if (declared > UrlPolicy.MAX_COVER_BYTES) {
                                    throw IOException("Imagem maior que o limite permitido.")
                                }
                                val code = c.responseCode
                                if (code !in 200..299) throw IOException("HTTP $code")
                                c.inputStream.use {
                                    UrlPolicy.readBytesLimited(it, UrlPolicy.MAX_COVER_BYTES)
                                }
                            } finally {
                                c.disconnect()
                            }
                        }.onFailure {
                            DebugLog.w("Cache", "cover_blocked_or_failed host=${DebugLog.hostOf(url)}")
                        }.getOrNull()
                        val decoded = downloaded?.let { decodeSampled(it) }
                        if (decoded != null && downloaded != null) {
                            CacheStore.saveCoverBytes(context, url, downloaded)
                        }
                        decoded
                    }
                    CoverCache.put(url, bmp)
                    bmp
                }
            }
        }
    }
    val bmp = state.value
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        // Placeholder neutro: sem texto "?" piscando em cada capa durante o load.
        Box(
            modifier = modifier.background(
                androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant,
            ),
        )
    }
}

@Composable
fun CoverThumb(url: String?) {
    CoverImage(url, modifier = Modifier.size(56.dp))
}
