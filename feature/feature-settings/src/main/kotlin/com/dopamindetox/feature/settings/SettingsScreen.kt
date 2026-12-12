package com.dopamindetox.feature.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.AccentSage
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.cooldown.ui.reconfirm.openReConfirm
import com.dopamindetox.feature.settings.components.SectionHeader
import com.dopamindetox.feature.settings.components.SectionSpacer
import com.dopamindetox.feature.settings.components.SettingsCard
import com.dopamindetox.feature.settings.components.SettingsDivider
import com.dopamindetox.feature.settings.components.SettingsRow
import com.dopamindetox.feature.settings.components.SettingsToggleRow
import com.dopamindetox.feature.settings.pendings.ConfirmRequestSheet
import com.dopamindetox.feature.settings.pendings.PendingChangesSection

/**
 * Settings-Übersicht.
 *
 * Vier Sektionen:
 *  1. **Blocklist** — wieviele Apps geblockt sind, Link zum Editor
 *  2. **Challenge** — Default-Schwierigkeit, Grant-Dauer
 *  3. **Benachrichtigungen** — wöchentliche Zusammenfassung,
 *     Notification-Block (Phase 2B aktiv, Lese-Pfad in Phase 6)
 *  4. **Atem-Übung** — Audio-Toggle
 *
 * Sleep Mode bekommt einen eigenen Editor (Phase 2B-Screen). Wir
 * geben hier lediglich einen Einsprung dorthin.
 */
@Composable
fun SettingsScreen(
    onNavigateToBlocklist: () -> Unit,
    onNavigateToSleepMode: () -> Unit,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pending by viewModel.pendingRequest.collectAsStateWithLifecycle()
    val vpnPermissionMissing by viewModel.vpnPermissionMissing.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // VpnService.prepare braucht eine Activity-Result-Antwort vom System-
    // Consent-Dialog ("X möchte ein VPN aufbauen"). Wenn der User OK tappt,
    // delegiert der Launcher an [SettingsViewModel.notifyVpnPermissionGranted],
    // das je nach aktuellem Intent-Zustand entweder das Flag flippt
    // (Initial-Setup) oder direkt den Controller-Retry triggert (Phase-4d-
    // Recovery nach extern entzogener Permission). Wenn der User ablehnt:
    // keine Änderung, der Recovery-State bleibt sichtbar.
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.notifyVpnPermissionGranted()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.threeXl),
        ) {
            ScreenHeader(title = "Einstellungen", onBack = onBack)

            // Pendings ganz nach oben: der User soll sehen, dass ein Antrag
            // läuft, bevor er einen zweiten anstößt — sonst landen die in
            // der Liste übereinander.
            PendingChangesSection(
                onReConfirm = { id -> context.openReConfirm(id) },
            )

            // ── Blocklist ──────────────────────────────────────────────────
            SectionHeader(text = "Blocklist")
            SettingsCard {
                SettingsRow(
                    title = "Geblockte Apps",
                    subtitle = blockedAppsSubtitle(state.blockedAppCount),
                    onClick = onNavigateToBlocklist,
                    trailing = {
                        Text(
                            text = "${state.blockedAppCount}  ›",
                            style = Typography.body,
                            color = AccentEmber,
                        )
                    },
                )
            }
            SectionSpacer()

            // ── Adult-Block (Phase 4a) ─────────────────────────────────────
            // System-weiter DNS-Sinkhole via VpnService. Einschalten = sofort.
            // Ausschalten = 48h Cooldown + Passphrase-Re-Confirm (CRITICAL).
            SectionHeader(text = "Adult-Block")

            // Phase 4d: Recovery-Card. Sichtbar wenn der User den VPN extern
            // abgeschaltet hat (Quick-Settings/System-Settings/Always-on-Off),
            // sein App-Intent aber noch auf "an" steht. Vor Phase 4d zeigte
            // die Toggle-Card "DNS-Sinkhole läuft" — was eine Lüge war, der
            // VPN war tot, der DataStore-Flag aber unverändert true. Karte
            // sitzt OBER der Toggle-Card, damit der Recovery-Pfad das
            // dominante Visual ist.
            if (state.settings.adultBlockEnabled && vpnPermissionMissing) {
                AdultBlockRecoveryCard(
                    onReconnect = {
                        val prepareIntent = VpnService.prepare(context)
                        if (prepareIntent == null) {
                            // Race: Permission ist plötzlich wieder da, ohne
                            // dass wir den Launcher brauchen. Direkt
                            // ViewModel-Pfad triggern, der startet via
                            // retryAfterRegrant den Service neu.
                            viewModel.notifyVpnPermissionGranted()
                        } else {
                            vpnPermissionLauncher.launch(prepareIntent)
                        }
                    },
                )
                Spacer(Modifier.height(Spacing.md))
            }

            SettingsCard {
                SettingsToggleRow(
                    title = "Adult-Domains blockieren",
                    subtitle = when {
                        state.settings.adultBlockEnabled && vpnPermissionMissing ->
                            "VPN-Verbindung unterbrochen — tappe \"Wieder verbinden\" oben."
                        state.settings.adultBlockEnabled ->
                            "DNS-Sinkhole läuft. Ausschalten braucht 48h Wartezeit."
                        else ->
                            "VPN-basiert, system-weit. Einmaliger Consent-Dialog."
                    },
                    checked = state.settings.adultBlockEnabled,
                    onCheckedChange = { wantEnabled ->
                        if (wantEnabled) {
                            val prepareIntent = VpnService.prepare(context)
                            if (prepareIntent == null) {
                                viewModel.notifyVpnPermissionGranted()
                            } else {
                                vpnPermissionLauncher.launch(prepareIntent)
                            }
                        } else {
                            // Geht durch ConfirmRequestSheet → 48h CRITICAL Cooldown.
                            viewModel.setAdultBlockEnabled(false)
                        }
                    },
                )
            }
            // Phase 4b: Always-on-VPN + Lockdown-Empfehlung. Nur sichtbar, wenn
            // der Block überhaupt aktiv ist — sonst ist die Empfehlung Noise.
            // Bewusst eine *zweite* Card statt zusätzliche Row in derselben:
            // der Text ist deutlich länger als die typische Settings-Row, und
            // visuell soll klar werden "das ist eine separate Empfehlung,
            // kein Toggle".
            if (state.settings.adultBlockEnabled) {
                Spacer(Modifier.height(Spacing.md))
                AdultBlockHardeningCard(
                    alwaysOnSetupConfirmed = state.settings.alwaysOnSetupConfirmed,
                    onOpenVpnSettings = {
                        // Phase 4e: Grace-Period-Anker setzen, damit der
                        // AppMonitorService den VPN-Settings-Hijack in
                        // den nächsten 5 Min überspringt — sonst werfen
                        // wir den User aus seinem eigenen
                        // Always-on-Setup-Flow raus.
                        viewModel.markVpnSettingsButtonTapped()
                        openVpnSystemSettings(context)
                    },
                    onConfirmSetupComplete = viewModel::confirmAlwaysOnSetupComplete,
                )
            }
            SectionSpacer()

            // ── Accessibility-Schutz (Phase 5) ─────────────────────────────
            // Nur zeigen, wenn der User Accessibility schon einmal aktiviert
            // hat — sonst ist die Info für einen Onboarding-Nutzer Lärm. Vor
            // dem ersten Einschalten ist der Schutz inaktiv, und das hilft
            // ihm gerade.
            if (state.settings.accessibilityEverEnabled) {
                SectionHeader(text = "Accessibility-Schutz")
                AccessibilityProtectionCard(
                    pauseUntilEpochMs = state.settings.accessibilityProtectionPauseUntilEpochMs,
                    onRequestPause = viewModel::requestAccessibilityPause,
                )
                SectionSpacer()
            }

            // ── Challenge ──────────────────────────────────────────────────
            SectionHeader(text = "Challenge")
            SettingsCard {
                DifficultyRow(
                    current = state.settings.difficultyDefault,
                    onChange = viewModel::setDifficultyDefault,
                )
                SettingsDivider()
                GrantDurationRow(
                    currentSeconds = state.settings.grantDurationSecondsDefault,
                    onChange = viewModel::setGrantDurationSeconds,
                )
            }
            SectionSpacer()

            // ── Sleep Mode ─────────────────────────────────────────────────
            SectionHeader(text = "Sleep Mode")
            SettingsCard {
                SettingsRow(
                    title = "Abendhärtung",
                    subtitle = "Härtere Challenges + kürzere Grants im Nachtfenster.",
                    onClick = onNavigateToSleepMode,
                    trailing = {
                        Text(
                            text = "›",
                            style = Typography.body,
                            color = AccentEmber,
                        )
                    },
                )
            }
            SectionSpacer()

            // ── Benachrichtigungen ─────────────────────────────────────────
            SectionHeader(text = "Benachrichtigungen")
            SettingsCard {
                SettingsToggleRow(
                    title = "Wöchentliche Zusammenfassung",
                    subtitle = "Sonntagabend, eine Push mit deinen Zahlen.",
                    checked = state.settings.weeklySummaryNotification,
                    onCheckedChange = viewModel::setWeeklySummaryNotification,
                )
                SettingsDivider()
                SettingsToggleRow(
                    title = "Notifications der geblockten Apps stumm",
                    subtitle = "Phase 2B — der Push selbst wird unterdrückt, " +
                        "nicht nur ausgeblendet.",
                    checked = state.settings.blockNotifications,
                    onCheckedChange = viewModel::setBlockNotifications,
                )
            }
            SectionSpacer()

            // ── Atem-Übung ─────────────────────────────────────────────────
            SectionHeader(text = "Atem-Übung")
            SettingsCard {
                SettingsToggleRow(
                    title = "Audio mitlaufen lassen",
                    subtitle = "Sanftes Atem-Cue. Standardmäßig stumm — die App " +
                        "soll dich nicht zusätzlich beschäftigen.",
                    checked = state.settings.audioInBreathing,
                    onCheckedChange = viewModel::setAudioInBreathing,
                )
            }
        }

        ConfirmRequestSheet(
            pendingRequest = pending,
            onConfirm = viewModel::confirmRequest,
            onDismiss = viewModel::dismissRequest,
        )
    }
}

@Composable
private fun ScreenHeader(
    title: String,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TextButton(
            onClick = onBack,
            contentPadding = PaddingValues(
                horizontal = Spacing.lg,
                vertical = Spacing.sm,
            ),
        ) {
            Text(
                text = "‹ Zurück",
                style = Typography.label,
                color = TextSecondary,
            )
        }
        Text(
            text = title,
            style = Typography.display,
            color = TextPrimary,
            modifier = Modifier.padding(
                horizontal = Spacing.lg,
                vertical = Spacing.sm,
            ),
        )
        Spacer(Modifier.height(Spacing.lg))
    }
}

@Composable
private fun DifficultyRow(
    current: Difficulty,
    onChange: (Difficulty) -> Unit,
) {
    SettingsRow(
        title = "Default-Schwierigkeit",
        subtitle = "Pro App überschreibbar (Phase 6).",
        onClick = { onChange(current.next()) },
        trailing = {
            Text(
                text = current.label(),
                style = Typography.body,
                color = AccentEmber,
            )
        },
    )
}

@Composable
private fun GrantDurationRow(
    currentSeconds: Int,
    onChange: (Int) -> Unit,
) {
    SettingsRow(
        title = "Grant-Dauer",
        subtitle = "Nach gelöster Challenge bleibst du so lange drin.",
        onClick = { onChange(nextGrantDuration(currentSeconds)) },
        trailing = {
            Text(
                text = formatDuration(currentSeconds),
                style = Typography.body,
                color = AccentEmber,
            )
        },
    )
}

// ── kleine Hilfen ───────────────────────────────────────────────────────────

private fun Difficulty.next(): Difficulty = when (this) {
    Difficulty.EASY -> Difficulty.MEDIUM
    Difficulty.MEDIUM -> Difficulty.HARD
    Difficulty.HARD -> Difficulty.EASY
}

private fun Difficulty.label(): String = when (this) {
    Difficulty.EASY -> "Leicht"
    Difficulty.MEDIUM -> "Mittel"
    Difficulty.HARD -> "Schwer"
}

/**
 * Statische Stufen für die Grant-Dauer. Slider wäre Phase-6-Polish;
 * für Phase 2A reicht ein Tap-Toggle durch sinnvolle Werte.
 */
private val GRANT_STEPS = listOf(60, 120, 180, 300, 420, 600, 900)

private fun nextGrantDuration(currentSeconds: Int): Int {
    val idx = GRANT_STEPS.indexOf(currentSeconds)
    return if (idx == -1 || idx == GRANT_STEPS.lastIndex) {
        GRANT_STEPS.first()
    } else {
        GRANT_STEPS[idx + 1]
    }
}

private fun formatDuration(seconds: Int): String {
    val mins = seconds / 60
    val rem = seconds % 60
    return if (rem == 0) "$mins min" else "$mins min $rem s"
}

private fun blockedAppsSubtitle(count: Int): String = when (count) {
    0 -> "Noch keine. Tippe, um welche hinzuzufügen."
    1 -> "Eine App auf der Liste."
    else -> "$count Apps auf der Liste."
}

// ── Phase 4b: Always-on-VPN-Empfehlung + Lockdown-WARNUNG ───────────────────

/**
 * Erklär-Card unter dem Adult-Block-Toggle.
 *
 * Wir können den System-Schalter "Always-on VPN" NICHT programmatisch setzen
 * — Android erlaubt das nur über einen Device Policy Controller (DPC) im
 * Enterprise-Provisioning. Auch einen Deep-Link direkt auf die VPN-Detail-
 * Page der App gibt es nicht: [Settings.ACTION_VPN_SETTINGS] landet auf der
 * VPN-Liste, von dort muss der User einmal tappen.
 *
 * Auch den Aktivierungs-Status können wir nicht lesen (kein öffentliches
 * API). Deswegen gibt's hier kein "✓ aktiviert"-Badge — der User muss
 * selber wissen, ob er's getan hat.
 *
 * **Hard-learned-Lesson (2026-05-18 nach Phase-5-Verify):** "Verbindungen
 * ohne VPN blockieren" (Lockdown) wurde ursprünglich mit empfohlen. Das war
 * falsch. Unser Tunnel routet bewusst nur die 13 IPs, die wir brauchen
 * (DNS-Server + DoH-Provider) — alles andere soll am Tunnel vorbei über
 * das normale Netz laufen. Mit Lockdown wird genau dieser "alles andere"-
 * Pfad vom OS als "non-VPN-traffic" gedroppt → kompletter Internet-Verlust,
 * obwohl der Adult-Block auch ohne Lockdown sauber wirkt. Wir empfehlen
 * daher Always-on (Schritt 1) und warnen explizit vor Lockdown (Schritt 2).
 *
 * Der Crash-Bypass-Vektor, gegen den Lockdown ursprünglich helfen sollte,
 * ist klein: der VpnService läuft als Foreground-Service mit
 * START_STICKY, plus der AdultBlockController-Watchdog re-spawnt nach
 * Boot. Ein Force-Stop öffnet ein Sekunden-Fenster — kein dauerhafter
 * Bypass. Die Phase-5-Accessibility-Härtung schließt parallel den größeren
 * Bypass-Vektor (App-Disable des Accessibility-Service).
 */
@Composable
private fun AdultBlockHardeningCard(
    alwaysOnSetupConfirmed: Boolean,
    onOpenVpnSettings: () -> Unit,
    onConfirmSetupComplete: () -> Unit,
) {
    // Phase 4f: Zwei verschiedene Card-Inhalte je nach Setup-Status. Vorher
    // war's eine einzige Card mit immer sichtbarem "VPN-Systemeinstellungen
    // öffnen"-Button — was sich nach Phase-4e-Hijack als Bypass-Pfad
    // herausgestellt hat (Button-Tap löst 5-Min-Grace aus, die jeden
    // Disconnect ungehindert durchgehen lässt).
    //
    // Setup-Phase: Card wie vorher PLUS Confirm-Button mit AlertDialog.
    // Post-Setup: schlanker Status-Block, kein Button-Tap-Pfad mehr in die
    // VPN-Settings — Re-Konfiguration nur via DisableAdultBlock-Cooldown.
    if (alwaysOnSetupConfirmed) {
        AdultBlockHardeningCompleteCard()
    } else {
        AdultBlockHardeningSetupCard(
            onOpenVpnSettings = onOpenVpnSettings,
            onConfirmSetupComplete = onConfirmSetupComplete,
        )
    }
}

/**
 * Phase 4f Setup-Phase: bestehende Hardening-Card-Inhalte plus ein
 * "System-Härtung abgeschlossen"-Confirm-Button mit AlertDialog. Der
 * AlertDialog stellt sicher, dass die Confirmation eine bewusste
 * Entscheidung ist — weil die Konsequenz (Card-Reset nur via 48h-Cooldown)
 * nicht trivial reversibel ist.
 */
@Composable
private fun AdultBlockHardeningSetupCard(
    onOpenVpnSettings: () -> Unit,
    onConfirmSetupComplete: () -> Unit,
) {
    var showConfirmDialog by remember { mutableStateOf(false) }

    SettingsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = "System-Härtung",
                style = Typography.body,
                color = TextPrimary,
            )
            Text(
                text = "Damit der Adult-Block auch nach Reboot und " +
                    "App-Force-Stop sauber wieder hochkommt, aktiviere " +
                    "in den System-VPN-Einstellungen NUR den ersten der " +
                    "beiden Schalter:",
                style = Typography.caption,
                color = TextSecondary,
            )
            Spacer(Modifier.height(Spacing.xs))
            HardeningStep(
                number = "1",
                text = "Always-on VPN — AN. Android verbindet den Tunnel " +
                    "automatisch beim Boot und nach Abstürzen.",
            )
            HardeningWarning(
                text = "Verbindungen ohne VPN blockieren (Lockdown) — AUS " +
                    "lassen. Unser Tunnel routet nur DNS; mit Lockdown würde " +
                    "der Rest des Internets gedroppt. Adult-Block wirkt auch " +
                    "ohne Lockdown — der DNS-Hijack greift unabhängig davon.",
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = "Pfad: System-Einstellungen → Netzwerk & Internet → " +
                    "VPN → DopaminDetox → ⚙ Zahnrad → nur \"Always-on VPN\" AN.",
                style = Typography.caption,
                color = TextSecondary,
            )
            Spacer(Modifier.height(Spacing.sm))
            Button(
                onClick = onOpenVpnSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentEmber,
                    contentColor = BgBase,
                ),
            ) {
                Text(
                    text = "VPN-Systemeinstellungen öffnen",
                    style = Typography.label,
                )
            }
            // Confirm-Button als OutlinedButton, weil er die finale Aktion
            // ist und visuell sekundär gegenüber dem primären "öffnen"-CTA
            // bleiben soll — der User soll erst konfigurieren, dann
            // bestätigen.
            OutlinedButton(
                onClick = { showConfirmDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = "System-Härtung abgeschlossen",
                    style = Typography.label,
                    color = TextPrimary,
                )
            }
        }
    }

    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = BgElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text(
                    text = "Sicher, dass Always-on aktiviert ist?",
                    style = Typography.body,
                )
            },
            text = {
                Text(
                    text = "Nach Bestätigung verschwindet der " +
                        "\"VPN-Systemeinstellungen öffnen\"-Button. " +
                        "\n\n" +
                        "Wenn du Always-on tatsächlich NICHT aktiviert hast, " +
                        "läuft der Adult-Block ohne Reboot-Schutz weiter — " +
                        "und um diesen Schritt nachzuholen, musst du den " +
                        "Adult-Block erst über den 48h-Cooldown abschalten " +
                        "und danach neu aktivieren." +
                        "\n\n" +
                        "Nur bestätigen, wenn Always-on wirklich an ist.",
                    style = Typography.caption,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        onConfirmSetupComplete()
                    },
                ) {
                    Text(
                        text = "Bestätigen",
                        style = Typography.label,
                        color = AccentEmber,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(
                        text = "Abbrechen",
                        style = Typography.label,
                        color = TextSecondary,
                    )
                }
            },
        )
    }
}

/**
 * Phase 4f Post-Setup-Status: schlanker Status-Block, kein Button-Tap-Pfad
 * mehr in die VPN-Systemeinstellungen. Der User hat bestätigt, dass
 * Always-on konfiguriert ist; der nächste Always-on-Anpassungs-Pfad geht
 * nur über DisableAdultBlock + 48h Cooldown + Re-Enable.
 */
@Composable
private fun AdultBlockHardeningCompleteCard() {
    SettingsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = "✓ System-Härtung abgeschlossen",
                style = Typography.body,
                color = AccentSage,
            )
            Text(
                text = "Always-on VPN ist aktiviert (laut deiner Bestätigung). " +
                    "Der Adult-Block kommt nach Reboot und Crash sauber wieder hoch.",
                style = Typography.caption,
                color = TextSecondary,
            )
            Text(
                text = "Falls du Always-on neu konfigurieren musst: zuerst den " +
                    "Adult-Block über den 48h-Cooldown abschalten, dann neu " +
                    "aktivieren — danach ist die Setup-Card wieder verfügbar.",
                style = Typography.caption,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun HardeningStep(
    number: String,
    text: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = number + ".",
            style = Typography.caption,
            color = AccentEmber,
        )
        Text(
            text = text,
            style = Typography.caption,
            color = TextSecondary,
        )
    }
}

/**
 * Variante von [HardeningStep], die explizit einen "NICHT aktivieren"-Hinweis
 * darstellt. Eigenes Composable statt einer flag-Variante, weil das
 * Symbol-Suffix ("." vs. nichts) sonst Sonderlogik verlangen würde — sauberer
 * lesbar so. Farb-Treatment ist bewusst gedämpft (kein Rot, weil wir generell
 * mit warmem Off-Beige arbeiten); das Symbol "✗" trägt die Bedeutung.
 */
@Composable
private fun HardeningWarning(
    text: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = "✗",
            style = Typography.caption,
            color = TextSecondary,
        )
        Text(
            text = text,
            style = Typography.caption,
            color = TextSecondary,
        )
    }
}

/**
 * Öffnet die System-VPN-Liste. Kein Deep-Link auf unseren App-Eintrag möglich
 * — Android bietet dafür keinen öffentlichen Intent. Vom User aus also: ein
 * Tap im Settings-Screen plus ein Tap auf "DopaminDetox" in der VPN-Liste.
 *
 * Wenn das Öffnen fehlschlägt (z.B. Settings-App deaktiviert, exotische ROM),
 * schlucken wir den Fehler — der User kann manuell navigieren. Kein Toast,
 * keine Notification, weil wir die UI nicht mit Edge-Case-Lärm zumüllen
 * wollen; im Logcat steht's, falls es jemand debuggen muss.
 */
private fun openVpnSystemSettings(context: Context) {
    val intent = Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/**
 * Phase 4d: Recovery-Card, sichtbar wenn der User-Intent ([AppSettings.adultBlockEnabled])
 * auf "an" steht, der VPN-Service aber nicht verbunden ist (extern entzogene
 * Permission, abgeschaltete Always-on, oder vom User per Quick-Settings/
 * Notification disconnectet).
 *
 * Visuell mit dem AccentEmber-Akzent gerahmt (warmer Orange-Ton der "wichtig"
 * signalisiert ohne Angst zu triggern — Designregel "kein Rot"). Die Card
 * sitzt OBER der Toggle-Card, damit "Schutz aktuell aus, hier ist der Knopf
 * zum Wiederverbinden" die dominante visuelle Botschaft ist.
 *
 * Bewusste Designentscheidungen:
 *  - KEIN Cooldown-Trigger beim Re-Connect. Der 48h-Cooldown bewacht
 *    Intent-Änderungen, nicht technische Verbindungs-Unterbrechungen.
 *    Versehentliche Disconnects sollen schnell behebbar sein, sonst hätte
 *    der User für 48h kein Schutz wegen eines Fehl-Taps.
 *  - KEIN "Adult-Block deaktivieren"-Button hier. Wer wirklich abschalten
 *    will, geht über den normalen Toggle → Cooldown-Sheet. Recovery ≠
 *    Disable.
 */
@Composable
private fun AdultBlockRecoveryCard(
    onReconnect: () -> Unit,
) {
    SettingsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = "Adult-Block aktuell NICHT aktiv",
                style = Typography.body,
                color = AccentEmber,
            )
            Text(
                text = "Die VPN-Verbindung wurde unterbrochen oder die Permission " +
                    "entzogen. Der DNS-Sinkhole läuft NICHT — Adult-Domains werden " +
                    "gerade nicht blockiert.",
                style = Typography.caption,
                color = TextSecondary,
            )
            Text(
                text = "Tippe \"Wieder verbinden\", um die VPN-Permission neu zu " +
                    "erteilen. Kein Cooldown — der 48h-Wartepfad gilt nur fürs " +
                    "Abschalten, nicht für Verbindungs-Recovery.",
                style = Typography.caption,
                color = TextSecondary,
            )
            Spacer(Modifier.height(Spacing.xs))
            Button(
                onClick = onReconnect,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentEmber,
                    contentColor = BgBase,
                ),
            ) {
                Text(
                    text = "Wieder verbinden",
                    style = Typography.label,
                )
            }
        }
    }
}

// ── Phase 5: Accessibility-Schutz-Card ──────────────────────────────────────

/**
 * Status-Card für den Phase-5-Accessibility-Schutz.
 *
 * Drei Anzeige-Zustände:
 *  1. Aktiver Pause-Fenster (`pauseUntilEpochMs > now`) — wir zeigen, bis
 *     wann der Schutz pausiert ist. Der "1h Pause beantragen"-Button ist
 *     ausgegraut bzw. macht nichts, weil ein zweiter Antrag während laufender
 *     Pause keinen Mehrwert hätte (er würde nur den nächsten 48h-Cooldown
 *     starten, ohne dass jemand das gerade braucht).
 *  2. Schutz scharf — Standard. Beschreibung + Antrag-Button.
 *
 * Wir lesen NICHT den aktuellen Watchdog-Zustand (ob Accessibility gerade
 * an oder aus ist), weil:
 *   - das einen feature-settings → feature-blocking-Dep schaffen würde,
 *   - der Lockscreen-UX den Off-Zustand sowieso voll abdeckt,
 *   - die Card hier nur dazu da ist, Antrag pre-emptiv stellen zu können.
 */
@Composable
private fun AccessibilityProtectionCard(
    pauseUntilEpochMs: Long,
    onRequestPause: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val isPaused = pauseUntilEpochMs > now

    SettingsCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = if (isPaused) "Schutz pausiert" else "Schutz aktiv",
                style = Typography.body,
                color = TextPrimary,
            )
            Text(
                text = if (isPaused) {
                    "Bis ${formatPauseUntil(pauseUntilEpochMs)} springt der " +
                        "Lockscreen nicht an, auch wenn Accessibility aus ist."
                } else {
                    "Wenn der Accessibility-Service deaktiviert wird, " +
                        "übernimmt der Lockscreen die App. Du kommst nur " +
                        "raus, indem du Accessibility wieder einschaltest — " +
                        "oder einen 48h-Antrag auf ein 1-Stunden-Pausefenster stellst."
                },
                style = Typography.caption,
                color = TextSecondary,
            )

            if (!isPaused) {
                Spacer(Modifier.height(Spacing.sm))
                Button(
                    onClick = onRequestPause,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentEmber,
                        contentColor = BgBase,
                    ),
                ) {
                    Text(
                        text = "1h Pause beantragen",
                        style = Typography.label,
                    )
                }
            }
        }
    }
}

/**
 * "in X h Y min" oder "morgen, HH:MM" — was kürzer ist. Aus Komplexitäts-
 * gründen NUR diese zwei Formen, kein vollständiger relativer Time-Format-
 * Stack. Genauigkeit ist hier irrelevant — der User sieht ein grobes Gefühl
 * für "wie lange noch".
 */
private fun formatPauseUntil(epochMs: Long): String {
    val now = System.currentTimeMillis()
    val remaining = (epochMs - now).coerceAtLeast(0)
    val totalMinutes = remaining / (60 * 1000)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours <= 0 -> "${minutes} min"
        minutes == 0L -> "${hours} h"
        else -> "${hours} h ${minutes} min"
    }
}
