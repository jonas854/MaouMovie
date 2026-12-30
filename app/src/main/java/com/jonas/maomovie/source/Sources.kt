package com.jonas.maomovie.source


/**
 * Dispatcher das fontes de filmes/séries do MaouMovie: Pobreflix (principal),
 * StartFlix e TopCine — as fontes de catálogo filme/série que no Maou de
 * anime ficavam desativadas (ver SOURCES.md do Maou / README deste repo).
 */
object Sources {
    val ids = listOf(PobreflixSource.name, StartFlixSource.name, TopCineSource.name)
    const val ALL = "Todas"

    fun search(sourceId: String, query: String): List<AnimesFhdSource.AnimeItem> {
        // Busca vazia não é busca: as fontes retornam [] para query vazia, o
        // que deixava a aba Buscar em branco. Mostra o catálogo inicial
        // (recent) da fonte principal no lugar.
        if (query.isBlank()) {
            val result = when (sourceId) {
                StartFlixSource.name -> StartFlixSource.search("").ifEmpty {
                    PobreflixSource.recent("movie") + PobreflixSource.recent("series")
                }
                TopCineSource.name -> TopCineSource.search("").ifEmpty {
                    PobreflixSource.recent("movie") + PobreflixSource.recent("series")
                }
                else -> PobreflixSource.recent("movie") + PobreflixSource.recent("series")
            }
            com.jonas.maomovie.DebugLog.d("Source", "search source=$sourceId empty-query results=${result.size}")
            return result
        }
        val result = when (sourceId) {
            StartFlixSource.name -> StartFlixSource.search(query)
            TopCineSource.name -> TopCineSource.search(query)
            else -> PobreflixSource.search(query)
        }
        com.jonas.maomovie.DebugLog.d("Source", "search source=$sourceId results=${result.size}")
        return result
    }

    fun defaultVersionKey(anime: AnimesFhdSource.AnimeItem): String = when (anime.sourceId) {
        StartFlixSource.name -> "sf:${anime.effectiveUrl}"
        TopCineSource.name -> "tc:${anime.effectiveUrl}"
        else -> "pb:${anime.effectiveUrl}"
    }

    /** Sinopse leve da própria página do título (meta description/og). */
    fun description(anime: AnimesFhdSource.AnimeItem): String {
        anime.description.trim().takeIf { it.isNotBlank() }?.let { return it }
        return runCatching {
            val referer = runCatching {
                java.net.URL(anime.effectiveUrl).let { "${it.protocol}://${it.host}/" }
            }.getOrDefault("")
            val doc = MovieHttp.fetchDoc(
                anime.effectiveUrl,
                referer,
                allowedHosts = com.jonas.maomovie.UrlPolicy.hostsForSource(anime.sourceId),
            )
            doc.select(
                "meta[name=description], meta[property=og:description], " +
                    ".description, .description-content, .film-description",
            ).asSequence()
                .map { if (it.tagName() == "meta") it.attr("content") else it.text() }
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
        }.getOrDefault("")
    }

    fun episodes(
        anime: AnimesFhdSource.AnimeItem,
        versionKey: String,
    ): Pair<List<AnimesFhdSource.Version>, List<AnimesFhdSource.EpisodeItem>> {
        val result = when (anime.sourceId) {
            StartFlixSource.name -> StartFlixSource.episodes(anime, versionKey)
            TopCineSource.name -> TopCineSource.episodes(anime, versionKey)
            else -> PobreflixSource.episodes(anime, versionKey)
        }
        com.jonas.maomovie.DebugLog.d(
            "Source",
            "episodes source=${anime.sourceId} versions=${result.first.size} episodes=${result.second.size}",
        )
        return result
    }

    fun streamOptions(sourceId: String, episodeId: Long, episodeUrl: String): List<StreamOption> {
        val result = when (sourceId) {
            StartFlixSource.name -> StartFlixSource.streamOptions(episodeUrl)
            TopCineSource.name -> TopCineSource.streamOptions(episodeUrl)
            else -> PobreflixSource.streamOptions(episodeUrl)
        }
        com.jonas.maomovie.DebugLog.d("Source", "stream_options source=$sourceId options=${result.size}")
        return result
    }
}
