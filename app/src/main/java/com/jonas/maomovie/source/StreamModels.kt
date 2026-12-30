package com.jonas.maomovie.source

/**
 * Uma opção reproduzível (fonte do episódio + URL final já resolvida).
 * Etapa 6: o seletor de reprodução lista estas opções antes do player externo.
 * Etapa 7: novas fontes preenchem o mesmo modelo.
 */
data class StreamOption(
    val sourceId: String,          // "AnimesFHD", "AnimeFire", ...
    val sourceLabel: String,       // rótulo legível no player, ex.: "Player 1"
    val mediaKind: String,         // ex.: "s5", "file", "hls"
    val url: String,               // URL final (já resolvida/probada)
    val referer: String = "",
    val userAgent: String = "",
    val origin: String = "",
    val audioLang: String = "",
    val subtitleUrl: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val sizeBytes: Long? = null,
    val isHls: Boolean = false,
) {
    /** Chave estável da opção, usada na preferência salva por anime. */
    val key: String get() = "$sourceLabel|$mediaKind|${height ?: 0}"

    val resolutionLabel: String get() = resolutionLabelFor(height, isHls)

    val headers: Map<String, String>
        get() = buildMap {
            if (referer.isNotBlank()) put("Referer", referer)
            if (userAgent.isNotBlank()) put("User-Agent", userAgent)
            if (origin.isNotBlank()) put("Origin", origin)
        }
}

fun resolutionLabelFor(height: Int?, isHls: Boolean): String = when {
    isHls -> "Auto (HLS)"
    height == null || height <= 0 -> "Resolução não informada"
    height >= 2160 -> "4K • 2160p"
    height >= 1080 -> "1080p • Full HD"
    height >= 720 -> "720p • HD"
    height >= 480 -> "480p"
    height >= 360 -> "360p"
    else -> "${height}p"
}

fun formatSize(bytes: Long?): String {
    if (bytes == null || bytes <= 0) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1) "%.0f MB".format(mb) else "${bytes / 1024} KB"
}
