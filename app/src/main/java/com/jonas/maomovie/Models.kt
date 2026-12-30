package com.jonas.maomovie

// Persistencia local (etapas seguintes). Estes modelos ja definem o escopo do
// backup: favoritos + lista "Continuar Assistindo" COM o tempo de exibição.

/** Anime favoritado pelo usuario. */
data class Favorite(
    val source: String,        // ex.: "AnimesFHD"
    val title: String,
    val animeUrl: String,      // URL da pagina do anime na fonte
    val coverUrl: String? = null,
    val addedAtEpochMs: Long,
)

/** Entrada de "Continuar Assistindo": o que esta sendo assistido e em que ponto parou. */
data class WatchProgress(
    val source: String,
    val title: String,
    val animeUrl: String,
    val episodeNumber: String,
    val episodeUrl: String,
    val coverUrl: String? = null,
    val positionMs: Long,      // tempo assistido dentro do episodio (ms)
    val durationMs: Long = 0,  // duracao conhecida, 0 = desconhecida
    val updatedAtEpochMs: Long,
    // Opcional desde schema v1: ausente em JSON/backup antigo => lista vazia.
    val watchedEpisodeUrls: List<String> = emptyList(),
    // Chave da versão/áudio no banco (ex.: "af:<url>", "fhd:<id>"); "" em backup antigo.
    val variantKey: String = "",
)

/** Arquivo de backup local (JSON). Restaurar = aplicar favorites + watching. */
data class BackupData(
    val version: Int = 1,
    val exportedAtEpochMs: Long,
    val favorites: List<Favorite>,
    val watching: List<WatchProgress>,
)
