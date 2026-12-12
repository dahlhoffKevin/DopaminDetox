package com.dopamindetox.feature.cooldown.domain

/**
 * Abstraktion über das Notification-Scheduling für fällige Pending Changes.
 *
 * Wird vom [CooldownManager] benutzt, um nach dem Anlegen eines Pendings
 * eine Notification zum [effectiveAt]-Zeitpunkt zu schedulen — und nach
 * Confirm/Cancel den Job wieder zu entfernen.
 *
 * Warum als Interface in `domain`:
 *  - Der Manager soll nichts über WorkManager wissen — sonst zieht er
 *    Android-Framework-Klassen in die Domain.
 *  - Tests können einen Fake-Scheduler einsetzen, ohne WorkManager-Robolectric
 *    aufzustellen.
 *
 * Die einzige produktive Implementierung ist [com.dopamindetox.feature.cooldown.scheduler.WorkManagerCooldownScheduler]
 * (siehe Phase-3-Task #34).
 */
interface CooldownScheduler {

    /**
     * Plant eine Re-Confirm-Notification für das Pending mit [pendingId],
     * das bei [effectiveAtMillis] (Wall-Clock) fällig wird.
     *
     * Implementierungen müssen idempotent sein: ein zweiter Aufruf mit
     * derselben [pendingId] überschreibt den vorherigen Job (uniqueWork).
     */
    fun schedule(pendingId: Long, effectiveAtMillis: Long)

    /**
     * Bricht einen geplanten Job ab. Aufruf nach Confirm oder Cancel.
     * No-op, falls kein Job mit dieser [pendingId] existiert.
     */
    fun cancel(pendingId: Long)
}
