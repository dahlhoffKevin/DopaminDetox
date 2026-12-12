package com.dopamindetox.core.data.model

/**
 * Globale App-Einstellungen aus DataStore.
 *
 * Nur Werte, die nicht pro App differenzieren — pro-App-Konfiguration
 * (Difficulty, Grant-Duration etc.) lebt in der `blocked_apps`-Tabelle.
 *
 * Phase 2A schreibt: difficultyDefault, grantDurationSecondsDefault.
 * Die Notification-Flags existieren bereits, werden aber erst in Phase 6
 * gelesen.
 *
 * Phase 4 schreibt: adultBlockEnabled. Ein-Schalter aus den Settings, der
 * den DNS-Sinkhole-VpnService (feature-adultblock) anstößt. Default false:
 * der Adult-Block bleibt aus, bis der User ihn im Setup-Wizard explizit
 * aktiviert. Das Ausschalten ist eine CRITICAL-Aktion und läuft durch den
 * CooldownManager mit 48h Verzögerung — das Repository-Setter darf
 * trotzdem direkt aufgerufen werden, weil der CooldownManager am Ende der
 * Cooldown-Strecke genau dasselbe tut.
 *
 * Phase 5 schreibt:
 *  - [accessibilityEverEnabled] — sticky One-Way-Flag, flippt **einmal**
 *    von `false` auf `true`, sobald der Watchdog erstmals beobachtet, dass
 *    Accessibility eingeschaltet ist. Wird nie wieder zurückgesetzt
 *    (außer per App-Reinstall / Datalöschung). Das ist der Onboarding-
 *    Diskriminator: vor dem ersten Einschalten ist der Gate stumm, sonst
 *    würde ein frisch installierter Nutzer beim Erst-Start sofort im
 *    Lockscreen landen, bevor er überhaupt die Chance hatte, die Permission
 *    zu erteilen.
 *  - [accessibilityProtectionPauseUntilEpochMs] — Epoch-Millis-Ende eines
 *    bewilligten Pause-Fensters. `0L` = aktuell keine Pause. Wird beim
 *    Confirm einer [PauseAccessibilityProtection]-ChangeRequest auf
 *    `now + 1h` gesetzt; währenddessen feuert der Gate nicht, auch wenn
 *    Accessibility aus ist. Das ist der LEGITIME Pfad, kurz Accessibility
 *    auszuschalten — z.B. für ein OS-Update oder einen exotischen Workaround
 *    — ohne dass der User sich aus seiner App aussperrt.
 */
data class AppSettings(
    val difficultyDefault: Difficulty = Difficulty.MEDIUM,
    val grantDurationSecondsDefault: Int = 300,
    val audioInBreathing: Boolean = false,
    val weeklySummaryNotification: Boolean = true,
    val blockNotifications: Boolean = false,
    val adultBlockEnabled: Boolean = false,
    val accessibilityEverEnabled: Boolean = false,
    val accessibilityProtectionPauseUntilEpochMs: Long = 0L,
    /**
     * Phase 4f: User-asserted Bestätigung, dass Always-on VPN konfiguriert ist.
     *
     * Default `false` (Setup-Phase). Sobald der User in der App auf
     * "System-Härtung abgeschlossen" tappt und den Confirm-Dialog akzeptiert,
     * springt das Flag auf `true` und die `AdultBlockHardeningCard` versteckt
     * den "VPN-Systemeinstellungen öffnen"-Button — sonst wäre die Card selbst
     * der einfachste Bypass-Pfad gegen den Phase-4e-Hijack (Button-Tap löst
     * die 5-Min-Grace aus, in der jeder Disconnect ungehindert möglich ist).
     *
     * Wir können Always-on nicht programmatisch detektieren (DPC-only-API),
     * also ist es user-asserted. Wer sich selbst belügt, lebt mit weniger
     * Hardening — das ist eine bewusste Designentscheidung, die anders
     * nicht lösbar ist auf consumer-Android ohne Device-Owner.
     *
     * Reset-Pfad: wird vom `CooldownManager.apply` bei
     * `ChangeRequest.DisableAdultBlock` zurückgesetzt, damit der Re-Enable-
     * Pfad nach 48h-Cooldown sauber wieder in die Setup-Phase springt
     * und der User die Always-on-Konfiguration neu durchziehen kann.
     */
    val alwaysOnSetupConfirmed: Boolean = false,
)
