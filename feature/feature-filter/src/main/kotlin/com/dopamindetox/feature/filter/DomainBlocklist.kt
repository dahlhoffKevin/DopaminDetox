package com.dopamindetox.feature.filter

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Domain-Sperrliste mit Suffix-Match.
 *
 * Quellen:
 *  1. `assets/blocked_domains.txt` (kuratierte Adult-Liste, ~76k Einträge),
 *  2. [BUILTIN_BLOCKED_DOMAINS] (Firefox-Canary und DNS-over-HTTPS-Anbieter),
 *  3. eigene Domains aus den Einstellungen ([updateCustomDomains]).
 *
 * Steht `example.com` in einer Liste, sind auch `www.example.com` und alle
 * anderen Subdomains gesperrt.
 */
@Singleton
class DomainBlocklist @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val mutex = Mutex()

    @Volatile
    private var base: Set<String>? = null

    @Volatile
    private var custom: Set<String> = emptySet()

    /** Lädt die Asset-Liste einmal in den Speicher (vor dem ersten Paket aufrufen). */
    suspend fun warmUp() {
        if (base != null) return
        mutex.withLock {
            if (base == null) base = withContext(Dispatchers.IO) { readAsset() }
        }
    }

    fun updateCustomDomains(domains: Collection<String>) {
        custom = domains.mapNotNull { normalize(it) }.toHashSet()
    }

    /**
     * Synchroner Check für den DNS-Hot-Path. Solange die Asset-Liste noch
     * nicht geladen ist, greifen wenigstens Built-ins und eigene Domains.
     */
    fun isBlocked(domain: String): Boolean {
        val normalized = normalize(domain) ?: return false
        val loaded = base ?: BUILTIN_BLOCKED_DOMAINS
        return matchesSuffix(normalized, loaded) || matchesSuffix(normalized, custom)
    }

    /** Anzahl Einträge der mitgelieferten Liste (für die Anzeige). */
    fun baseSize(): Int = base?.size ?: 0

    // --- internals ---------------------------------------------------------

    private fun readAsset(): Set<String> = runCatching {
        context.assets.open(ASSET_NAME).bufferedReader().useLines { lines ->
            lines.map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .mapNotNull { normalize(it) }
                .toHashSet()
                .also { it.addAll(BUILTIN_BLOCKED_DOMAINS) }
        }
    }.getOrElse { HashSet(BUILTIN_BLOCKED_DOMAINS) }

    private fun matchesSuffix(domain: String, set: Set<String>): Boolean {
        if (set.isEmpty()) return false
        if (domain in set) return true
        var idx = domain.indexOf('.')
        while (idx in 0 until domain.lastIndex) {
            if (domain.substring(idx + 1) in set) return true
            idx = domain.indexOf('.', startIndex = idx + 1)
        }
        return false
    }

    companion object {
        private const val ASSET_NAME = "blocked_domains.txt"

        /**
         * Normalisiert Eingaben wie `https://www.Example.com/pfad` zu
         * `www.example.com`. `null` für Leeres oder offensichtlich Ungültiges.
         */
        fun normalize(raw: String): String? {
            val noScheme = raw.trim().lowercase().substringAfter("://")
            val host = noScheme.substringBefore('/').substringBefore('?').substringBefore(':')
                .trimEnd('.')
            if (host.isEmpty() || !host.contains('.')) return null
            if (host.any { !(it.isLetterOrDigit() || it == '.' || it == '-') }) return null
            return host
        }

        /**
         * Immer gesperrt, unabhängig von der Asset-Liste:
         *
         *  - `use-application-dns.net`: Mozillas Canary. Ist sie nicht
         *    auflösbar, schaltet Firefox sein eigenes DNS-over-HTTPS ab.
         *  - Hostnamen bekannter DNS-over-HTTPS/TLS-Anbieter. Apps, die DoH
         *    nutzen wollen, müssen diese Namen zuerst über das System-DNS
         *    auflösen; schlägt das fehl, fallen sie auf unseren Filter zurück.
         */
        val BUILTIN_BLOCKED_DOMAINS: Set<String> = setOf(
            "use-application-dns.net",
            "dns.google",
            "dns.google.com",
            "cloudflare-dns.com",
            "one.one.one.one",
            "1dot1dot1dot1.cloudflare-dns.com",
            "dns.quad9.net",
            "dns9.quad9.net",
            "dns10.quad9.net",
            "dns11.quad9.net",
            "doh.opendns.com",
            "doh.familyshield.opendns.com",
            "dns.adguard.com",
            "dns.adguard-dns.com",
            "dns-family.adguard.com",
            "dns.nextdns.io",
            "doh.cleanbrowsing.org",
            "doh.mullvad.net",
            "dns.mullvad.net",
            "dns.controld.com",
            "freedns.controld.com",
            "doh.dns.sb",
            "dns.alidns.com",
            "doh.pub",
            "dns.switch.ch",
            "dns.digitale-gesellschaft.ch",
        )
    }
}
