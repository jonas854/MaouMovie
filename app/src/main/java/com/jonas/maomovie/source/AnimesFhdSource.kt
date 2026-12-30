package com.jonas.maomovie.source

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Porte 1:1 do cliente Go `internal/scraper/providers/animesfhd/client.go`
 * do fork jonas854/GoAnime: mesmos endpoints, headers e regra de seleção
 * de stream (fonte nativa, probe com Range bytes=0-0, URL final assinada).
 */
object AnimesFhdSource {
    const val name = "AnimesFHD"
    const val base = "https://animesfhd.net"

    // netx.UserAgent / netx.AcceptLanguage do upstream (pareados de propósito).
    private const val userAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:109.0) Gecko/20100101 Firefox/121.0"
    private const val acceptLanguage = "pt-BR,pt;q=0.8,en-US;q=0.5,en;q=0.3"

    data class AnimeItem(
        val id: Long,
        val title: String,
        val coverUrl: String?,
        val category: String,
        val year: Int,
        val audios: List<String>,
        val description: String = "",
        val sourceId: String = name,
        val animeUrl: String = "",
        val dubUrl: String? = null,
        /** Títulos alternativos da fonte (BR/US/JP), p/ casar com títulos de outras bases. */
        val altTitles: List<String> = emptyList(),
    ) {
        val effectiveUrl: String get() = animeUrl.ifBlank { "$base/serie/$id" }
    }

    data class Version(
        val seriesId: Long,
        val label: String,
        val audio: String,
        val season: Int,
        val versionKey: String = "",
    ) {
        val key: String get() = versionKey.ifBlank { "fhd:$seriesId" }
    }

    data class EpisodeItem(
        val id: Long,
        val number: Double,
        val title: String,
        val aired: String,
        val sourceId: String = name,
        val episodeUrl: String = "",
        val animeUrl: String = "",
    ) {
        val effectiveUrl: String get() = episodeUrl.ifBlank { "$base/episod/$id" }
    }

    data class StreamResult(
        val url: String,
        val referer: String,
        val audioLang: String,
        val subtitleUrl: String?,
    )

    data class Detail(
        val seriesId: Long,
        val title: String,
        val description: String,
        val versions: List<Version>,
        val episodes: List<EpisodeItem>,
        val hasMore: Boolean,
    )

    open class SourceException(message: String, val retryable: Boolean = false) : Exception(message)

    fun search(query: String): List<AnimeItem> {
        val q = mutableListOf("pagination=1", "page=1", "per_page=50")
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            q += "q=" + URLEncoder.encode(trimmed, "UTF-8")
        } else {
            q += "sort=popular"
        }
        val page = getJson("$base/api/series?" + q.joinToString("&"))
        val arr: JSONArray = page.optJSONArray("series")
            ?: throw SourceException("Resposta da fonte sem a lista de animes. Tente de novo.")
        val out = mutableListOf<AnimeItem>()
        val seen = mutableSetOf<Long>()
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            val id = s.optLong("id")
            val title = s.optString("title").trim()
            if (id <= 0 || title.isEmpty() || !seen.add(id)) continue
            val audios = mutableListOf<String>()
            s.optJSONArray("audios")?.let { a ->
                for (j in 0 until a.length()) audios += a.optString(j)
            }
            out += AnimeItem(
                id = id,
                title = title,
                coverUrl = s.optString("cover_image").ifBlank { null },
                category = s.optString("category"),
                year = s.optInt("year"),
                audios = audios,
                description = s.optString("description").ifBlank {
                    s.optString("synopsis")
                }.trim(),
            )
        }
        return out
    }

    fun detail(seriesId: Long, page: Int): Detail {
        val obj = getJson("$base/api/series/$seriesId?page=$page&per_page=200")
        val series = obj.optJSONObject("series")
            ?: throw SourceException("Resposta da fonte sem os dados do anime.")
        if (series.optLong("id") != seriesId) {
            throw SourceException("A fonte respondeu com outro anime. Tente de novo.")
        }
        val versions = mutableListOf<Version>()
        val seenV = mutableSetOf<Long>()
        obj.optJSONArray("versions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val v = arr.getJSONObject(i)
                val vid = v.optLong("series_id")
                if (vid <= 0 || !seenV.add(vid)) continue
                var label = v.optString("season_label").ifBlank { v.optString("title") }
                val season = v.optInt("season")
                val part = v.optInt("part")
                if (v.optString("season_label").isBlank()) {
                    if (season > 0) label = "Temporada $season"
                    if (part > 0) label += " - Parte $part"
                } else if (part > 0 && !label.contains("Parte")) {
                    label += " - Parte $part"
                }
                val audio = audioName(v.optString("audio"))
                if (audio.isNotEmpty()) label += " — $audio"
                versions += Version(vid, label, audio, season)
            }
        }
        val episodes = mutableListOf<EpisodeItem>()
        obj.optJSONArray("episodes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                val eid = e.optLong("id")
                if (eid <= 0) continue
                episodes += EpisodeItem(
                    id = eid,
                    number = e.optDouble("episode_number", 0.0),
                    title = e.optString("title"),
                    aired = e.optString("aired_at"),
                )
            }
        }
        return Detail(
            seriesId = seriesId,
            title = series.optString("title"),
            description = series.optString("description").ifBlank {
                series.optString("synopsis")
            }.trim(),
            versions = versions,
            episodes = episodes,
            hasMore = obj.optBoolean("has_more"),
        )
    }

    /** Todas as páginas de episódios da versão escolhida, em ordem numérica. */
    fun episodes(seriesId: Long): Pair<List<Version>, List<EpisodeItem>> {
        var versions: List<Version> = emptyList()
        val all = mutableListOf<EpisodeItem>()
        val seen = mutableSetOf<Long>()
        for (page in 1..100) {
            val d = detail(seriesId, page)
            if (page == 1) versions = d.versions
            val before = all.size
            for (e in d.episodes) if (seen.add(e.id)) all += e
            if (!d.hasMore) {
                all.sortBy { it.number }
                return versions to all
            }
            if (all.size == before) {
                throw SourceException("A fonte parou de enviar episódios (paginação travada).")
            }
        }
        throw SourceException("Episódios demais para listar (limite de 100 páginas).")
    }

    fun stream(episodeId: Long): StreamResult {
        val obj = getJson("$base/api/episodes/$episodeId")
        val episode = obj.optJSONObject("episode")
            ?: throw SourceException("Resposta da fonte sem o episódio.")
        if (episode.optLong("id") != episodeId) {
            throw SourceException("A fonte respondeu com outro episódio.")
        }
        val sources = obj.optJSONArray("sources")
            ?: throw SourceException("Episódio sem fontes de vídeo.")
        val wantAudio = audioName(episode.optString("series_category"))
        var lastErr: Exception? = null
        for (i in 0 until sources.length()) {
            val c = sources.getJSONObject(i)
            if (!c.optBoolean("native_video")) continue
            if (c.optString("kind").equals("embed", ignoreCase = true)) continue
            val rawUrl = c.optString("url").trim()
            if (rawUrl.isEmpty()) continue
            val candAudio = audioName(c.optString("audio"))
            if (wantAudio.isNotEmpty() && candAudio.isNotEmpty() && wantAudio != candAudio) continue
            try {
                val resolved = URL(URL("$base/"), rawUrl).toString()
                val finalUrl = resolveMedia(resolved)
                val subtitleRaw = c.optString("subtitle_url")
                    .ifBlank { episode.optString("subtitle_url") }
                val subtitle = if (subtitleRaw.isNotBlank()) {
                    runCatching {
                        val abs = URL(URL("$base/"), subtitleRaw.trim()).toString()
                        com.jonas.maomovie.UrlPolicy.requireAllowedHttps(
                            abs,
                            resolveDns = false,
                        ).toString()
                    }.getOrNull()
                } else null
                val dubbed = candAudio == "Dublado" || wantAudio == "Dublado"
                return StreamResult(
                    url = finalUrl,
                    referer = "$base/",
                    audioLang = if (dubbed) "por" else "",
                    subtitleUrl = subtitle,
                )
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                lastErr = e
            }
        }
        throw SourceException(
            "Nenhuma fonte de vídeo funcionou agora (link expirado ou fonte fora do ar)." +
                (lastErr?.message?.let { " $it" } ?: ""),
        )
    }

    /**
     * Etapa 6: todas as sources nativas do episódio, já probadas (URL final),
     * com resolução detectada via moov/tkhd do MP4 quando disponível.
     */
    fun listStreamOptions(episodeId: Long): List<StreamOption> {
        val obj = getJson("$base/api/episodes/$episodeId")
        val episode = obj.optJSONObject("episode")
            ?: throw SourceException("Resposta da fonte sem o episódio.")
        if (episode.optLong("id") != episodeId) {
            throw SourceException("A fonte respondeu com outro episódio.")
        }
        val sources = obj.optJSONArray("sources")
            ?: throw SourceException("Episódio sem fontes de vídeo.")
        val wantAudio = audioName(episode.optString("series_category"))
        val out = mutableListOf<StreamOption>()
        var lastErr: Exception? = null
        for (i in 0 until sources.length()) {
            val c = sources.getJSONObject(i)
            if (!c.optBoolean("native_video")) continue
            if (c.optString("kind").equals("embed", ignoreCase = true)) continue
            val rawUrl = c.optString("url").trim()
            if (rawUrl.isEmpty()) continue
            val candAudio = audioName(c.optString("audio"))
            if (wantAudio.isNotEmpty() && candAudio.isNotEmpty() && wantAudio != candAudio) continue
            try {
                val resolved = URL(URL("$base/"), rawUrl).toString()
                val probed = probeMedia(resolved)
                val subtitleRaw = c.optString("subtitle_url")
                    .ifBlank { episode.optString("subtitle_url") }
                val subtitle = if (subtitleRaw.isNotBlank()) {
                    runCatching {
                        val abs = URL(URL("$base/"), subtitleRaw.trim()).toString()
                        com.jonas.maomovie.UrlPolicy.requireAllowedHttps(
                            abs,
                            resolveDns = false,
                        ).toString()
                    }.getOrNull()
                } else null
                val dubbed = candAudio == "Dublado" || wantAudio == "Dublado"
                val hls = isHls(probed.finalUrl)
                val dims = if (hls) null else runCatching {
                    mp4Dimensions(probed.finalUrl, probed.totalSize)
                }.getOrNull()
                out += StreamOption(
                    sourceId = name,
                    sourceLabel = c.optString("label").ifBlank { "Player ${i + 1}" },
                    mediaKind = c.optString("media_kind").ifBlank { c.optString("kind") },
                    url = probed.finalUrl,
                    referer = "$base/",
                    userAgent = userAgent,
                    audioLang = if (dubbed) "por" else "",
                    subtitleUrl = subtitle,
                    width = dims?.first,
                    height = dims?.second,
                    sizeBytes = probed.totalSize?.takeIf { it > 0 },
                    isHls = hls,
                )
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                lastErr = e
            }
        }
        if (out.isEmpty()) {
            throw SourceException(
                "Nenhuma fonte de vídeo funcionou agora (link expirado ou fonte fora do ar)." +
                    (lastErr?.message?.let { " $it" } ?: ""),
            )
        }
        return out
    }

    private data class Probed(val finalUrl: String, val totalSize: Long?)

    private fun probeMedia(target: String): Probed {
        val conn = open(target, "bytes=0-0")
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                throw friendlyHttpError(code, "o servidor de vídeo recusou o link")
            }
            val type = (conn.contentType ?: "").lowercase()
            if (type.contains("text/html") || type.contains("application/json")) {
                throw SourceException("O link do vídeo virou uma página (expirado?).")
            }
            val finalUrl = conn.url.toString()
            val path = runCatching { URL(finalUrl).path.lowercase() }.getOrDefault("")
            if (!isHls(finalUrl) && !path.endsWith(".mp4") && !type.startsWith("video/") &&
                !type.contains("mpegurl")
            ) {
                throw SourceException("O link retornado não parece ser um vídeo ($type).")
            }
            val total = conn.getHeaderField("Content-Range")
                ?.substringAfterLast("/")?.toLongOrNull()
            return Probed(finalUrl, total ?: conn.contentLengthLong.takeIf { it > 0 })
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchRange(url: String, start: Long, endInclusive: Long): ByteArray {
        val conn = open(url, "bytes=$start-$endInclusive")
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                throw IOException("range HTTP $code")
            }
            return conn.inputStream.readBytes()
        } finally {
            conn.disconnect()
        }
    }

    /** Largura/altura do MP4 lendo o box moov (fast-start ou no fim do arquivo). */
    internal fun mp4Dimensions(url: String, totalSize: Long?): Pair<Int, Int>? {
        fun u32(b: ByteArray, off: Int): Long =
            ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
                ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)
        fun dimsInMoov(moov: ByteArray): Pair<Int, Int>? {
            var best: Pair<Int, Int>? = null
            var idx = 0
            while (true) {
                var found = -1
                for (j in idx until moov.size - 3) {
                    if (moov[j] == 't'.code.toByte() && moov[j + 1] == 'k'.code.toByte() &&
                        moov[j + 2] == 'h'.code.toByte() && moov[j + 3] == 'd'.code.toByte()
                    ) {
                        found = j
                        break
                    }
                }
                if (found < 4) return best
                val boxStart = found - 4
                val boxSize = u32(moov, boxStart).toInt()
                if (boxSize >= 8 && boxStart + boxSize <= moov.size && boxSize >= 92) {
                    val w = (u32(moov, boxStart + boxSize - 8) / 65536).toInt()
                    val h = (u32(moov, boxStart + boxSize - 4) / 65536).toInt()
                    if (w > 0 && h > 0 && (best == null || w * h > best.first * best.second)) {
                        best = w to h
                    }
                }
                idx = found + 4
            }
        }
        val firstEnd = minOf(totalSize?.minus(1) ?: 131071L, 131071L)
        val first = fetchRange(url, 0, firstEnd)
        var off = 0
        while (off + 8 <= first.size) {
            var size = u32(first, off)
            val type = first.copyOfRange(off + 4, off + 8).toString(Charsets.ISO_8859_1)
            var header = 8
            if (size == 1L && off + 16 <= first.size) {
                size = 0
                for (k in 0..7) size = (size shl 8) or (first[off + 8 + k].toLong() and 0xFF)
                header = 16
            }
            if (size < header.toLong()) break
            if (type == "moov") {
                val moov = if (off + size <= first.size) {
                    first.copyOfRange(off, (off + size).toInt())
                } else {
                    val take = minOf(size, 8L * 1024 * 1024)
                    fetchRange(url, off.toLong(), off + take - 1)
                }
                return dimsInMoov(moov)
            }
            off += size.toInt()
        }
        if (totalSize != null && totalSize > first.size) {
            val tailSize = minOf(2L * 1024 * 1024, totalSize)
            val tailStart = totalSize - tailSize
            val tail = fetchRange(url, tailStart, totalSize - 1)
            var found = -1
            for (j in tail.size - 4 downTo 4) {
                if (tail[j] == 'm'.code.toByte() && tail[j + 1] == 'o'.code.toByte() &&
                    tail[j + 2] == 'o'.code.toByte() && tail[j + 3] == 'v'.code.toByte()
                ) {
                    found = j
                    break
                }
            }
            if (found >= 4) {
                val boxStart = tailStart + (found - 4)
                val boxSize = u32(tail, found - 4)
                if (boxSize in 16..16L * 1024 * 1024) {
                    val take = minOf(boxSize, 8L * 1024 * 1024)
                    val moov = fetchRange(url, boxStart, boxStart + take - 1)
                    return dimsInMoov(moov)
                }
                // moov inteiro já está no pedaço final
                return dimsInMoov(tail.copyOfRange(found - 4, tail.size))
            }
        }
        return null
    }

    private fun isHls(raw: String): Boolean {
        val u = runCatching { URL(raw) }.getOrNull() ?: return false
        val path = u.path.lowercase()
        val query = u.query ?: ""
        return path.endsWith(".m3u8") || query.contains("playlist=.m3u8")
    }

    /** Probe igual ao Go: GET com Range bytes=0-0, segue redirect, valida mídia. */
    private fun resolveMedia(target: String): String {
        val conn = open(target, "bytes=0-0")
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                throw friendlyHttpError(code, "o servidor de vídeo recusou o link")
            }
            val type = (conn.contentType ?: "").lowercase()
            if (type.contains("text/html") || type.contains("application/json")) {
                throw SourceException("O link do vídeo virou uma página (expirado?).")
            }
            val finalUrl = conn.url.toString()
            val path = runCatching { URL(finalUrl).path.lowercase() }.getOrDefault("")
            val query = runCatching { URL(finalUrl).query }.getOrNull() ?: ""
            val isHls = path.endsWith(".m3u8") || query.contains("playlist=.m3u8")
            if (!isHls && !path.endsWith(".mp4") && !type.startsWith("video/") && !type.contains("mpegurl")) {
                throw SourceException("O link retornado não parece ser um vídeo ($type).")
            }
            return finalUrl
        } finally {
            conn.disconnect()
        }
    }

    private fun getJson(target: String): JSONObject {
        var attempt = 0
        while (true) {
            try {
                return getJsonOnce(target)
            } catch (e: SourceException) {
                val retryable = e.retryable
                if (!retryable || attempt >= 2) throw e
                attempt++
                Thread.sleep(350)
            } catch (e: IOException) {
                if (attempt >= 2) {
                    throw SourceException("Sem conexão com a fonte. Verifique a internet e tente de novo.")
                }
                attempt++
                Thread.sleep(350)
            }
        }
    }

    // retryable espelha shouldRetry do Go (429/5xx/rede): ate 2 tentativas.
    private class RetryableSourceException(message: String) : SourceException(message, retryable = true)

    private fun getJsonOnce(target: String): JSONObject {
        val conn = open(target, null, allowedHosts = setOf("animesfhd.net"))
        try {
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            val type = (conn.contentType ?: "").lowercase()
            if (code != HttpURLConnection.HTTP_OK) {
                if (code == 429 || code >= 500) {
                    throw RetryableSourceException(friendlyHttpErrorText(code, "a fonte está sobrecarregada ou fora do ar"))
                }
                throw SourceException(friendlyHttpErrorText(code, "a fonte recusou o pedido"))
            }
            val body = conn.inputStream.use {
                com.jonas.maomovie.UrlPolicy.readTextLimited(
                    it,
                    com.jonas.maomovie.UrlPolicy.MAX_TEXT_RESPONSE_BYTES,
                )
            }
            if (type.contains("text/html") || body.trimStart().startsWith("<")) {
                throw SourceException(
                    "A fonte mostrou uma página de bloqueio (Cloudflare/anti-bot) em vez dos dados. " +
                        "Tente de novo mais tarde ou outra fonte.",
                )
            }
            return try {
                JSONObject(body)
            } catch (e: Exception) {
                throw SourceException("A fonte respondeu com dados inválidos. Tente de novo.")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(
        target: String,
        rangeHeader: String?,
        allowedHosts: Set<String>? = null,
    ): HttpURLConnection = com.jonas.maomovie.UrlPolicy.openHttpsConnection(
        rawUrl = target,
        allowedHosts = allowedHosts,
        resolveDns = true,
        connectTimeoutMs = 15_000,
        readTimeoutMs = 20_000,
    ) { conn ->
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Referer", "$base/")
        conn.setRequestProperty("Accept-Language", acceptLanguage)
        if (rangeHeader != null) conn.setRequestProperty("Range", rangeHeader)
    }

    private fun friendlyHttpError(code: Int, what: String): SourceException = when (code) {
        403 -> SourceException("A fonte bloqueou o acesso (HTTP 403 — anti-bot/Cloudflare). Tente mais tarde.")
        404 -> SourceException("Conteúdo não encontrado na fonte (HTTP 404 — pode ter sido removido).")
        429 -> SourceException("A fonte pediu para esperar um pouco (HTTP 429 — muitas tentativas).")
        in 500..599 -> SourceException("A fonte está fora do ar ou com erro (HTTP $code). Tente mais tarde.")
        else -> SourceException("Não consegui concluir (${what}, HTTP $code).")
    }

    private fun friendlyHttpErrorText(code: Int, what: String): String =
        friendlyHttpError(code, what).message ?: "Erro HTTP $code"

    private fun audioName(audio: String): String = when (audio.lowercase().trim()) {
        "dublado" -> "Dublado"
        "legendado" -> "Legendado"
        else -> ""
    }
}
