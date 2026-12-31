package com.jonas.maomovie.source

import android.util.Base64
import com.jonas.maomovie.DebugLog
import com.jonas.maomovie.UrlPolicy
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Fontes de filmes/séries herdadas do reference Go do Maou
 * (`goanime-ref/internal/scraper/providers/{pobreflix,startflix,topcine}`),
 * que no Maou (anime) estavam fora do app. Cada fonte espelha a interface
 * Search / Episodes / StreamOptions das fontes de anime e devolve os mesmos
 * modelos ([AnimesFhdSource.AnimeItem] etc.).
 *
 * - Pobreflix: API de catálogo JSON (`/api?action=catalog`) + JSON embutido
 *   nas páginas (`initialMovieData`/`initialSeriesData`/`initialEpisodeData`)
 *   com servidores de arquivo direto.
 * - StartFlix: busca WordPress, painel de vídeo por TMDB/IMDb; players
 *   resolvidos quando são arquivo direto ou host Byse/filemoon (AES-256-GCM,
 *   remontando a chave pelo `version` da resposta).
 * - TopCine: catálogo HTML; a página do título nomeia o player por episódio
 *   (TMDB id na URL), que é aberto e resolvido como player do StartFlix.
 *
 * Pomfy NÃO foi portada: exige prova de trabalho customizada (hash `gr` do
 * bundle do player) + API chaveada por TMDB id. Fica registrada no README.
 */
internal object MovieHttp {
    const val userAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:109.0) Gecko/20100101 Firefox/121.0"
    const val acceptLanguage = "pt-BR,pt;q=0.8,en-US;q=0.5,en;q=0.3"

    private const val NO_CONNECTION =
        "Sem conexão com a fonte. Verifique a internet e tente de novo."

    /**
     * Abre uma conexão GET validada por [UrlPolicy]: apenas HTTPS, sem
     * endereços locais/privados e com redirecionamentos revalidados a cada salto.
     */
    fun open(
        target: String,
        referer: String,
        range: String? = null,
        accept: String? = null,
        allowedHosts: Set<String>? = null,
    ): HttpURLConnection = UrlPolicy.openHttpsConnection(
        rawUrl = target,
        allowedHosts = allowedHosts,
        resolveDns = true,
        connectTimeoutMs = 15_000,
        readTimeoutMs = 25_000,
    ) { conn ->
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept-Language", acceptLanguage)
        if (accept != null) conn.setRequestProperty("Accept", accept)
        if (referer.isNotBlank()) conn.setRequestProperty("Referer", referer)
        if (range != null) conn.setRequestProperty("Range", range)
    }

    fun fetchText(
        target: String,
        referer: String,
        accept: String = "text/html",
        allowedHosts: Set<String>? = null,
    ): String {
        val conn = try {
            open(target, referer, accept = accept, allowedHosts = allowedHosts)
        } catch (e: SecurityException) {
            DebugLog.w("Source", "blocked_url host=${DebugLog.hostOf(target)} reason=security")
            throw AnimesFhdSource.SourceException("Endereço bloqueado pela política de segurança.")
        } catch (e: IOException) {
            throw AnimesFhdSource.SourceException(NO_CONNECTION)
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw AnimesFhdSource.SourceException(httpError(code))
            }
            return UrlPolicy.readTextLimited(conn.inputStream, UrlPolicy.MAX_TEXT_RESPONSE_BYTES)
        } catch (e: AnimesFhdSource.SourceException) {
            throw e
        } catch (e: SecurityException) {
            throw AnimesFhdSource.SourceException("Endereço bloqueado pela política de segurança.")
        } catch (e: IOException) {
            val limited = e.message?.contains("limite", ignoreCase = true) == true
            throw AnimesFhdSource.SourceException(
                if (limited) "A fonte enviou uma resposta grande demais." else NO_CONNECTION,
            )
        } finally {
            conn.disconnect()
        }
    }

    fun fetchDoc(
        target: String,
        referer: String,
        allowedHosts: Set<String>? = null,
    ): Document = Jsoup.parse(fetchText(target, referer, allowedHosts = allowedHosts), target)

    fun fetchJson(
        target: String,
        referer: String,
        allowedHosts: Set<String>? = null,
    ): JSONObject {
        val body = fetchText(target, referer, accept = "application/json", allowedHosts = allowedHosts)
        return try {
            JSONObject(body)
        } catch (e: Exception) {
            throw AnimesFhdSource.SourceException("A fonte respondeu com dados inválidos. Tente de novo.")
        }
    }

    fun httpError(code: Int): String = when (code) {
        403 -> "A fonte bloqueou o acesso (HTTP 403 — anti-bot/Cloudflare). Tente mais tarde."
        404 -> "Conteúdo não encontrado na fonte (HTTP 404 — pode ter sido removido)."
        429 -> "A fonte pediu para esperar um pouco (HTTP 429 — muitas tentativas)."
        in 500..599 -> "A fonte está fora do ar ou com erro (HTTP $code). Tente mais tarde."
        else -> "A fonte respondeu HTTP $code. Tente de novo."
    }

    fun isHls(raw: String): Boolean {
        val u = runCatching { URL(raw) }.getOrNull() ?: return false
        val q = u.query ?: ""
        return u.path.lowercase().endsWith(".m3u8") || q.contains("playlist=.m3u8")
    }

    fun isMediaFile(raw: String): Boolean {
        val t = raw.trim()
        if (t.isEmpty()) return false
        if (t.contains("/api?")) return true
        val path = runCatching { URL(t).path.lowercase() }.getOrDefault(t.lowercase())
        return listOf(".mp4", ".m4v", ".mkv", ".webm", ".mov", ".m3u8").any { path.endsWith(it) }
    }

    data class Probed(val finalUrl: String, val totalSize: Long?)

    /** Probe igual ao das fontes de anime: Range bytes=0-0, valida mídia. */
    fun probeMedia(target: String, referer: String): Probed {
        val conn = try {
            open(target, referer, range = "bytes=0-0")
        } catch (e: SecurityException) {
            throw AnimesFhdSource.SourceException("Link de vídeo bloqueado pela política de segurança.")
        } catch (e: IOException) {
            throw AnimesFhdSource.SourceException(NO_CONNECTION)
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                throw AnimesFhdSource.SourceException(httpError(code))
            }
            val type = (conn.contentType ?: "").lowercase()
            if (type.contains("text/html") || type.contains("application/json")) {
                throw AnimesFhdSource.SourceException("O link do vídeo virou uma página (expirado?).")
            }
            val finalUrl = UrlPolicy.requireAllowedHttps(
                conn.url.toString(),
                resolveDns = false,
            ).toString()
            val path = runCatching { URL(finalUrl).path.lowercase() }.getOrDefault("")
            if (!isHls(finalUrl) && !path.endsWith(".mp4") && !path.endsWith(".mkv") &&
                !path.endsWith(".webm") && !type.startsWith("video/") && !type.contains("mpegurl")
            ) {
                // Portas /api? do Pobreflix redirecionam p/ o arquivo; se o
                // redirect não apontou p/ mídia, o endpoint em si é devolvido
                // (o player segue redirects sozinho), como no Go.
                if (target.contains("/api?")) return Probed(finalUrl, null)
                throw AnimesFhdSource.SourceException("O link retornado não parece ser um vídeo ($type).")
            }
            val total = conn.getHeaderField("Content-Range")?.substringAfterLast("/")?.toLongOrNull()
            return Probed(finalUrl, total ?: conn.contentLengthLong.takeIf { it > 0 })
        } catch (e: AnimesFhdSource.SourceException) {
            throw e
        } catch (e: SecurityException) {
            throw AnimesFhdSource.SourceException("Link de vídeo bloqueado pela política de segurança.")
        } catch (e: IOException) {
            throw AnimesFhdSource.SourceException(NO_CONNECTION)
        } finally {
            conn.disconnect()
        }
    }

    fun heightFromLabel(raw: String): Int? {
        val t = raw.lowercase()
        Regex("""(\d{3,4})\s*p\b""").find(t)?.let { return it.groupValues[1].toIntOrNull() }
        return when (t.trim()) {
            "4k", "uhd" -> 2160
            "1440p", "2k" -> 1440
            "1080p", "fullhd", "full hd", "fhd" -> 1080
            "720p", "hd" -> 720
            "480p", "sd" -> 480
            "360p" -> 360
            else -> null
        }
    }

    fun qualityRank(raw: String): Int = heightFromLabel(raw) ?: 0

    fun audioLabel(raw: String): String = when (raw.lowercase().trim()) {
        "dub", "dublado", "dual", "dual-dublado" -> "Dublado"
        "leg", "legendado", "sub", "subtitled" -> "Legendado"
        else -> ""
    }

    fun audioLang(audio: String): String = if (audio == "Dublado") "por" else ""

    fun stableId(url: String): Long = (url.hashCode().toLong() and 0x7fffffffL) + 1

    fun absolutize(raw: String, base: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        return runCatching { URL(URL(base), t).toString() }.getOrDefault(t)
    }

    fun slugTitle(slug: String): String =
        slug.replace(Regex("-"), " ").split(Regex("\\s+")).filter { it.isNotBlank() }
            .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
}

/** Um botão/inline player da página de um painel (StartFlix/TopCine). */
internal data class PanelPlayer(
    val url: String,
    val type: String = "",
    val subtitles: String = "",
    val label: String = "",
)

internal object PanelPlayers {
    private val inlinePlayRe = Regex("""play\((\{.*?\})\);?\s*(?:</script>|$)""", RegexOption.DOT_MATCHES_ALL)

    fun parsePlayers(doc: Document): List<PanelPlayer> {
        val buttons = doc.select("[data-show-player][data-source]").mapNotNull { b ->
            val src = b.attr("data-source").trim()
            if (src.isEmpty()) return@mapNotNull null
            PanelPlayer(
                url = src,
                type = b.attr("data-type").trim(),
                subtitles = b.attr("data-subtitles").trim(),
                label = b.text().trim(),
            )
        }
        if (buttons.isNotEmpty()) return buttons
        val inline = mutableListOf<PanelPlayer>()
        for (script in doc.select("script")) {
            for (m in inlinePlayRe.findAll(script.html() + "</script>")) {
                val rec = runCatching { JSONObject(m.groupValues[1]) }.getOrNull() ?: continue
                val src = rec.optString("source").trim()
                if (src.isEmpty()) continue
                val audioType = rec.optString("audio_type").trim()
                val audioSuffix = when (audioType.lowercase()) {
                    "dubbed" -> " • Dublado"
                    "subbed", "legendado" -> " • Legendado"
                    else -> ""
                }
                inline += PanelPlayer(
                    url = src,
                    type = rec.optString("type").ifBlank { rec.optString("player") }.trim(),
                    subtitles = rec.optString("subtitles").trim(),
                    label = rec.optString("title").trim() + audioSuffix,
                )
            }
        }
        if (inline.isNotEmpty()) return inline
        // Página de player do TopCine pode só embraçar o embed.
        return doc.select("iframe[src]").mapNotNull { f ->
            val src = f.absUrl("src")
            if (src.isBlank()) null else PanelPlayer(url = src, type = "iframe")
        }
    }

    fun safeSubtitleOf(player: PanelPlayer): String? =
        player.subtitles.trim().takeIf {
            it.isNotBlank() && UrlPolicy.isAllowedHttps(it, resolveDns = false)
        }

    fun audioOf(player: PanelPlayer, listAudio: String = ""): String {
        val label = player.label.lowercase()
        return when {
            label.contains("dublad") -> "Dublado"
            label.contains("legendad") -> "Legendado"
            else -> listAudio
        }
    }

    /**
     * Resolve os players de um painel: arquivo direto (probe), Byse/filemoon
     * ou Abyss (MP4 chunked servido pelo DataSource interno). Só entrega
     * "webpage" como último recurso, quando nenhum player gerou mídia direta.
     */
    fun resolve(players: List<PanelPlayer>, sourceId: String, referer: String): List<StreamOption> {
        val out = mutableListOf<StreamOption>()
        val iframePlayers = mutableListOf<PanelPlayer>()
        val unsupported = linkedSetOf<String>()
        players.forEachIndexed { i, p ->
            val label = p.label.ifBlank { "Player ${i + 1}" }
            val audio = audioOf(p)
            val safeSubtitle = safeSubtitleOf(p)
            try {
                val type = p.type.lowercase()
                val host = runCatching { URL(p.url).host.lowercase() }.getOrDefault("")
                when {
                    type in setOf("jwplayer", "videojs", "plyr") || MovieHttp.isMediaFile(p.url) -> {
                        val probed = MovieHttp.probeMedia(p.url, referer)
                        out += StreamOption(
                            sourceId = sourceId,
                            sourceLabel = label,
                            mediaKind = p.type.ifBlank { "file" },
                            url = probed.finalUrl,
                            referer = referer,
                            userAgent = MovieHttp.userAgent,
                            audioLang = MovieHttp.audioLang(audio),
                            subtitleUrl = safeSubtitle,
                            height = MovieHttp.heightFromLabel(label),
                            sizeBytes = probed.totalSize?.takeIf { it > 0 },
                            isHls = MovieHttp.isHls(probed.finalUrl),
                        )
                    }
                    host.contains("byse") || host.contains("filemoon") -> {
                        out += ByseResolver.resolve(p.url).map { s ->
                            StreamOption(
                                sourceId = sourceId,
                                sourceLabel = label,
                                mediaKind = "hls",
                                url = s.url,
                                referer = s.referer,
                                userAgent = MovieHttp.userAgent,
                                audioLang = MovieHttp.audioLang(audio),
                                subtitleUrl = safeSubtitle,
                                height = s.height,
                                isHls = true,
                            )
                        }
                    }
                    host.contains("abyss") || host.contains("playembedapi") ||
                        host.contains("hydrax") -> {
                        out += AbyssResolver.resolve(p.url, referer).map { s ->
                            StreamOption(
                                sourceId = sourceId,
                                sourceLabel = label,
                                mediaKind = "file",
                                url = s.url,
                                referer = referer,
                                userAgent = MovieHttp.userAgent,
                                audioLang = MovieHttp.audioLang(audio),
                                subtitleUrl = safeSubtitle,
                                height = s.height,
                                sizeBytes = s.size.takeIf { it > 0 },
                                isHls = false,
                            )
                        }
                    }
                    type == "iframe" -> iframePlayers += p
                    else -> unsupported += host.ifBlank { "player" }
                }
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                // Player individual falhou: tenta o próximo, como no Go.
            }
        }
        // Página de embed só vira opção "webpage" se nenhuma mídia direta
        // respondeu; com stream direto disponível, o navegador é desnecessário.
        if (out.isEmpty()) {
            iframePlayers.forEachIndexed { i, p ->
                val url = runCatching {
                    UrlPolicy.requireAllowedHttps(p.url, resolveDns = false).toString()
                }.getOrNull() ?: return@forEachIndexed
                val audio = audioOf(p)
                out += StreamOption(
                    sourceId = sourceId,
                    sourceLabel = (p.label.ifBlank { "Player ${i + 1}" } + " (web)"),
                    mediaKind = "webpage",
                    url = url,
                    referer = referer,
                    userAgent = MovieHttp.userAgent,
                    audioLang = MovieHttp.audioLang(audio),
                    subtitleUrl = safeSubtitleOf(p),
                    isHls = false,
                )
            }
        }
        if (out.isEmpty()) {
            val hosts = unsupported.joinToString(", ").ifBlank { "desconhecidos" }
            throw AnimesFhdSource.SourceException(
                "Nenhum player pôde ser resolvido neste título (servidores: $hosts). " +
                    "Tente outra fonte ou outro episódio."
            )
        }
        return out
    }
}

/** Porte do resolver Byse do Go (`startflix/byse.go`): AES-256-GCM, chave por `version`. */
internal object ByseResolver {
    data class Resolved(val url: String, val referer: String, val height: Int?)

    private val codeRe = Regex("""^/(?:e|d|v|download)/([A-Za-z0-9]{6,})""")

    fun resolve(embedUrl: String): List<Resolved> {
        val embed = UrlPolicy.requireAllowedHttps(embedUrl)
        val host = embed.host.lowercase()
        if (!host.contains("byse") && !host.contains("filemoon")) {
            throw AnimesFhdSource.SourceException("Byse: host de player não permitido.")
        }
        val code = codeRe.find(embed.path)?.groupValues?.get(1)
            ?: throw AnimesFhdSource.SourceException("Byse: sem código de vídeo no embed.")
        val origin = "https://$host"
        val video = MovieHttp.fetchJson(
            "$origin/api/videos/${URLEncoder.encode(code, "UTF-8")}",
            referer = "$origin/e/$code",
            allowedHosts = setOf(host),
        )
        video.optString("error").takeIf { it.isNotBlank() }?.let {
            throw AnimesFhdSource.SourceException("Byse $code: $it")
        }
        val pb = video.optJSONObject("playback")
            ?: throw AnimesFhdSource.SourceException("Byse $code: sem payload de reprodução.")
        val plain = decrypt(pb)
        val sources = plain.optJSONArray("sources")
            ?: throw AnimesFhdSource.SourceException("Byse $code: payload sem fontes.")
        val out = mutableListOf<Resolved>()
        for (i in 0 until sources.length()) {
            val s = sources.getJSONObject(i)
            val rawUrl = s.optString("url").trim()
            val url = runCatching {
                UrlPolicy.requireAllowedHttps(rawUrl).toString()
            }.getOrNull() ?: continue
            val height = s.optInt("height", 0).takeIf { it > 0 }
                ?: MovieHttp.heightFromLabel(s.optString("label"))
            out += Resolved(url, "$origin/", height)
        }
        if (out.isEmpty()) throw AnimesFhdSource.SourceException("Byse $code: nenhuma fonte reproduzível.")
        return out.sortedByDescending { it.height ?: 0 }
    }

    private fun b64url(s: String): ByteArray {
        val cleaned = s.trim().trimEnd('=').replace('+', '-').replace('/', '_')
        return Base64.decode(cleaned, Base64.URL_SAFE)
    }

    private fun decrypt(pb: JSONObject): JSONObject {
        val algorithm = pb.optString("algorithm")
        if (algorithm.isNotBlank() && !algorithm.uppercase().contains("GCM")) {
            throw AnimesFhdSource.SourceException("Byse: algoritmo não suportado ($algorithm).")
        }
        val parts = pb.optJSONArray("key_parts") ?: throw AnimesFhdSource.SourceException("Byse: sem key_parts.")
        val partList = (0 until parts.length()).map { parts.optString(it) }
        val version = pb.optString("version").trim().toIntOrNull()
        val selected = if (version != null && version in 1..20 && maxOf(version, 31 - version) <= partList.size) {
            listOf(partList[version - 1], partList[30 - version])
        } else {
            partList
        }
        val key = selected.fold(mutableListOf<Byte>()) { acc, p ->
            if (p.isNotEmpty()) acc.addAll(b64url(p).toList())
            acc
        }.toByteArray()
        if (key.size !in listOf(16, 24, 32)) {
            throw AnimesFhdSource.SourceException("Byse: chave inesperada (${key.size} bytes).")
        }
        val iv = b64url(pb.optString("iv"))
        val payload = b64url(pb.optString("payload"))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val plain = cipher.doFinal(payload)
        return try {
            JSONObject(String(plain, Charsets.UTF_8))
        } catch (e: Exception) {
            throw AnimesFhdSource.SourceException("Byse: payload ilegível após descriptografar.")
        }
    }
}

object PobreflixSource {
    const val name = "Pobreflix"
    const val base = "https://pobreflixtvfree.cc"

    // Espelhos conhecidos do catálogo. O tema atual vive no .sbs (a .cc
    // redireciona para lá): prefira o .sbs primeiro para economizar um salto
    // de redirect — com rede lenta, esse salto estourava o timeout da Home.
    private val mirrors = listOf("https://pobreflixtvfree.sbs", base)

    /** Busca do tema atual: GET /api/busca?q= (JSON). */
    fun search(query: String): List<AnimesFhdSource.AnimeItem> {
        val q = query.replace("-", " ").replace("_", " ").split(Regex("\\s+"))
            .filter { it.isNotEmpty() }.joinToString(" ")
        if (q.isEmpty()) return emptyList()
        var lastErr: Exception? = null
        for (host in mirrors) {
            try {
                val body = MovieHttp.fetchText(
                    "$host/api/busca?q=${URLEncoder.encode(q, "UTF-8")}", "$host/",
                    accept = "application/json",
                    allowedHosts = UrlPolicy.POBREFLIX_HOSTS,
                )
                val arr = JSONArray(body)
                val out = mutableListOf<AnimesFhdSource.AnimeItem>()
                val seen = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val it = arr.getJSONObject(i)
                    val rel = it.optString("url").trim()
                    if (rel.isEmpty()) continue
                    val url = MovieHttp.absolutize(rel, "$host/")
                    if (!seen.add(url)) continue
                    val path = runCatching { URL(url).path }.getOrDefault("")
                    if (path.contains("/episodios/")) continue
                    val isMovie = !path.contains("/series/")
                    val audio = when {
                        path.contains("-dublado") -> "Dublado"
                        path.contains("-legendado") -> "Legendado"
                        else -> ""
                    }
                    out += AnimesFhdSource.AnimeItem(
                        id = MovieHttp.stableId(url),
                        title = it.optString("title").trim(),
                        coverUrl = it.optString("poster").trim().ifBlank { null }
                            ?.let { p -> MovieHttp.absolutize(p.replace(Regex("/t/p/w\\d+/"), "/t/p/w500/"), "$host/") },
                        category = if (isMovie) "Filme" else "Série",
                        year = it.optInt("year", 0),
                        audios = listOfNotNull(audio.ifBlank { null }),
                        sourceId = name,
                        animeUrl = url,
                    )
                }
                if (out.isNotEmpty()) return out
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                lastErr = e
            }
        }
        lastErr?.let { throw it }
        return emptyList()
    }

    /** Recentes do catálogo (listagens /filmes e /series) — usado pela Home. */
    fun recent(kind: String): List<AnimesFhdSource.AnimeItem> {
        val path = if (kind == "series") "/series" else "/filmes"
        var lastErr: Exception? = null
        for (host in mirrors) {
            try {
                val doc = MovieHttp.fetchDoc(
                    "$host$path",
                    "$host/",
                    allowedHosts = UrlPolicy.POBREFLIX_HOSTS,
                )
                val cards = doc.select("a.movie-card, a.series-card")
                val out = mutableListOf<AnimesFhdSource.AnimeItem>()
                val seen = mutableSetOf<String>()
                for (card in cards) {
                    val href = card.absUrl("href")
                    if (href.isBlank() || !seen.add(href)) continue
                    val title = card.selectFirst(".card-title, h3")?.text()?.trim().orEmpty()
                    if (title.isBlank()) continue
                    val poster = card.selectFirst("img")?.let {
                        listOf("src", "data-src").firstNotNullOfOrNull { a -> it.attr(a).ifBlank { null } }
                    }
                    val meta = card.selectFirst(".card-meta")?.text()?.trim().orEmpty()
                    val year = Regex("""\b(19|20)\d{2}\b""").find(meta)?.value?.toIntOrNull() ?: 0
                    val audio = when {
                        href.contains("-dublado") -> "Dublado"
                        href.contains("-legendado") -> "Legendado"
                        else -> ""
                    }
                    out += AnimesFhdSource.AnimeItem(
                        id = MovieHttp.stableId(href),
                        title = title,
                        coverUrl = poster?.let { MovieHttp.absolutize(it.replace(Regex("/t/p/w\\d+/"), "/t/p/w500/"), "$host/") },
                        category = if (kind == "series") "Série" else "Filme",
                        year = year,
                        audios = listOfNotNull(audio.ifBlank { null }),
                        sourceId = name,
                        animeUrl = href,
                    )
                }
                if (out.isNotEmpty()) return out
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                lastErr = e
            }
        }
        lastErr?.let { throw it }
        return emptyList()
    }

    private fun embedded(doc: org.jsoup.nodes.Document, id: String): JSONObject? {
        val raw = doc.selectFirst("script#$id")?.html()?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching { JSONObject(raw) }.getOrNull()
    }

    private data class Server(
        val url: String, val download: String, val quality: String,
        val audio: String, val serverName: String,
    ) {
        val direct: String get() = url.ifBlank { download }
    }

    private fun serversFromJson(servers: JSONObject?): List<Server> {
        if (servers == null) return emptyList()
        val out = mutableListOf<Server>()
        val seen = mutableSetOf<String>()
        val keys = servers.keys()
        while (keys.hasNext()) {
            val groupKey = keys.next()
            val groupAudio = MovieHttp.audioLabel(groupKey)
            val arr: JSONArray = servers.optJSONArray(groupKey) ?: continue
            for (i in 0 until arr.length()) {
                val s = arr.getJSONObject(i)
                val url = s.optString("url").trim()
                val download = s.optString("download").trim()
                if (url.isEmpty() && download.isEmpty()) continue
                if (!seen.add("$url $download")) continue
                out += Server(
                    url = MovieHttp.absolutize(url, "$base/"),
                    download = MovieHttp.absolutize(download, "$base/"),
                    quality = s.optString("quality").trim(),
                    audio = MovieHttp.audioLabel(s.optString("audio")).ifBlank { groupAudio },
                    serverName = s.optString("name").trim(),
                )
            }
        }
        return out.sortedWith(
            compareByDescending<Server> { it.audio == "Dublado" }
                .thenByDescending { MovieHttp.qualityRank(it.quality) }
        )
    }

    private fun playerEpisode(pageUrl: String, title: String, playerSrc: String) =
        AnimesFhdSource.EpisodeItem(
            id = MovieHttp.stableId(pageUrl),
            number = 1.0, title = title, aired = "",
            sourceId = name, episodeUrl = playerSrc.ifBlank { pageUrl }, animeUrl = pageUrl,
        )

    fun episodes(
        anime: AnimesFhdSource.AnimeItem,
        versionKey: String,
    ): Pair<List<AnimesFhdSource.Version>, List<AnimesFhdSource.EpisodeItem>> {
        val pageUrl = anime.effectiveUrl
        val host = runCatching { URL(pageUrl).let { "${it.protocol}://${it.host}" } }.getOrDefault(base)
        val doc = MovieHttp.fetchDoc(pageUrl, "$host/", allowedHosts = UrlPolicy.POBREFLIX_HOSTS)
        val playerSrc = doc.selectFirst(".player[data-src]")?.attr("data-src")?.trim().orEmpty()
        val embeddedMovie = embedded(doc, "initialMovieData")
        val embeddedSeries = embedded(doc, "initialSeriesData")
        val path = runCatching { URL(pageUrl).path }.getOrDefault(pageUrl)

        if (embeddedMovie != null) {
            // Mantém a URL da página: streamOptions lê os servidores embutidos
            // e, se o player atual estiver morto, ainda consegue usar o título
            // para a fonte alternativa.
            return emptyList<AnimesFhdSource.Version>() to listOf(
                playerEpisode(pageUrl, anime.title, "")
            )
        }
        if (embeddedSeries != null) {
            val item = embeddedSeries.getJSONObject("item")
            val slug = item.optString("slug").trim()
            val itemAudio = MovieHttp.audioLabel(item.optString("audio"))
            val epsArr = embeddedSeries.optJSONArray("episodes") ?: JSONArray()
            data class Slot(val season: Int, val audio: String, val number: Int,
                            val title: String, val url: String)
            val slots = mutableListOf<Slot>()
            for (i in 0 until epsArr.length()) {
                val e = epsArr.getJSONObject(i)
                if (!e.optBoolean("available", true)) continue
                val season = e.optInt("season"); val number = e.optInt("episode")
                if (season <= 0 || number <= 0) continue
                val audio = MovieHttp.audioLabel(e.optString("audio")).ifBlank { itemAudio }
                val url = if (slug.isNotBlank()) "$host/assistir/$slug-t${season}-ep$number.html" else pageUrl
                slots += Slot(season, audio, number,
                    e.optString("title").trim().ifBlank { "Episódio $number" }, url)
            }
            if (slots.isEmpty()) {
                throw AnimesFhdSource.SourceException("Pobreflix: nenhum episódio disponível nesta série.")
            }
            val grouped = slots.groupBy { it.season to it.audio }
            val versions = grouped.keys.sortedWith(compareBy({ it.first }, { it.second != "Dublado" })).map { (season, audio) ->
                AnimesFhdSource.Version(
                    seriesId = anime.id,
                    label = "Temporada $season" + if (audio.isBlank()) "" else " — $audio",
                    audio = audio, season = season,
                    versionKey = "pb:$season:$audio:$pageUrl",
                )
            }
            val wanted = versionKey.removePrefix("pb:").split(":", limit = 3)
            val selected = versions.firstOrNull {
                wanted.size >= 2 && it.season.toString() == wanted[0] && it.audio == wanted.getOrElse(1) { "" }
            } ?: versions.first()
            val episodes = grouped[selected.season to selected.audio].orEmpty().sortedBy { it.number }.map { s ->
                AnimesFhdSource.EpisodeItem(
                    id = MovieHttp.stableId(s.url + "|" + s.audio),
                    number = s.number.toDouble(), title = s.title, aired = "",
                    sourceId = name, episodeUrl = s.url, animeUrl = pageUrl,
                )
            }
            return versions to episodes
        }

        val isSeriesPage = path.contains("/series/") || path.contains("/serie/")
        if (!isSeriesPage && playerSrc.isNotBlank()) {
            return emptyList<AnimesFhdSource.Version>() to listOf(
                playerEpisode(pageUrl, anime.title, "")
            )
        }
        // Tema atual (série): links de episódio nas seções .seasons.
        val slotRe = Regex("""(?i)(\d+)x(\d+)""")
        data class Slot2(val season: Int, val number: Int, val title: String, val url: String, val audio: String)
        val slots2 = mutableListOf<Slot2>()
        for (a in doc.select(".seasons a[href], section.seasons a[href]")) {
            val href = a.absUrl("href")
            val m = slotRe.find(href) ?: continue
            val season = m.groupValues[1].toIntOrNull() ?: continue
            val number = m.groupValues[2].toIntOrNull() ?: continue
            val title = a.selectFirst("strong")?.text()?.trim().orEmpty().ifBlank { "Episódio $number" }
            val audio = when {
                href.contains("-dublado") -> "Dublado"
                href.contains("-legendado") -> "Legendado"
                else -> ""
            }
            slots2 += Slot2(season, number, title, href, audio)
        }
        if (slots2.isNotEmpty()) {
            val grouped = slots2.groupBy { it.season to it.audio }
            val versions = grouped.keys.sortedWith(compareBy({ it.first }, { it.second != "Dublado" })).map { (season, audio) ->
                AnimesFhdSource.Version(
                    seriesId = anime.id,
                    label = "Temporada $season" + if (audio.isBlank()) "" else " — $audio",
                    audio = audio, season = season,
                    versionKey = "pb:$season:$audio:$pageUrl",
                )
            }
            val wanted = versionKey.removePrefix("pb:").split(":", limit = 3)
            val selected = versions.firstOrNull {
                wanted.size >= 2 && it.season.toString() == wanted[0] && it.audio == wanted.getOrElse(1) { "" }
            } ?: versions.first()
            val episodes = grouped[selected.season to selected.audio].orEmpty().sortedBy { it.number }.map { s ->
                AnimesFhdSource.EpisodeItem(
                    id = MovieHttp.stableId(s.url + "|" + s.audio),
                    number = s.number.toDouble(), title = s.title, aired = "",
                    sourceId = name, episodeUrl = s.url, animeUrl = pageUrl,
                )
            }
            return versions to episodes
        }
        if (playerSrc.isNotBlank()) {
            return emptyList<AnimesFhdSource.Version>() to listOf(
                playerEpisode(pageUrl, anime.title, "")
            )
        }
        throw AnimesFhdSource.SourceException(
            "Pobreflix: esta página não traz player nem lista de episódios (tema/espelho mudou?)."
        )
    }

    /** POST JSON do player RedeFlixApi (playback-resolve/source), igual ao script da página. */
    private fun postPlayerJson(endpoint: String, origin: String, referer: String, payload: JSONObject): JSONObject {
        val allowedHosts = UrlPolicy.POBREFLIX_HOSTS + UrlPolicy.REDEFLIX_HOSTS
        val url = try {
            UrlPolicy.requireAllowedHttps(endpoint, allowedHosts, resolveDns = true)
        } catch (e: SecurityException) {
            throw AnimesFhdSource.SourceException("Pobreflix: player bloqueado pela política de segurança.")
        }
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            instanceFollowRedirects = false
            requestMethod = "POST"
            setRequestProperty("User-Agent", MovieHttp.userAgent)
            setRequestProperty("Accept-Language", MovieHttp.acceptLanguage)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Origin", origin)
            setRequestProperty("Referer", referer)
            setRequestProperty("X-Requested-With", "RedeFlixPlayer")
            doOutput = true
        }
        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = try {
                conn.inputStream.use {
                    UrlPolicy.readTextLimited(it, UrlPolicy.MAX_TEXT_RESPONSE_BYTES)
                }
            } catch (e: Exception) {
                conn.errorStream?.use {
                    runCatching {
                        UrlPolicy.readTextLimited(it, UrlPolicy.MAX_TEXT_RESPONSE_BYTES)
                    }.getOrDefault("")
                }.orEmpty()
            }
            if (code !in 200..299) {
                val err = runCatching { JSONObject(body).optString("error") }.getOrDefault("")
                throw AnimesFhdSource.SourceException(
                    "Pobreflix: o player recusou a reprodução" +
                        if (err.isNotBlank()) " ($err)" else " (HTTP $code)" + "."
                )
            }
            return JSONObject(body)
        } catch (e: AnimesFhdSource.SourceException) {
            throw e
        } catch (e: SecurityException) {
            throw AnimesFhdSource.SourceException("Pobreflix: player bloqueado pela política de segurança.")
        } catch (e: IOException) {
            throw AnimesFhdSource.SourceException("Sem conexão com a fonte. Verifique a internet e tente de novo.")
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Resolve o player do título:
     * 1) tema com JSON embutido e servidores diretos;
     * 2) player RedeFlixApi (ticket -> playback-resolve.php -> source.php);
     * 3) se só houver a página do player, devolve ela como "webpage" para
     *    abrir no navegador (o fluxo atual pede verificação humana).
     */
    fun streamOptions(episodeUrl: String): List<StreamOption> {
        val ref = runCatching { URL(episodeUrl).let { "${it.protocol}://${it.host}/" } }.getOrDefault("$base/")
        val isPlayerPage = episodeUrl.contains("redeflix", ignoreCase = true)
        if (isPlayerPage) {
            try {
                return resolveRedeflix(episodeUrl)
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                return listOf(
                    StreamOption(
                        sourceId = name, sourceLabel = "Player web (abrir no navegador)",
                        mediaKind = "webpage", url = episodeUrl, referer = ref,
                        userAgent = MovieHttp.userAgent, isHls = false,
                    )
                )
            }
        }
        val host = runCatching { URL(episodeUrl).let { "${it.protocol}://${it.host}" } }.getOrDefault(base)
        val doc = MovieHttp.fetchDoc(episodeUrl, "$host/", allowedHosts = UrlPolicy.POBREFLIX_HOSTS)
        val servers = when {
            embedded(doc, "initialMovieData") != null ->
                serversFromJson(embedded(doc, "initialMovieData")?.optJSONObject("servers"))
            embedded(doc, "initialEpisodeData") != null ->
                serversFromJson(embedded(doc, "initialEpisodeData")?.optJSONObject("servers"))
            else -> emptyList()
        }
        val direct = servers.filter { MovieHttp.isMediaFile(it.direct) }
        if (direct.isNotEmpty()) {
            val out = mutableListOf<StreamOption>()
            direct.forEachIndexed { i, s ->
                try {
                    val probed = MovieHttp.probeMedia(s.direct, "$host/")
                    val label = s.serverName.ifBlank { "Player ${i + 1}" } +
                        (if (s.quality.isBlank()) "" else " • ${s.quality}")
                    out += StreamOption(
                        sourceId = name, sourceLabel = label,
                        mediaKind = if (MovieHttp.isHls(probed.finalUrl)) "hls" else "file",
                        url = probed.finalUrl, referer = "$host/",
                        userAgent = MovieHttp.userAgent, audioLang = MovieHttp.audioLang(s.audio),
                        height = MovieHttp.heightFromLabel(s.quality),
                        sizeBytes = probed.totalSize?.takeIf { it > 0 },
                        isHls = MovieHttp.isHls(probed.finalUrl),
                    )
                } catch (e: Exception) {
                    if (e is InterruptedException) throw e
                }
            }
            if (out.isNotEmpty()) return out
            throw AnimesFhdSource.SourceException(
                "Pobreflix: nenhum arquivo respondeu agora (link expirado ou fonte fora do ar)."
            )
        }
        val playerSrc = doc.selectFirst(".player[data-src]")?.attr("data-src")?.trim().orEmpty()
        // O player legado (RedeFlixApi) está fora do ar há um tempo e cada
        // espelho gastava até 15 s em timeout. Tenta primeiro o painel do
        // StartFlix pelo título; o caminho antigo continua como reserva.
        val path = runCatching { URL(episodeUrl).path }.getOrDefault(episodeUrl)
        val isSeries = path.contains("/series/") || path.contains("/serie/") ||
            playerSrc.contains("/serie/", ignoreCase = true) ||
            embedded(doc, "initialSeriesData") != null ||
            embedded(doc, "initialEpisodeData") != null
        val seasonEp = seasonEpisodeOf(playerSrc, episodeUrl)
        val title = pobretitle(doc)
        if (title.isNotBlank()) {
            try {
                val viaStartFlix = StartFlixSource.streamOptionsByTitle(
                    title = title,
                    isSeries = isSeries,
                    season = seasonEp?.first,
                    episode = seasonEp?.second,
                    sourceId = name,
                )
                if (viaStartFlix.isNotEmpty()) return viaStartFlix
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                DebugLog.w("Source", "pobreflix_fallback_failed title='$title' err=${e.javaClass.simpleName}")
            }
        }
        if (playerSrc.isNotBlank()) {
            try {
                return resolveRedeflix(playerSrc)
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
            }
        }
        if (playerSrc.isNotBlank()) {
            return listOf(
                StreamOption(
                    sourceId = name, sourceLabel = "Player web (abrir no navegador)",
                    mediaKind = "webpage", url = playerSrc, referer = "$host/",
                    userAgent = MovieHttp.userAgent, isHls = false,
                )
            )
        }
        if (embedded(doc, "initialSeriesData") != null) {
            throw AnimesFhdSource.SourceException("Pobreflix: escolha um episódio para assistir.")
        }
        throw AnimesFhdSource.SourceException(
            "Pobreflix: esta página não lista servidores reproduzíveis."
        )
    }

    /** Título limpo da página do Pobreflix ("Assistir X Online" -> "X"). */
    private fun pobretitle(doc: Document): String {
        val raw = doc.selectFirst("h1.page-title, h1")?.text()?.trim().orEmpty()
            .ifBlank { doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim().orEmpty() }
            .ifBlank { doc.title().trim() }
        return raw
            .replace(Regex("""(?i)^assistir\s+"""), "")
            .replace(Regex("""(?i)\s+online(?:\s+gr[áa]tis)?\s*$"""), "")
            .replace(Regex("""(?i)\s+gr[áa]tis\s*$"""), "")
            .trim()
    }

    private fun seasonEpisodeOf(playerSrc: String, pageUrl: String): Pair<Int, Int>? {
        val sources = listOf(playerSrc, pageUrl)
        val patterns = listOf(
            Regex("""/serie/\d+/(\d+)/(\d+)""", RegexOption.IGNORE_CASE),
            Regex("""(?i)(?:t|temporada)[-/ ]?(\d+).*?(?:ep|epis[óo]dio)[-/ ]?(\d+)"""),
            Regex("""(?i)(\d+)x(\d+)"""),
        )
        for (src in sources) {
            if (src.isBlank()) continue
            for (re in patterns) {
                val m = re.find(src) ?: continue
                val s = m.groupValues[1].toIntOrNull() ?: continue
                val e = m.groupValues[2].toIntOrNull() ?: continue
                if (s > 0 && e > 0) return s to e
            }
        }
        return null
    }

    private val redeflixTicketRe = Regex("""playbackResolveTicket\s*=\s*"([A-Za-z0-9._~-]+)"""")
    private val redeflixFastRe = Regex("""fastLaunchTickets\s*=\s*(\{[^}]*\})""")
    private val redeflixResolveRe = Regex("""playbackResolveUrl\s*=\s*"([^"\s]+)"""")

    private fun resolveRedeflix(playerUrl: String): List<StreamOption> {
        val allowedHosts = UrlPolicy.POBREFLIX_HOSTS + UrlPolicy.REDEFLIX_HOSTS
        val candidates = mutableListOf(playerUrl)
        for (h in listOf("redeflixapi.my", "redeflixapi.cfd", "redeflixapi.bar", "redeflixapi.autos", "redeflixapi.click")) {
            candidates += playerUrl.replaceFirst(Regex("""^https?://[^/]+"""), "https://$h")
        }
        var lastErr: Exception? = null
        for (pageUrl in candidates.distinct().filter {
                UrlPolicy.isAllowedHttps(it, allowedHosts, resolveDns = false)
            }) {
            try {
                val origin = URL(pageUrl).let { "${it.protocol}://${it.host}" }
                val body = MovieHttp.fetchText(
                    pageUrl,
                    "$base/",
                    allowedHosts = allowedHosts,
                )
                // O player novo (React) embute os dados em <script id="rf-data">;
                // o formato legado expunha variáveis globais (playbackResolveTicket).
                val rfProps = runCatching {
                    val m = Regex(
                        """<script[^>]*id=["']rf-data["'][^>]*>(.*?)</script>""",
                        RegexOption.DOT_MATCHES_ALL,
                    ).find(body) ?: return@runCatching null
                    JSONObject(m.groupValues[1]).optJSONObject("props")
                }.getOrNull()
                val ticket = rfProps?.optString("ticket")?.takeIf { it.isNotBlank() }
                    ?: redeflixTicketRe.find(body)?.groupValues?.get(1)
                val pageHost = URL(pageUrl).host
                val rawResolveUrl = rfProps?.optString("resolve")?.takeIf { it.isNotBlank() }
                    ?: redeflixResolveRe.find(body)?.groupValues?.get(1)
                val resolveUrl = rawResolveUrl?.let { u ->
                    val parsed = runCatching { URL(u) }.getOrNull()
                    if (parsed != null && parsed.host.equals(pageHost, ignoreCase = true)) u else "$origin/playback-resolve.php"
                } ?: "$origin/playback-resolve.php"
                val finalOrigin = resolveUrl.substringBefore("/playback-resolve.php")
                val out = mutableListOf<StreamOption>()
                for ((server, audioLabel) in listOf("default" to "Dublado", "legendado" to "Legendado")) {
                    try {
                        var resolved = ""
                        if (ticket != null) {
                            val step1 = postPlayerJson(
                                resolveUrl, finalOrigin, pageUrl,
                                JSONObject().put("ticket", ticket).put("server", server),
                            )
                            val media = step1.optString("url").trim()
                            val launch = step1.optString("launchTicket").trim()
                            resolved = when {
                                media.isNotBlank() -> media
                                launch.isNotBlank() -> postPlayerJson(
                                    "$finalOrigin/playerkys/source.php", finalOrigin,
                                    "$finalOrigin/playerkys/index.html",
                                    JSONObject().put("ticket", launch),
                                ).optString("url").trim()
                                else -> ""
                            }
                        }
                        if (resolved.isBlank()) {
                            val fastFromRf = rfProps?.optJSONObject("fast")?.optString(server).orEmpty()
                            val fastJson = redeflixFastRe.find(body)?.groupValues?.get(1)
                            val fast = fastFromRf.ifBlank {
                                fastJson?.let { runCatching { JSONObject(it).optString(server) }.getOrDefault("") }.orEmpty()
                            }
                            if (fast.isNotBlank()) {
                                resolved = postPlayerJson(
                                    "$finalOrigin/playerkys/source.php", finalOrigin,
                                    "$finalOrigin/playerkys/index.html",
                                    JSONObject().put("ticket", fast),
                                ).optString("url").trim()
                            }
                        }
                        if (resolved.isNotBlank()) {
                            val safeResolved = runCatching {
                                UrlPolicy.requireAllowedHttps(resolved).toString()
                            }.getOrNull()
                            if (safeResolved != null) {
                                out += StreamOption(
                                    sourceId = name,
                                    sourceLabel = "Player $audioLabel",
                                    mediaKind = if (MovieHttp.isHls(safeResolved)) "hls" else "file",
                                    url = safeResolved, referer = "$finalOrigin/",
                                    userAgent = MovieHttp.userAgent,
                                    audioLang = MovieHttp.audioLang(audioLabel),
                                    isHls = MovieHttp.isHls(safeResolved),
                                )
                            }
                        }
                    } catch (e: Exception) {
                        if (e is InterruptedException) throw e
                        lastErr = e
                    }
                }
                if (out.isNotEmpty()) return out
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                lastErr = e
            }
        }
        throw lastErr ?: AnimesFhdSource.SourceException("Pobreflix: player web indisponível agora.")
    }
}



object StartFlixSource {
    const val name = "StartFlix"
    const val base = "https://www.startflix.biz"

    private val panelPathRe = Regex("""^/(embed|filme)/(\d+|tt\d+)/?$""")

    fun search(query: String): List<AnimesFhdSource.AnimeItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val doc = MovieHttp.fetchDoc(
            "$base/?s=${URLEncoder.encode(q, "UTF-8")}",
            "$base/",
            allowedHosts = UrlPolicy.STARTFLIX_HOSTS,
        )
        val out = mutableListOf<AnimesFhdSource.AnimeItem>()
        val seen = mutableSetOf<String>()
        // Tema atual: o seletor antigo "div.result-item article" pode voltar
        // vazio se o tema mudar; cai para qualquer article com link de
        // título de filme/série (o filtro por /filmes//series/ logo abaixo
        // continua valendo).
        var items: List<org.jsoup.nodes.Element> = doc.select("div.result-item article")
        if (items.isEmpty()) items = doc.select("article").filter {
            it.selectFirst(".details .title a, a[href*=\"/series/\"], a[href*=\"/filmes/\"]") != null
        }
        for (item in items) {
            val link = item.selectFirst(".details .title a") ?: continue
            val href = link.absUrl("href")
            val title = link.text().trim()
            if (href.isBlank() || title.isBlank() || !matchesQuery(title, q)) continue
            if (!seen.add(href)) continue
            val path = runCatching { URL(href).path }.getOrDefault("")
            val category = when {
                path.startsWith("/filmes/") -> "Filme"
                path.startsWith("/series/") -> "Série"
                else -> continue
            }
            val poster = item.selectFirst(".image img")?.let {
                listOf("src", "data-src").firstNotNullOfOrNull { a -> it.attr(a).ifBlank { null } }
            }?.let { Regex("""/t/p/w\d+/""").replace(it, "/t/p/w500/") }
            val year = item.selectFirst(".meta .year")?.text()?.trim()?.toIntOrNull() ?: 0
            out += AnimesFhdSource.AnimeItem(
                id = MovieHttp.stableId(href),
                title = title,
                coverUrl = poster?.let { MovieHttp.absolutize(it, "$base/") },
                category = category,
                year = year,
                audios = emptyList(),
                sourceId = name,
                animeUrl = href,
            )
        }
        if (out.isEmpty()) {
            DebugLog.d("Source", "startflix_search q='$q' raw=${items.size} relevant=0")
        }
        return out
    }

    private data class Panel(val url: String, val isMovie: Boolean) {
        val origin: String get() = URL(url).let { "${it.protocol}://${it.host}" }
    }

    private fun panelOf(pageUrl: String): Panel {
        val doc = MovieHttp.fetchDoc(pageUrl, "$base/", allowedHosts = UrlPolicy.STARTFLIX_HOSTS)
        for (f in doc.select("iframe[src]")) {
            val src = f.attr("src").trim()
            val u = runCatching { URL(src) }.getOrNull() ?: continue
            if (!UrlPolicy.isAllowedHttps(src, UrlPolicy.STARTFLIX_HOSTS, resolveDns = false)) continue
            val m = panelPathRe.find(u.path) ?: continue
            if (m.groupValues[1] == "filme" && !m.groupValues[2].startsWith("tt")) continue
            return Panel("https://${u.host}/${m.groupValues[0].trimStart('/')}", m.groupValues[1] == "filme")
        }
        throw AnimesFhdSource.SourceException("StartFlix: a página do título não traz o painel de vídeo.")
    }

    fun episodes(
        anime: AnimesFhdSource.AnimeItem,
        versionKey: String,
    ): Pair<List<AnimesFhdSource.Version>, List<AnimesFhdSource.EpisodeItem>> {
        val pageUrl = anime.effectiveUrl
        val panel = panelOf(pageUrl)
        if (panel.isMovie) {
            val ep = AnimesFhdSource.EpisodeItem(
                id = MovieHttp.stableId(panel.url),
                number = 1.0,
                title = anime.title,
                aired = "",
                sourceId = name,
                episodeUrl = panel.url,
                animeUrl = pageUrl,
            )
            return emptyList<AnimesFhdSource.Version>() to listOf(ep)
        }
        val body = MovieHttp.fetchText(
            panel.url,
            "$base/",
            allowedHosts = UrlPolicy.STARTFLIX_HOSTS,
        )
        if (body.contains("Conteúdo não encontrado") && body.length < 4096) {
            throw AnimesFhdSource.SourceException("StartFlix: o painel não tem este título.")
        }
        val doc = Jsoup.parse(body, panel.url)
        val numberById = linkedMapOf<String, Int>()
        for (li in doc.select(".header-navigation li[data-season-id]")) {
            val id = li.attr("data-season-id").trim()
            val n = li.attr("data-season-number").trim().toIntOrNull() ?: continue
            if (id.isNotEmpty()) numberById[id] = n
        }
        data class Slot(val season: Int, val audio: String, val number: Int,
                        val title: String, val episodeId: String)
        val slots = mutableListOf<Slot>()
        for (card in doc.select(".cards .card")) {
            val audio = when (card.selectFirst(".card-title")?.text()?.trim()?.lowercase()) {
                "dublado" -> "Dublado"
                "legendado" -> "Legendado"
                else -> continue
            }
            val position = mutableMapOf<String, Int>()
            for (li in card.select("li[data-episode-id]")) {
                val seasonId = li.attr("data-season-id").trim()
                val episodeId = li.attr("data-episode-id").trim()
                val season = numberById[seasonId] ?: continue
                if (episodeId.isEmpty()) continue
                val pos = (position[seasonId] ?: 0) + 1
                position[seasonId] = pos
                val label = li.selectFirst("a")?.text()?.trim().orEmpty()
                val lead = Regex("""^\s*(\d+)\s*[-–:.]""").find(label)
                val word = Regex("""(?i)epis[óo]dio\s*(\d+)""").find(label)
                val number = lead?.groupValues?.get(1)?.toIntOrNull()
                    ?: word?.groupValues?.get(1)?.toIntOrNull() ?: pos
                var title = Regex("""^\s*\d+\s*[-–:.]\s*""").replace(label, "").trim()
                if (title.isBlank() || Regex("""(?i)^epis[óo]dio\s*\d*$""").matches(title)) {
                    title = "Episódio $number"
                }
                slots += Slot(season, audio, number, title, episodeId)
            }
        }
        if (slots.isEmpty()) {
            throw AnimesFhdSource.SourceException("StartFlix: nenhum episódio listado no painel.")
        }
        val grouped = slots.groupBy { it.season to it.audio }
        val versions = grouped.keys.sortedWith(compareBy({ it.first }, { it.second != "Dublado" })).map { (season, audio) ->
            AnimesFhdSource.Version(
                seriesId = anime.id,
                label = "Temporada $season — $audio",
                audio = audio,
                season = season,
                versionKey = "sf:$season:$audio:$pageUrl",
            )
        }
        val wanted = versionKey.removePrefix("sf:").split(":", limit = 3)
        val selected = versions.firstOrNull {
            wanted.size >= 2 && it.season.toString() == wanted[0] && it.audio == wanted.getOrElse(1) { "" }
        } ?: versions.first()
        val episodes = grouped[selected.season to selected.audio].orEmpty()
            .sortedBy { it.number }.map { s ->
                val epUrl = "${panel.origin}/episodio/${s.episodeId}"
                AnimesFhdSource.EpisodeItem(
                    id = MovieHttp.stableId(epUrl),
                    number = s.number.toDouble(),
                    title = s.title,
                    aired = "",
                    sourceId = name,
                    episodeUrl = epUrl,
                    animeUrl = pageUrl,
                )
            }
        return versions to episodes
    }

    fun streamOptions(episodeUrl: String): List<StreamOption> {
        val ref = URL(episodeUrl).let { "${it.protocol}://${it.host}/" }
        val doc = MovieHttp.fetchDoc(episodeUrl, ref, allowedHosts = UrlPolicy.STARTFLIX_HOSTS)
        if (doc.text().contains("Conteúdo não encontrado") && doc.html().length < 4096) {
            throw AnimesFhdSource.SourceException("StartFlix: o painel não tem este conteúdo.")
        }
        val players = PanelPlayers.parsePlayers(doc)
        if (players.isEmpty()) {
            throw AnimesFhdSource.SourceException("StartFlix: nenhum player listado para este conteúdo.")
        }
        return PanelPlayers.resolve(players, name, ref)
    }

    /**
     * Fallback usado por fontes cujo player próprio sumiu (ex.: RedeFlixApi
     * do Pobreflix): procura o mesmo título no catálogo do StartFlix, chega
     * ao painel e resolve os players de lá.
     */
    fun streamOptionsByTitle(
        title: String,
        isSeries: Boolean,
        season: Int? = null,
        episode: Int? = null,
        sourceId: String = name,
    ): List<StreamOption> {
        val wanted = normalizeTitle(title)
        if (wanted.isEmpty()) {
            throw AnimesFhdSource.SourceException("StartFlix: título vazio para busca.")
        }
        val results = search(title).filter { (it.category == "Série") == isSeries }
        // Só aceita título equivalente: escolher o primeiro resultado da busca
        // do WordPress (que faz matching por conteúdo e devolve títulos
        // vizinhos quando o termo não existe) fazia o Pobreflix tocar outro
        // filme — ex.: "A Era do Gelo 2" caía em "O Degelo".
        val picked = results.firstOrNull { normalizeTitle(it.title) == wanted }
            ?: throw AnimesFhdSource.SourceException(
                "StartFlix: título \"$title\" não encontrado no catálogo."
            )

        val panelEpisodeUrl: String
        if (!isSeries) {
            val (_, eps) = episodes(picked, Sources.defaultVersionKey(picked))
            panelEpisodeUrl = eps.firstOrNull()?.effectiveUrl
                ?: throw AnimesFhdSource.SourceException("StartFlix: painel sem player para o filme.")
        } else {
            val s = (season ?: 1).coerceAtLeast(1)
            val e = (episode ?: 1).coerceAtLeast(1)
            var found: String? = null
            for (audio in listOf("Dublado", "Legendado", "")) {
                try {
                    val (_, eps) = episodes(picked, "sf:$s:$audio:${picked.effectiveUrl}")
                    val ep = eps.firstOrNull { kotlin.math.abs(it.number - e) < 0.01 }
                    if (ep != null) {
                        found = ep.effectiveUrl
                        break
                    }
                } catch (ex: Exception) {
                    if (ex is InterruptedException) throw ex
                }
            }
            panelEpisodeUrl = found
                ?: throw AnimesFhdSource.SourceException("StartFlix: episódio não encontrado no painel.")
        }
        return streamOptions(panelEpisodeUrl).map { it.copy(sourceId = sourceId) }
    }

    private val stopWords = setOf(
        "a", "o", "as", "os", "um", "uma", "uns", "umas",
        "de", "da", "do", "das", "dos", "e", "em", "no", "na", "nos", "nas",
        "ao", "aos", "para", "por", "com", "sem",
        "the", "of", "and", "in", "on", "to",
    )

    private fun matchesQuery(title: String, query: String): Boolean {
        val queryTokens = normalizeTitle(query).split(' ').filter { it.isNotEmpty() }
        if (queryTokens.isEmpty()) return true
        val meaningful = queryTokens.filter { it !in stopWords }.ifEmpty { queryTokens }
        val titleTokens = normalizeTitle(title).split(' ').filter { it.isNotEmpty() }
        return meaningful.all { q ->
            titleTokens.any { t ->
                t == q || (q.length >= 4 && t.length >= 4 && (t.startsWith(q) || q.startsWith(t)))
            }
        }
    }

    private fun normalizeTitle(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{M}+"""), "")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
            .replace(Regex("""\s+"""), " ")
    }
}

object TopCineSource {
    const val name = "TopCine"
    const val base = "https://topcine3.site"

    private val moviePlayerRe = Regex("""^/filme/(\d+)/?$""")
    private val seriesPlayerRe = Regex("""^/serie/(\d+)/(\d+)/(\d+)/?$""")

    fun search(query: String): List<AnimesFhdSource.AnimeItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val doc = MovieHttp.fetchDoc(
            "$base/buscar?q=${URLEncoder.encode(q, "UTF-8")}",
            "$base/",
            allowedHosts = UrlPolicy.TOPCINE_HOSTS,
        )
        val out = mutableListOf<AnimesFhdSource.AnimeItem>()
        val seen = mutableSetOf<String>()
        for (card in doc.select("article.pagina-busca-card")) {
            val href = card.selectFirst("a[href]")?.absUrl("href").orEmpty()
            val title = card.selectFirst("h2")?.text()?.trim().orEmpty()
            if (href.isBlank() || title.isBlank() || !seen.add(href)) continue
            val path = runCatching { URL(href).path }.getOrDefault("")
            val category = when {
                path.startsWith("/filme/") && path.length > "/filme/".length -> "Filme"
                path.startsWith("/serie/") && path.length > "/serie/".length -> "Série"
                else -> continue
            }
            val poster = card.selectFirst("img")?.let {
                listOf("src", "data-src").firstNotNullOfOrNull { a -> it.attr(a).ifBlank { null } }
            }?.let { Regex("""/t/p/w\d+/""").replace(it, "/t/p/w500/") }
            val year = Regex("""\b(19|20)\d{2}\b""").find(card.selectFirst("small")?.text().orEmpty())
                ?.value?.toIntOrNull() ?: 0
            out += AnimesFhdSource.AnimeItem(
                id = MovieHttp.stableId(href),
                title = title,
                coverUrl = poster?.let { MovieHttp.absolutize(it, "$base/") },
                category = category,
                year = year,
                audios = emptyList(),
                sourceId = name,
                animeUrl = href,
            )
        }
        return out
    }

    fun episodes(
        anime: AnimesFhdSource.AnimeItem,
        versionKey: String,
    ): Pair<List<AnimesFhdSource.Version>, List<AnimesFhdSource.EpisodeItem>> {
        val pageUrl = anime.effectiveUrl
        val doc = MovieHttp.fetchDoc(pageUrl, "$base/", allowedHosts = UrlPolicy.TOPCINE_HOSTS)
        // Série: um player por episódio nos <option data-player>.
        val bySeason = sortedMapOf<Int, MutableList<AnimesFhdSource.EpisodeItem>>()
        var tmdb = 0
        for (opt in doc.select("option[data-player]")) {
            val player = opt.attr("data-player").trim()
            if (!UrlPolicy.isAllowedHttps(player, UrlPolicy.TOPCINE_HOSTS, resolveDns = false)) continue
            val u = runCatching { URL(player) }.getOrNull() ?: continue
            val m = seriesPlayerRe.find(u.path) ?: continue
            val id = m.groupValues[1].toIntOrNull() ?: 0
            val season = m.groupValues[2].toIntOrNull() ?: 0
            val number = m.groupValues[3].toIntOrNull() ?: 0
            if (id <= 0 || season <= 0 || number <= 0) continue
            if (tmdb == 0) tmdb = id else if (id != tmdb) continue
            var title = opt.attr("data-titulo").trim()
            if (title.isBlank() || Regex("""(?i)^epis[óo]dio\s*\d*$""").matches(title)) {
                title = "Episódio $number"
            }
            bySeason.getOrPut(season) { mutableListOf() } += AnimesFhdSource.EpisodeItem(
                id = MovieHttp.stableId(player),
                number = number.toDouble(),
                title = title,
                aired = "",
                sourceId = name,
                episodeUrl = player,
                animeUrl = pageUrl,
            )
        }
        if (bySeason.isNotEmpty()) {
            val versions = bySeason.keys.map { season ->
                AnimesFhdSource.Version(
                    seriesId = anime.id,
                    label = "Temporada $season",
                    audio = "",
                    season = season,
                    versionKey = "tc:$season:$pageUrl",
                )
            }
            val wantedSeason = versionKey.removePrefix("tc:").split(":").firstOrNull()?.toIntOrNull()
            val selected = versions.firstOrNull { it.season == wantedSeason } ?: versions.first()
            val episodes = bySeason[selected.season].orEmpty().sortedBy { it.number }
            return versions to episodes
        }
        // Filme: um iframe de player /filme/<tmdb>.
        for (f in doc.select("iframe[src]")) {
            val src = f.attr("src").trim()
            if (!UrlPolicy.isAllowedHttps(src, UrlPolicy.TOPCINE_HOSTS, resolveDns = false)) continue
            val u = runCatching { URL(src) }.getOrNull() ?: continue
            if (moviePlayerRe.find(u.path) == null) continue
            val ep = AnimesFhdSource.EpisodeItem(
                id = MovieHttp.stableId(src),
                number = 1.0,
                title = anime.title,
                aired = "",
                sourceId = name,
                episodeUrl = src,
                animeUrl = pageUrl,
            )
            return emptyList<AnimesFhdSource.Version>() to listOf(ep)
        }
        throw AnimesFhdSource.SourceException("TopCine: a página do título não traz player.")
    }

    fun streamOptions(episodeUrl: String): List<StreamOption> {
        val ref = URL(episodeUrl).let { "${it.protocol}://${it.host}/" }
        val doc = MovieHttp.fetchDoc(episodeUrl, ref, allowedHosts = UrlPolicy.TOPCINE_HOSTS)
        val players = PanelPlayers.parsePlayers(doc)
        if (players.isEmpty()) {
            throw AnimesFhdSource.SourceException(
                "TopCine: o player não listou servidores reproduzíveis (página protegida)."
            )
        }
        return PanelPlayers.resolve(players, name, ref)
    }
}