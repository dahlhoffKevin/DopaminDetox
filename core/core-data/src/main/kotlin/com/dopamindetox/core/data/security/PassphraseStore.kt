package com.dopamindetox.core.data.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.experimental.or
import kotlin.experimental.xor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Verschlüsselter Storage für die Passphrase-Hashes der App.
 *
 * Wir speichern **niemals** die Klartext-Passphrase. Beim Setup wird sie
 * mit PBKDF2WithHmacSHA256 und 16-Byte-SecureRandom-Salt zu einem
 * 256-Bit-Hash gerechnet (≥100k Iterationen) und in
 * [EncryptedSharedPreferences] hinter einem `MasterKey` aus dem Android
 * KeyStore abgelegt. Damit ist der Hash auf zwei Ebenen geschützt:
 *
 *  1. Selbst wenn das Telefon verloren / rooted wird, sind die Preferences
 *     mit AES-256-GCM verschlüsselt; der Schlüssel sitzt im
 *     Hardware-KeyStore und verlässt das Gerät nicht.
 *  2. Selbst wenn jemand den Hash lesen könnte, schützt PBKDF2 +
 *     gerätespezifisches Salt vor Rainbow-Table / Wörterbuch-Angriffen.
 *
 * Bewusst NICHT enthalten:
 *  - `clear()` / `reset()` — die einzige Reset-Route ist System-App-Daten
 *    löschen, was eh nuklear ist (DESIGN.md §10, "Akzeptierte Limits").
 *  - Backup-Codes — die Passphrase ist die einzige Wahrheit. Wer sie
 *    verliert, kann die App nicht mehr aufweichen, nur deinstallieren.
 *
 * Crypto-Operationen laufen auf [Dispatchers.Default], weil PBKDF2 mit
 * 100k Iterationen auf älteren Geräten 100-300ms blocken kann.
 */
@Singleton
class PassphraseStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val prefs: SharedPreferences by lazy { openPrefs() }

    fun isSetUp(): Boolean =
        prefs.contains(KEY_HASH) && prefs.contains(KEY_SALT)

    /**
     * Speichert den PBKDF2-Hash von [plain] mit frischem Salt. Überschreibt
     * einen vorherigen Hash, falls einer existiert — Setup darf nicht
     * doppelt durchlaufen werden, die UI sorgt dafür.
     */
    suspend fun setPassphrase(plain: CharArray) = withContext(Dispatchers.Default) {
        val salt = ByteArray(SALT_LENGTH).also { SecureRandom().nextBytes(it) }
        val hash = derive(plain, salt)
        prefs.edit()
            .putString(KEY_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putLong(KEY_SETUP_AT, System.currentTimeMillis())
            .apply()
        plain.fill(' ')
    }

    /**
     * Liefert `true` wenn [plain] dem gespeicherten Passphrase-Hash
     * entspricht. Konstant-zeitlicher Vergleich (kein early-return per
     * Byte), um Timing-Angriffe auszuschließen — gegen einen lokalen
     * Angreifer mit Geräte-Zugriff fast egal, aber kostet nichts.
     */
    suspend fun verify(plain: CharArray): Boolean = withContext(Dispatchers.Default) {
        val storedHash = prefs.getString(KEY_HASH, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
        val storedSalt = prefs.getString(KEY_SALT, null)?.let { Base64.decode(it, Base64.NO_WRAP) }
        if (storedHash == null || storedSalt == null) {
            plain.fill(' ')
            return@withContext false
        }
        val candidate = derive(plain, storedSalt)
        plain.fill(' ')
        constantTimeEquals(candidate, storedHash)
    }

    // --- internals ---------------------------------------------------------

    private fun derive(plain: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(plain, salt, ITERATIONS, KEY_LENGTH_BITS)
        try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            return factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff: Byte = 0
        for (i in a.indices) diff = diff or (a[i] xor b[i])
        return diff.toInt() == 0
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

    private companion object {
        const val PREFS_NAME: String = "dopamindetox_secure"
        const val MASTER_KEY_ALIAS: String = "dopamindetox_master_key"
        const val KEY_HASH: String = "passphrase_hash"
        const val KEY_SALT: String = "passphrase_salt"
        const val KEY_SETUP_AT: String = "setup_at"
        const val SALT_LENGTH: Int = 16
        const val KEY_LENGTH_BITS: Int = 256
        // 120k Iterationen — bewusst über OWASP-2023-Empfehlung (≥100k für
        // PBKDF2-HMAC-SHA256). Auf einem Pixel 7 liegt das bei ~180ms,
        // was im Setup- und Re-Confirm-Flow unauffällig ist.
        const val ITERATIONS: Int = 120_000
    }
}
