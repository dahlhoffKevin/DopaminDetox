package com.dopamindetox.core.data.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Notfallcodes für die Vertrauensperson.
 *
 * Bei der Einrichtung erzeugt die App [CODE_COUNT] zufällige Einmal-Codes
 * (je 60 Bit, Format `XXXX-XXXX-XXXX`). Sie werden genau einmal angezeigt,
 * damit die Vertrauensperson sie abschreiben kann. Gespeichert wird nur ein
 * HMAC-SHA256 je Code (mit zufälligem Geräte-Schlüssel) in
 * [EncryptedSharedPreferences]; die Codes selbst verlassen den Speicher nie.
 *
 * Jeder Code funktioniert genau **einmal**. Gibt die Vertrauensperson dir
 * also einen Code, öffnet das genau eine Aktion, nicht dauerhaft alles.
 *
 * Schutz gegen Durchprobieren: Nach [FREE_ATTEMPTS] Fehlversuchen wächst
 * eine Sperrzeit exponentiell (1, 2, 4, … Minuten, höchstens 24 h). Bei
 * 60 Bit Zufall ist Raten damit aussichtslos. Die Uhr lässt sich nicht
 * zurückdrehen, weil der Device Owner die Zeiteinstellung sperrt.
 */
@Singleton
class EmergencyCodeStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val prefs: SharedPreferences by lazy { openPrefs() }
    private val mutex = Mutex()
    private val random = SecureRandom()

    fun isSetUp(): Boolean = prefs.contains(KEY_HASHES)

    fun remainingCodes(): Int = prefs.getStringSet(KEY_HASHES, emptySet())?.size ?: 0

    /** Ende einer aktiven Sperre nach Fehlversuchen (epoch ms), 0 = keine. */
    fun lockedUntilEpochMs(): Long {
        val until = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        return if (until > System.currentTimeMillis()) until else 0L
    }

    /**
     * Erzeugt einen neuen Satz Codes und ersetzt alle alten. Darf nur bei der
     * Ersteinrichtung oder nach Verbrauch eines gültigen Codes aufgerufen
     * werden (siehe `EmergencyAccessManager`), sonst könnte man sich selbst
     * neue Codes ausstellen.
     */
    suspend fun generateNewCodes(): List<String> = withContext(Dispatchers.Default) {
        mutex.withLock {
            val key = ByteArray(KEY_BYTES).also { random.nextBytes(it) }
            val codes = List(CODE_COUNT) { randomCode() }
            val hashes = codes.map { hmac(key, normalize(it)!!) }.toSet()
            prefs.edit()
                .putString(KEY_HMAC_KEY, Base64.encodeToString(key, Base64.NO_WRAP))
                .putStringSet(KEY_HASHES, hashes)
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_LOCKOUT_UNTIL, 0L)
                .commit()
            codes
        }
    }

    /**
     * Prüft [input] und verbraucht den Code bei Erfolg. Ein Code kann
     * danach nie wieder benutzt werden.
     */
    suspend fun consume(input: String): CodeCheck = withContext(Dispatchers.Default) {
        mutex.withLock {
            if (!isSetUp()) return@withLock CodeCheck.NotSetUp
            val now = System.currentTimeMillis()
            val lockedUntil = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
            if (lockedUntil > now) return@withLock CodeCheck.LockedOut(lockedUntil)

            val normalized = normalize(input)
            val key = prefs.getString(KEY_HMAC_KEY, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
            val hashes = prefs.getStringSet(KEY_HASHES, emptySet()).orEmpty()
            val candidate = if (normalized != null && key != null) hmac(key, normalized) else null

            if (candidate != null && hashes.any { constantTimeEquals(it, candidate) }) {
                prefs.edit()
                    .putStringSet(KEY_HASHES, hashes - candidate)
                    .putInt(KEY_FAILED_ATTEMPTS, 0)
                    .putLong(KEY_LOCKOUT_UNTIL, 0L)
                    .commit()
                return@withLock CodeCheck.Accepted(remaining = hashes.size - 1)
            }

            val failed = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            val lockout = lockoutDurationMs(failed)
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, failed)
                .putLong(KEY_LOCKOUT_UNTIL, if (lockout > 0) now + lockout else 0L)
                .commit()
            if (lockout > 0) CodeCheck.LockedOut(now + lockout) else CodeCheck.Wrong
        }
    }

    // --- internals ---------------------------------------------------------

    private fun lockoutDurationMs(failedAttempts: Int): Long {
        val over = failedAttempts - FREE_ATTEMPTS
        if (over <= 0) return 0L
        val minutes = 1L shl (over - 1).coerceAtMost(20)
        return (minutes * 60_000L).coerceAtMost(MAX_LOCKOUT_MS)
    }

    private fun randomCode(): String = buildString {
        repeat(CODE_LENGTH) { i ->
            if (i > 0 && i % GROUP_SIZE == 0) append('-')
            append(ALPHABET[random.nextInt(ALPHABET.length)])
        }
    }

    private fun hmac(key: ByteArray, normalized: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return Base64.encodeToString(mac.doFinal(normalized.toByteArray()), Base64.NO_WRAP)
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }

    private fun openPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context, MASTER_KEY_ALIAS)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    companion object {
        const val CODE_COUNT: Int = 10

        /** Crockford-Base32: ohne I, L, O, U, damit nichts verwechselt wird. */
        private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        private const val CODE_LENGTH = 12
        private const val GROUP_SIZE = 4
        private const val KEY_BYTES = 32
        private const val FREE_ATTEMPTS = 3
        private const val MAX_LOCKOUT_MS = 24L * 60 * 60 * 1000

        private const val PREFS_NAME = "dopamindetox_emergency"
        private const val MASTER_KEY_ALIAS = "dopamindetox_master_key"
        private const val KEY_HMAC_KEY = "hmac_key"
        private const val KEY_HASHES = "code_hashes"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"

        /**
         * Normalisiert eine Eingabe: Großbuchstaben, ohne Leerzeichen und
         * Bindestriche, verwechselbare Zeichen gemappt. `null`, wenn die
         * Eingabe kein gültiger Code sein kann.
         */
        fun normalize(input: String): String? {
            val cleaned = input.uppercase()
                .filterNot { it == '-' || it.isWhitespace() }
                .map {
                    when (it) {
                        'O' -> '0'
                        'I', 'L' -> '1'
                        else -> it
                    }
                }
                .joinToString("")
            if (cleaned.length != CODE_LENGTH) return null
            if (cleaned.any { it !in ALPHABET }) return null
            return cleaned
        }
    }
}

sealed interface CodeCheck {
    data class Accepted(val remaining: Int) : CodeCheck
    data object Wrong : CodeCheck
    data class LockedOut(val untilEpochMs: Long) : CodeCheck
    data object NotSetUp : CodeCheck
}
