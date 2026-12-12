package com.dopamindetox.feature.filter

import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * SafeSearch-Erzwingung per DNS.
 *
 * Die Suchanbieter bieten dafür offizielle "Umleitungs"-Hostnamen an: Wer
 * `www.google.de` auf die Adresse von `forcesafesearch.google.com`
 * auflöst, bekommt immer SafeSearch, egal was in den Kontoeinstellungen
 * steht. Genauso für YouTube (Eingeschränkter Modus), Bing und DuckDuckGo.
 * Das wirkt in allen Apps, auch in der YouTube-App.
 */
@Singleton
class SafeSearch @Inject constructor() {

    @Volatile
    var searchEnforced: Boolean = true

    @Volatile
    var youtubeRestricted: Boolean = true

    private val cache = ConcurrentHashMap<String, Resolved>()

    /** Ziel-Hostname der Umleitung für [domain], oder `null`, wenn nicht betroffen. */
    fun redirectTargetFor(domain: String): String? {
        val d = domain.lowercase().trimEnd('.')
        if (youtubeRestricted && d in YOUTUBE_HOSTS) return YOUTUBE_TARGET
        if (!searchEnforced) return null
        if (isGoogleSearchHost(d)) return GOOGLE_TARGET
        if (d in BING_HOSTS) return BING_TARGET
        if (d in DUCKDUCKGO_HOSTS) return DUCKDUCKGO_TARGET
        return null
    }

    /**
     * IPv4-Adressen des Umleitungsziels. Wird über den normalen Resolver
     * aufgelöst (unsere eigene App läuft am Tunnel vorbei) und eine Stunde
     * gecacht. `null`, wenn das Ziel nicht auflösbar ist und es keine
     * bekannte Ausweich-Adresse gibt; dann wird die Domain gesperrt.
     */
    fun addressesFor(target: String): List<ByteArray>? {
        val now = System.currentTimeMillis()
        cache[target]?.takeIf { it.expiresAt > now }?.let { return it.addresses }
        val resolved = runCatching {
            InetAddress.getAllByName(target).filterIsInstance<Inet4Address>().map { it.address }
        }.getOrNull().orEmpty()
        val addresses = resolved.ifEmpty { FALLBACK_ADDRESSES[target].orEmpty() }
        if (addresses.isEmpty()) return null
        cache[target] = Resolved(addresses, now + CACHE_TTL_MS)
        return addresses
    }

    /** Löst alle Ziele einmal vorab auf, damit der erste Treffer nicht wartet. */
    fun warmUp() {
        listOf(GOOGLE_TARGET, YOUTUBE_TARGET, BING_TARGET, DUCKDUCKGO_TARGET).forEach {
            runCatching { addressesFor(it) }
        }
    }

    private fun isGoogleSearchHost(d: String): Boolean {
        val host = d.removePrefix("www.")
        if (!host.startsWith("google.")) return false
        return host.removePrefix("google.") in GOOGLE_TLDS
    }

    private class Resolved(val addresses: List<ByteArray>, val expiresAt: Long)

    companion object {
        const val ANSWER_TTL_SECONDS: Int = 300
        private const val CACHE_TTL_MS: Long = 60L * 60 * 1000

        private const val GOOGLE_TARGET = "forcesafesearch.google.com"
        private const val YOUTUBE_TARGET = "restrictmoderate.youtube.com"
        private const val BING_TARGET = "strict.bing.com"
        private const val DUCKDUCKGO_TARGET = "safe.duckduckgo.com"

        private val FALLBACK_ADDRESSES: Map<String, List<ByteArray>> = mapOf(
            GOOGLE_TARGET to listOf(ipv4(216, 239, 38, 120)),
            YOUTUBE_TARGET to listOf(ipv4(216, 239, 38, 119)),
            BING_TARGET to listOf(ipv4(204, 79, 197, 220)),
        )

        private val GOOGLE_TLDS: Set<String> = setOf(
            "com", "de", "at", "ch", "li", "lu", "nl", "be", "fr", "it", "es", "pt",
            "pl", "cz", "dk", "se", "no", "fi", "ie", "co.uk", "com.tr", "gr", "hu",
            "ro", "hr", "si", "sk", "ru", "ca", "com.au", "co.jp", "com.br", "us",
        )

        private val YOUTUBE_HOSTS: Set<String> = setOf(
            "www.youtube.com",
            "m.youtube.com",
            "youtubei.googleapis.com",
            "youtube.googleapis.com",
            "www.youtube-nocookie.com",
        )

        private val BING_HOSTS: Set<String> = setOf("bing.com", "www.bing.com")

        private val DUCKDUCKGO_HOSTS: Set<String> = setOf(
            "duckduckgo.com",
            "www.duckduckgo.com",
            "start.duckduckgo.com",
            "html.duckduckgo.com",
            "lite.duckduckgo.com",
        )

        private fun ipv4(a: Int, b: Int, c: Int, d: Int): ByteArray =
            byteArrayOf(a.toByte(), b.toByte(), c.toByte(), d.toByte())
    }
}
