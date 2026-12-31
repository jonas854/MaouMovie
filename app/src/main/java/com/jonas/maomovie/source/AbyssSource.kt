package com.jonas.maomovie.source

import android.net.Uri
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.jonas.maomovie.DebugLog
import com.jonas.maomovie.UrlPolicy
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Resolver do player Abyss (player.abyssplayer.com / playembedapi / hydrax).
 *
 * O HTML do embed traz `const datas = "<base64>"`; o JSON aberto contém a
 * lista de rendições selada em AES-256-CTR (chave = MD5 hexadecimal ASCII de
 * "user_id:slug:md5_id", contador = os 16 primeiros bytes dessa chave).
 *
 * As rendições vêm em dois formatos:
 *  - arquivo único (url + path): MP4 servido com Range; os primeiros 64 KiB
 *    são cifrados com AES-CTR usando como seed o último segmento do path;
 *  - chunked (sub + domains + fristDatas): os primeiros `partSize` bytes vêm
 *    de um `.fd` (mesma cifra no cabeçalho de 64 KiB) e o restante é servido
 *    em partes de 2 MiB em `https://<domain>/sora/<size>/<token>`, onde o
 *    token é o path virtual cifrado com AES-CTR e Base64 duplo.
 *
 * O app reproduz com o ExoPlayer embutido. Em vez de expor um proxy HTTP,
 * [AbyssDataSource] implementa `DataSource` do Media3 e entrega os bytes já
 * descriptografados, montando o MP4 virtual a partir das partes.
 */
internal object AbyssResolver {
    private const val ENCRYPTED_HEAD = 65536L
    private const val PART_SIZE = 2L * 1024 * 1024

    private val datasRe = Regex("""datas\s*=\s*"([A-Za-z0-9+/=]+)"""")
    private val bareHostRe = Regex(
        """^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$""",
    )

    data class Resolved(
        val url: String,
        val height: Int?,
        val size: Long,
        val label: String,
    )

    /** Uma rendição Abyss pronta para ser servida pelo [AbyssDataSource]. */
    internal data class AbyssFile(
        val embedUrl: String,
        val origin: String,
        val resId: Int,
        val codec: String,
        val label: String,
        val height: Int?,
        val size: Long,
        // Arquivo único
        val singleUrl: String? = null,
        val singleSeed: String? = null,
        // Chunks
        val chunkBasePath: String? = null,
        val chunkDomain: String? = null,
        val chunkDomains: List<String> = emptyList(),
        val firstUrl: String? = null,
        val firstSize: Long = 0L,
        val firstSeed: String? = null,
    ) {
        val partSize: Long get() = if (size < PART_SIZE) size else PART_SIZE

        fun cacheKey(idx: Long): String = "${embedUrl}|$resId|$codec|$idx"
    }

    private data class Datas(
        val slug: String,
        val md5Id: Long,
        val userId: Long,
        val media: String,
    )

    private data class Source(
        val label: String,
        val resId: Int,
        val size: Long,
        val codec: String,
        val path: String,
        val url: String,
        val sub: String,
    )

    private data class FirstData(
        val resId: Int,
        val size: Long,
        val codec: String,
        val url: String,
        val partSize: Long,
    )

    // O resultado da resolução é reutilizado pelo DataSource logo depois que
    // o usuário escolhe a opção. Não guarda tokens de sessão, apenas URLs de
    // mídia estáveis do player.
    private val cache = object : LinkedHashMap<String, List<AbyssFile>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<AbyssFile>>?): Boolean =
            size > 16
    }

    fun resolve(embedUrl: String, referer: String = ""): List<Resolved> =
        resolveFiles(embedUrl, referer).map { f ->
            Resolved(
                url = optionUrl(embedUrl, f),
                height = f.height,
                size = f.size,
                label = f.label,
            )
        }

    internal fun resolveFiles(embedUrl: String, referer: String = "", probe: Boolean = true): List<AbyssFile> {
        val safeEmbed = UrlPolicy.requireAllowedHttps(embedUrl).toString()
        synchronized(cache) { cache[safeEmbed]?.let { return it } }

        val host = URL(safeEmbed).host.lowercase()
        val ref = referer.ifBlank { "https://$host/" }
        val page = MovieHttp.fetchText(
            safeEmbed,
            ref,
            allowedHosts = setOf(host),
        )
        val datas = parseDatas(page)
        val media = decryptMedia(datas)
        val files = buildFiles(safeEmbed, datas, media)
        if (files.isEmpty()) {
            throw AnimesFhdSource.SourceException("Abyss: nenhuma rendição MP4 disponível.")
        }

        val usable = if (!probe) files else files.filter { f ->
            try {
                probeFile(f)
                true
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                DebugLog.w("Source", "abyss_probe_failed res=${f.resId} height=${f.height} err=${e.javaClass.simpleName}")
                false
            }
        }
        if (usable.isEmpty()) {
            throw AnimesFhdSource.SourceException("Abyss: as rendições não responderam agora.")
        }
        synchronized(cache) { cache[safeEmbed] = usable }
        return usable
    }

    internal fun fileFor(optionUrl: String): AbyssFile {
        val uri = Uri.parse(optionUrl)
        if (uri.scheme != "abyss") throw IOException("URI Abyss inválida.")
        val embed = uri.getQueryParameter("embed")
            ?: throw IOException("Abyss: embed ausente.")
        val embedUrl = String(
            Base64.decode(embed, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
            Charsets.UTF_8,
        )
        val res = uri.getQueryParameter("res")?.toIntOrNull()
        val codec = uri.getQueryParameter("codec").orEmpty()
        val files = resolveFiles(embedUrl, probe = false)
        return files.firstOrNull { it.resId == res && (codec.isBlank() || it.codec.equals(codec, true)) }
            ?: files.firstOrNull { it.resId == res }
            ?: files.first()
    }

    /** Valida o esquema interno antes de o player abrir a mídia. */
    fun isValidOptionUrl(raw: String): Boolean = runCatching {
        val uri = Uri.parse(raw)
        if (uri.scheme != "abyss") return false
        val embed = uri.getQueryParameter("embed") ?: return false
        val embedUrl = String(
            Base64.decode(embed, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
            Charsets.UTF_8,
        )
        UrlPolicy.requireAllowedHttps(embedUrl, resolveDns = false)
        true
    }.getOrDefault(false)

    private fun optionUrl(embedUrl: String, file: AbyssFile): String {
        val encoded = Base64.encodeToString(
            embedUrl.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        val codec = URLEncoder.encode(file.codec, "UTF-8")
        return "abyss://abyss/play?embed=$encoded&res=${file.resId}&codec=$codec"
    }

    private fun parseDatas(page: String): Datas {
        val raw = datasRe.find(page)?.groupValues?.get(1)
            ?: throw AnimesFhdSource.SourceException("Abyss: página do player sem dados.")
        val bytes = Base64.decode(raw, Base64.DEFAULT)
        // O JSON carrega a cifra como string Latin-1 (bytes >= 0x80 crus).
        val json = String(bytes, Charsets.ISO_8859_1)
        val obj = try {
            JSONObject(json)
        } catch (e: Exception) {
            throw AnimesFhdSource.SourceException("Abyss: dados do player ilegíveis.")
        }
        val slug = obj.optString("slug").trim()
        val media = obj.optString("media")
        val md5Id = obj.optLong("md5_id")
        val userId = obj.optLong("user_id")
        if (slug.isEmpty() || media.isEmpty() || md5Id <= 0 || userId <= 0) {
            throw AnimesFhdSource.SourceException("Abyss: dados do player incompletos.")
        }
        return Datas(slug, md5Id, userId, media)
    }

    private fun decryptMedia(d: Datas): JSONObject {
        val ciphertext = d.media.toByteArray(Charsets.ISO_8859_1)
        val seed = "${d.userId}:${d.slug}:${d.md5Id}"
        val key = md5Hex(seed.toByteArray(Charsets.UTF_8)).toByteArray(Charsets.US_ASCII)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(key.copyOf(16)))
        val plain = try {
            cipher.doFinal(ciphertext)
        } catch (e: Exception) {
            throw AnimesFhdSource.SourceException("Abyss: não foi possível abrir a lista de mídia.")
        }
        return try {
            JSONObject(String(plain, Charsets.UTF_8))
        } catch (e: Exception) {
            throw AnimesFhdSource.SourceException("Abyss: lista de mídia inválida.")
        }
    }

    private fun buildFiles(embedUrl: String, datas: Datas, media: JSONObject): List<AbyssFile> {
        val mp4 = media.optJSONObject("mp4") ?: return emptyList()
        val origin = URL(embedUrl).let { "${it.protocol}://${it.host}" }
        val domains = mutableListOf<String>()
        mp4.optJSONArray("domains")?.let { arr ->
            for (i in 0 until arr.length()) {
                val h = arr.optString(i).trim().lowercase()
                if (isBareHost(h)) domains += h
            }
        }
        val firstDatas = mutableListOf<FirstData>()
        mp4.optJSONArray("fristDatas")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                firstDatas += FirstData(
                    resId = o.optInt("res_id"),
                    size = o.optLong("size"),
                    codec = o.optString("codec"),
                    url = o.optString("url").trim(),
                    partSize = o.optLong("partSize"),
                )
            }
        }

        val files = mutableListOf<AbyssFile>()
        val sources = mp4.optJSONArray("sources") ?: return emptyList()
        for (i in 0 until sources.length()) {
            val o = sources.optJSONObject(i) ?: continue
            val src = Source(
                label = o.optString("label").trim(),
                resId = o.optInt("res_id"),
                size = o.optLong("size"),
                codec = o.optString("codec").trim(),
                path = o.optString("path").trim(),
                url = o.optString("url").trim(),
                sub = o.optString("sub").trim(),
            )
            if (src.size <= ENCRYPTED_HEAD || src.resId <= 0) continue
            val height = MovieHttp.heightFromLabel(src.label)
                ?: src.label.filter { it.isDigit() }.toIntOrNull()
            if (src.url.isNotBlank() && src.path.isNotBlank()) {
                val single = "${src.url.trimEnd('/')}/${src.path.trimStart('/')}"
                val u = runCatching { URL(single) }.getOrNull() ?: continue
                if (!u.protocol.equals("https", true) || !isBareHost(u.host.lowercase())) continue
                files += AbyssFile(
                    embedUrl = embedUrl,
                    origin = origin,
                    resId = src.resId,
                    codec = src.codec,
                    label = src.label,
                    height = height,
                    size = src.size,
                    singleUrl = single,
                    singleSeed = single.substringAfterLast('/'),
                )
                continue
            }
            if (src.sub.isEmpty()) continue
            val domain = chunkDomain(domains, src.size, src.sub)
            if (!isBareHost(domain)) continue
            var firstUrl: String? = null
            var firstSize = 0L
            var firstSeed: String? = null
            val first = firstDatas.firstOrNull {
                it.size == src.size && it.resId == src.resId &&
                    it.codec.equals(src.codec, ignoreCase = true) &&
                    it.url.isNotBlank() && it.partSize > 0
            }
            if (first != null) {
                val part = minOf(src.size, PART_SIZE)
                val u = runCatching { URL(first.url) }.getOrNull()
                if (u != null && u.protocol.equals("https", true) &&
                    isBareHost(u.host.lowercase()) &&
                    part > 0 && first.partSize % part == 0L
                ) {
                    firstUrl = first.url
                    firstSize = first.partSize
                    firstSeed = u.path.substringAfterLast('/')
                }
            }
            files += AbyssFile(
                embedUrl = embedUrl,
                origin = origin,
                resId = src.resId,
                codec = src.codec,
                label = src.label,
                height = height,
                size = src.size,
                chunkBasePath = "/mp4/${datas.md5Id}/${src.resId}/${src.size}",
                chunkDomain = domain,
                chunkDomains = domains.filter { it != domain },
                firstUrl = firstUrl,
                firstSize = firstSize,
                firstSeed = firstSeed,
            )
        }
        return files.sortedWith(
            compareByDescending<AbyssFile> { it.height ?: 0 }
                .thenBy { it.codec.equals("av1", ignoreCase = true) }
                .thenBy { if (it.singleUrl == null) 1 else 0 },
        )
    }

    private fun chunkDomain(domains: List<String>, size: Long, sub: String): String {
        domains.firstOrNull { it.contains(sub, ignoreCase = true) }?.let { return it }
        if (domains.isEmpty() || size <= 0) return ""
        return domains[(size % domains.size).toInt()]
    }

    private fun isBareHost(host: String): Boolean =
        host.length <= 253 && !host.contains(':') && bareHostRe.matches(host) &&
            host.split('.').none { it.isEmpty() || it.length > 63 }

    private fun probeFile(f: AbyssFile) {
        val head = fetchSlice(f, 0, 16)
        if (head.size < 8 || String(head, 4, 4, Charsets.US_ASCII) != "ftyp") {
            throw IOException("cabeçalho MP4 inválido")
        }
        // A cauda também precisa existir: uploads truncados deixam o player
        // travar perto do fim.
        val tail = fetchSlice(f, f.size - 16, 16)
        if (tail.size != 16) throw IOException("cauda da rendição indisponível")
    }

    internal fun fetchPart(f: AbyssFile, idx: Long): ByteArray {
        val part = f.partSize
        val lo = idx * part
        if (lo < 0 || lo >= f.size) throw IOException("Parte Abyss fora do arquivo.")
        val hi = minOf(lo + part - 1, f.size - 1)
        val want = (hi - lo + 1).toInt()
        if (f.singleUrl != null) {
            val body = fetchUrlRange(f.singleUrl, f.origin, lo, hi, want)
            decryptHead(f.singleSeed.orEmpty(), lo, body, 0, body.size)
            return body
        }
        val firstSize = f.firstSize
        if (firstSize > 0L && lo < firstSize) {
            val url = f.firstUrl ?: throw IOException("Abyss sem URL inicial.")
            val body = fetchUrlRange(url, f.origin, lo, hi, want)
            decryptHead(f.firstSeed.orEmpty(), lo, body, 0, body.size)
            return body
        }
        val domain = f.chunkDomain ?: throw IOException("Abyss sem domínio de chunks.")
        val base = f.chunkBasePath ?: throw IOException("Abyss sem caminho de chunks.")
        val path = "$base/$part/$idx"
        val token = chunkToken(path, f.size)
        if (token.isEmpty()) throw IOException("Abyss: token de chunk vazio.")
        val url = "https://$domain/sora/${f.size}/$token"
        return fetchUrlRange(url, f.origin, 0L, want - 1L, want)
    }

    internal fun fetchSlice(f: AbyssFile, offset: Long, length: Int): ByteArray {
        if (offset < 0 || length <= 0 || offset >= f.size) return ByteArray(0)
        val end = minOf(f.size, offset + length)
        val want = (end - offset).toInt()
        if (f.singleUrl != null) {
            val body = fetchUrlRange(f.singleUrl, f.origin, offset, end - 1, want)
            decryptHead(f.singleSeed.orEmpty(), offset, body, 0, body.size)
            return body
        }
        // Para .fd e /sora/ ambos aceitam Range; pedimos só a fatia desejada.
        val part = f.partSize
        val idx = offset / part
        val lo = idx * part
        val hi = minOf(lo + part - 1, f.size - 1)
        val sliceEnd = minOf(end - 1, hi)
        val sliceWant = (sliceEnd - offset + 1).toInt()
        if (f.firstSize > 0L && lo < f.firstSize) {
            val url = f.firstUrl ?: throw IOException("Abyss sem URL inicial.")
            val body = fetchUrlRange(url, f.origin, offset, sliceEnd, sliceWant)
            decryptHead(f.firstSeed.orEmpty(), offset, body, 0, body.size)
            return body
        }
        val domain = f.chunkDomain ?: throw IOException("Abyss sem domínio de chunks.")
        val base = f.chunkBasePath ?: throw IOException("Abyss sem caminho de chunks.")
        val path = "$base/$part/$idx"
        val token = chunkToken(path, f.size)
        val url = "https://$domain/sora/${f.size}/$token"
        val relFrom = offset - lo
        val relTo = sliceEnd - lo
        return fetchUrlRange(url, f.origin, relFrom, relTo, sliceWant)
    }

    private fun decryptHead(seed: String, fileOffset: Long, data: ByteArray, dataOffset: Int, length: Int) {
        if (fileOffset >= ENCRYPTED_HEAD || length <= 0 || seed.isEmpty()) return
        val available = minOf(length.toLong(), ENCRYPTED_HEAD - fileOffset).toInt()
        if (available <= 0) return
        ctrXor(seed.toByteArray(Charsets.UTF_8), fileOffset, data, dataOffset, available)
    }

    private fun fetchUrlRange(
        rawUrl: String,
        origin: String,
        from: Long,
        to: Long,
        want: Int,
    ): ByteArray {
        var last: Exception? = null
        for (attempt in 0..2) {
            try {
                return fetchUrlRangeOnce(rawUrl, origin, from, to, want)
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                last = e
                if (e is SecurityException) break
                if (attempt < 2) {
                    try {
                        Thread.sleep((attempt + 1) * 250L)
                    } catch (ie: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw IOException("Interrompido", ie)
                    }
                }
            }
        }
        throw IOException("Abyss: falha ao ler mídia (${last?.message ?: "erro"}).")
    }

    private fun fetchUrlRangeOnce(
        rawUrl: String,
        origin: String,
        from: Long,
        to: Long,
        want: Int,
    ): ByteArray {
        val conn = UrlPolicy.openHttpsConnection(
            rawUrl = rawUrl,
            allowedHosts = null,
            resolveDns = true,
            connectTimeoutMs = 15_000,
            readTimeoutMs = 30_000,
        ) { c ->
            c.setRequestProperty("User-Agent", MovieHttp.userAgent)
            c.setRequestProperty("Accept", "*/*")
            c.setRequestProperty("Accept-Language", MovieHttp.acceptLanguage)
            c.setRequestProperty("Origin", origin)
            c.setRequestProperty("Referer", "$origin/")
            if (from >= 0) c.setRequestProperty("Range", "bytes=$from-$to")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            when (code) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    val body = readExactly(stream, want)
                    return body
                }
                HttpURLConnection.HTTP_OK -> {
                    val skip = if (from > 0) from else 0L
                    skipFully(stream, skip)
                    return readExactly(stream, want)
                }
                else -> throw IOException("HTTP $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readExactly(stream: java.io.InputStream, want: Int): ByteArray {
        val out = ByteArray(want)
        var off = 0
        while (off < want) {
            val n = stream.read(out, off, want - off)
            if (n < 0) break
            off += n
        }
        if (off != want) throw IOException("resposta curta ($off/$want bytes)")
        return out
    }

    private fun skipFully(stream: java.io.InputStream, count: Long) {
        var left = count
        val scratch = ByteArray(16 * 1024)
        while (left > 0) {
            val n = stream.read(scratch, 0, minOf(scratch.size.toLong(), left).toInt())
            if (n < 0) throw IOException("resposta curta ao pular prefixo")
            left -= n
        }
    }

    internal fun chunkToken(path: String, size: Long): String {
        val decimal = size.toString()
        val digits = decimal.map { (it - '0').toByte() }.toByteArray()
        val key = md5Hex(digits).toByteArray(Charsets.US_ASCII)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(key.copyOf(16)))
        val ciphertext = cipher.doFinal(path.toByteArray(Charsets.UTF_8))
        val inner = Base64.encodeToString(
            ciphertext,
            Base64.NO_WRAP or Base64.NO_PADDING,
        )
        return Base64.encodeToString(
            inner.toByteArray(Charsets.US_ASCII),
            Base64.NO_WRAP or Base64.NO_PADDING,
        )
    }

    private fun ctrXor(
        seed: ByteArray,
        absoluteOffset: Long,
        data: ByteArray,
        dataOffset: Int,
        length: Int,
    ) {
        val key = md5Hex(seed).toByteArray(Charsets.US_ASCII)
        val counter = key.copyOf(16)
        addCounter(counter, absoluteOffset / 16)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(counter))
        val skip = (absoluteOffset % 16).toInt()
        if (skip > 0) cipher.update(ByteArray(skip))
        val out = cipher.doFinal(data, dataOffset, length)
        System.arraycopy(out, 0, data, dataOffset, length)
    }

    private fun addCounter(counter: ByteArray, blocks: Long) {
        var carry = blocks
        var i = counter.size - 1
        while (i >= 0 && carry != 0L) {
            val v = (counter[i].toInt() and 0xFF) + (carry and 0xFF)
            counter[i] = (v and 0xFF).toByte()
            carry = (carry ushr 8) + (v ushr 8)
            i--
        }
    }

    private fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    // Cache pequeno de partes (4 x 2 MiB) compartilhado entre aberturas de
    // DataSource — ajuda seeks e reaberturas do ExoPlayer sem crescer demais.
    private const val PART_CACHE_ENTRIES = 4
    private val partCache = object : LinkedHashMap<String, ByteArray>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean =
            size > PART_CACHE_ENTRIES
    }

    internal fun fetchPartCached(f: AbyssFile, idx: Long): ByteArray {
        synchronized(partCache) { partCache[f.cacheKey(idx)] }?.let { return it }
        val data = fetchPart(f, idx)
        synchronized(partCache) { partCache[f.cacheKey(idx)] = data }
        return data
    }
}

/** DataSource do Media3 que serve um MP4 virtual do Abyss (URL `abyss://`). */
@OptIn(UnstableApi::class)
internal class AbyssDataSource : BaseDataSource(true) {
    private var uri: Uri? = null
    private var file: AbyssResolver.AbyssFile? = null
    private var pos: Long = 0L
    private var end: Long = 0L
    private var currentPart: Long = -1L
    private var currentData: ByteArray = ByteArray(0)
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val f = try {
            AbyssResolver.fileFor(dataSpec.uri.toString())
        } catch (e: Exception) {
            throw IOException(e.message ?: "Abyss: não foi possível abrir a mídia.", e)
        }
        val start = dataSpec.position.coerceAtLeast(0L)
        if (start >= f.size) {
            throw IOException("Abyss: posição além do fim do arquivo.")
        }
        val wanted = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else f.size - start
        val stop = minOf(f.size, start + wanted)
        file = f
        uri = dataSpec.uri
        pos = start
        end = stop
        currentPart = -1L
        currentData = ByteArray(0)
        opened = true
        transferStarted(dataSpec)
        return (stop - start).coerceAtLeast(0L)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val f = file ?: throw IOException("Abyss: fonte não aberta.")
        if (pos >= end) return C.RESULT_END_OF_INPUT
        val want = minOf(length.toLong(), end - pos).toInt()

        val part = f.partSize
        val idx = pos / part
        if (idx != currentPart) {
            currentData = AbyssResolver.fetchPartCached(f, idx)
            currentPart = idx
        }
        val partStart = idx * part
        val from = (pos - partStart).toInt()
        if (from < 0 || from >= currentData.size) {
            throw IOException("Abyss: parte $idx sem dados suficientes.")
        }
        val n = minOf(want, currentData.size - from)
        System.arraycopy(currentData, from, buffer, offset, n)
        pos += n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
        }
        file = null
        uri = null
        currentPart = -1L
        currentData = ByteArray(0)
    }
}

/** Encaminha `abyss://` para o DataSource local e todo o resto para o HTTP. */
@OptIn(UnstableApi::class)
internal class SchemeRoutingDataSourceFactory(
    private val fallbackFactory: DataSource.Factory,
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        RoutingDataSource(fallbackFactory.createDataSource())
}

@OptIn(UnstableApi::class)
private class RoutingDataSource(private val fallback: DataSource) : DataSource {
    private val abyss = AbyssDataSource()
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        fallback.addTransferListener(transferListener)
        abyss.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val target = if (dataSpec.uri.scheme == "abyss") abyss else fallback
        active = target
        return target.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        (active ?: throw IOException("DataSource não aberto.")).read(buffer, offset, length)

    override fun getUri(): Uri? = active?.uri ?: fallback.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        active?.responseHeaders ?: emptyMap()

    override fun close() {
        active?.close()
        active = null
    }
}
