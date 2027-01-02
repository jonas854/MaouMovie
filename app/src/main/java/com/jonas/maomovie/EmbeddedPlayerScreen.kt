package com.jonas.maomovie

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player as Media3Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.jonas.maomovie.source.AbyssResolver
import com.jonas.maomovie.source.AnimesFhdSource
import com.jonas.maomovie.source.SchemeRoutingDataSourceFactory
import com.jonas.maomovie.source.StreamOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy

private val PlayerPurple = Color(0xFF9D4EDD)
private val PlayerPurpleLight = Color(0xFFC77DFF)

// Overlay Compose das legendas: branco suave (#F4F4F6) com contorno preto
// sólido e nítido, sem fundo/cápsula e sem sombra borrada atrás das palavras.
private val SubtitleTextColor = Color(0xFFF4F4F6)
private val SubtitleOutlineColor = Color(0xFF000000)
private val SubtitleOutlineWidth = 4.dp
private val SubtitleOverlayTextStyle = TextStyle(
    color = SubtitleTextColor,
    fontSize = 19.sp,
    fontWeight = FontWeight.SemiBold,
    lineHeight = 25.sp,
    letterSpacing = 0.1.sp,
    textAlign = TextAlign.Center,
)

@Composable
private fun SubtitleLineText(
    text: String,
    maxWidth: Dp,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val maxWidthPx = with(density) { maxWidth.roundToPx() }
    val outlinePadding = 3.dp
    val outlinePaddingPx = with(density) { outlinePadding.toPx() }
    val layoutResult = remember(text, maxWidthPx, textMeasurer) {
        textMeasurer.measure(
            text = text,
            style = SubtitleOverlayTextStyle,
            constraints = Constraints(maxWidth = maxWidthPx),
        )
    }
    Canvas(
        modifier = Modifier.size(
            width = with(density) { layoutResult.size.width.toDp() } + outlinePadding * 2,
            height = with(density) { layoutResult.size.height.toDp() } + outlinePadding * 2,
        ),
    ) {
        val topLeft = Offset(outlinePaddingPx, outlinePaddingPx)
        drawText(
            textLayoutResult = layoutResult,
            color = SubtitleOutlineColor,
            topLeft = topLeft,
            drawStyle = Stroke(
                width = SubtitleOutlineWidth.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        drawText(
            textLayoutResult = layoutResult,
            color = SubtitleTextColor,
            topLeft = topLeft,
            drawStyle = Fill,
        )
    }
}

// Faixas bitmap (PGS/DVD etc.) não são parseáveis como texto: nesse caso o
// overlay fica inativo e o SubtitleView nativo assume como fallback.
private fun CueGroup.toOverlaySubtitleLines(): List<String> {
    if (cues.isEmpty()) return emptyList()
    val lines = ArrayList<String>()
    for (cue in cues) {
        if (cue.bitmap != null) return emptyList()
        val text = cue.text?.toString() ?: continue
        text.replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { lines += it }
    }
    return lines
}

private fun PlayerView.applySubtitleStyle() {
    subtitleView?.apply {
        setBackgroundColor(AndroidColor.TRANSPARENT)
        setStyle(
            CaptionStyleCompat(
                0xFFF4F4F6.toInt(),
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                AndroidColor.BLACK,
                Typeface.DEFAULT_BOLD,
            ),
        )
        // Fallback para faixas embutidas/ASS/SSA/bitmap quando não há Cues de
        // texto para o overlay Compose; sem fundo ou janela atrás do texto.
        setApplyEmbeddedStyles(false)
        setApplyEmbeddedFontSizes(false)
    }
    DebugLog.d("Player", "subtitle_style fallback_fg=#F4F4F6 fallback_bg=transparent edge=outline")
}

private val PauseVector: ImageVector by lazy {
    ImageVector.Builder("Pause", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(6f, 5f); lineTo(10f, 5f); lineTo(10f, 19f); lineTo(6f, 19f); close()
        }
        path(fill = SolidColor(Color.White)) {
            moveTo(14f, 5f); lineTo(18f, 5f); lineTo(18f, 19f); lineTo(14f, 19f); close()
        }
    }.build()
}

private val RotateVector: ImageVector by lazy {
    ImageVector.Builder("ScreenRotate", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(7f, 4f); lineTo(17f, 4f); lineTo(17f, 14f); lineTo(7f, 14f); close()
            moveTo(9f, 6f); lineTo(9f, 12f); lineTo(15f, 12f); lineTo(15f, 6f); close()
            moveTo(4f, 16f); lineTo(20f, 16f); lineTo(20f, 20f); lineTo(4f, 20f); close()
        }
    }.build()
}

private val PlayerSkipNextVector: ImageVector by lazy {
    ImageVector.Builder("SkipNextPlayer", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(6f, 4f); lineTo(16f, 12f); lineTo(6f, 20f); close()
        }
        path(fill = SolidColor(Color.White)) {
            moveTo(16f, 4f); lineTo(20f, 4f); lineTo(20f, 20f); lineTo(16f, 20f); close()
        }
    }.build()
}

private val BrightnessVector: ImageVector by lazy {
    ImageVector.Builder("Brightness", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 7f)
            arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 12f, 17f)
            arcTo(5f, 5f, 0f, isMoreThanHalf = false, isPositiveArc = true, 12f, 7f)
            close()
        }
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
        ) {
            moveTo(12f, 2f); lineTo(12f, 4.5f)
            moveTo(12f, 19.5f); lineTo(12f, 22f)
            moveTo(2f, 12f); lineTo(4.5f, 12f)
            moveTo(19.5f, 12f); lineTo(22f, 12f)
            moveTo(4.9f, 4.9f); lineTo(6.7f, 6.7f)
            moveTo(17.3f, 17.3f); lineTo(19.1f, 19.1f)
            moveTo(19.1f, 4.9f); lineTo(17.3f, 6.7f)
            moveTo(6.7f, 17.3f); lineTo(4.9f, 19.1f)
        }
    }.build()
}

private val VolumeVector: ImageVector by lazy {
    ImageVector.Builder("Volume", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(3f, 9f); lineTo(7f, 9f); lineTo(12f, 5f); lineTo(12f, 19f); lineTo(7f, 15f); lineTo(3f, 15f); close()
        }
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(15.5f, 8.5f); lineTo(17.2f, 10.2f); lineTo(17.2f, 13.8f); lineTo(15.5f, 15.5f)
            moveTo(18.5f, 6f); lineTo(21f, 8.5f); lineTo(21f, 15.5f); lineTo(18.5f, 18f)
        }
    }.build()
}

data class ActivePlayback(
    val target: PlayTarget,
    val option: StreamOption,
    val nextEpisode: AnimesFhdSource.EpisodeItem? = null,
    val episodeQueue: List<AnimesFhdSource.EpisodeItem> = emptyList(),
)

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun ensureCookieManager() {
    if (CookieHandler.getDefault() == null) {
        CookieHandler.setDefault(CookieManager(null, CookiePolicy.ACCEPT_ALL))
    }
}

@OptIn(UnstableApi::class)
@Composable
fun EmbeddedPlayerScreen(
    playback: ActivePlayback,
    autoPlayNextEpisode: Boolean,
    onSaveProgress: (target: PlayTarget, positionMs: Long, durationMs: Long, isEnded: Boolean) -> Unit,
    onNextEpisode: (AnimesFhdSource.EpisodeItem) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val latestSaveProgress by rememberUpdatedState(onSaveProgress)
    val latestOnNext by rememberUpdatedState(onNextEpisode)
    val latestAutoPlay by rememberUpdatedState(autoPlayNextEpisode)
    val latestPlayback by rememberUpdatedState(playback)

    var controlsVisible by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var currentPosMs by remember { mutableLongStateOf(playback.target.basePositionMs.coerceAtLeast(0L)) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var seeking by remember { mutableStateOf(false) }
    var seekSliderPos by remember { mutableLongStateOf(0L) }
    var nextChipDismissed by remember(playback.target.episodeUrl) { mutableStateOf(false) }
    var endedHandled by remember(playback.target.episodeUrl) { mutableStateOf(false) }
    var initialSeekApplied by remember(playback.target.episodeUrl, playback.option.url) { mutableStateOf(false) }
    var subtitleLines by remember { mutableStateOf<List<String>>(emptyList()) }

    // Brightness (left swipe) & Volume (right swipe) state
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    val originalBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness ?: -1f
    }
    // Brightness and volume are fully isolated: separate integer-percent state,
    // separate HUD visibility and separate gesture detectors per screen half.
    // Quantizing to integer % avoids recomposition on every pixel of drag.
    var brightnessPercent by remember {
        mutableStateOf(
            if (originalBrightness >= 0f) {
                (originalBrightness.coerceIn(0.02f, 1f) * 100f).roundToInt()
            } else {
                50
            },
        )
    }
    var volumePercent by remember {
        mutableStateOf(
            ((audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat())
                .coerceIn(0f, 1f) * 100f).roundToInt(),
        )
    }
    var brightnessHudVisible by remember { mutableStateOf(false) }
    var volumeHudVisible by remember { mutableStateOf(false) }

    val exoPlayer = remember(context) {
        ensureCookieManager()
        ExoPlayer.Builder(context)
            .build()
            .apply {
                playWhenReady = true
            }
    }

    fun readSafePosition(): Long {
        val p = exoPlayer.currentPosition
        return if (p == C.TIME_UNSET || p < 0L) 0L else p
    }

    fun readSafeDuration(): Long {
        val d = exoPlayer.duration
        return if (d == C.TIME_UNSET || d <= 0L) 0L else d
    }

    fun flushProgress(isEnded: Boolean = false) {
        latestSaveProgress(
            latestPlayback.target,
            readSafePosition(),
            readSafeDuration(),
            isEnded,
        )
    }

    // Immersive fullscreen opening in LANDSCAPE by default; restores the orientation
    // the activity had on entry (UNSPECIFIED alone can leave the screen stuck in
    // landscape on devices with auto-rotate off).
    DisposableEffect(activity) {
        val wasLandscape = activity?.resources?.configuration?.orientation ==
            Configuration.ORIENTATION_LANDSCAPE
        val previousRequested = activity?.requestedOrientation
            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val window = activity?.window
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                val lp = window.attributes
                lp.screenBrightness = originalBrightness
                window.attributes = lp
            }
            activity?.requestedOrientation = when {
                previousRequested != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED -> previousRequested
                wasLandscape -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }

    // Load MediaItem with full HTTP headers (User-Agent, Referer, Origin, Accept, redirects).
    LaunchedEffect(playback.target.episodeUrl, playback.option.url, playback.option.subtitleUrl) {
        playerError = null
        isBuffering = true
        endedHandled = false
        nextChipDismissed = false
        initialSeekApplied = false
        subtitleLines = emptyList()
        currentPosMs = playback.target.basePositionMs.coerceAtLeast(0L)
        durationMs = 0L

        val isAbyss = playback.option.url.startsWith("abyss://")
        // Valida a URL de mídia (e do redirecionamento inicial) fora da thread principal.
        val safeMediaUrl = withContext(Dispatchers.IO) {
            runCatching {
                if (isAbyss) {
                    if (AbyssResolver.isValidOptionUrl(playback.option.url)) playback.option.url else null
                } else {
                    UrlPolicy.requireAllowedHttps(playback.option.url, resolveDns = true).toString()
                }
            }.getOrNull()
        }
        if (safeMediaUrl == null) {
            isBuffering = false
            controlsVisible = true
            playerError = "Link de vídeo inválido ou inseguro."
            DebugLog.w("Player", "blocked_media host=${DebugLog.hostOf(playback.option.url)}")
            return@LaunchedEffect
        }

        val headers = mutableMapOf<String, String>()
        playback.option.referer.takeIf { it.isNotBlank() }?.let { headers["Referer"] = it }
        playback.option.origin.takeIf { it.isNotBlank() }?.let { headers["Origin"] = it }
        headers["Accept"] = "*/*"

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(false)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setUserAgent(
                playback.option.userAgent.ifBlank {
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:109.0) Gecko/20100101 Firefox/121.0"
                },
            )
            .setDefaultRequestProperties(headers)
        val dataSourceFactory: DataSource.Factory = if (isAbyss) {
            SchemeRoutingDataSourceFactory(httpDataSourceFactory)
        } else {
            httpDataSourceFactory
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        val mimeType = when {
            isAbyss -> MimeTypes.VIDEO_MP4
            playback.option.isHls ||
                safeMediaUrl.contains(".m3u8", ignoreCase = true) ||
                playback.option.mediaKind.equals("HLS", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
            else -> null
        }
        val mediaItemBuilder = MediaItem.Builder()
            .setUri(Uri.parse(safeMediaUrl))
        if (mimeType != null) mediaItemBuilder.setMimeType(mimeType)

        // Algumas fontes entregam a legenda como faixa externa WebVTT/SRT em
        // subtitleUrl. Anexa ao MediaItem para o ExoPlayer baixar e renderizar.
        val subtitleRaw = playback.option.subtitleUrl?.trim().orEmpty()
        val safeSubtitleUrl: String = if (subtitleRaw.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    UrlPolicy.requireAllowedHttps(subtitleRaw, resolveDns = true).toString()
                }.getOrNull()
            }.orEmpty()
        } else {
            ""
        }
        val subtitleMime = when {
            subtitleRaw.substringBefore('?').lowercase().endsWith(".srt") ->
                MimeTypes.APPLICATION_SUBRIP
            subtitleRaw.substringBefore('?').lowercase().endsWith(".ass") ||
                subtitleRaw.substringBefore('?').lowercase().endsWith(".ssa") ->
                MimeTypes.TEXT_SSA
            subtitleRaw.substringBefore('?').lowercase().endsWith(".ttml") ||
                subtitleRaw.substringBefore('?').lowercase().endsWith(".xml") ->
                MimeTypes.APPLICATION_TTML
            else -> MimeTypes.TEXT_VTT
        }
        if (safeSubtitleUrl.isNotBlank()) {
            mediaItemBuilder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(safeSubtitleUrl))
                        .setMimeType(subtitleMime)
                        .setLanguage("pt-BR")
                        .setLabel("Português")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build(),
                ),
            )
            DebugLog.d(
                "Player",
                "subtitle_attach ep=${playback.target.episodeNumber} mime=$subtitleMime " +
                    "host=${DebugLog.hostOf(safeSubtitleUrl)}",
            )
        } else if (subtitleRaw.isNotBlank()) {
            DebugLog.w("Player", "subtitle_blocked host=${DebugLog.hostOf(subtitleRaw)}")
        }

        val mediaItem = mediaItemBuilder.build()
        val mediaSource = if (isAbyss) {
            ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
        } else {
            mediaSourceFactory.createMediaSource(mediaItem)
        }
        val startPos = playback.target.basePositionMs.coerceAtLeast(0L)
        DebugLog.i(
            "Player",
            "prepare ep=${playback.target.episodeNumber} kind=${playback.option.mediaKind} " +
                "hls=${playback.option.isHls} host=${DebugLog.hostOf(safeMediaUrl)}",
        )
        exoPlayer.setMediaSource(mediaSource, startPos)
        if (safeSubtitleUrl.isNotBlank()) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                .setPreferredTextLanguage("pt-BR")
                .setSelectUndeterminedTextLanguage(true)
                .build()
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Player listener for buffering, errors, initial seek safety, and STATE_ENDED.
    DisposableEffect(exoPlayer) {
        val listener = object : Media3Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Media3Player.STATE_BUFFERING
                if (playbackState == Media3Player.STATE_BUFFERING ||
                    playbackState == Media3Player.STATE_ENDED
                ) {
                    subtitleLines = emptyList()
                }
                if (playbackState == Media3Player.STATE_READY) {
                    val safeDur = readSafeDuration()
                    if (safeDur > 0L) durationMs = safeDur
                    if (!initialSeekApplied) {
                        initialSeekApplied = true
                        val saved = latestPlayback.target.basePositionMs
                        if (saved > 0L && (safeDur <= 0L || saved < safeDur - 2_000L)) {
                            if (kotlin.math.abs(readSafePosition() - saved) > 2_000L) {
                                exoPlayer.seekTo(saved)
                            }
                        }
                    }
                }
                if (playbackState == Media3Player.STATE_ENDED && !endedHandled) {
                    endedHandled = true
                    val safeDur = readSafeDuration()
                    val safePos = readSafePosition().coerceAtLeast(safeDur)
                    if (safeDur > 0L) {
                        latestSaveProgress(latestPlayback.target, safePos, safeDur, true)
                    }
                    val next = latestPlayback.nextEpisode
                    if (latestAutoPlay && next != null) {
                        latestOnNext(next)
                    } else {
                        controlsVisible = true
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onCues(cueGroup: CueGroup) {
                val lines = cueGroup.toOverlaySubtitleLines()
                if (lines != subtitleLines) {
                    subtitleLines = lines
                    if (lines.isNotEmpty()) {
                        DebugLog.d("Player", "subtitle_overlay lines=${lines.size}")
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                controlsVisible = true
                subtitleLines = emptyList()
                playerError = "Falha ao reproduzir no player interno (${error.errorCodeName}). " +
                    "Você pode tentar abrir em um player externo."
                DebugLog.w(
                    "Player",
                    "error code=${error.errorCodeName} host=${DebugLog.hostOf(playback.option.url)}",
                )
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            flushProgress(isEnded = false)
            exoPlayer.release()
        }
    }

    // Pausa imediatamente ao perder foco/ir para segundo plano (Home, troca de
    // app, tela bloqueada, outro app por cima) e salva o progresso no ponto exato.
    // Ao voltar, permanece pausado; não força play automático.
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    val wasPlaying = exoPlayer.isPlaying || exoPlayer.playWhenReady
                    if (wasPlaying) {
                        val pos = readSafePosition()
                        exoPlayer.pause()
                        DebugLog.d(
                            "Player",
                            "lifecycle_pause event=$event ep=${latestPlayback.target.episodeNumber} pos=$pos",
                        )
                    }
                    flushProgress(isEnded = false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Poll player position every 500ms for smooth UI & save to Room every 2.5s while playing.
    LaunchedEffect(exoPlayer, playback.target.episodeUrl) {
        var tick = 0
        while (true) {
            delay(500)
            if (!seeking) {
                currentPosMs = readSafePosition()
            }
            val d = readSafeDuration()
            if (d > 0L) durationMs = d
            tick++
            if (tick % 5 == 0 && exoPlayer.isPlaying) {
                flushProgress(isEnded = false)
            }
        }
    }

    // Auto-hide controls after 4s while playing.
    LaunchedEffect(controlsVisible, isPlaying, playerError) {
        if (controlsVisible && isPlaying && playerError == null) {
            delay(4_000)
            controlsVisible = false
        }
    }

    BackHandler {
        flushProgress(isEnded = false)
        onClose()
    }

    // derivedStateOf isola a checagem de "últimos 3s" do tick de 500 ms: a tela
    // inteira só recompõe quando o boolean muda, não a cada atualização de posição.
    val showNext3sChip by remember(playback.nextEpisode) {
        derivedStateOf {
            playback.nextEpisode != null &&
                !nextChipDismissed &&
                durationMs > 0L &&
                (durationMs - currentPosMs) in 0..3_000L
        }
    }
    val subtitleOverlayActive = subtitleLines.isNotEmpty()
    val subtitleBottomPadding by animateDpAsState(
        targetValue = if (controlsVisible) 112.dp else 24.dp,
        label = "subtitleBottomPadding",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { controlsVisible = !controlsVisible },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    applySubtitleStyle()
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
                view.subtitleView?.visibility =
                    if (subtitleOverlayActive) View.INVISIBLE else View.VISIBLE
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Overlay Compose das legendas: esconde o SubtitleView nativo quando há
        // Cues de texto, renderizando apenas texto branco suave com contorno preto.
        if (subtitleOverlayActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 24.dp, end = 24.dp, bottom = subtitleBottomPadding),
                contentAlignment = Alignment.BottomCenter,
            ) {
                BoxWithConstraints(modifier = Modifier.widthIn(max = 640.dp)) {
                    val maxLineWidth = maxWidth
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        subtitleLines.forEach { line ->
                            SubtitleLineText(
                                text = line,
                                maxWidth = maxLineWidth,
                            )
                        }
                    }
                }
            }
        }

        // Isolated gesture zones: LEFT half = brightness only, RIGHT half = volume only.
        // Each zone has its own detector/state and can never trigger the other HUD.
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(activity) {
                        var accumulated = brightnessPercent.toFloat()
                        detectVerticalDragGestures(
                            onDragStart = {
                                val currentWin = activity?.window?.attributes?.screenBrightness ?: -1f
                                if (currentWin >= 0f) {
                                    brightnessPercent =
                                        (currentWin.coerceIn(0.02f, 1f) * 100f).roundToInt()
                                }
                                accumulated = brightnessPercent.toFloat()
                                brightnessHudVisible = true
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                // Float accumulator internally; published only as integer %,
                                // so the HUD recomposes at most once per 1% step.
                                accumulated += -dragAmount /
                                    size.height.toFloat().coerceAtLeast(1f) * 140f
                                accumulated = accumulated.coerceIn(2f, 100f)
                                val updated = accumulated.roundToInt()
                                if (updated != brightnessPercent) {
                                    brightnessPercent = updated
                                    activity?.window?.let { win ->
                                        val lp = win.attributes
                                        lp.screenBrightness = updated / 100f
                                        win.attributes = lp
                                    }
                                }
                            },
                            onDragEnd = { brightnessHudVisible = false },
                            onDragCancel = { brightnessHudVisible = false },
                        )
                    },
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(audioManager, maxVolume) {
                        var accumulated = volumePercent.toFloat()
                        detectVerticalDragGestures(
                            onDragStart = {
                                volumePercent = ((audioManager.getStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                ).toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f) * 100f)
                                    .roundToInt()
                                accumulated = volumePercent.toFloat()
                                volumeHudVisible = true
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                accumulated += -dragAmount /
                                    size.height.toFloat().coerceAtLeast(1f) * 140f
                                accumulated = accumulated.coerceIn(0f, 100f)
                                val updated = accumulated.roundToInt()
                                if (updated != volumePercent) {
                                    volumePercent = updated
                                    val targetIndex = (updated / 100f * maxVolume)
                                        .roundToInt().coerceIn(0, maxVolume)
                                    // Flags=0: never shows the system volume UI.
                                    audioManager.setStreamVolume(
                                        AudioManager.STREAM_MUSIC,
                                        targetIndex,
                                        0,
                                    )
                                }
                            },
                            onDragEnd = { volumeHudVisible = false },
                            onDragCancel = { volumeHudVisible = false },
                        )
                    },
            )
        }

        if (isBuffering && playerError == null) {
            CircularProgressIndicator(
                color = PlayerPurple,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Error overlay with "Abrir em player externo" escape button
        playerError?.let { err ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE60D0B12))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Não foi possível reproduzir aqui",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    err,
                    color = Color(0xFFD8CCEB),
                    fontSize = 13.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            Player.open(
                                context,
                                playback.option,
                                "${playback.target.animeTitle} — Ep. ${playback.target.episodeNumber}",
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PlayerPurple),
                    ) {
                        Text("Abrir em player externo")
                    }
                    OutlinedButton(
                        onClick = {
                            flushProgress(false)
                            onClose()
                        },
                        border = BorderStroke(1.dp, PlayerPurple),
                    ) {
                        Text("Voltar", color = PlayerPurpleLight)
                    }
                }
            }
        }

        // Top & bottom controls overlay
        AnimatedVisibility(
            visible = controlsVisible && playerError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xCC000000), Color.Transparent),
                            ),
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        flushProgress(isEnded = false)
                        onClose()
                    }) {
                        Icon(
                            Icons.Rounded.ArrowBack,
                            contentDescription = "Voltar",
                            tint = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            playback.target.animeTitle,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "Episódio ${playback.target.episodeNumber} • ${playback.option.sourceLabel} • ${playback.option.resolutionLabel}",
                            color = Color(0xFFD8CCEB),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            flushProgress(isEnded = false)
                            Player.open(
                                context,
                                playback.option,
                                "${playback.target.animeTitle} — Ep. ${playback.target.episodeNumber}",
                            )
                        },
                        border = BorderStroke(1.dp, PlayerPurple.copy(alpha = 0.8f)),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 32.dp),
                    ) {
                        Text(
                            "Externo",
                            color = PlayerPurpleLight,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                // Center controls: -10s  Play/Pause  +10s
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xAA000000),
                        border = BorderStroke(1.dp, PlayerPurple.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .clickable {
                                val targetPos = (readSafePosition() - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(targetPos)
                                currentPosMs = targetPos
                                flushProgress(isEnded = false)
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "-10s",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            if (exoPlayer.isPlaying) {
                                exoPlayer.pause()
                                flushProgress(isEnded = false)
                            } else {
                                exoPlayer.play()
                            }
                        },
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(Color(0xBB000000)),
                    ) {
                        Icon(
                            if (isPlaying) PauseVector else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pausar" else "Reproduzir",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp),
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color(0xAA000000),
                        border = BorderStroke(1.dp, PlayerPurple.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .clickable {
                                val maxPos = readSafeDuration()
                                val raw = readSafePosition() + 10_000L
                                val targetPos = if (maxPos > 0L) raw.coerceAtMost(maxPos) else raw
                                exoPlayer.seekTo(targetPos)
                                currentPosMs = targetPos
                                flushProgress(isEnded = false)
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                "+10s",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                // Skip-intro pill: discreet, above the seek bar, never blocks it.
                // Shown while still in the opening window of the episode.
                if (durationMs > 1_000L &&
                    currentPosMs <= 180_000L &&
                    durationMs - currentPosMs > 1_000L
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xCC0D0B12),
                        border = BorderStroke(1.dp, PlayerPurple.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 100.dp)
                            .clip(RoundedCornerShape(50))
                            .focusRing(RoundedCornerShape(50))
                            .clickable {
                                val safeDur = readSafeDuration().takeIf { it > 0L } ?: durationMs
                                val from = readSafePosition()
                                val cap = if (safeDur > 1_000L) safeDur - 1_000L else from + 85_000L
                                val target = (from + 85_000L).coerceIn(0L, cap)
                                exoPlayer.seekTo(target)
                                currentPosMs = target
                                // Persist the exact new point in Room immediately.
                                latestSaveProgress(playback.target, target, safeDur, false)
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                PlayerSkipNextVector,
                                contentDescription = "Pular introdução",
                                tint = PlayerPurpleLight,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Pular intro",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                // Bottom bar (seek + times + manual Próximo ep. + rotate)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xDD000000)),
                            ),
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    val maxDur = durationMs.coerceAtLeast(1L)
                    val sliderVal = if (seeking) seekSliderPos else currentPosMs
                    Slider(
                        value = sliderVal.coerceIn(0L, maxDur).toFloat(),
                        onValueChange = {
                            seeking = true
                            seekSliderPos = it.toLong()
                        },
                        onValueChangeFinished = {
                            exoPlayer.seekTo(seekSliderPos)
                            currentPosMs = seekSliderPos
                            seeking = false
                            flushProgress(isEnded = false)
                        },
                        valueRange = 0f..maxDur.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = PlayerPurple,
                            activeTrackColor = PlayerPurple,
                            inactiveTrackColor = Color(0x55FFFFFF),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${Store.formatPosition(sliderVal)} / ${if (durationMs > 0L) Store.formatPosition(durationMs) else "--:--"}",
                            color = Color(0xFFE6DDF2),
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        if (playback.nextEpisode != null) {
                            OutlinedButton(
                                onClick = {
                                    flushProgress(isEnded = false)
                                    latestOnNext(playback.nextEpisode)
                                },
                                border = BorderStroke(1.dp, PlayerPurple),
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 34.dp),
                            ) {
                                Icon(
                                    PlayerSkipNextVector,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "Próximo ep.",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        IconButton(
                            onClick = {
                                activity?.requestedOrientation = if (isLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                RotateVector,
                                contentDescription = "Alternar orientação",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }

        // Fixed-geometry brightness HUD: width/height/track/text are locked, so a
        // percentage change can never resize or shift the layout (no tremor).
        AnimatedVisibility(
            visible = brightnessHudVisible && playerError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 20.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xCC0D0B12),
                border = BorderStroke(1.dp, PlayerPurple.copy(alpha = 0.7f)),
                modifier = Modifier.width(64.dp).height(176.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier.width(44.dp).height(22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            BrightnessVector,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(100.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x55FFFFFF)),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(6.dp)
                                .fillMaxHeight((brightnessPercent / 100f).coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(50))
                                .background(PlayerPurple),
                        )
                    }
                    Text(
                        "$brightnessPercent%",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.width(44.dp).height(16.dp),
                    )
                }
            }
        }

        // Fixed-geometry volume HUD: width/height/track/text are locked, so a
        // percentage change can never resize or shift the layout (no tremor).
        AnimatedVisibility(
            visible = volumeHudVisible && playerError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(horizontal = 20.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xCC0D0B12),
                border = BorderStroke(1.dp, PlayerPurple.copy(alpha = 0.7f)),
                modifier = Modifier.width(64.dp).height(176.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier.width(44.dp).height(22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            VolumeVector,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(100.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x55FFFFFF)),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(6.dp)
                                .fillMaxHeight((volumePercent / 100f).coerceIn(0f, 1f))
                                .clip(RoundedCornerShape(50))
                                .background(PlayerPurple),
                        )
                    }
                    Text(
                        "$volumePercent%",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.width(44.dp).height(16.dp),
                    )
                }
            }
        }

        // Last 3 seconds discrete "Próximo episódio" chip with dismiss button
        AnimatedVisibility(
            visible = showNext3sChip && playerError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = if (controlsVisible) 88.dp else 28.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xE6171320),
                border = BorderStroke(1.dp, PlayerPurple),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .focusRing(RoundedCornerShape(50))
                        .clickable {
                            flushProgress(isEnded = false)
                            playback.nextEpisode?.let { latestOnNext(it) }
                        }
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    Icon(
                        PlayerSkipNextVector,
                        contentDescription = null,
                        tint = PlayerPurpleLight,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Próximo episódio",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                    IconButton(
                        onClick = { nextChipDismissed = true },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Fechar aviso",
                            tint = Color(0xFFB9AFC7),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}
