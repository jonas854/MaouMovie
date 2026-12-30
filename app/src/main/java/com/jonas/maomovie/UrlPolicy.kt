package com.jonas.maomovie

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URL
import java.security.MessageDigest

/**
 * Política central de rede do MaouMovie (portada do Maou e adaptada para as
 * fontes de filmes/séries):
 * - somente HTTPS, sem credenciais embutidas na URL;
 * - allowlist de hosts por fonte quando a finalidade permite;
 * - bloqueio de loopback, IPs privados/link-local/multicast e nomes locais;
 * - redirecionamentos seguidos manualmente, validando cada salto;
 * - leituras de resposta com limite de tamanho.
 */
object UrlPolicy {
    const val MAX_REDIRECTS = 5
    const val MAX_BACKUP_BYTES = 5 * 1024 * 1024
    const val MAX_COVER_BYTES = 10 * 1024 * 1024
    const val MAX_TEXT_RESPONSE_BYTES = 5 * 1024 * 1024
    const val MAX_UPDATE_APK_BYTES = 200L * 1024 * 1024

    val GITHUB_API_HOSTS = setOf("api.github.com")
    val GITHUB_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
    )

    // Fontes de filmes/séries (mirrors incluídos).
    val POBREFLIX_HOSTS = setOf("pobreflixtvfree.cc", "pobreflixtvfree.sbs")
    val REDEFLIX_HOSTS = setOf(
        "redeflixapi.my",
        "redeflixapi.cfd",
        "redeflixapi.bar",
        "redeflixapi.autos",
        "redeflixapi.click",
    )
    // Site WordPress + painel de vídeo que os iframes atuais apontam
    // (visto em https://www.painel-aso.sbs/embed/<id> ao abrir um título).
    // Apenas o painel/embed entra na allowlist da fonte — nada de cleartext.
    val STARTFLIX_HOSTS = setOf("startflix.biz", "painel-aso.sbs")
    val TOPCINE_HOSTS = setOf("topcine3.site")

    fun hostsForSource(sourceId: String): Set<String>? = when (sourceId) {
        "Pobreflix" -> POBREFLIX_HOSTS + REDEFLIX_HOSTS
        "StartFlix" -> STARTFLIX_HOSTS
        "TopCine" -> TOPCINE_HOSTS
        else -> null
    }

    fun isAllowedHttps(
        raw: String,
        allowedHosts: Set<String>? = null,
        resolveDns: Boolean = true,
    ): Boolean = runCatching { requireAllowedHttps(raw, allowedHosts, resolveDns) }.isSuccess

    fun requireAllowedHttps(
        raw: String,
        allowedHosts: Set<String>? = null,
        resolveDns: Boolean = true,
    ): URL {
        val url = try {
            URL(raw.trim())
        } catch (e: Exception) {
            throw SecurityException("URL inválida.")
        }
        if (!url.protocol.equals("https", ignoreCase = true)) {
            throw SecurityException("Somente conexões HTTPS são permitidas.")
        }
        if (!url.userInfo.isNullOrBlank()) {
            throw SecurityException("URL com credenciais embutidas não é permitida.")
        }
        val host = url.host?.trim()?.trimEnd('.')?.lowercase().orEmpty()
        if (host.isBlank()) throw SecurityException("URL sem host.")
        val bareHost = host.removePrefix("[").removeSuffix("]")
        if (allowedHosts != null && allowedHosts.none { hostMatches(bareHost, it) }) {
            throw SecurityException("Host não permitido: $bareHost")
        }
        validatePublicHost(bareHost, resolveDns)
        return url
    }

    /**
     * Abre uma conexão HTTPS validada. Redirecionamentos não são seguidos pelo
     * HttpURLConnection: cada salto é validado de novo com a mesma allowlist.
     */
    fun openHttpsConnection(
        rawUrl: String,
        allowedHosts: Set<String>? = null,
        resolveDns: Boolean = true,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 20_000,
        maxRedirects: Int = MAX_REDIRECTS,
        configure: (HttpURLConnection) -> Unit = {},
    ): HttpURLConnection {
        var current = requireAllowedHttps(rawUrl, allowedHosts, resolveDns)
        var redirects = 0
        while (true) {
            val conn = current.openConnection() as HttpURLConnection
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.instanceFollowRedirects = false
            configure(conn)
            val code = try {
                conn.responseCode
            } catch (e: IOException) {
                conn.disconnect()
                throw e
            }
            if (code in 300..399 && code != HttpURLConnection.HTTP_NOT_MODIFIED) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirecionamento sem destino.")
                }
                if (++redirects > maxRedirects) {
                    throw IOException("Redirecionamentos demais.")
                }
                val next = URL(current, location).toString()
                current = requireAllowedHttps(next, allowedHosts, resolveDns)
                continue
            }
            return conn
        }
    }

    fun readBytesLimited(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw IOException("Resposta excede o limite permitido.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun readTextLimited(input: InputStream, maxBytes: Int): String =
        String(readBytesLimited(input, maxBytes), Charsets.UTF_8)

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun hostMatches(host: String, allowed: String): Boolean {
        val a = allowed.trim().trimEnd('.').lowercase()
        return host == a || host.endsWith(".$a")
    }

    private fun validatePublicHost(host: String, resolveDns: Boolean) {
        if (host == "localhost" || host.endsWith(".localhost") ||
            host.endsWith(".local") || host.endsWith(".internal") ||
            host.endsWith(".lan") || host.endsWith(".home")
        ) {
            throw SecurityException("Host local não é permitido.")
        }
        if (!host.contains('.') && !host.contains(':')) {
            throw SecurityException("Host inválido.")
        }
        val literal = parseLiteralAddress(host)
        if (literal != null) {
            if (isBlockedAddress(literal)) {
                throw SecurityException("Endereço de rede local/privado não é permitido.")
            }
            return
        }
        if (!resolveDns) return
        val addresses = InetAddress.getAllByName(host)
        if (addresses.isEmpty() || addresses.any { isBlockedAddress(it) }) {
            throw SecurityException("Host resolve para endereço de rede local/privado.")
        }
    }

    private fun parseLiteralAddress(host: String): InetAddress? {
        val looksV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(host)
        val looksV6 = host.contains(':')
        val looksNumeric = Regex(
            "^(?:0[xX][0-9a-fA-F]+|[0-9]+)(?:\\.(?:0[xX][0-9a-fA-F]+|[0-9]+)){0,3}$",
        ).matches(host)
        if (!looksV4 && !looksV6) {
            if (looksNumeric) throw SecurityException("Endereço IP inválido.")
            return null
        }
        return try {
            InetAddress.getByName(host)
        } catch (e: Exception) {
            throw SecurityException("Endereço IP inválido.")
        }
    }

    private fun isBlockedAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) {
            return true
        }
        val b = addr.address
        if (addr is Inet4Address && b.size == 4) {
            return isBlockedV4(
                b[0].toInt() and 0xFF,
                b[1].toInt() and 0xFF,
                b[2].toInt() and 0xFF,
                b[3].toInt() and 0xFF,
            )
        }
        if (addr is Inet6Address && b.size == 16) {
            val uniqueLocal = (b[0].toInt() and 0xFE) == 0xFC
            if (uniqueLocal) return true
            val mapped = (0..9).all { b[it] == 0.toByte() } &&
                b[10] == 0xFF.toByte() && b[11] == 0xFF.toByte()
            val compatible = (0..11).all { b[it] == 0.toByte() }
            if (mapped || compatible) {
                return isBlockedV4(
                    b[12].toInt() and 0xFF,
                    b[13].toInt() and 0xFF,
                    b[14].toInt() and 0xFF,
                    b[15].toInt() and 0xFF,
                )
            }
        }
        return false
    }

    private fun isBlockedV4(a: Int, b: Int, c: Int, d: Int): Boolean {
        if (a == 0 || a == 10 || a == 127) return true
        if (a == 100 && b in 64..127) return true
        if (a == 169 && b == 254) return true
        if (a == 172 && b in 16..31) return true
        if (a == 192 && b == 168) return true
        if (a == 192 && b == 0 && c == 0) return true
        if (a == 198 && b in 18..19) return true
        if (a >= 224) return true
        return false
    }
}
