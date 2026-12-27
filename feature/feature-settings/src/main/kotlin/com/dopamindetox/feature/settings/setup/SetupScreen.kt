package com.dopamindetox.feature.settings.setup

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.settings.components.BodyText
import com.dopamindetox.feature.settings.components.CodeList
import com.dopamindetox.feature.settings.components.PrimaryButton
import com.dopamindetox.feature.settings.components.ScreenColumn
import com.dopamindetox.feature.settings.components.SecondaryButton
import com.dopamindetox.feature.settings.components.StatusCard

/**
 * Einrichtung. Erscheint, solange die Einrichtung nicht abgeschlossen ist,
 * und nach einer vollständigen Aufhebung ([protectionRemoved]).
 */
@Composable
fun SetupScreen(
    protectionRemoved: Boolean,
    viewModel: SetupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Nach der Rückkehr aus einem Terminal/ADB den Status neu prüfen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.recheckDeviceOwner() }

    when (state.step) {
        SetupStep.DEVICE_OWNER -> DeviceOwnerStep(state, protectionRemoved, viewModel)
        SetupStep.TRUSTED_PERSON -> TrustedPersonStep(viewModel)
        SetupStep.CODES -> CodesStep(state, viewModel)
        SetupStep.ACTIVATE -> ActivateStep(state, viewModel)
    }
}

@Composable
private fun DeviceOwnerStep(state: SetupUiState, protectionRemoved: Boolean, viewModel: SetupViewModel) {
    val context = LocalContext.current
    ScreenColumn(title = if (protectionRemoved) "Schutz aufgehoben" else "Einrichtung") {
        if (protectionRemoved && !state.isDeviceOwner) {
            BodyText(
                "Alle Sperren sind entfernt. Du kannst die App jetzt deinstallieren " +
                    "oder den Schutz neu einrichten.",
            )
            Spacer(Modifier.height(Spacing.md))
            SecondaryButton("App deinstallieren") {
                context.startActivity(
                    Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            Spacer(Modifier.height(Spacing.xl))
        }

        BodyText(
            "Damit sich der Filter nicht umgehen lässt, muss DopaminDetox einmalig als " +
                "Geräteverwalter (Device Owner) eingetragen werden. Das geht nur per ADB " +
                "vom Computer aus.",
        )
        Spacer(Modifier.height(Spacing.md))

        if (state.isDeviceOwner) {
            StatusCard("Device Owner aktiv", "DopaminDetox ist als Geräteverwalter eingetragen.", ok = true)
            Spacer(Modifier.height(Spacing.lg))
            PrimaryButton("Weiter", onClick = viewModel::continueFromDeviceOwner)
        } else {
            StatusCard(
                "Noch kein Device Owner",
                "Vorher alle Konten entfernen (Google, Samsung, …) sowie Sicherer Ordner, " +
                    "Dual Messenger und Arbeitsprofile löschen. Danach diesen Befehl am Computer ausführen:",
                ok = false,
            )
            Text(
                state.adbCommand,
                style = Typography.caption.copy(fontFamily = Typography.math.fontFamily),
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md),
            )
            SecondaryButton("Befehl kopieren") {
                context.getSystemService<ClipboardManager>()
                    ?.setPrimaryClip(ClipData.newPlainText("adb", state.adbCommand))
            }
            PrimaryButton("Erneut prüfen", onClick = viewModel::recheckDeviceOwner)
            BodyText("Die ausführliche Anleitung steht in der README des Projekts.")
        }
    }
}

@Composable
private fun TrustedPersonStep(viewModel: SetupViewModel) {
    ScreenColumn(title = "Deine Vertrauensperson", onBack = viewModel::back) {
        BodyText(
            "Gleich erzeugt die App 10 Notfallcodes. Nur damit lässt sich der Schutz " +
                "pausieren oder aufheben.",
        )
        BodyText(
            "Gib das Handy jetzt deiner Vertrauensperson. Sie schreibt die Codes ab und " +
                "bewahrt sie auf. Du selbst schaust nicht hin.",
            color = TextPrimary,
        )
        BodyText(
            "Jeder Code gilt genau einmal. Braucht ihr später neue, geht das mit einem " +
                "der alten Codes.",
        )
        Spacer(Modifier.height(Spacing.lg))
        PrimaryButton("Codes anzeigen", onClick = viewModel::generateCodes)
    }
}

@Composable
private fun CodesStep(state: SetupUiState, viewModel: SetupViewModel) {
    ScreenColumn(title = "Notfallcodes", onBack = viewModel::back) {
        BodyText("Nur für die Vertrauensperson. Bitte vollständig abschreiben.")
        CodeList(state.codes)
        BodyText(
            "Diese Codes werden nicht noch einmal angezeigt. Screenshots sind in dieser App gesperrt.",
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md),
        ) {
            Checkbox(
                checked = state.codesHandedOver,
                onCheckedChange = viewModel::setCodesHandedOver,
                colors = CheckboxDefaults.colors(checkedColor = AccentEmber),
            )
            Text("Die Codes sind abgeschrieben und bei der Vertrauensperson.", style = Typography.body, color = TextSecondary)
        }
        Spacer(Modifier.height(Spacing.md))
        PrimaryButton("Weiter", enabled = state.codesHandedOver, onClick = viewModel::continueFromCodes)
    }
}

@Composable
private fun ActivateStep(state: SetupUiState, viewModel: SetupViewModel) {
    ScreenColumn(title = "Schutz aktivieren", onBack = viewModel::back) {
        BodyText("Ab jetzt gilt:")
        BodyText("• Gesperrte Seiten sind auf dem ganzen Handy nicht mehr erreichbar.")
        BodyText("• SafeSearch und der eingeschränkte YouTube-Modus sind erzwungen.")
        BodyText("• VPN, privates DNS, Datum/Uhrzeit, Entwickleroptionen, abgesicherter Modus und Zurücksetzen sind gesperrt.")
        BodyText("• DopaminDetox und Brick lassen sich nicht deinstallieren, beenden oder zurücksetzen.")
        BodyText("• Pausieren oder Aufheben geht nur mit einem Notfallcode.")
        Spacer(Modifier.height(Spacing.lg))
        PrimaryButton("Schutz jetzt aktivieren", enabled = !state.busy, onClick = viewModel::activate)
        Text(
            "Android Auto ist vom Filter ausgenommen, damit es weiter verbindet.",
            style = Typography.caption,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        )
    }
}
