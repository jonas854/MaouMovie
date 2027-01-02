package com.jonas.maomovie

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Icon
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jonas.maomovie.source.AnimesFhdSource
import com.jonas.maomovie.source.PobreflixSource
import com.jonas.maomovie.source.Sources
import com.jonas.maomovie.source.StreamOption
import com.jonas.maomovie.source.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Skip-next (triângulo + barra), equivalente ao Icons.Rounded.SkipNext. */
private val SkipNextVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "SkipNext",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(androidx.compose.ui.graphics.Color.Black)) {
            moveTo(6f, 4f)
            lineTo(16f, 12f)
            lineTo(6f, 20f)
            close()
        }
        path(fill = SolidColor(androidx.compose.ui.graphics.Color.Black)) {
            moveTo(16f, 4f)
            lineTo(20f, 4f)
            lineTo(20f, 20f)
            lineTo(16f, 20f)
            close()
        }
    }.build()
}

enum class Tab(val label: String, val glyph: String) {
    INICIO("Início", "⌂"),
    BUSCAR("Buscar", "⌕"),
    FAVORITOS("Favoritos", "★"),
    MAIS("Mais", "☰"),
}

private val MaouAmoledScheme = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF9D4EDD),
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF5A189A),
    onPrimaryContainer = androidx.compose.ui.graphics.Color.White,
    secondary = androidx.compose.ui.graphics.Color(0xFF7B2CBF),
    onSecondary = androidx.compose.ui.graphics.Color.White,
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF240046),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFE6DDF2),
    tertiary = androidx.compose.ui.graphics.Color(0xFF9D4EDD),
    background = androidx.compose.ui.graphics.Color(0xFF000000),
    onBackground = androidx.compose.ui.graphics.Color(0xFFF5F0FF),
    surface = androidx.compose.ui.graphics.Color(0xFF0D0B12),
    onSurface = androidx.compose.ui.graphics.Color(0xFFF5F0FF),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF171320),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFB9AFC7),
    outline = androidx.compose.ui.graphics.Color(0xFF5A189A),
    error = androidx.compose.ui.graphics.Color(0xFFFF6B81),
)

private val MaouLightScheme = lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF9D4EDD),
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFE0AAFF),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF5A189A),
    secondary = androidx.compose.ui.graphics.Color(0xFF7B2CBF),
    onSecondary = androidx.compose.ui.graphics.Color.White,
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFF0E6FF),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF240046),
    tertiary = androidx.compose.ui.graphics.Color(0xFF9D4EDD),
    background = androidx.compose.ui.graphics.Color(0xFFFAF7FF),
    onBackground = androidx.compose.ui.graphics.Color(0xFF1A1025),
    surface = androidx.compose.ui.graphics.Color.White,
    onSurface = androidx.compose.ui.graphics.Color(0xFF1A1025),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFFF1EAF9),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF5A4A6B),
    outline = androidx.compose.ui.graphics.Color(0xFFC77DFF),
    error = androidx.compose.ui.graphics.Color(0xFFBA1A1A),
)

enum class ThemeMode(val label: String, val desc: String) {
    SISTEMA("Seguir o aparelho", "Usa o tema claro/escuro do Android"),
    CLARO("Claro", "Sempre o tema claro"),
    ESCURO("Escuro", "Sempre o tema escuro"),
}

/** Clock icon vector matching the compact time badge design. */
private val ClockBadgeVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "ClockBadge",
        defaultWidth = 14.dp,
        defaultHeight = 14.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color(0xFFC77DFF)),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // Outer circle via two arcs
            moveTo(12f, 3f)
            arcTo(9f, 9f, 0f, isMoreThanHalf = false, isPositiveArc = true, 12f, 21f)
            arcTo(9f, 9f, 0f, isMoreThanHalf = false, isPositiveArc = true, 12f, 3f)
            close()
            // Hands
            moveTo(12f, 7.5f)
            lineTo(12f, 12f)
            lineTo(15.2f, 14f)
        }
    }.build()
}

/** Alvo de reprodução: episódio escolhido aguardando source/resolução. */
data class PlayTarget(
    val animeTitle: String,
    val animeUrl: String,
    val coverUrl: String?,
    val episodeNumber: String,
    val episodeUrl: String,
    val episodeId: Long,
    val basePositionMs: Long,
    val versionKey: String = "",
    val sourceId: String = PobreflixSource.name,
    val episodeQueue: List<AnimesFhdSource.EpisodeItem> = emptyList(),
)

data class EpisodeMarkTarget(
    val source: String,
    val title: String,
    val animeUrl: String,
    val coverUrl: String?,
    val episodeNumber: String,
    val episodeUrl: String,
    val variantKey: String = "default",
    val allEpisodes: List<EpisodeRef> = emptyList(),
)

/** Sessão de reprodução: ao voltar do player externo, soma o tempo decorrido. */
private data class PlaySession(
    val source: String,
    val animeUrl: String,
    val episodeUrl: String,
    val basePositionMs: Long,
    val startElapsedMs: Long,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Surface(modifier = Modifier.fillMaxSize()) {
                MaouMovieApp()
            }
        }
    }
}

@Composable
fun MaouMovieApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // --- Tema (Configurações): persistido em SharedPreferences ---
    val prefs = remember {
        context.getSharedPreferences("maomovie_prefs", Context.MODE_PRIVATE)
    }
    var themeMode by remember {
        mutableStateOf(
            runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", "SISTEMA")!!) }
                .getOrDefault(ThemeMode.SISTEMA),
        )
    }
    var autoPlayNextEpisode by remember {
        mutableStateOf(prefs.getBoolean("auto_play_next_episode", false))
    }
    val isTv = remember(context) { isTelevisionDevice(context) }
    var disclaimerAccepted by remember {
        mutableStateOf(prefs.getBoolean("disclaimer_accepted", false))
    }
    var showDisclaimerAbout by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }
    // Leitura de disco (listar arquivos do cache) fora da thread principal.
    var cacheBytes by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) { CacheStore.sizeBytes(context) }
    }
    val homeState = rememberHomeScreenState()
    val installedVersion = remember { UpdateChecker.installedVersionName(context) }
    var availableUpdate by remember {
        mutableStateOf(UpdateChecker.loadCachedAvailableUpdate(context))
    }
    var updateBannerDismissed by remember { mutableStateOf(false) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateStatusMsg by remember { mutableStateOf<String?>(null) }
    var downloadingUpdate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        prefs.edit().remove("virtual_cursor_enabled").apply()
        DebugLog.i(
            "App",
            "app_start version=$installedVersion isTv=$isTv " +
                "disclaimerAccepted=$disclaimerAccepted",
        )
    }

    LaunchedEffect(Unit) {
        if (UpdateChecker.shouldAutoCheck(context)) {
            val result = withContext(Dispatchers.IO) {
                UpdateChecker.checkLatestRelease(context, force = false)
            }
            if (result is UpdateChecker.CheckResult.UpdateAvailable) {
                availableUpdate = result.release
            }
        }
    }

    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.SISTEMA -> systemDark
        ThemeMode.CLARO -> false
        ThemeMode.ESCURO -> true
    }

    // --- Persistência local via Room (com migração única do JSON legado) ---
    val db = remember(context) { MaouDatabase.get(context) }
    val dao = remember(db) { db.dao() }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            MaouDatabase.migrateLegacyJsonIfNeeded(context)
            MaouDatabase.mergeDefaultVariantsIfNeeded(context)
        }
    }

    val favoriteEntities by dao.observeFavorites().collectAsState(initial = emptyList())
    val animeProgressEntities by dao.observeAnimeProgress().collectAsState(initial = emptyList())
    val episodeProgressEntities by dao.observeAllEpisodeProgress().collectAsState(initial = emptyList())

    val favorites = remember(favoriteEntities) {
        favoriteEntities.map { it.toModel() }
    }
    val watchedUrlsByAnime = remember(episodeProgressEntities) {
        episodeProgressEntities
            .filter { it.isWatched }
            .groupBy { it.source + "|" + normalizeAnimeKey(it.animeKey) }
            .mapValues { (_, list) -> list.map { it.episodeUrl }.distinct() }
    }
    val watching = remember(animeProgressEntities, watchedUrlsByAnime) {
        animeProgressEntities
            .filter { !it.isCompleted }
            .map { entity ->
                WatchProgress(
                    source = entity.source,
                    title = entity.title,
                    animeUrl = entity.animeUrl,
                    episodeNumber = entity.lastEpisodeNumber,
                    episodeUrl = entity.lastEpisodeUrl,
                    coverUrl = entity.coverUrl,
                    positionMs = entity.lastPositionMs,
                    durationMs = entity.lastDurationMs,
                    updatedAtEpochMs = entity.updatedAtEpochMs,
                    watchedEpisodeUrls = watchedUrlsByAnime[entity.source + "|" + entity.animeKey].orEmpty(),
                    variantKey = entity.variantKey,
                )
            }
            .sortedByDescending { it.updatedAtEpochMs }
    }
    var activePlayback by remember { mutableStateOf<ActivePlayback?>(null) }
    var playSession by remember { mutableStateOf<PlaySession?>(null) }
    var selected by rememberSaveable { mutableStateOf(Tab.INICIO) }
    var searchAnimeOpen by rememberSaveable { mutableStateOf(false) }
    var animeOriginTab by rememberSaveable { mutableStateOf(Tab.INICIO) }

    fun toggleFavorite(anime: AnimesFhdSource.AnimeItem) {
        val animeUrl = anime.effectiveUrl
        val exists = favorites.any { it.animeUrl == animeUrl }
        scope.launch(Dispatchers.IO) {
            if (exists) {
                dao.deleteFavoriteByUrl(animeUrl)
            } else {
                dao.upsertFavorite(
                    FavoriteEntity(
                        animeUrl = animeUrl,
                        source = anime.sourceId,
                        title = anime.title,
                        coverUrl = anime.coverUrl,
                        addedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun toggleFavoriteForWatch(w: WatchProgress) {
        val exists = favorites.any { it.animeUrl == w.animeUrl }
        scope.launch(Dispatchers.IO) {
            if (exists) {
                dao.deleteFavoriteByUrl(w.animeUrl)
            } else {
                dao.upsertFavorite(
                    FavoriteEntity(
                        animeUrl = w.animeUrl,
                        source = w.source,
                        title = w.title,
                        coverUrl = w.coverUrl,
                        addedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun registerWatching(w: WatchProgress) {
        playSession = PlaySession(
            source = w.source,
            animeUrl = w.animeUrl,
            episodeUrl = w.episodeUrl,
            basePositionMs = w.positionMs,
            startElapsedMs = SystemClock.elapsedRealtime(),
        )
    }

    // Ao voltar do player externo (ON_RESUME), salva o tempo decorrido no Room.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                playSession?.let { session ->
                    val elapsed = SystemClock.elapsedRealtime() - session.startElapsedMs
                    if (elapsed > 2_000L && activePlayback == null) {
                        val current = watching.firstOrNull {
                            it.source == session.source && it.animeUrl == session.animeUrl &&
                                it.episodeUrl == session.episodeUrl
                        }
                        if (current != null) {
                            scope.launch(Dispatchers.IO) {
                                dao.savePlaybackPosition(
                                    source = current.source,
                                    animeUrl = current.animeUrl,
                                    variantKey = "default",
                                    title = current.title,
                                    coverUrl = current.coverUrl,
                                    episodeNumber = current.episodeNumber,
                                    episodeUrl = current.episodeUrl,
                                    positionMs = session.basePositionMs + elapsed,
                                    durationMs = current.durationMs,
                                    isEnded = false,
                                )
                            }
                        }
                    }
                    playSession = null
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // --- Etapa 6: seletor de fonte/resolução antes de reproduzir ---
    var playTarget by remember { mutableStateOf<PlayTarget?>(null) }
    var sheetOptions by remember { mutableStateOf<List<StreamOption>>(emptyList()) }
    var sheetLoading by remember { mutableStateOf(false) }
    var sheetError by remember { mutableStateOf<String?>(null) }
    var preferredKey by remember { mutableStateOf<String?>(null) }
    var playRequestSeq by remember { mutableStateOf(0L) }
    var playRequestJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun dismissStreamPicker() {
        playRequestJob?.cancel()
        playRequestJob = null
        playRequestSeq++
        playTarget = null
        sheetOptions = emptyList()
        sheetLoading = false
        sheetError = null
    }

    fun markEpisode(target: EpisodeMarkTarget, previousEpisodes: List<EpisodeRef>) {
        val animeKey = normalizeAnimeKey(target.animeUrl)
        val normVariant = normalizeVariantKey(target.variantKey)
        val normEp = normalizeEpisodeNumber(target.episodeNumber)
        scope.launch(Dispatchers.IO) {
            if (previousEpisodes.isNotEmpty()) {
                // Atomic @Transaction marking strictly previous episodes without touching the target.
                dao.markPreviousEpisodesWatched(
                    source = target.source,
                    animeUrl = target.animeUrl,
                    variantKey = normVariant,
                    title = target.title,
                    coverUrl = target.coverUrl,
                    previousEpisodes = previousEpisodes,
                    allEpisodes = target.allEpisodes,
                )
            } else {
                val existing = dao.getEpisode(target.source, animeKey, normEp, normVariant)
                if (existing?.isWatched == true) {
                    dao.unmarkEpisodeWatched(
                        source = target.source,
                        animeUrl = target.animeUrl,
                        variantKey = normVariant,
                        title = target.title,
                        coverUrl = target.coverUrl,
                        episodeNumber = target.episodeNumber,
                        episodeUrl = target.episodeUrl,
                        allEpisodes = target.allEpisodes,
                    )
                } else {
                    dao.markEpisodeWatched(
                        source = target.source,
                        animeUrl = target.animeUrl,
                        variantKey = normVariant,
                        title = target.title,
                        coverUrl = target.coverUrl,
                        episodeNumber = target.episodeNumber,
                        episodeUrl = target.episodeUrl,
                        allEpisodes = target.allEpisodes,
                    )
                }
            }
        }
    }

    fun requestPlay(target: PlayTarget, forceRefresh: Boolean = false) {
        DebugLog.d(
            "Source",
            "play_request source=${target.sourceId} ep=${target.episodeNumber} refresh=$forceRefresh",
        )
        playRequestJob?.cancel()
        val seq = ++playRequestSeq
        playTarget = target
        sheetOptions = emptyList()
        sheetLoading = true
        sheetError = null
        val preferenceKey = "play_src_${target.sourceId}_${target.animeUrl}"
        val prefSource = prefs.getString(preferenceKey, null)
        val prefQuality = prefs.getString("play_quality_${target.sourceId}", prefs.getString("play_quality", null))
        preferredKey = prefSource
        playRequestJob = scope.launch {
            val sortOptions: (List<StreamOption>) -> List<StreamOption> = { options ->
                options.sortedWith(
                    compareByDescending<StreamOption> { it.key == prefSource }
                        .thenByDescending { it.height?.toString() == prefQuality }
                        .thenByDescending { it.height ?: -1 },
                )
            }
            var hasCachedOptions = false
            try {
                if (!forceRefresh) {
                    val cached = withContext(Dispatchers.IO) {
                        CacheStore.loadStreams(
                            context,
                            target.sourceId,
                            target.animeUrl,
                            target.episodeUrl,
                            target.versionKey,
                        )
                    }
                    if (seq != playRequestSeq) return@launch
                    if (cached != null && cached.options.isNotEmpty()) {
                        sheetOptions = sortOptions(cached.options)
                        sheetLoading = false
                        hasCachedOptions = true
                        if (cached.isFresh) return@launch
                    }
                }
                val opts = withContext(Dispatchers.IO) {
                    Sources.streamOptions(target.sourceId, target.episodeId, target.episodeUrl)
                }
                if (seq != playRequestSeq) return@launch
                if (opts.any { it.mediaKind != "webpage" }) {
                    withContext(Dispatchers.IO) {
                        CacheStore.saveStreams(
                            context,
                            target.sourceId,
                            target.animeUrl,
                            target.episodeUrl,
                            target.versionKey,
                            opts,
                        )
                    }
                }
                sheetOptions = sortOptions(opts)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: AnimesFhdSource.SourceException) {
                DebugLog.w("Source", "stream_failed source=${target.sourceId} msg=${e.message}")
                if (seq == playRequestSeq && !hasCachedOptions) sheetError = e.message
            } catch (e: Exception) {
                DebugLog.w("Source", "stream_error source=${target.sourceId} error=${e.javaClass.simpleName}")
                if (seq == playRequestSeq && !hasCachedOptions) {
                    sheetError = "Não consegui buscar as fontes deste episódio: ${e.message ?: "tente de novo"}"
                }
            } finally {
                if (seq == playRequestSeq) sheetLoading = false
            }
        }
    }

    fun invalidateCachedOption(option: StreamOption) {
        val target = playTarget ?: return
        scope.launch(Dispatchers.IO) {
            CacheStore.invalidateStreamOption(
                context,
                target.sourceId,
                target.animeUrl,
                target.episodeUrl,
                target.versionKey,
                option,
            )
        }
    }

    fun chooseOption(option: StreamOption, useExternal: Boolean = false) {
        val target = playTarget ?: return
        // "webpage" (ex.: player iframe do StartFlix/Abyss) não é mídia
        // direta: abre direto no navegador em vez de mandar ao ExoPlayer.
        val goExternal = useExternal || option.mediaKind == "webpage"
        DebugLog.i(
            "Player",
            "option_choose source=${option.sourceId} kind=${option.mediaKind} " +
                "external=$goExternal host=${DebugLog.hostOf(option.url)}",
        )
        // Preferência por anime + qualidade global.
        prefs.edit()
            .putString("play_src_${target.sourceId}_${target.animeUrl}", option.key)
            .putString(
                "play_quality_${target.sourceId}",
                option.height?.toString() ?: if (option.isHls) "hls" else "",
            )
            .apply()

        if (goExternal) {
            registerWatching(
                WatchProgress(
                    source = option.sourceId,
                    title = target.animeTitle,
                    animeUrl = target.animeUrl,
                    episodeNumber = target.episodeNumber,
                    episodeUrl = target.episodeUrl,
                    coverUrl = target.coverUrl,
                    positionMs = target.basePositionMs,
                    updatedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            val err = Player.open(
                context, option,
                "${target.animeTitle} — Episódio ${target.episodeNumber}",
            )
            if (err != null) {
                invalidateCachedOption(option)
                requestPlay(target, forceRefresh = true)
            } else {
                dismissStreamPicker()
            }
            return
        }

        // Media3 / ExoPlayer embutido com fila e próximo episódio
        val queue = target.episodeQueue
        val curNum = target.episodeNumber.toDoubleOrNull()
        val nextEp = if (queue.isNotEmpty() && curNum != null) {
            queue.filter { it.number > curNum }.minByOrNull { it.number }
        } else {
            null
        }
        dismissStreamPicker()
        activePlayback = ActivePlayback(
            target = target.copy(sourceId = option.sourceId),
            option = option,
            nextEpisode = nextEp,
            episodeQueue = queue,
        )
    }

    fun playNextInEmbeddedPlayer(current: ActivePlayback, nextEp: AnimesFhdSource.EpisodeItem) {
        val nextNumStr = formatNumber(nextEp.number)
        val sourceId = nextEp.sourceId.ifBlank { current.target.sourceId }
        val nextTarget = PlayTarget(
            animeTitle = current.target.animeTitle,
            animeUrl = nextEp.animeUrl.ifBlank { current.target.animeUrl },
            coverUrl = current.target.coverUrl,
            episodeNumber = nextNumStr,
            episodeUrl = nextEp.effectiveUrl,
            episodeId = nextEp.id,
            basePositionMs = 0L,
            versionKey = current.target.versionKey,
            sourceId = sourceId,
            episodeQueue = current.episodeQueue,
        )
        scope.launch {
            val opts = withContext(Dispatchers.IO) {
                runCatching {
                    Sources.streamOptions(sourceId, nextEp.id, nextEp.effectiveUrl)
                }.getOrDefault(emptyList())
            }
            if (opts.isEmpty()) {
                activePlayback = null
                requestPlay(nextTarget, forceRefresh = true)
                return@launch
            }
            val preferred = opts.firstOrNull {
                it.sourceLabel == current.option.sourceLabel && it.height == current.option.height
            } ?: opts.firstOrNull { it.sourceLabel == current.option.sourceLabel }
                ?: opts.first()
            val nextNext = current.episodeQueue.filter { it.number > nextEp.number }.minByOrNull { it.number }
            activePlayback = ActivePlayback(
                target = nextTarget,
                option = preferred,
                nextEpisode = nextNext,
                episodeQueue = current.episodeQueue,
            )
        }
    }

    // Abertura vinda da Home: os itens já são títulos das fontes de
    // filmes/séries (Pobreflix), então abrem direto na página do título.
    var pendingAnime by remember { mutableStateOf<AnimesFhdSource.AnimeItem?>(null) }
    var pendingKey by remember { mutableStateOf(0L) }
    var resolveError by remember { mutableStateOf<String?>(null) }

    fun openHomeAnime(item: AnimesFhdSource.AnimeItem) {
        animeOriginTab = Tab.INICIO
        resolveError = null
        pendingAnime = item
        pendingKey = System.currentTimeMillis()
        selected = Tab.BUSCAR
    }

    /** Botão Assistir do destaque: abre os episódios e já pede o 1º não assistido. */
    fun playHomeAnime(item: AnimesFhdSource.AnimeItem) {
        animeOriginTab = Tab.INICIO
        resolveError = null
        scope.launch {
            val anime = item
            pendingAnime = anime
            pendingKey = System.currentTimeMillis()
            selected = Tab.BUSCAR
            val versionKey = Sources.defaultVersionKey(anime)
            val eps = withContext(Dispatchers.IO) {
                runCatching { Sources.episodes(anime, versionKey).second }
                    .getOrDefault(emptyList())
            }
            if (eps.isEmpty()) {
                DebugLog.w("Source", "home_play_no_episodes source=${item.sourceId}")
                resolveError = "Não encontrei episódios de \"${item.title}\" nas fontes."
                return@launch
            }
            val animeKey = normalizeAnimeKey(anime.effectiveUrl)
            val watchedUrls = episodeProgressEntities
                .filter { it.source == anime.sourceId && it.animeKey == animeKey && it.isWatched }
                .map { it.episodeUrl }
                .toSet()
            val targetEp = eps.firstOrNull { it.effectiveUrl !in watchedUrls } ?: eps.first()
            val basePos = watching.firstOrNull {
                it.source == anime.sourceId && it.animeUrl == anime.effectiveUrl &&
                    it.episodeUrl == targetEp.effectiveUrl
            }?.positionMs ?: 0L
            requestPlay(
                PlayTarget(
                    animeTitle = anime.title,
                    animeUrl = anime.effectiveUrl,
                    coverUrl = anime.coverUrl,
                    episodeNumber = formatNumber(targetEp.number),
                    episodeUrl = targetEp.effectiveUrl,
                    episodeId = targetEp.id,
                    basePositionMs = basePos,
                    versionKey = versionKey,
                    sourceId = anime.sourceId,
                    episodeQueue = eps,
                ),
            )
        }
    }

    fun openAnimeFromSaved(title: String, animeUrl: String, coverUrl: String?, sourceId: String = PobreflixSource.name) {
        animeOriginTab = selected
        pendingAnime = AnimesFhdSource.AnimeItem(
            id = 0,
            title = title, coverUrl = coverUrl, category = "", year = 0, audios = emptyList(),
            sourceId = sourceId.ifBlank { PobreflixSource.name },
            animeUrl = animeUrl,
        )
        pendingKey = System.currentTimeMillis()
    }

    BackHandler(enabled = !disclaimerAccepted) { }
    BackHandler(enabled = showSettings) { showSettings = false }
    BackHandler(enabled = playTarget != null) {
        dismissStreamPicker()
    }

    MaterialTheme(colorScheme = if (dark) MaouAmoledScheme else MaouLightScheme) {
      CompositionLocalProvider(LocalIsTelevision provides isTv) {
        // O Scaffold fica sempre composto e o player entra como overlay por cima:
        // sair do player não descarta o estado da tela de baixo (busca/detalhes).
        // Em TV, o padding extra evita overscan.
        Box(
            modifier = if (isTv && activePlayback == null) {
                Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 10.dp)
            } else {
                Modifier.fillMaxSize()
            },
        ) {
        Scaffold(
            topBar = {
                // A Home já tem o próprio título; barra superior só nas demais abas.
                if (selected != Tab.INICIO && !(selected == Tab.BUSCAR && searchAnimeOpen)) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("MaouMovie", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                ) {
                    // Altura mínima 80dp (não fixa): ícone + rótulo cabem sem
                    // corte mesmo com font_scale maior. minHeight preserva o
                    // padrão Material 3 e cresce se o texto precisar.
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Tab.entries.forEach { tab ->
                            val tabSelected = selected == tab
                            val tabColor = if (tabSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 80.dp)
                                    .focusRing(RoundedCornerShape(12.dp))
                                    .selectable(
                                        selected = tabSelected,
                                        role = Role.Tab,
                                        onClick = {
                                            DebugLog.d("Tv", "tab_select tab=${tab.name}")
                                            selected = tab
                                            if (tab != Tab.BUSCAR) {
                                                searchAnimeOpen = false
                                                pendingAnime = null
                                                animeOriginTab = Tab.BUSCAR
                                            }
                                        },
                                    )
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    tab.glyph,
                                    fontSize = 20.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = tabColor,
                                )
                                Text(
                                    tab.label,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    color = tabColor,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                val bannerRelease = availableUpdate
                if (bannerRelease != null &&
                    !updateBannerDismissed &&
                    !(selected == Tab.BUSCAR && searchAnimeOpen)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Nova versão disponível: ${bannerRelease.tagName}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { showSettings = true }) {
                                Text("Ver")
                            }
                            TextButton(onClick = { updateBannerDismissed = true }) {
                                Text("×")
                            }
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selected) {
                    Tab.INICIO -> HomeScreen(
                        state = homeState,
                        onOpenAnime = { openHomeAnime(it) },
                        onPlayAnime = { playHomeAnime(it) },
                    )
                    Tab.MAIS -> MaisScreen(
                        onOpenSettings = {
                            showSettings = true
                            scope.launch {
                                cacheBytes = withContext(Dispatchers.IO) {
                                    CacheStore.sizeBytes(context)
                                }
                            }
                        },
                        watching = watching,
                        favorites = favorites,
                        isFavorite = { w -> favorites.any { it.animeUrl == w.animeUrl } },
                        onToggleFavorite = { toggleFavoriteForWatch(it) },
                        onRequestPlay = { requestPlay(it) },
                        onRemoveWatching = { animeUrl ->
                            scope.launch(Dispatchers.IO) {
                                dao.deleteAnimeProgressByUrl(animeUrl)
                            }
                        },
                        onOpenAnime = { w ->
                            openAnimeFromSaved(w.title, w.animeUrl, w.coverUrl, w.source)
                            selected = Tab.BUSCAR
                        },
                        onRestore = { data ->
                            scope.launch(Dispatchers.IO) {
                                dao.replaceAllFromBackup(data.favorites, data.watching)
                            }
                        },
                    )
                    Tab.BUSCAR -> SearchScreen(
                        favoriteUrls = favorites.map { it.animeUrl }.toSet(),
                        onToggleFavorite = { toggleFavorite(it) },
                        onRequestPlay = { requestPlay(it) },
                        onMarkWatched = { target, previousEpisodes ->
                            markEpisode(target, previousEpisodes)
                        },
                        watching = watching,
                        episodeProgress = episodeProgressEntities,
                        pendingAnime = pendingAnime,
                        pendingKey = pendingKey,
                        onAnimeOpenStateChanged = { open ->
                            searchAnimeOpen = open
                            if (open && pendingAnime == null) animeOriginTab = Tab.BUSCAR
                        },
                        onBackFromAnimePage = {
                            searchAnimeOpen = false
                            if (animeOriginTab != Tab.BUSCAR) {
                                selected = animeOriginTab
                                pendingAnime = null
                                pendingKey++
                            }
                        },
                    )
                    Tab.FAVORITOS -> FavoritesScreen(
                        favorites = favorites,
                        onRemove = { fav ->
                            scope.launch(Dispatchers.IO) {
                                dao.deleteFavoriteByUrl(fav.animeUrl)
                            }
                        },
                        onOpen = { fav ->
                            openAnimeFromSaved(fav.title, fav.animeUrl, fav.coverUrl, fav.source)
                            selected = Tab.BUSCAR
                        },
                    )
                }
                }
            }
        }

        playTarget?.let { target ->
            StreamPickerSheet(
                target = target,
                options = sheetOptions,
                loading = sheetLoading,
                error = sheetError,
                preferredKey = preferredKey,
                onDismiss = { dismissStreamPicker() },
                onRetry = { requestPlay(target, forceRefresh = true) },
                onChoose = { chooseOption(it, useExternal = false) },
                onChooseExternal = { chooseOption(it, useExternal = true) },
            )
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Configurações") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text("Aparência", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        ThemeMode.entries.forEach { mode ->
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .clickable {
                                        themeMode = mode
                                        prefs.edit().putString("theme_mode", mode.name).apply()
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = themeMode == mode,
                                    onClick = {
                                        themeMode = mode
                                        prefs.edit().putString("theme_mode", mode.name).apply()
                                    },
                                )
                                Column(modifier = Modifier.padding(start = 8.dp)) {
                                    Text(mode.label, fontWeight = FontWeight.SemiBold)
                                    Text(mode.desc, fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Reprodução automática", fontWeight = FontWeight.Bold)
                                Text(
                                    "Avançar para o próximo episódio ao terminar",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = autoPlayNextEpisode,
                                onCheckedChange = { enabled ->
                                    autoPlayNextEpisode = enabled
                                    prefs.edit().putBoolean("auto_play_next_episode", enabled).apply()
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Aviso legal", fontWeight = FontWeight.Bold)
                        Text(
                            Disclaimer.SHORT_SUMMARY,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { showDisclaimerAbout = true },
                            modifier = Modifier.focusRing(RoundedCornerShape(8.dp)),
                        ) {
                            Text("Ver aviso completo")
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Cache de episódios e fontes: %.1f MB / 150 MB".format(
                                cacheBytes / (1024.0 * 1024.0),
                            ),
                            fontWeight = FontWeight.SemiBold,
                        )
                        TextButton(onClick = {
                            confirmClearCache = true
                        }) {
                            Text("Limpar cache")
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Atualizações", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Versão atual: v$installedVersion",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        availableUpdate?.let { release ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Nova versão disponível: ${release.tagName}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        updateStatusMsg?.let { msg ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                msg,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                updateChecking = true
                                updateStatusMsg = null
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        UpdateChecker.checkLatestRelease(context, force = true)
                                    }
                                    updateChecking = false
                                    when (result) {
                                        is UpdateChecker.CheckResult.UpdateAvailable -> {
                                            availableUpdate = result.release
                                            updateBannerDismissed = false
                                            updateStatusMsg = if (result.release.apkUrl != null) {
                                                "Atualização ${result.release.tagName} pronta para baixar."
                                            } else {
                                                result.release.apkUnavailableReason
                                                    ?: "Versão ${result.release.tagName} encontrada, mas sem arquivo .apk verificável na release."
                                            }
                                        }
                                        is UpdateChecker.CheckResult.UpToDate -> {
                                            availableUpdate = null
                                            updateStatusMsg = "Você já está na versão mais recente (v${result.currentVersion})."
                                        }
                                        is UpdateChecker.CheckResult.Error -> {
                                            updateStatusMsg = result.message
                                        }
                                    }
                                }
                            },
                            enabled = !updateChecking && !downloadingUpdate,
                        ) {
                            Text(if (updateChecking) "Buscando..." else "Buscar atualização")
                        }
                        val release = availableUpdate
                        if (release != null) {
                            Spacer(Modifier.height(6.dp))
                            if (release.apkUrl != null) {
                                Button(
                                    onClick = {
                                        updateStatusMsg = null
                                        downloadingUpdate = true
                                        scope.launch {
                                            val outcome = withContext(Dispatchers.IO) {
                                                when (val downloaded =
                                                    UpdateChecker.downloadUpdate(context, release)
                                                ) {
                                                    is UpdateChecker.DownloadResult.Ready -> {
                                                        val installed = UpdateChecker.installVerifiedApk(
                                                            context,
                                                            downloaded.file,
                                                        )
                                                        if (installed) {
                                                            "Atualização verificada. Confirme a instalação na tela do Android."
                                                        } else {
                                                            "O APK baixado não passou na verificação de pacote/assinatura."
                                                        }
                                                    }
                                                    is UpdateChecker.DownloadResult.Error -> downloaded.message
                                                }
                                            }
                                            downloadingUpdate = false
                                            updateStatusMsg = outcome
                                        }
                                    },
                                    enabled = !downloadingUpdate && !updateChecking,
                                ) {
                                    Text(if (downloadingUpdate) "Baixando..." else "Atualizar / Baixar atualização")
                                }
                            } else {
                                Text(
                                    release.apkUnavailableReason
                                        ?: "Release sem asset .apk disponível para download.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSettings = false }) { Text("Fechar") }
                },
            )
        }

        if (confirmClearCache) {
            AlertDialog(
                onDismissRequest = { confirmClearCache = false },
                title = { Text("Limpar cache?") },
                text = {
                    Text(
                        "Episódios, fontes e capas em cache serão apagados " +
                            "(e baixados de novo ao navegar). Seus favoritos e " +
                            "progresso não são afetados.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmClearCache = false
                        CoverCache.clear()
                        cacheBytes = 0L
                        scope.launch(Dispatchers.IO) {
                            CacheStore.clear(context)
                        }
                    }) { Text("Limpar") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmClearCache = false }) { Text("Cancelar") }
                },
            )
        }

        if (showDisclaimerAbout) {
            AlertDialog(
                onDismissRequest = { showDisclaimerAbout = false },
                title = { Text("Aviso legal") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(Disclaimer.fullText, fontSize = 13.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDisclaimerAbout = false }) { Text("Fechar") }
                },
            )
        }

        if (!disclaimerAccepted) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Aviso legal") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(Disclaimer.fullText, fontSize = 13.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        disclaimerAccepted = true
                        prefs.edit().putBoolean("disclaimer_accepted", true).apply()
                        DebugLog.i("App", "disclaimer_accepted")
                    }) {
                        Text("Entendi")
                    }
                },
            )
        }

        resolveError?.let { msg ->
            AlertDialog(
                onDismissRequest = { resolveError = null },
                title = { Text("Título não encontrado") },
                text = { Text(msg) },
                confirmButton = {
                    TextButton(onClick = { resolveError = null }) { Text("Fechar") }
                },
            )
        }

        activePlayback?.let { currentPlayback ->
            EmbeddedPlayerScreen(
                playback = currentPlayback,
                autoPlayNextEpisode = autoPlayNextEpisode,
                onSaveProgress = { target, posMs, durMs, isEnded ->
                    val queueRefs = currentPlayback.episodeQueue.map {
                        EpisodeRef(formatNumber(it.number), it.effectiveUrl)
                    }
                    scope.launch(Dispatchers.IO) {
                        dao.savePlaybackPosition(
                            source = target.sourceId,
                            animeUrl = target.animeUrl,
                            variantKey = normalizeVariantKey(target.versionKey),
                            title = target.animeTitle,
                            coverUrl = target.coverUrl,
                            episodeNumber = target.episodeNumber,
                            episodeUrl = target.episodeUrl,
                            positionMs = posMs,
                            durationMs = durMs,
                            isEnded = isEnded,
                            allEpisodes = queueRefs,
                        )
                    }
                },
                onNextEpisode = { nextEp ->
                    playNextInEmbeddedPlayer(currentPlayback, nextEp)
                },
                onClose = {
                    DebugLog.d("Player", "close_return_to_app")
                    activePlayback = null
                },
            )
        }
      }
    }
}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamPickerSheet(
    target: PlayTarget,
    options: List<StreamOption>,
    loading: Boolean,
    error: String?,
    preferredKey: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onChoose: (StreamOption) -> Unit,
    onChooseExternal: (StreamOption) -> Unit = onChoose,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Fonte e qualidade", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                "${target.animeTitle} — Episódio ${target.episodeNumber}",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            when {
                loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text(" Buscando fontes e resoluções…", Modifier.padding(start = 8.dp))
                }
                error != null -> Column {
                    Text(error, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRetry) { Text("Tentar de novo") }
                        OutlinedButton(onClick = onDismiss) { Text("Fechar") }
                    }
                }
                options.isEmpty() -> Text("Nenhuma fonte disponível para este episódio agora.")
                else -> {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                            itemsIndexed(
                                options,
                                key = { _, opt -> "${opt.sourceId}|${opt.key}|${opt.url}" },
                            ) { _, opt ->
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                    .focusRing(RoundedCornerShape(12.dp))
                                    .clickable { onChoose(opt) },
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            opt.resolutionLabel,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (opt.key == preferredKey) {
                                            Text(
                                                "★ última usada",
                                                color = MaterialTheme.colorScheme.primary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    Text(
                                        "${opt.sourceLabel} • ${opt.mediaKind} • ${opt.sourceId}",
                                        fontSize = 13.sp,
                                    )
                                    val meta = listOfNotNull(
                                        formatSize(opt.sizeBytes).ifBlank { null },
                                        if (opt.audioLang == "por") "Áudio PT-BR" else null,
                                        if (opt.subtitleUrl != null) "legenda" else null,
                                        if (opt.width != null && opt.height != null) {
                                            "${opt.width}×${opt.height}"
                                        } else null,
                                    ).joinToString(" • ")
                                    if (meta.isNotEmpty()) {
                                        Text(meta, fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        TextButton(
                                            onClick = { onChooseExternal(opt) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.heightIn(min = 32.dp),
                                        ) {
                                            Text(
                                                "Abrir em player externo",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        "Se travar no player, volte aqui e escolha outra opção.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onRetry) { Text("Atualizar fontes") }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Placeholder(title: String, body: String) {
    Column(modifier = Modifier.padding(20.dp)) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(body, modifier = Modifier.padding(top = 12.dp), fontSize = 15.sp)
    }
}

private fun formatNumber(n: Double): String =
    if (n == n.toLong().toDouble()) n.toLong().toString() else n.toString()

@Composable
fun MaisScreen(
    onOpenSettings: () -> Unit,
    watching: List<WatchProgress>,
    favorites: List<Favorite>,
    isFavorite: (WatchProgress) -> Boolean,
    onToggleFavorite: (WatchProgress) -> Unit,
    onRequestPlay: (PlayTarget) -> Unit,
    onRemoveWatching: (String) -> Unit,
    onOpenAnime: (WatchProgress) -> Unit,
    onRestore: (BackupData) -> Unit,
) {
    var section by remember { mutableStateOf("continuar") }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = section == "continuar",
                onClick = { section = "continuar" },
                label = { Text("Continuar Assistindo") },
            )
            FilterChip(
                selected = section == "backups",
                onClick = { section = "backups" },
                label = { Text("Backups") },
            )
        }
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            TextButton(onClick = onOpenSettings) {
                Text("⚙ Configurações", maxLines = 1)
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (section == "continuar") {
                ContinueWatchingScreen(
                    watching = watching,
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onRequestPlay = onRequestPlay,
                    onRemove = onRemoveWatching,
                    onOpenAnime = onOpenAnime,
                )
            } else {
                BackupsScreen(
                    favorites = favorites,
                    watching = watching,
                    onRestore = onRestore,
                )
            }
        }
    }
}

@Composable
fun ContinueWatchingScreen(
    watching: List<WatchProgress>,
    isFavorite: (WatchProgress) -> Boolean,
    onToggleFavorite: (WatchProgress) -> Unit,
    onRequestPlay: (PlayTarget) -> Unit,
    onRemove: (String) -> Unit,
    onOpenAnime: (WatchProgress) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busyUrl by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var pendingRemove by remember { mutableStateOf<WatchProgress?>(null) }

    fun play(entry: WatchProgress) {
        msg = null
        val sourceId = entry.source.ifBlank { PobreflixSource.name }
        val animeForKey = AnimesFhdSource.AnimeItem(
            id = 0,
            title = entry.title, coverUrl = entry.coverUrl, category = "", year = 0,
            audios = emptyList(), sourceId = sourceId, animeUrl = entry.animeUrl,
        )
        onRequestPlay(
            PlayTarget(
                animeTitle = entry.title,
                animeUrl = entry.animeUrl,
                coverUrl = entry.coverUrl,
                episodeNumber = entry.episodeNumber,
                episodeUrl = entry.episodeUrl,
                episodeId = Store.idFromUrl(entry.episodeUrl) ?: 0,
                basePositionMs = entry.positionMs,
                versionKey = entry.variantKey.ifBlank { Sources.defaultVersionKey(animeForKey) },
                sourceId = sourceId,
            ),
        )
    }

    fun playNext(entry: WatchProgress) {
        val current = entry.episodeNumber.toDoubleOrNull()
        if (current == null) {
            msg = "Não consegui achar o próximo episódio deste item."
            return
        }
        busyUrl = entry.episodeUrl
        msg = null
        scope.launch {
            try {
                val sourceId = entry.source.ifBlank { PobreflixSource.name }
                val anime = AnimesFhdSource.AnimeItem(
                    id = 0,
                    title = entry.title, coverUrl = entry.coverUrl, category = "", year = 0,
                    audios = emptyList(), sourceId = sourceId, animeUrl = entry.animeUrl,
                )
                val eps = withContext(Dispatchers.IO) {
                    Sources.episodes(anime, Sources.defaultVersionKey(anime)).second
                }
                val next = eps.filter { it.number > current }.minByOrNull { it.number }
                if (next == null) {
                    msg = "Você já está no último episódio de ${entry.title}."
                    return@launch
                }
                onRequestPlay(
                    PlayTarget(
                        animeTitle = entry.title,
                        animeUrl = next.animeUrl.ifBlank { entry.animeUrl },
                        coverUrl = entry.coverUrl,
                        episodeNumber = formatNumber(next.number),
                        episodeUrl = next.effectiveUrl,
                        episodeId = next.id,
                        basePositionMs = 0,
                        versionKey = entry.variantKey.ifBlank { Sources.defaultVersionKey(anime) },
                        sourceId = sourceId,
                    ),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: AnimesFhdSource.SourceException) {
                msg = e.message
            } catch (e: Exception) {
                msg = "Não consegui ir para o próximo episódio: ${e.message ?: "tente de novo"}"
            } finally {
                busyUrl = null
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Continuar Assistindo", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        msg?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        if (watching.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Nada por aqui ainda. Busque um título, abra um episódio e ele aparece " +
                    "nesta lista com o tempo assistido.",
            )
            return@Column
        }
        LazyColumn(modifier = Modifier.padding(top = 10.dp)) {
            itemsIndexed(
                watching,
                key = { _, w -> "${w.source}|${w.animeUrl}|${w.episodeUrl}" },
            ) { _, w ->
                val busy = busyUrl == w.episodeUrl
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(
                            w.coverUrl,
                            Modifier
                                .size(52.dp, 72.dp)
                                .clip(RoundedCornerShape(9.dp)),
                        )
                        Column(modifier = Modifier.padding(start = 10.dp).weight(1f)) {
                            Text(
                                w.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Ep. ${w.episodeNumber} • ${Store.formatPosition(w.positionMs)}" +
                                    if (w.updatedAtEpochMs > 0) {
                                        " • ${Store.formatDateTime(w.updatedAtEpochMs)}"
                                    } else "",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { play(w) },
                            enabled = !busy,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Assistir",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        IconButton(
                            onClick = { playNext(w) },
                            enabled = !busy,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                SkipNextVector,
                                contentDescription = "Próximo episódio",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        IconButton(
                            onClick = { onOpenAnime(w) },
                            enabled = !busy,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = "Detalhes",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        IconButton(
                            onClick = { pendingRemove = w },
                            enabled = !busy,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Remover",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        IconButton(
                            onClick = { onToggleFavorite(w) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Text(
                                if (isFavorite(w)) "★" else "☆",
                                fontSize = 20.sp,
                                color = if (isFavorite(w)) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }
        pendingRemove?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingRemove = null },
                title = { Text("Remover do Continuar Assistindo?") },
                text = { Text("${target.title} — Episódio ${target.episodeNumber} sairá da lista.") },
                confirmButton = {
                    TextButton(onClick = {
                        onRemove(target.animeUrl)
                        pendingRemove = null
                    }) { Text("Remover") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRemove = null }) { Text("Cancelar") }
                },
            )
        }
    }
}

@Composable
fun FavoritesScreen(
    favorites: List<Favorite>,
    onRemove: (Favorite) -> Unit,
    onOpen: (Favorite) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Favoritos", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (favorites.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("Nenhum favorito ainda. Na busca, use ☆ Favoritar em um título para salvar aqui.")
            return@Column
        }
        LazyColumn(modifier = Modifier.padding(top = 12.dp)) {
            itemsIndexed(
                favorites,
                key = { _, fav -> "${fav.source}|${fav.animeUrl}" },
            ) { _, fav ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        .focusRing(RoundedCornerShape(12.dp))
                        .clickable { onOpen(fav) },
                ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CoverImage(
                                fav.coverUrl,
                                Modifier
                                    .size(76.dp, 108.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(fav.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                Text(
                                "${fav.source}" +
                                    if (fav.addedAtEpochMs > 0) " • ${Store.formatDateTime(fav.addedAtEpochMs)}" else "",
                                fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onRemove(fav) }) {
                                Text(
                                    "★",
                                    fontSize = 26.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                }
            }
        }
    }
}

private data class PendingRestore(val data: BackupData, val label: String)

@Composable
fun BackupsScreen(
    favorites: List<Favorite>,
    watching: List<WatchProgress>,
    onRestore: (BackupData) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var msg by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<PendingRestore?>(null) }
    var pendingDelete by remember { mutableStateOf<File?>(null) }
    var countsByPath by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(Unit) {
        files = withContext(Dispatchers.IO) { Store.listInternalBackups(context) }
    }

    // Contagens dos arquivos lidas fora da composição (nada de IO na thread de UI).
    LaunchedEffect(files) {
        countsByPath = withContext(Dispatchers.IO) {
            files.associate { f ->
                f.absolutePath to (runCatching {
                    val d = Store.parseBackup(Store.readBackupFile(f))
                    "${d.favorites.size} favoritos • ${d.watching.size} em andamento"
                }.getOrElse { "ilegível/corrompido" })
            }
        }
    }

    fun currentData() = BackupData(
        version = 1,
        exportedAtEpochMs = System.currentTimeMillis(),
        favorites = favorites,
        watching = watching,
    )

    // SAF: salvar em arquivo escolhido pelo usuário.
    val createDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        error = null
        scope.launch {
            try {
                val json = withContext(Dispatchers.IO) { Store.backupToJson(currentData()) }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                        ?: throw Store.BackupException("Não consegui escrever no arquivo escolhido.")
                }
                msg = "Backup salvo no arquivo (${favorites.size} favoritos, ${watching.size} em andamento)."
            } catch (e: Store.BackupException) {
                error = e.message
                msg = null
            } catch (e: Exception) {
                error = "Erro ao salvar o arquivo: ${e.message ?: "tente de novo"}"
                msg = null
            }
        }
    }

    // SAF: restaurar de um arquivo escolhido pelo usuário.
    val openDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        error = null
        msg = null
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { Store.readBackupText(it) }
                        ?: throw Store.BackupException("Não consegui ler o arquivo escolhido.")
                }
                val data = Store.parseBackup(text) // valida antes de qualquer confirmação
                pending = PendingRestore(data, "arquivo escolhido")
            } catch (e: Store.BackupException) {
                error = e.message
            } catch (e: Exception) {
                error = "Erro ao ler o backup: ${e.message ?: "arquivo inválido"}"
            }
        }
    }

    fun suggestFileName(): String {
        val stamp = java.text.SimpleDateFormat(
            "yyyyMMdd-HHmmss", java.util.Locale.US,
        ).format(java.util.Date())
        return "maou-backup-$stamp.json"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text("Backups (local)", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Salva e restaura, somente neste aparelho:\n" +
                "• Continuar Assistindo (com o tempo assistido de cada episódio)\n" +
                "• Favoritos\n\n" +
                "Restaurar substitui a lista atual — por isso pede confirmação antes.",
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                error = null
                scope.launch {
                    try {
                        val file = withContext(Dispatchers.IO) {
                            Store.writeInternalBackup(context, currentData())
                        }
                        files = withContext(Dispatchers.IO) {
                            Store.listInternalBackups(context)
                        }
                        msg = "Backup criado: ${file.name} (${favorites.size} favoritos, ${watching.size} em andamento)."
                    } catch (e: Exception) {
                        error = "Não consegui criar o backup: ${e.message ?: "tente de novo"}"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Criar backup agora") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { createDoc.launch(suggestFileName()) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Salvar backup em arquivo…") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { openDoc.launch(arrayOf("application/json", "text/plain", "*/*")) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Restaurar de arquivo…") }

        msg?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = MaterialTheme.colorScheme.primary)
        }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(16.dp))
        Text("Backups neste aparelho", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (files.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Nenhum backup interno ainda. Toque em “Criar backup agora”.", fontSize = 14.sp)
        }
        Spacer(Modifier.height(8.dp))
        files.forEach { file ->
                Card(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(file.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        val counts = countsByPath[file.absolutePath] ?: "…"
                        Text("${Store.backupFileLabel(file)} • $counts", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(onClick = {
                                error = null
                                msg = null
                                scope.launch {
                                    try {
                                        val data = withContext(Dispatchers.IO) {
                                            Store.parseBackup(Store.readBackupFile(file))
                                        }
                                        pending = PendingRestore(data, file.name)
                                    } catch (e: Store.BackupException) {
                                        error = e.message
                                    } catch (e: Exception) {
                                        error = "Não consegui ler ${file.name}: ${e.message ?: "arquivo inválido"}"
                                    }
                                }
                            }) { Text("Restaurar") }
                            TextButton(onClick = {
                                pendingDelete = file
                            }) { Text("Excluir") }
                        }
                    }
                }
        }
    }

    pendingDelete?.let { f ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Excluir backup?") },
            text = { Text("${f.name} será apagado deste aparelho. Essa ação não pode ser desfeita.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { f.delete() } }
                        files = withContext(Dispatchers.IO) {
                            Store.listInternalBackups(context)
                        }
                        msg = "Backup excluído: ${f.name}"
                        error = null
                        pendingDelete = null
                    }
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") }
            },
        )
    }

    pending?.let { p ->
        val datePart = if (p.data.exportedAtEpochMs > 0) {
            " de ${Store.formatDateTime(p.data.exportedAtEpochMs)}"
        } else {
            ""
        }
        val detailPart = "\n\n• ${p.data.favorites.size} favoritos\n" +
            "• ${p.data.watching.size} em andamento (com o tempo assistido)\n\n" +
            "Isso substitui seus favoritos e sua lista atual. Continuar?"
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Restaurar backup?") },
            text = {
                Text("Backup (${p.label})$datePart$detailPart")
            },
            confirmButton = {
                TextButton(onClick = {
                    onRestore(p.data)
                    pending = null
                    error = null
                    msg = "Backup restaurado (${p.data.favorites.size} favoritos, " +
                        "${p.data.watching.size} em andamento)."
                }) { Text("Restaurar") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
fun SearchScreen(
    favoriteUrls: Set<String>,
    onToggleFavorite: (AnimesFhdSource.AnimeItem) -> Unit,
    onRequestPlay: (PlayTarget) -> Unit,
    onMarkWatched: (EpisodeMarkTarget, List<EpisodeRef>) -> Unit,
    watching: List<WatchProgress>,
    episodeProgress: List<EpisodeProgressEntity> = emptyList(),
    pendingAnime: AnimesFhdSource.AnimeItem?,
    pendingKey: Long,
    onAnimeOpenStateChanged: (Boolean) -> Unit,
    onBackFromAnimePage: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<AnimesFhdSource.AnimeItem>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }

    var selectedSource by remember { mutableStateOf(Sources.ALL) }
    var sourceNotices by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedAnime by remember { mutableStateOf<AnimesFhdSource.AnimeItem?>(null) }
    var versions by remember { mutableStateOf<List<AnimesFhdSource.Version>>(emptyList()) }
    var episodes by remember { mutableStateOf<List<AnimesFhdSource.EpisodeItem>>(emptyList()) }
    var selectedVersionKey by remember { mutableStateOf<String?>(null) }
    var playMsg by remember { mutableStateOf<String?>(null) }
    var batchTarget by remember { mutableStateOf<EpisodeMarkTarget?>(null) }
    var batchRefs by remember { mutableStateOf<List<EpisodeRef>>(emptyList()) }
    var synopsisExpanded by remember { mutableStateOf(false) }
    var searchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var episodesJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var episodesSeq by remember { mutableStateOf(0L) }

    fun doSearch(q: String, sourceOverride: String? = null) {
        // Nova busca cancela a anterior: resposta antiga não sobrescreve a atual.
        searchJob?.cancel()
        loading = true
        error = null
        playMsg = null
        sourceNotices = emptyList()
        val effectiveSource = sourceOverride ?: selectedSource
        // Populares (query vazia) vêm da fonte principal; com texto, todas as selecionadas
        // em paralelo, 25s por fonte — uma fora do ar vira aviso, não derruba a busca.
        // (9s era curto demais para mirror/CDN lento: a Home e a busca vazia
        // voltavam vazias por timeout silencioso.)
        val targets = if (q.isBlank()) {
            listOf(PobreflixSource.name)
        } else if (effectiveSource == Sources.ALL || effectiveSource == "Dublados") {
            Sources.ids
        } else {
            listOf(effectiveSource)
        }
        searchJob = scope.launch {
            val jobs = targets.map { src ->
                async(Dispatchers.IO) {
                    val found = withTimeoutOrNull(25_000) {
                        try {
                            Result.success(Sources.search(src, q))
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure<List<AnimesFhdSource.AnimeItem>>(e)
                        }
                    }
                    src to (found ?: Result.failure(Exception("demorou para responder (tempo esgotado)")))
                }
            }
            val settled = jobs.awaitAll()
            val notices = mutableListOf<String>()
            val combined = mutableListOf<AnimesFhdSource.AnimeItem>()
            settled.forEach { (src, result) ->
                result.onSuccess { combined += it }
                    .onFailure { e ->
                        DebugLog.w("Source", "search_failed source=$src error=${e.javaClass.simpleName} msg=${e.message?.take(120)}")
                        notices += "$src: ${e.message ?: "falhou"}"
                    }
            }
            val filtered = if (effectiveSource == "Dublados") {
                combined.filter { item ->
                    item.audios.any { it.equals("dublado", ignoreCase = true) }
                }
            } else {
                combined
            }
            results = filtered.distinctBy { it.sourceId + "|" + it.effectiveUrl }
            sourceNotices = notices
            if (results.isEmpty() && notices.isNotEmpty() && q.isNotBlank()) {
                error = "Nenhuma fonte respondeu com resultados. ${notices.joinToString(" ")}"
            }
            searched = true
            loading = false
        }
    }

    fun loadEpisodes(
        anime: AnimesFhdSource.AnimeItem,
        versionKey: String,
        forceRefresh: Boolean = false,
    ) {
        episodesJob?.cancel()
        val seq = ++episodesSeq
        selectedAnime = anime
        selectedVersionKey = versionKey
        synopsisExpanded = false
        onAnimeOpenStateChanged(true)
        loading = forceRefresh
        error = null
        playMsg = null
        episodesJob = scope.launch {
            var hasDisplayedCache = false
            try {
                val cachedMeta = withContext(Dispatchers.IO) {
                    CacheStore.loadMetadata(context, anime.sourceId, anime.effectiveUrl)
                }?.takeIf { it.isFresh }
                var workingAnime = if (cachedMeta != null) {
                    anime.copy(
                        coverUrl = cachedMeta.anime.coverUrl ?: anime.coverUrl,
                        description = cachedMeta.anime.description.ifBlank { anime.description },
                    )
                } else {
                    anime
                }
                selectedAnime = workingAnime

                if (!forceRefresh) {
                    val cached = withContext(Dispatchers.IO) {
                        CacheStore.loadEpisodes(
                            context,
                            anime.sourceId,
                            anime.effectiveUrl,
                            versionKey,
                        )
                    }
                    if (cached != null) {
                        workingAnime = workingAnime.copy(
                            coverUrl = workingAnime.coverUrl ?: cached.anime.coverUrl,
                            description = workingAnime.description.ifBlank { cached.anime.description },
                        )
                        selectedAnime = workingAnime
                        versions = cached.versions
                        episodes = cached.episodes
                        hasDisplayedCache = true
                        loading = false
                        if (cached.isFresh) {
                            // Cache fresco de episódios, mas sem sinopse (ex.: descrição
                            // em inglês higienizada do cache antigo): busca em 2º plano.
                            if (workingAnime.description.isBlank()) {
                                val desc = withContext(Dispatchers.IO) {
                                    runCatching { Sources.description(workingAnime) }.getOrDefault("")
                                }
                                if (desc.isNotBlank() && selectedAnime?.effectiveUrl == workingAnime.effectiveUrl) {
                                    val updated = workingAnime.copy(description = desc)
                                    selectedAnime = updated
                                    withContext(Dispatchers.IO) {
                                        CacheStore.saveMetadata(context, updated)
                                    }
                                }
                            }
                            return@launch
                        }
                    } else {
                        loading = true
                    }
                }
                // Carrega episódios primeiro (sem bloquear esperando a sinopse!).
                val data = withContext(Dispatchers.IO) {
                    Sources.episodes(workingAnime, versionKey)
                }
                if (seq != episodesSeq) return@launch
                selectedAnime = workingAnime
                versions = data.first
                episodes = data.second
                loading = false
                withContext(Dispatchers.IO) {
                    CacheStore.saveEpisodes(
                        context,
                        workingAnime,
                        versionKey,
                        data.first,
                        data.second,
                    )
                }
                // Busca sinopse em segundo plano (não bloqueia a lista de episódios).
                if (workingAnime.description.isBlank() || forceRefresh) {
                    val desc = withContext(Dispatchers.IO) {
                        runCatching { Sources.description(workingAnime) }.getOrDefault("")
                    }
                    if (desc.isNotBlank() && selectedAnime?.effectiveUrl == workingAnime.effectiveUrl) {
                        val updated = workingAnime.copy(description = desc)
                        selectedAnime = updated
                        withContext(Dispatchers.IO) {
                            CacheStore.saveMetadata(context, updated)
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: AnimesFhdSource.SourceException) {
                if (seq == episodesSeq && !hasDisplayedCache) {
                    error = e.message
                    versions = emptyList()
                    episodes = emptyList()
                }
            } catch (e: Exception) {
                if (seq == episodesSeq && !hasDisplayedCache) {
                    error = "Erro ao listar episódios: ${e.message ?: "tente de novo"}"
                    versions = emptyList()
                    episodes = emptyList()
                }
            } finally {
                if (seq == episodesSeq) loading = false
            }
        }
    }

    fun closeAnimePage() {
        episodesJob?.cancel()
        episodesJob = null
        episodesSeq++
        selectedAnime = null
        onAnimeOpenStateChanged(false)
        episodes = emptyList()
        versions = emptyList()
        loading = false
        selectedVersionKey = null
        playMsg = null
        error = null
        onBackFromAnimePage()
    }

    BackHandler(enabled = selectedAnime != null) {
        closeAnimePage()
    }

    fun playEpisode(ep: AnimesFhdSource.EpisodeItem) {
        val anime = selectedAnime ?: return
        playMsg = null
        error = null
        val animeUrl = ep.animeUrl.ifBlank { anime.effectiveUrl }
        val episodeUrl = ep.effectiveUrl
        val normVariant = normalizeVariantKey(selectedVersionKey)
        val normEp = normalizeEpisodeNumber(formatNumber(ep.number))
        val animeKey = normalizeAnimeKey(animeUrl)
        val epRow = episodeProgress.firstOrNull {
            it.source == anime.sourceId &&
                it.animeKey == animeKey &&
                it.episodeNumber == normEp &&
                (it.variantKey == normVariant || it.variantKey == "default")
        }
        val basePosition = if (epRow != null && !epRow.isWatched && epRow.lastPositionMs > 0L) {
            epRow.lastPositionMs
        } else {
            watching.firstOrNull {
                it.source == anime.sourceId && it.episodeUrl == episodeUrl
            }?.positionMs ?: 0L
        }
        onRequestPlay(
            PlayTarget(
                animeTitle = anime.title,
                animeUrl = animeUrl,
                coverUrl = anime.coverUrl,
                episodeNumber = formatNumber(ep.number),
                episodeUrl = episodeUrl,
                episodeId = ep.id,
                basePositionMs = basePosition,
                versionKey = selectedVersionKey.orEmpty(),
                sourceId = anime.sourceId,
                episodeQueue = episodes,
            ),
        )
    }

    // Ao abrir a aba, mostra os populares da fonte (como o Go com query vazia).
    LaunchedEffect(Unit) {
        if (!searched && results.isEmpty()) doSearch("")
    }

    // Vindo de Favoritos/Continuar: abre direto os episódios daquele anime.
    LaunchedEffect(pendingKey) {
        pendingAnime?.let { anime -> loadEpisodes(anime, Sources.defaultVersionKey(anime)) }
    }

    batchTarget?.let { target ->
        AlertDialog(
            onDismissRequest = {
                batchTarget = null
                batchRefs = emptyList()
            },
            title = { Text("Marcar episódios anteriores?") },
            text = {
                Text(
                    "${batchRefs.size} episódio(s) anterior(es) a ${target.episodeNumber} " +
                        "serão marcados como assistidos.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onMarkWatched(target, batchRefs)
                    batchTarget = null
                    batchRefs = emptyList()
                }) { Text("Marcar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    batchTarget = null
                    batchRefs = emptyList()
                }) { Text("Cancelar") }
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val anime = selectedAnime

        if (anime == null) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text(
                                "Pesquise por nome, gênero ou estúdio...",
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = "Buscar",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp),
                            )
                        },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            cursorColor = MaterialTheme.colorScheme.primary,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { doSearch(query) },
                            onDone = { doSearch(query) },
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { doSearch(query) },
                        enabled = !loading,
                        shape = CircleShape,
                        modifier = Modifier.size(52.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = "Buscar",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    (listOf(Sources.ALL) + Sources.ids + listOf("Dublados")).forEach { src ->
                        FilterChip(
                            selected = selectedSource == src,
                            onClick = {
                                selectedSource = src
                                if (query.isNotBlank() && !loading) doSearch(query, src)
                            },
                            label = { Text(src, fontSize = 12.sp, maxLines = 1) },
                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        } else {
            // Página de anime: o cabeçalho da busca fica oculto. Esta barra mínima
            // usa safe-drawing/status-bar padding e evita corte de notch/recuo.
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { closeAnimePage() }) {
                        Text(
                            "‹ Resultados",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        anime.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                        maxLines = 1,
                    )
                }
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp).weight(1f)) {

        if (anime == null) {
            if (loading) {
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    repeat(3) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(10.dp),
                        ) {
                            SkeletonBlock(
                                modifier = Modifier.size(72.dp, 104.dp),
                                shape = RoundedCornerShape(12.dp),
                            )
                            Column(
                                modifier = Modifier.padding(start = 12.dp).weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SkeletonBlock(Modifier.fillMaxWidth(0.72f).height(18.dp))
                                SkeletonBlock(Modifier.fillMaxWidth(0.45f).height(14.dp))
                                SkeletonBlock(Modifier.width(70.dp).height(16.dp))
                            }
                        }
                    }
                }
            }
            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            if (sourceNotices.isNotEmpty() && error == null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    sourceNotices.joinToString("\n"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            if (searched && !loading && results.isEmpty() && error == null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "Nada encontrado para essa busca. Confira o nome ou tente outro termo.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            }
            if (searched && results.isNotEmpty()) {
                Text(
                    "Resultados da busca",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                )
            }
            LazyColumn(modifier = Modifier.padding(top = 6.dp)) {
                itemsIndexed(
                    results,
                    key = { _, item -> "${item.sourceId}|${item.effectiveUrl}" },
                ) { _, item ->
                    val isFav = item.effectiveUrl in favoriteUrls
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 9.dp)
                            .focusRing(RoundedCornerShape(16.dp))
                            .clickable { loadEpisodes(item, Sources.defaultVersionKey(item)) },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverImage(
                                item.coverUrl,
                                Modifier
                                    .size(72.dp, 104.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                            Column(
                                modifier = Modifier.padding(start = 12.dp).weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    item.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                ) {
                                    if (item.year > 0) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer)
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                        ) {
                                            Text(item.year.toString(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    val audioLabel = item.audios.joinToString(" • ") { audio ->
                                        audio.replaceFirstChar { it.titlecase() }
                                    }
                                    if (audioLabel.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                        ) {
                                            Text(audioLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(item.sourceId, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                            IconButton(onClick = { onToggleFavorite(item) }) {
                                Text(
                                    if (isFav) "★" else "☆",
                                    fontSize = 24.sp,
                                    color = if (isFav) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val animeUrl = anime.effectiveUrl
            val isFav = animeUrl in favoriteUrls
            LazyColumn(modifier = Modifier.padding(top = 10.dp)) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        CoverImage(
                            anime.coverUrl,
                            Modifier
                                .size(96.dp, 136.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Column(
                            modifier = Modifier.padding(start = 14.dp).weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(verticalAlignment = Alignment.Top) {
                                Text(
                                    anime.title,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(onClick = {
                                    onToggleFavorite(
                                        anime.copy(animeUrl = animeUrl),
                                    )
                                }) {
                                    Text(
                                        if (isFav) "★" else "☆",
                                        fontSize = 27.sp,
                                        color = if (isFav) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                            val meta = listOfNotNull(
                                anime.sourceId,
                                anime.year.takeIf { it > 0 }?.toString(),
                                anime.audios.joinToString(" / ") { it.replaceFirstChar { c -> c.titlecase() } }
                                    .takeIf { it.isNotBlank() },
                            ).joinToString(" • ")
                            if (meta.isNotBlank()) {
                                Text(
                                    meta,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val tags = anime.category
                                .split(",", "•")
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                            if (tags.isNotBlank()) {
                                Text(
                                    tags,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    loadEpisodes(
                                        anime,
                                        selectedVersionKey ?: Sources.defaultVersionKey(anime),
                                        forceRefresh = true,
                                    )
                                },
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.padding(top = 6.dp).heightIn(min = 36.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            ) {
                                Text(
                                    "Atualizar lista",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    }
                    if (anime.description.isNotBlank()) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            Text(
                                anime.description,
                                maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 20.sp,
                            )
                            TextButton(
                                onClick = { synopsisExpanded = !synopsisExpanded },
                                modifier = Modifier.padding(start = 0.dp),
                            ) {
                                Text(if (synopsisExpanded) "Ver menos" else "Ver mais")
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (versions.isNotEmpty()) {
                        Text("Versão (temporada/áudio):", fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            versions.forEach { v ->
                                FilterChip(
                                    selected = selectedVersionKey == v.key,
                                    onClick = {
                                        if (selectedVersionKey != v.key) loadEpisodes(anime, v.key)
                                    },
                                    label = { Text(v.label) },
                                )
                            }
                        }
                    }
                    if (loading) {
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator()
                            Text(" Carregando episódios…", Modifier.padding(start = 8.dp))
                        }
                    }
                    error?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    playMsg?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    if (!loading && episodes.isEmpty() && error == null) {
                        Spacer(Modifier.height(12.dp))
                        Text("Nenhum episódio encontrado nesta versão.")
                    }
                }
                item {
                    Row(
                        modifier = Modifier.padding(top = 16.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Episódios", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            " (${episodes.size})",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                itemsIndexed(
                    episodes,
                    key = { _, ep -> "${ep.effectiveUrl}|${ep.number}" },
                ) { _, ep ->
                    val episodeSource = ep.sourceId.ifBlank { anime.sourceId }
                    val episodeAnimeUrl = ep.animeUrl.ifBlank { anime.effectiveUrl }
                    val animeKey = normalizeAnimeKey(episodeAnimeUrl)
                    val normVariant = normalizeVariantKey(selectedVersionKey)
                    val normEp = normalizeEpisodeNumber(formatNumber(ep.number))
                    val allRefs = episodes.map { EpisodeRef(formatNumber(it.number), it.effectiveUrl) }
                    val markTarget = EpisodeMarkTarget(
                        source = episodeSource,
                        title = anime.title,
                        animeUrl = episodeAnimeUrl,
                        coverUrl = anime.coverUrl,
                        episodeNumber = formatNumber(ep.number),
                        episodeUrl = ep.effectiveUrl,
                        variantKey = normVariant,
                        allEpisodes = allRefs,
                    )
                    val epEntity = episodeProgress.firstOrNull {
                        it.source == episodeSource &&
                            it.animeKey == animeKey &&
                            it.episodeNumber == normEp &&
                            (it.variantKey == normVariant || it.variantKey == "default")
                    }
                    val isWatched = epEntity?.isWatched == true
                    val inProgressPosMs = if (!isWatched && epEntity != null && epEntity.lastPositionMs > 0L) {
                        epEntity.lastPositionMs
                    } else 0L
                    val inProgressDurMs = if (inProgressPosMs > 0L) epEntity?.durationMs ?: 0L else 0L
                    val previousRefs = episodes
                        .filter { it.number < ep.number }
                        .distinctBy { it.effectiveUrl }
                        .map { EpisodeRef(formatNumber(it.number), it.effectiveUrl) }
                    val hasProgress = inProgressPosMs > 0L
                    val progressFraction = when {
                        !hasProgress -> 0f
                        inProgressDurMs > 0L -> (inProgressPosMs.toFloat() / inProgressDurMs.toFloat()).coerceIn(0.05f, 1f)
                        else -> 0.55f
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            .focusRing(RoundedCornerShape(14.dp))
                            .clickable { playEpisode(ep) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Ep. ${formatNumber(ep.number)}" +
                                            if (ep.title.isNotBlank()) " — ${ep.title}" else "",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    @OptIn(ExperimentalLayoutApi::class)
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        when {
                                            hasProgress -> {
                                                // Compact clock chip: e.g. [🕒 17:03] — replaces "Em andamento •"
                                                Row(
                                                    modifier = Modifier
                                                        .align(Alignment.CenterVertically)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                                        .border(
                                                            1.dp,
                                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                                            RoundedCornerShape(8.dp),
                                                        )
                                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Icon(
                                                        ClockBadgeVector,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Text(
                                                        Store.formatPosition(inProgressPosMs),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                    )
                                                }
                                            }
                                            isWatched -> Text(
                                                "✓ Assistido",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.align(Alignment.CenterVertically),
                                            )
                                        }
                                        TextButton(
                                            onClick = { onMarkWatched(markTarget, emptyList()) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            modifier = Modifier
                                                .align(Alignment.CenterVertically)
                                                .heightIn(min = 32.dp),
                                        ) {
                                            Text(
                                                if (isWatched || hasProgress) "↶ Desmarcar" else "✓ Marcar assistido",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                        if (previousRefs.isNotEmpty()) {
                                            OutlinedButton(
                                                onClick = {
                                                    batchTarget = markTarget
                                                    batchRefs = previousRefs
                                                },
                                                shape = RoundedCornerShape(50),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                                modifier = Modifier
                                                    .align(Alignment.CenterVertically)
                                                    .heightIn(min = 32.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            ) {
                                                Text(
                                                    "Marcar anteriores",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                        }
                                    }
                                    if (ep.aired.isNotBlank()) {
                                        Text(
                                            ep.aired,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                val highlighted = hasProgress || isWatched
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (highlighted) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                Color.Transparent
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "Assistir episódio ${formatNumber(ep.number)}",
                                        tint = if (highlighted) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                            if (hasProgress) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progressFraction)
                                            .height(3.dp)
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
