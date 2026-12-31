package com.jonas.maomovie

import android.content.Context
import com.jonas.maomovie.source.AbyssResolver
import com.jonas.maomovie.source.AnimesFhdSource
import com.jonas.maomovie.source.StreamOption
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Cache persistente do app. Cada entrada é um JSON independente para permitir
 * evicção LRU sem reescrever um arquivo único grande.
 */
object CacheStore {
    const val HOME_TTL_MS = 3L * 60L * 60L * 1000L
    const val EPISODES_TTL_MS = 6L * 60L * 60L * 1000L
    const val METADATA_TTL_MS = 30L * 24L * 60L * 60L * 1000L
    const val COVERS_TTL_MS = 30L * 24L * 60L * 60L * 1000L
    const val STREAMS_TTL_MS = 24L * 60L * 60L * 1000L
    const val MAX_BYTES = 150L * 1024L * 1024L

    data class MetadataCache(
        val anime: AnimesFhdSource.AnimeItem,
        val savedAtEpochMs: Long,
    ) {
        val isFresh: Boolean
            get() = System.currentTimeMillis() - savedAtEpochMs <= METADATA_TTL_MS
    }

    /** Descrições vêm das próprias fontes; mantido como ponto único de higienização. */
    fun ptAnime(anime: AnimesFhdSource.AnimeItem): AnimesFhdSource.AnimeItem = anime

    data class EpisodeCache(
        val anime: AnimesFhdSource.AnimeItem,
        val versions: List<AnimesFhdSource.Version>,
        val episodes: List<AnimesFhdSource.EpisodeItem>,
        val savedAtEpochMs: Long,
    ) {
        val isFresh: Boolean
            get() = System.currentTimeMillis() - savedAtEpochMs <= EPISODES_TTL_MS
    }

    data class StreamCache(
        val options: List<StreamOption>,
        val savedAtEpochMs: Long,
    ) {
        val isFresh: Boolean
            get() = System.currentTimeMillis() - savedAtEpochMs <= STREAMS_TTL_MS
    }

    private fun directory(context: Context): File =
        File(context.filesDir, "loroi-cache").also { it.mkdirs() }

    private fun key(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun episodeFile(context: Context, source: String, animeUrl: String, versionKey: String) =
        File(directory(context), "episodes-${key("$source|$animeUrl|$versionKey")}.json")

    private fun metadataFile(context: Context, source: String, animeUrl: String) =
        File(directory(context), "metadata-${key("$source|$animeUrl")}.json")

    private fun coverFile(context: Context, url: String) =
        File(directory(context), "cover-${key(url)}.bin")

    // v2: invalida opções resolvidas pelo fallback antigo do StartFlix, que
    // podia associar o stream de outro título (ex.: "A Era do Gelo 2" →
    // "O Degelo") e ficava em cache por 24 h mesmo após a correção.
    // v3: invalida "webpage" em cache gerado quando o parser do player
    // RedeFlix não entendia o formato React (rf-data) e não resolvia o MP4.
    private const val STREAM_CACHE_KEY_VERSION = 3

    private fun streamFile(
        context: Context,
        source: String,
        animeUrl: String,
        episodeUrl: String,
        versionKey: String,
    ) = File(
        directory(context),
        "streams-${key("v$STREAM_CACHE_KEY_VERSION|$source|$animeUrl|$episodeUrl|$versionKey")}.json",
    )

    @Synchronized
    fun loadEpisodes(
        context: Context,
        source: String,
        animeUrl: String,
        versionKey: String,
    ): EpisodeCache? {
        val file = episodeFile(context, source, animeUrl, versionKey)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val animeJson = root.getJSONObject("anime")
            val anime = ptAnime(animeJson.toAnime())
            val versions = root.getJSONArray("versions").toVersions()
            val episodes = root.getJSONArray("episodes").toEpisodes()
            file.setLastModified(System.currentTimeMillis())
            EpisodeCache(anime, versions, episodes, root.optLong("savedAtEpochMs"))
        }.getOrNull()
    }

    @Synchronized
    fun saveEpisodes(
        context: Context,
        anime: AnimesFhdSource.AnimeItem,
        versionKey: String,
        versions: List<AnimesFhdSource.Version>,
        episodes: List<AnimesFhdSource.EpisodeItem>,
    ) {
        val now = System.currentTimeMillis()
        val root = JSONObject()
            .put("savedAtEpochMs", now)
            .put("anime", anime.toJson())
            .put("versions", versions.toVersionsJson())
            .put("episodes", episodes.toEpisodesJson())
        val file = episodeFile(context, anime.sourceId, anime.effectiveUrl, versionKey)
        file.writeText(root.toString())
        file.setLastModified(now)
        saveMetadata(context, anime)
        enforceLimit(context)
    }

    @Synchronized
    fun loadMetadata(
        context: Context,
        source: String,
        animeUrl: String,
    ): MetadataCache? {
        val file = metadataFile(context, source, animeUrl)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val anime = ptAnime(root.getJSONObject("anime").toAnime())
            file.setLastModified(System.currentTimeMillis())
            MetadataCache(anime, root.optLong("savedAtEpochMs"))
        }.getOrNull()
    }

    @Synchronized
    fun saveMetadata(
        context: Context,
        anime: AnimesFhdSource.AnimeItem,
    ) {
        val now = System.currentTimeMillis()
        val root = JSONObject()
            .put("savedAtEpochMs", now)
            .put("anime", anime.toJson())
        val file = metadataFile(context, anime.sourceId, anime.effectiveUrl)
        file.writeText(root.toString())
        file.setLastModified(now)
        enforceLimit(context)
    }

    @Synchronized
    fun loadCoverBytes(context: Context, url: String): ByteArray? {
        val file = coverFile(context, url)
        if (!file.exists()) return null
        return runCatching {
            if (file.length() > UrlPolicy.MAX_COVER_BYTES + 8L) {
                file.delete()
                return null
            }
            val all = file.readBytes()
            if (all.size <= 8) return null
            val savedAtEpochMs = java.nio.ByteBuffer.wrap(all, 0, 8).long
            if (System.currentTimeMillis() - savedAtEpochMs > COVERS_TTL_MS) return null
            file.setLastModified(System.currentTimeMillis())
            all.copyOfRange(8, all.size)
        }.getOrNull()
    }

    @Synchronized
    fun saveCoverBytes(context: Context, url: String, bytes: ByteArray) {
        if (bytes.isEmpty() || bytes.size > UrlPolicy.MAX_COVER_BYTES) return
        if (!UrlPolicy.isAllowedHttps(url, resolveDns = false)) return
        val now = System.currentTimeMillis()
        val payload = java.nio.ByteBuffer.allocate(8 + bytes.size)
            .putLong(now)
            .put(bytes)
            .array()
        val file = coverFile(context, url)
        file.writeBytes(payload)
        file.setLastModified(now)
        enforceLimit(context)
    }

    @Synchronized
    fun loadStreams(
        context: Context,
        source: String,
        animeUrl: String,
        episodeUrl: String,
        versionKey: String,
    ): StreamCache? {
        val file = streamFile(context, source, animeUrl, episodeUrl, versionKey)
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val options = root.getJSONArray("options").toStreamOptions()
                .filter {
                    UrlPolicy.isAllowedHttps(it.url, resolveDns = false) ||
                        AbyssResolver.isValidOptionUrl(it.url)
                }
            file.setLastModified(System.currentTimeMillis())
            StreamCache(options, root.optLong("savedAtEpochMs"))
        }.getOrNull()
    }

    @Synchronized
    fun saveStreams(
        context: Context,
        source: String,
        animeUrl: String,
        episodeUrl: String,
        versionKey: String,
        options: List<StreamOption>,
    ) {
        val now = System.currentTimeMillis()
        val root = JSONObject()
            .put("savedAtEpochMs", now)
            .put("options", options.toStreamOptionsJson())
        val file = streamFile(context, source, animeUrl, episodeUrl, versionKey)
        file.writeText(root.toString())
        file.setLastModified(now)
        enforceLimit(context)
    }

    @Synchronized
    fun invalidateStreamOption(
        context: Context,
        source: String,
        animeUrl: String,
        episodeUrl: String,
        versionKey: String,
        option: StreamOption,
    ) {
        val file = streamFile(context, source, animeUrl, episodeUrl, versionKey)
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            val kept = root.getJSONArray("options").toStreamOptions()
                .filterNot { it.key == option.key && it.url == option.url }
            root.put("options", kept.toStreamOptionsJson())
            file.writeText(root.toString())
            file.setLastModified(System.currentTimeMillis())
        }
    }

    @Synchronized
    fun sizeBytes(context: Context): Long =
        directory(context).listFiles().orEmpty().filter { it.isFile }.sumOf { it.length() }

    @Synchronized
    fun clear(context: Context) {
        directory(context).listFiles().orEmpty().forEach { it.delete() }
    }

    @Volatile
    private var writesSinceCleanup = 0
    @Volatile
    private var lastCleanupEpochMs = 0L

    @Synchronized
    private fun enforceLimit(context: Context) {
        writesSinceCleanup++
        val now = System.currentTimeMillis()
        if (writesSinceCleanup < 20 && now - lastCleanupEpochMs < 60_000L) return
        writesSinceCleanup = 0
        lastCleanupEpochMs = now
        val files = directory(context).listFiles().orEmpty()
            .filter { it.isFile }
            .sortedBy { it.lastModified() }
            .toMutableList()
        var total = files.sumOf { it.length() }
        while (total > MAX_BYTES && files.isNotEmpty()) {
            val oldest = files.removeAt(0)
            total -= oldest.length()
            oldest.delete()
        }
    }

    private fun AnimesFhdSource.AnimeItem.toJson() = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("coverUrl", coverUrl ?: "")
        .put("category", category)
        .put("year", year)
        .put("audios", JSONArray(audios))
        .put("description", description)
        .put("sourceId", sourceId)
        .put("animeUrl", animeUrl)
        .put("dubUrl", dubUrl ?: "")
        .put("altTitles", JSONArray(altTitles))

    private fun JSONObject.toAnime() = AnimesFhdSource.AnimeItem(
        id = optLong("id"),
        title = optString("title"),
        coverUrl = optString("coverUrl").ifBlank { null },
        category = optString("category"),
        year = optInt("year"),
        audios = optJSONArray("audios").toStrings(),
        description = optString("description"),
        sourceId = optString("sourceId").ifBlank { "Pobreflix" },
        animeUrl = optString("animeUrl"),
        dubUrl = optString("dubUrl").ifBlank { null },
        altTitles = optJSONArray("altTitles").toStrings().filter { it.isNotBlank() },
    )

    private fun List<AnimesFhdSource.Version>.toVersionsJson() = JSONArray().also { array ->
        forEach { v ->
            array.put(
                JSONObject()
                    .put("seriesId", v.seriesId)
                    .put("label", v.label)
                    .put("audio", v.audio)
                    .put("season", v.season)
                    .put("versionKey", v.versionKey),
            )
        }
    }

    private fun JSONArray.toVersions(): List<AnimesFhdSource.Version> =
        List(length()) { i ->
            getJSONObject(i).let { v ->
                AnimesFhdSource.Version(
                    seriesId = v.optLong("seriesId"),
                    label = v.optString("label"),
                    audio = v.optString("audio"),
                    season = v.optInt("season"),
                    versionKey = v.optString("versionKey"),
                )
            }
        }

    private fun List<AnimesFhdSource.EpisodeItem>.toEpisodesJson() = JSONArray().also { array ->
        forEach { e ->
            array.put(
                JSONObject()
                    .put("id", e.id)
                    .put("number", e.number)
                    .put("title", e.title)
                    .put("aired", e.aired)
                    .put("sourceId", e.sourceId)
                    .put("episodeUrl", e.episodeUrl)
                    .put("animeUrl", e.animeUrl),
            )
        }
    }

    private fun JSONArray.toEpisodes(): List<AnimesFhdSource.EpisodeItem> =
        List(length()) { i ->
            getJSONObject(i).let { e ->
                AnimesFhdSource.EpisodeItem(
                    id = e.optLong("id"),
                    number = e.optDouble("number"),
                    title = e.optString("title"),
                    aired = e.optString("aired"),
                    sourceId = e.optString("sourceId").ifBlank { AnimesFhdSource.name },
                    episodeUrl = e.optString("episodeUrl"),
                    animeUrl = e.optString("animeUrl"),
                )
            }
        }

    private fun List<StreamOption>.toStreamOptionsJson() = JSONArray().also { array ->
        forEach { option ->
            array.put(
                JSONObject()
                    .put("sourceId", option.sourceId)
                    .put("sourceLabel", option.sourceLabel)
                    .put("mediaKind", option.mediaKind)
                    .put("url", option.url)
                    .put("referer", option.referer)
                    .put("userAgent", option.userAgent)
                    .put("origin", option.origin)
                    .put("audioLang", option.audioLang)
                    .put("subtitleUrl", option.subtitleUrl ?: "")
                    .put("width", option.width ?: 0)
                    .put("height", option.height ?: 0)
                    .put("sizeBytes", option.sizeBytes ?: 0)
                    .put("isHls", option.isHls),
            )
        }
    }

    private fun JSONArray.toStreamOptions(): List<StreamOption> =
        List(length()) { i ->
            getJSONObject(i).let { o ->
                StreamOption(
                    sourceId = o.optString("sourceId"),
                    sourceLabel = o.optString("sourceLabel"),
                    mediaKind = o.optString("mediaKind"),
                    url = o.optString("url"),
                    referer = o.optString("referer"),
                    userAgent = o.optString("userAgent"),
                    origin = o.optString("origin"),
                    audioLang = o.optString("audioLang"),
                    subtitleUrl = o.optString("subtitleUrl").ifBlank { null },
                    width = o.optInt("width").takeIf { it > 0 },
                    height = o.optInt("height").takeIf { it > 0 },
                    sizeBytes = o.optLong("sizeBytes").takeIf { it > 0 },
                    isHls = o.optBoolean("isHls"),
                )
            }
        }

    private fun JSONArray?.toStrings(): List<String> =
        this?.let { array -> List(array.length()) { i -> array.optString(i) } } ?: emptyList()
}
