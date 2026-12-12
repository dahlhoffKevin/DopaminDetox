package com.dopamindetox.feature.adultblock

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * In-Memory-Blocklist für Domain-Suffix-Matches.
 *
 * Lädt einmal pro Prozess die Datei `assets/adultblock_domains.txt`,
 * normalisiert jede Zeile (lowercase, ohne Trailing-Dot, ohne Whitespace)
 * und legt sie in eine [HashSet] ab. Das geschieht lazy beim ersten
 * [isBlocked]-Aufruf — der DNS-Pfad ist heiß und darf den Disk-I/O nicht
 * jedes Paket lesen, aber wir wollen ihn auch nicht im Application-onCreate
 * blocken, falls die Liste mal größer wird.
 *
 * Match-Strategie ist **Suffix-Match**, kein Equality:
 *  - Steht `pornhub.com` in der Liste, blockt `pornhub.com`,
 *    `www.pornhub.com`, `cdn.img.pornhub.com`.
 *  - Steht `example.org` NICHT in der Liste, blockt es nicht, auch wenn
 *    `evil.example.org` in der Liste stünde (das wäre dann ein anderer
 *    Eintrag).
 *
 * Wir matchen rightmost-leftward: bauen aus den Labels der Anfrage Suffixe
 * der Form `a.b.c`, `b.c`, `c` und prüfen jedes Mal die Set-Mitgliedschaft.
 * Bei einer mittleren Blocklist (≤ ein paar zehntausend Domains) ist das
 * O(Labels) Hash-Lookups pro Query, also Mikrosekunden — vernachlässigbar
 * verglichen mit Disk- oder Netz-I/O.
 *
 * Achtung: Wir prüfen NICHT, ob ein Eintrag in der Blocklist eine
 * Top-Level-Domain wie `com` ist. Wenn jemand sowas einträgt, blockt es
 * das ganze Internet — bewusst nicht geschützt, weil die Liste aus
 * kuratierten Quellen kommt und ein TLD-Eintrag immer ein Bug wäre.
 */
@Singleton
class DomainBlocklist @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val mutex = Mutex()

    @Volatile
    private var blocked: Set<String>? = null

    /**
     * Liefert `true`, wenn die übergebene Domain (oder eine ihrer Eltern)
     * in der Blockliste steht. Lädt die Liste beim ersten Aufruf lazy.
     */
    suspend fun isBlocked(domain: String): Boolean {
        val set = blocked ?: loadOnce()
        if (set.isEmpty()) return false
        val normalized = normalize(domain) ?: return false
        return matchesSuffix(normalized, set)
    }

    /**
     * Synchrone Variante für den DNS-Pfad. Setzt voraus, dass [warmUp]
     * vorher gelaufen ist. Falls nicht, fällt auf `false` zurück — wir
     * blockieren lieber nicht als einen Crash im VpnService-Hot-Loop
     * auszulösen.
     */
    fun isBlockedSync(domain: String): Boolean {
        val set = blocked ?: return false
        if (set.isEmpty()) return false
        val normalized = normalize(domain) ?: return false
        return matchesSuffix(normalized, set)
    }

    /**
     * Wird vom [AdultBlockController] beim Service-Start aufgerufen, damit
     * der DNS-Pfad nie auf den Disk-Load warten muss.
     */
    suspend fun warmUp() {
        if (blocked == null) loadOnce()
    }

    /** Anzahl Einträge in der geladenen Liste — für Stats/Settings. */
    fun size(): Int = blocked?.size ?: 0

    // --- internals ---------------------------------------------------------

    private suspend fun loadOnce(): Set<String> = mutex.withLock {
        blocked?.let { return@withLock it }
        val loaded = withContext(Dispatchers.IO) { readAsset() }
        blocked = loaded
        loaded
    }

    private fun readAsset(): Set<String> = runCatching {
        context.assets.open(ASSET_NAME).bufferedReader().useLines { lines ->
            lines
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .mapNotNull { normalize(it) }
                .toHashSet()
                .also { set -> set.addAll(BUILTIN_BLOCKED_DOMAINS) }
        }
    }.getOrElse {
        // Asset-Read kaputt: Set bleibt klein, aber die Built-ins müssen
        // DRIN sein, sonst geht z.B. der Firefox-Canary verloren und Firefox
        // dreht DoH auf. Wir liefern also wenigstens den Built-in-Kern.
        HashSet(BUILTIN_BLOCKED_DOMAINS)
    }

    private fun normalize(raw: String): String? {
        val trimmed = raw.trim().trimEnd('.').lowercase()
        if (trimmed.isEmpty()) return null
        // Schema/Pfad-Fragmente abschneiden, falls jemand eine URL einträgt.
        val noScheme = trimmed.substringAfter("://", trimmed)
        val noPath = noScheme.substringBefore('/')
        return noPath.ifEmpty { null }
    }

    private fun matchesSuffix(domain: String, set: Set<String>): Boolean {
        if (domain in set) return true
        var idx = domain.indexOf('.')
        while (idx in 0 until domain.lastIndex) {
            val suffix = domain.substring(idx + 1)
            if (suffix in set) return true
            idx = domain.indexOf('.', startIndex = idx + 1)
        }
        return false
    }

    private companion object {
        const val ASSET_NAME = "adultblock_domains.txt"

        /**
         * Domains, die immer geblockt werden — unabhängig vom Asset-File.
         *
         * Phase 4c: Mozilla-DoH-Canary. Firefox fragt beim Start
         * `use-application-dns.net` ab; wenn die Antwort NXDOMAIN oder
         * gefiltert ist, deaktiviert Firefox seinen eigenen DoH-Pfad. Das
         * ist der offizielle Mozilla-Mechanismus für genau unseren Use-Case
         * (Netzwerk-/Geräte-weite Filterung) — siehe
         * https://support.mozilla.org/kb/canary-domain-use-application-dnsnet
         *
         * Wir packen es bewusst als HARDCODED-Konstante und NICHT ins
         * Asset-File: wenn das Asset später mal aus StevenBlack/hosts neu
         * gezogen wird, dürfen Canaries dabei nicht versehentlich
         * rausfallen, und sie sind unabhängig vom Adult-Content-Scope.
         */
        val BUILTIN_BLOCKED_DOMAINS: Set<String> = setOf(
            "use-application-dns.net",
        )
    }
}
