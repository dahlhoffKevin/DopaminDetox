package com.dopamindetox.feature.cooldown.domain

import com.dopamindetox.core.data.db.entity.PendingChangeEntity
import com.dopamindetox.core.data.model.ChangeImpact
import com.dopamindetox.core.data.model.ChangeType
import com.dopamindetox.core.data.model.Difficulty

/**
 * Eine konkrete Settings-Änderung, die der Nutzer beantragt.
 *
 * Jeder Sub-Typ codiert sich selbst in einen String-Payload für die
 * [PendingChangeEntity]-Persistenz. Beim Confirm-Flow geht der Pfad
 * andersrum — [fromEntity] rekonstruiert den passenden Sub-Typ aus dem
 * gespeicherten Payload.
 *
 * Warum sealed class + manuelle Encoding statt JSON-Lib:
 *  - Wertebereich ist klein und stabil (Phase 3 hat 5 Typen).
 *  - Konvention im Repo (siehe [com.dopamindetox.core.data.db.Converters]):
 *    keine Drittanbieter-Serialisierung in core-data.
 *  - Type-Safety durch sealed class + `when`-Exhaustiveness — der
 *    Compiler erinnert mich, wenn ein neuer Sub-Typ dazukommt.
 *
 * HARDENING-Aktionen (App hinzufügen, Difficulty erhöhen, etc.) gehen
 * NICHT durch diese Klasse — sie laufen direkt durch die jeweiligen
 * Repositories ohne Cooldown.
 */
sealed class ChangeRequest {

    abstract val type: ChangeType
    abstract val impact: ChangeImpact

    /** Payload zur Persistenz — wird beim Confirm via [fromEntity] zurück gemappt. */
    abstract fun encodePayload(): String

    /**
     * Menschenlesbare Kurzbeschreibung für die Settings-UI / Notification.
     * Bewusst knapp, weil sie in Listen und Notification-Titeln auftaucht.
     */
    abstract fun describe(): String

    data class RemoveFromBlocklist(val packageName: String) : ChangeRequest() {
        override val type: ChangeType = ChangeType.REMOVE_FROM_BLOCKLIST
        override val impact: ChangeImpact = ChangeImpact.SOFTENING
        override fun encodePayload(): String = packageName
        override fun describe(): String = "$packageName aus der Blockliste entfernen"
    }

    data class LowerDefaultDifficulty(val newDifficulty: Difficulty) : ChangeRequest() {
        override val type: ChangeType = ChangeType.LOWER_DEFAULT_DIFFICULTY
        override val impact: ChangeImpact = ChangeImpact.SOFTENING
        override fun encodePayload(): String = newDifficulty.name
        override fun describe(): String =
            "Standard-Schwierigkeit auf ${newDifficulty.name.lowercase()} senken"
    }

    data class IncreaseGrantDuration(val newSeconds: Int) : ChangeRequest() {
        override val type: ChangeType = ChangeType.INCREASE_GRANT_DURATION
        override val impact: ChangeImpact = ChangeImpact.SOFTENING
        override fun encodePayload(): String = newSeconds.toString()
        override fun describe(): String =
            "Zugriffsdauer auf ${newSeconds / 60} min erhöhen"
    }

    data class ShrinkSleepWindow(
        val newStartMinutes: Int,
        val newEndMinutes: Int,
    ) : ChangeRequest() {
        override val type: ChangeType = ChangeType.SHRINK_SLEEP_WINDOW
        override val impact: ChangeImpact = ChangeImpact.SOFTENING
        override fun encodePayload(): String = "$newStartMinutes:$newEndMinutes"
        override fun describe(): String {
            val start = formatTime(newStartMinutes)
            val end = formatTime(newEndMinutes)
            return "Sleep-Mode-Fenster auf $start–$end verkleinern"
        }
    }

    data object DisableSleepMode : ChangeRequest() {
        override val type: ChangeType = ChangeType.DISABLE_SLEEP_MODE
        override val impact: ChangeImpact = ChangeImpact.CRITICAL
        override fun encodePayload(): String = ""
        override fun describe(): String = "Sleep Mode komplett ausschalten"
    }

    data object DisableAdultBlock : ChangeRequest() {
        override val type: ChangeType = ChangeType.DISABLE_ADULT_BLOCK
        override val impact: ChangeImpact = ChangeImpact.CRITICAL
        override fun encodePayload(): String = ""
        override fun describe(): String = "Adult-Block komplett ausschalten"
    }

    /**
     * Phase 5: Pause des Accessibility-Schutzes für 1h. Bewusst KEIN
     * "permanent ausschalten" — der Schutz ist always-on, sobald Accessibility
     * einmal aktiviert wurde. Nur die 1h-Pause ist der legitime Pfad,
     * Accessibility kurz auszuschalten (z.B. für OS-Updates), ohne dass der
     * Fullscreen-Gate auf den User zurückspringt.
     *
     * Warum nicht permanent? Weil "Accessibility-Schutz für immer aus" das
     * Phase-5-Härtungsziel exakt nullt — wenn das per Cooldown erreichbar
     * wäre, hätten wir nur einen 48h-Aufschub geschaffen statt echter Friktion.
     * Der User, der ernsthaft mit DopaminDetox aufhören will, deinstalliert
     * stattdessen.
     */
    data object PauseAccessibilityProtection : ChangeRequest() {
        override val type: ChangeType = ChangeType.PAUSE_ACCESSIBILITY_PROTECTION
        override val impact: ChangeImpact = ChangeImpact.CRITICAL
        override fun encodePayload(): String = ""
        override fun describe(): String = "Accessibility-Schutz für 1h pausieren"
    }

    companion object {

        /**
         * Decodet eine persistierte Pending Change zurück in einen
         * [ChangeRequest]. Liefert `null`, wenn der Eintrag korrupt ist
         * (unbekannter Typ, kaputter Payload) — Aufrufer behandelt das als
         * "diese Pending Change ist nicht mehr anwendbar" und cancelt sie.
         */
        fun fromEntity(entity: PendingChangeEntity): ChangeRequest? = runCatching {
            when (entity.type) {
                ChangeType.REMOVE_FROM_BLOCKLIST ->
                    RemoveFromBlocklist(entity.payload)
                ChangeType.LOWER_DEFAULT_DIFFICULTY ->
                    LowerDefaultDifficulty(Difficulty.valueOf(entity.payload))
                ChangeType.INCREASE_GRANT_DURATION ->
                    IncreaseGrantDuration(entity.payload.toInt())
                ChangeType.SHRINK_SLEEP_WINDOW -> {
                    val parts = entity.payload.split(":")
                    require(parts.size == 2)
                    ShrinkSleepWindow(parts[0].toInt(), parts[1].toInt())
                }
                ChangeType.DISABLE_SLEEP_MODE ->
                    DisableSleepMode
                ChangeType.DISABLE_ADULT_BLOCK ->
                    DisableAdultBlock
                ChangeType.PAUSE_ACCESSIBILITY_PROTECTION ->
                    PauseAccessibilityProtection
            }
        }.getOrNull()

        private fun formatTime(minutesOfDay: Int): String {
            val h = (minutesOfDay / 60).coerceIn(0, 23)
            val m = (minutesOfDay % 60).coerceIn(0, 59)
            return "%02d:%02d".format(h, m)
        }
    }
}
