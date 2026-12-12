package com.dopamindetox.feature.blocking.accessibility

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography

/**
 * Phase-5-Hard-Mode-Gate.
 *
 * Vollbild-Sperre, die in der MainActivity an Stelle der normalen Navigation
 * gezeigt wird, wenn der [AccessibilityProtectionController] feststellt:
 * Accessibility ist aus, war aber schon mal an, und es läuft gerade kein
 * Pause-Fenster.
 *
 * Designprinzip: Kein Weg in die App, solange Accessibility off ist — keine
 * Settings, keine Stats, kein Toggle. Genau zwei Aktionen:
 *
 *  1. **Accessibility erlauben** — Deep-Link in die System-Einstellungen.
 *     Sobald der User dort den Toggle umlegt, picked der Watchdog das auf,
 *     der Gate-StateFlow flippt auf false, MainActivity rendert wieder die
 *     normale Navigation. Kein Restart, kein Re-Login.
 *
 *  2. **1h Pause beantragen** — startet eine CRITICAL-ChangeRequest mit 48h
 *     Cooldown. Erst nach 48h + Passphrase-Re-Confirm bekommt der User ein
 *     1-Stunden-Fenster, in dem der Gate NICHT feuert, selbst wenn
 *     Accessibility off bleibt. Das ist der legitime Pfad für temporäres
 *     Aussetzen (OS-Update, exotischer Workaround). Permanent ausschalten
 *     gibt's nicht — Friktion ist der Sinn der Übung.
 *
 * Wir zeigen bewusst KEINEN "deinstallieren"-Hinweis: wer dahin will, weiß
 * wie's geht; wir wollen den Pfad nicht aktiv vorschlagen.
 *
 * Stateless Composable — alles Wiring (Intent feuern, CooldownManager rufen)
 * passiert in den Callback-Lambdas oben in der MainActivity.
 */
@Composable
fun AccessibilityLockScreen(
    onOpenAccessibilitySettings: () -> Unit,
    onRequestPause: () -> Unit,
) {
    var showPauseDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
            .safeDrawingPadding()
            .padding(horizontal = Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Schutz aus",
                style = Typography.display,
                color = TextPrimary,
            )

            Spacer(Modifier.height(Spacing.lg))

            Text(
                text = "Der Accessibility-Service von DopaminDetox ist gerade " +
                    "deaktiviert. Ohne ihn kann keine geblockte App erkannt " +
                    "werden — der Türsteher ist weg.",
                style = Typography.bodyL,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )

            Spacer(Modifier.height(Spacing.md))

            Text(
                text = "Sobald du den Service in den System-Einstellungen " +
                    "wieder einschaltest, springt die App von selbst zurück.",
                style = Typography.body,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )

            Spacer(Modifier.height(Spacing.threeXl))

            Button(
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentEmber,
                    contentColor = BgBase,
                ),
            ) {
                Text(
                    text = "Accessibility-Einstellungen öffnen",
                    style = Typography.label,
                )
            }

            Spacer(Modifier.height(Spacing.md))

            OutlinedButton(
                onClick = { showPauseDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BorderSubtle),
            ) {
                Text(
                    text = "1h Pause beantragen (48h Wartezeit)",
                    style = Typography.label,
                    color = TextSecondary,
                )
            }
        }
    }

    if (showPauseDialog) {
        AlertDialog(
            onDismissRequest = { showPauseDialog = false },
            containerColor = BgElevated,
            title = {
                Text(
                    text = "1h Pause beantragen?",
                    style = Typography.title,
                    color = TextPrimary,
                )
            },
            text = {
                Text(
                    text = "Der Antrag läuft 48 Stunden. Danach bekommst du eine " +
                        "Benachrichtigung, gibst deine Passphrase ein, und erhältst " +
                        "ein 1-Stunden-Fenster, in dem der Schutz pausiert.\n\n" +
                        "Wenn du Accessibility jetzt sofort wieder einschaltest, " +
                        "brauchst du den Antrag nicht.",
                    style = Typography.body,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPauseDialog = false
                        onRequestPause()
                    },
                ) {
                    Text(
                        text = "Antrag stellen",
                        style = Typography.label,
                        color = AccentEmber,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showPauseDialog = false }) {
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
