package com.jonas.maomovie

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jonas.maomovie.source.AnimesFhdSource
import com.jonas.maomovie.source.PobreflixSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

private val MaouPurple = Color(0xFF9D4EDD)
private val MaouDeepPurple = Color(0xFF7B2CBF)

/**
 * Estado da Home mantido acima da tela. Trocar de aba e voltar preserva
 * resultados e posição de rolagem, sem refazer rede nem perder o scroll.
 */
@Stable
class HomeScreenState {
    var movies by mutableStateOf<List<AnimesFhdSource.AnimeItem>>(emptyList())
    var series by mutableStateOf<List<AnimesFhdSource.AnimeItem>>(emptyList())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var loadedOnce by mutableStateOf(false)
    var initialFocusRequested by mutableStateOf(false)
    val listState = LazyListState()
}

@Composable
fun rememberHomeScreenState(): HomeScreenState = remember { HomeScreenState() }

@Composable
fun HomeSectionTitle(title: String) {
    Text(
        title,
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 23.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun PosterCard(item: AnimesFhdSource.AnimeItem, onOpen: (AnimesFhdSource.AnimeItem) -> Unit) {
    Column(
        modifier = Modifier
            .width(118.dp)
            .focusRing(RoundedCornerShape(14.dp))
            .clickable { onOpen(item) }
            .padding(2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            CoverImage(
                item.coverUrl,
                Modifier.size(118.dp, 172.dp).clip(RoundedCornerShape(14.dp)),
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            item.title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = listOfNotNull(
            item.year.takeIf { it > 0 }?.toString(),
            item.audios.firstOrNull(),
        ).joinToString(" • ")
        if (sub.isNotBlank()) {
            Text(sub, color = MaouPurple, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FeaturedCard(
    item: AnimesFhdSource.AnimeItem,
    onOpen: (AnimesFhdSource.AnimeItem) -> Unit,
    onPlay: (AnimesFhdSource.AnimeItem) -> Unit,
    playFocusRequester: FocusRequester? = null,
) {
    val isTv = LocalIsTelevision.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .focusRing(RoundedCornerShape(20.dp))
            .clickable { onOpen(item) },
    ) {
        CoverImage(item.coverUrl, Modifier.fillMaxWidth().height(300.dp))
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xB3000000), Color(0xF2000000)),
                        startY = 120f,
                    )
                ),
        )
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(
                "EM DESTAQUE",
                color = Color(0xFFE0AAFF),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                item.title,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { onPlay(item) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaouDeepPurple),
                    modifier = if (playFocusRequester != null) {
                        Modifier.focusRequester(playFocusRequester).focusRing(RoundedCornerShape(8.dp))
                    } else {
                        Modifier.focusRing(RoundedCornerShape(8.dp))
                    },
                ) {
                    Text("▶ Assistir")
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    listOfNotNull(item.category, item.year.takeIf { it > 0 }?.toString())
                        .joinToString(" • "),
                    color = Color(0xFFCFBFF5),
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                if (isTv) "Pressione OK em Assistir ou abra os detalhes e outras fontes"
                else "Toque para ver detalhes e outras fontes",
                color = Color(0xFFEDE4FF),
                fontSize = 12.sp,
                modifier = Modifier.padding(2.dp),
            )
        }
    }
}

/** Erros de rede viram mensagem amigável (nada de exceção técnica em inglês na tela). */
private fun friendlyHomeError(e: Exception): String {
    val m = e.message.orEmpty()
    val offline = e is IOException ||
        "Unable to resolve host" in m ||
        "No address associated" in m ||
        "Failed to connect" in m
    return if (offline) {
        "Sem conexão com a internet. Verifique o Wi-Fi/dados móveis e tente novamente."
    } else {
        m.ifBlank { "Não foi possível carregar a Home." }
    }
}

@Composable
private fun HomeLoadingSkeleton() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SkeletonBlock(
            Modifier.fillMaxWidth().height(300.dp),
            RoundedCornerShape(20.dp),
        )
        SkeletonBlock(Modifier.width(180.dp).height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) {
                SkeletonBlock(
                    Modifier.width(118.dp).height(172.dp),
                    RoundedCornerShape(14.dp),
                )
            }
        }
        SkeletonBlock(Modifier.width(160.dp).height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) {
                SkeletonBlock(
                    Modifier.width(118.dp).height(172.dp),
                    RoundedCornerShape(14.dp),
                )
            }
        }
    }
}

@Composable
fun HomeScreen(
    state: HomeScreenState = rememberHomeScreenState(),
    onOpenAnime: (AnimesFhdSource.AnimeItem) -> Unit,
    onPlayAnime: (AnimesFhdSource.AnimeItem) -> Unit = onOpenAnime,
) {
    val scope = rememberCoroutineScope()

    fun load() {
        scope.launch {
            state.loading = true
            state.error = null
            try {
                val (m, s) = withContext(Dispatchers.IO) {
                    coroutineScope {
                        // Loga a causa real (rede/URL block) em vez de engolir em
                        // silêncio: Home vazia sem nenhum erro no logcat.
                        val dm = async {
                            runCatching { PobreflixSource.recent("movie") }
                                .onFailure { e ->
                                    DebugLog.w("App", "home_movies_failed error=${e.javaClass.simpleName} msg=${e.message?.take(160)}")
                                }.getOrDefault(emptyList())
                        }
                        val ds = async {
                            runCatching { PobreflixSource.recent("series") }
                                .onFailure { e ->
                                    DebugLog.w("App", "home_series_failed error=${e.javaClass.simpleName} msg=${e.message?.take(160)}")
                                }.getOrDefault(emptyList())
                        }
                        awaitAll(dm, ds)
                    }
                }
                state.movies = m
                state.series = s
                DebugLog.d("App", "home_load movies=${m.size} series=${s.size}")
                if (m.isEmpty() && s.isEmpty()) {
                    state.error = "Nenhum título respondeu agora. Tente de novo em instantes."
                }
                state.loadedOnce = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DebugLog.w("App", "home_load_failed error=${e.javaClass.simpleName}")
                state.error = friendlyHomeError(e)
                state.loadedOnce = true
            } finally {
                state.loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!state.loadedOnce) load()
    }

    val isTv = LocalIsTelevision.current
    val firstFocus = remember { FocusRequester() }
    val movies = state.movies
    val series = state.series
    val loading = state.loading
    val error = state.error
    val featured = movies.firstOrNull()
    LaunchedEffect(isTv, featured?.effectiveUrl) {
        if (isTv && featured != null && !state.initialFocusRequested) {
            delay(250)
            runCatching { firstFocus.requestFocus() }
            state.initialFocusRequested = true
            DebugLog.d("Tv", "home_initial_focus requested=true")
        }
    }

    LazyColumn(state = state.listState, modifier = Modifier.fillMaxSize()) {
        item {
            Spacer(Modifier.height(12.dp))
            Text(
                "MaouMovie",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                "Filmes e séries das fontes Pobreflix, StartFlix e TopCine",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }
        if (loading && (movies.isNotEmpty() || series.isNotEmpty())) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    color = MaouPurple,
                    trackColor = Color.Transparent,
                )
            }
        }
        val showSkeleton = loading && movies.isEmpty() && series.isEmpty()
        if (showSkeleton) {
            item { HomeLoadingSkeleton() }
        }
        if (!showSkeleton) {
            error?.let { msg ->
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(16.dp),
                    ) {
                        Text(msg, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { load() }) { Text("Tentar de novo") }
                    }
                }
            }
        }
        if (featured != null) {
            item {
                Spacer(Modifier.height(10.dp))
                FeaturedCard(
                    featured,
                    onOpenAnime,
                    onPlayAnime,
                    playFocusRequester = if (isTv) firstFocus else null,
                )
            }
        }
        if (movies.isNotEmpty()) {
            item { HomeSectionTitle("Filmes recentes") }
            item {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(
                        movies,
                        key = { "${it.sourceId}|${it.effectiveUrl}" },
                    ) { item -> PosterCard(item, onOpenAnime) }
                }
            }
        }
        if (series.isNotEmpty()) {
            item { HomeSectionTitle("Séries recentes") }
            item {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(
                        series,
                        key = { "${it.sourceId}|${it.effectiveUrl}" },
                    ) { item -> PosterCard(item, onOpenAnime) }
                }
            }
        }
        item { Spacer(Modifier.height(28.dp)) }
    }
}
