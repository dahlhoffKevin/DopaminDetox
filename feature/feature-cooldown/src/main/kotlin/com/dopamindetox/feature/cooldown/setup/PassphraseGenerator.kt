package com.dopamindetox.feature.cooldown.setup

import java.security.SecureRandom

/**
 * Generiert die initiale 16-Zeichen-Passphrase für den Setup-Flow.
 *
 * Alphabet:
 *  - Großbuchstaben A–Z ohne `I`, `O`
 *  - Kleinbuchstaben a–z ohne `l`, `o`
 *  - Ziffern 2–9 (`0` und `1` weggelassen, weil mit O/I verwechselbar)
 *  → 56 Zeichen → 16 Zeichen ≈ 93 Bit Entropie. Weit jenseits dessen,
 *    was ein lokaler Angreifer in der Cooldown-Zeit ausprobieren könnte.
 *
 * Mehrdeutige Zeichen sind weg, damit der User die Passphrase beim
 * Re-Confirm sauber abtippen kann, ohne sich an "war das O oder 0?"
 * aufzureiben.
 *
 * [SecureRandom] mit Default-Provider — auf Android ist das der
 * `AndroidOpenSSL`/`Conscrypt`-Provider, der `/dev/urandom` benutzt.
 */
object PassphraseGenerator {

    const val LENGTH: Int = 16

    private const val ALPHABET: String =
        "ABCDEFGHJKLMNPQRSTUVWXYZ" + // ohne I, O
            "abcdefghijkmnpqrstuvwxyz" + // ohne l, o
            "23456789"                   // ohne 0, 1

    fun generate(random: SecureRandom = SecureRandom()): String {
        val sb = StringBuilder(LENGTH)
        repeat(LENGTH) {
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }
}
