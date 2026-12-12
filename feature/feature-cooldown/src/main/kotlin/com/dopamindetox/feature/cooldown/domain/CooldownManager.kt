package com.dopamindetox.feature.cooldown.domain

import com.dopamindetox.core.data.db.entity.PendingChangeEntity
import com.dopamindetox.core.data.model.ChangeImpact
import com.dopamindetox.core.data.model.PendingStatus
import com.dopamindetox.core.data.repository.BlockingRepository
import com.dopamindetox.core.data.repository.PendingChangeRepository
import com.dopamindetox.core.data.repository.SettingsRepository
import com.dopamindetox.core.data.repository.SleepModeRepository
import com.dopamindetox.core.data.security.PassphraseStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/**
 * Zentraler Orchestrator für alle aufweichenden Settings-Änderungen.
 *
 * Pflicht-Eintrittspunkt: jede Stelle in der App, die ein SOFTENING- oder
 * CRITICAL-Setting ändern will, MUSS durch [request] gehen. Direkte
 * Repository-Aufrufe sind ein Bug (siehe Phase-3-Hinweis im
 * [PendingChangeRepository]-KDoc).
 *
 * Flow im Überblick:
 *  1. UI ruft [request] mit einem [ChangeRequest] auf.
 *  2. Manager legt eine [PendingChangeEntity] mit
 *     `effectiveAt = now + cooldown` an und schedult eine Notification.
 *  3. Wenn die Notification kommt, tappt der User und landet in der
 *     `ReConfirmActivity`. Dort gibt er die Passphrase ein.
 *  4. Activity ruft [confirm] auf. Manager verifiziert die Passphrase,
 *     decodiert den Payload zurück zu einem [ChangeRequest] und wendet die
 *     Mutation auf das passende Repository an. Dann markiert er den Eintrag
 *     als APPLIED und cancelt den Worker (für den Fall, dass die
 *     Notification noch nicht abgelaufen war).
 *
 * Die [confirm]-Logik prüft auch, ob `effectiveAt` schon erreicht ist —
 * sonst könnte ein Angreifer per ADB die Notification triggern und sofort
 * apply'en. Die Notification SOLLTE per WorkManager erst um die Zeit kommen,
 * aber Belt + Suspenders.
 */
@Singleton
class CooldownManager @Inject constructor(
    private val pendingRepo: PendingChangeRepository,
    private val blockingRepo: BlockingRepository,
    private val settingsRepo: SettingsRepository,
    private val sleepModeRepo: SleepModeRepository,
    private val passphraseStore: PassphraseStore,
    private val scheduler: CooldownScheduler,
    private val clock: Clock = Clock.System,
) {

    /** Reaktiver Stream der aktiven Pendings — wird von der Settings-UI beobachtet. */
    fun observePending(): Flow<List<PendingChangeEntity>> =
        pendingRepo.observePending()

    /**
     * Beantragt eine aufweichende Änderung. Der Manager
     *  - berechnet `effectiveAt` (24h SOFTENING / 48h CRITICAL),
     *  - persistiert den Eintrag als PENDING,
     *  - schedult die Re-Confirm-Notification.
     *
     * Returns [CooldownResult.Scheduled] mit der frisch erzeugten ID, damit
     * die UI sofort darauf scrollen / hervorheben kann.
     */
    suspend fun request(change: ChangeRequest): CooldownResult.Scheduled {
        val now = clock.nowMillis()
        val cooldown = when (change.impact) {
            ChangeImpact.CRITICAL -> CRITICAL_COOLDOWN_MS
            ChangeImpact.SOFTENING -> DEFAULT_COOLDOWN_MS
            // HARDENING sollte hier niemals ankommen — alle ChangeRequest-Sub-Typen
            // sind SOFTENING oder CRITICAL. Falls jemand das später bricht, lassen
            // wir's mit Default-Cooldown durchlaufen, statt zu crashen.
            ChangeImpact.HARDENING -> DEFAULT_COOLDOWN_MS
        }
        val effectiveAt = now + cooldown
        val id = pendingRepo.create(
            type = change.type,
            payload = change.encodePayload(),
            impact = change.impact,
            requestedAt = now,
            effectiveAt = effectiveAt,
        )
        scheduler.schedule(id, effectiveAt)
        return CooldownResult.Scheduled(pendingId = id, effectiveAtMillis = effectiveAt)
    }

    /**
     * Re-Confirm-Pfad: User hat in der ReConfirmActivity die Passphrase
     * eingegeben. Wir verifizieren, prüfen Cooldown, decodieren den Payload
     * und wenden die Änderung an.
     *
     * Wichtig: [plain] wird in [PassphraseStore.verify] sofort genullt — der
     * Aufrufer muss das `CharArray` NICHT selbst clearen.
     */
    suspend fun confirm(pendingId: Long, plain: CharArray): CooldownResult {
        val entity = pendingRepo.getById(pendingId)
            ?: run {
                plain.fill(' ')
                return CooldownResult.Unknown
            }

        if (entity.status != PendingStatus.PENDING) {
            plain.fill(' ')
            return CooldownResult.Unknown
        }

        val now = clock.nowMillis()
        if (now < entity.effectiveAt) {
            plain.fill(' ')
            return CooldownResult.NotYetEffective(entity.effectiveAt)
        }

        val ok = passphraseStore.verify(plain) // nullt plain selbst
        if (!ok) return CooldownResult.WrongPassphrase

        val change = ChangeRequest.fromEntity(entity)
            ?: run {
                // Korruption sollte praktisch nie passieren — wir cancellen den
                // Eintrag, damit er nicht ewig in der Liste bleibt und Re-Confirms
                // failen lässt.
                pendingRepo.cancel(pendingId)
                scheduler.cancel(pendingId)
                return CooldownResult.Corrupt
            }

        apply(change)
        pendingRepo.markApplied(pendingId)
        scheduler.cancel(pendingId)
        return CooldownResult.Applied
    }

    /**
     * Manueller Abbruch durch den User aus der Settings-UI. Markiert das
     * Pending als CANCELLED und entfernt den geplanten Worker — keine
     * Passphrase nötig, weil Abbruch immer härter ist als Anwenden.
     */
    suspend fun cancel(pendingId: Long) {
        pendingRepo.cancel(pendingId)
        scheduler.cancel(pendingId)
    }

    /**
     * Catch-up nach Reboot/Doze: alle Pendings, deren `effectiveAt` schon in
     * der Vergangenheit liegt und die noch PENDING sind, kriegen erneut eine
     * Notification geschedult. Wird vom App-Start (siehe Task #39) und vom
     * BootReceiver aufgerufen.
     */
    suspend fun rescheduleAllDue() {
        val now = clock.nowMillis()
        pendingRepo.getDueBefore(now).forEach { entity ->
            scheduler.schedule(entity.id, entity.effectiveAt)
        }
    }

    /**
     * Wartung: streicht alle Pendings, die älter als [EXPIRATION_MS] sind und
     * nie bestätigt wurden. Wird vom täglichen Expiration-Worker (Task #34)
     * aufgerufen.
     */
    suspend fun expireStale() {
        val cutoff = clock.nowMillis() - EXPIRATION_MS
        pendingRepo.expireOlderThan(cutoff)
    }

    // --- internals ---------------------------------------------------------

    private suspend fun apply(change: ChangeRequest) {
        when (change) {
            is ChangeRequest.RemoveFromBlocklist ->
                blockingRepo.removeBlock(change.packageName)
            is ChangeRequest.LowerDefaultDifficulty ->
                settingsRepo.setDifficultyDefault(change.newDifficulty)
            is ChangeRequest.IncreaseGrantDuration ->
                settingsRepo.setGrantDurationSeconds(change.newSeconds)
            is ChangeRequest.ShrinkSleepWindow ->
                sleepModeRepo.setWindow(change.newStartMinutes, change.newEndMinutes)
            ChangeRequest.DisableSleepMode ->
                sleepModeRepo.setEnabled(false)
            // Reines Flag-Toggling — der AdultBlockController beobachtet
            // den Settings-Flow und stoppt seinen VpnService selbst.
            // Phase 4f: zusätzlich alwaysOnSetupConfirmed zurücksetzen,
            // damit der Re-Enable-Pfad nach 48h sauber wieder in die
            // Setup-Phase springt und die AdultBlockHardeningCard ihren
            // "VPN-Systemeinstellungen öffnen"-Button wieder zeigt. Sonst
            // wäre der User nach Re-Aktivierung in einem Zustand, in dem
            // er Always-on weder konfigurieren noch verifizieren kann.
            ChangeRequest.DisableAdultBlock -> {
                settingsRepo.setAdultBlockEnabled(false)
                settingsRepo.setAlwaysOnSetupConfirmed(false)
            }
            // Phase 5: setzt das Pause-Fenster auf now + 1h. Der
            // AccessibilityProtectionController beobachtet das Settings-Feld
            // und unterdrückt den Gate, solange das Fenster offen ist.
            ChangeRequest.PauseAccessibilityProtection ->
                settingsRepo.setAccessibilityProtectionPauseUntilEpochMs(
                    clock.nowMillis() + ACCESSIBILITY_PAUSE_WINDOW_MS,
                )
        }
    }

    companion object {
        /** Standard-Cooldown für SOFTENING (App raus aus Blockliste, Difficulty senken, …). */
        const val DEFAULT_COOLDOWN_MS: Long = 24L * 60 * 60 * 1000

        /** Cooldown für CRITICAL (Sleep Mode aus, später DNS-VPN aus). */
        const val CRITICAL_COOLDOWN_MS: Long = 48L * 60 * 60 * 1000

        /** Nach 7 Tagen ohne Re-Confirm verfällt ein Pending automatisch. */
        const val EXPIRATION_MS: Long = 7L * 24 * 60 * 60 * 1000

        /**
         * Phase 5: Länge des bewilligten Pause-Fensters für den
         * Accessibility-Schutz nach Confirm einer
         * [ChangeRequest.PauseAccessibilityProtection]. 1h ist genug, um in
         * den System-Einstellungen Accessibility kurz aus und wieder an zu
         * machen (z.B. nach einem OS-Update, in dem Android den Service
         * deaktiviert hat), aber nicht so lang, dass es als "Block-aus"-Lücke
         * sinnvoll wäre — nach 1h springt der Gate zurück, falls Accessibility
         * noch immer off ist.
         */
        const val ACCESSIBILITY_PAUSE_WINDOW_MS: Long = 60L * 60 * 1000
    }
}

/**
 * Minimal-Clock-Abstraktion. Existiert ausschließlich, um Tests Zeit
 * springen zu lassen. Produktiv = [Clock.System].
 */
fun interface Clock {
    fun nowMillis(): Long

    object System : Clock {
        override fun nowMillis(): Long = java.lang.System.currentTimeMillis()
    }
}
