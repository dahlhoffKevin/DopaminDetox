package com.dopamindetox.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.feature.lockdown.ProtectionManager
import com.dopamindetox.feature.settings.components.BodyText
import com.dopamindetox.feature.settings.components.PrimaryButton
import com.dopamindetox.feature.settings.components.ScreenColumn
import com.dopamindetox.feature.settings.components.SectionHeader
import com.dopamindetox.feature.settings.components.SectionSpacer
import com.dopamindetox.feature.settings.components.SecondaryButton

/**
 * Notfallausstieg: sofortige Pause oder vollständige Aufhebung
 * (Antrag → 24 h → Bestätigung). Beides braucht einen Notfallcode.
 */
@Composable
fun EmergencyScreen(
    state: ProtectionUiState,
    viewModel: ProtectionViewModel,
    onBack: () -> Unit,
) {
    val settings = state.settings
    ScreenColumn(title = "Notfall", onBack = onBack) {
        BodyText("Noch ${state.remainingCodes} von 10 Notfallcodes übrig. Jeder Code gilt einmal.")

        SectionSpacer()
        SectionHeader("Sofort pausieren")
        BodyText(
            "Für echte Notfälle, z. B. wenn das Internet wegen des Filters nicht geht. " +
                "Danach schaltet sich der Filter von selbst wieder ein. Alle anderen Sperren bleiben, " +
                "auch Chromes Erwachsenenfilter.",
        )
        if (settings.isPaused(state.nowMs)) {
            BodyText(
                "Pausiert, noch ${formatRemaining(settings.pauseUntilEpochMs, state.nowMs)}.",
                color = TextPrimary,
            )
            SecondaryButton("Pause jetzt beenden", onClick = viewModel::endPauseNow)
        } else {
            ProtectionManager.PAUSE_DURATIONS_MS.forEach { duration ->
                SecondaryButton("${formatDuration(duration)} pausieren") {
                    viewModel.request(CodeAction.Pause(duration))
                }
            }
        }

        SectionSpacer()
        SectionHeader("Schutz vollständig aufheben")
        when {
            !settings.isRemovalPending() -> {
                BodyText(
                    "Mit einem Code beantragen. Nach 24 Stunden mit einem zweiten Code " +
                        "bestätigen. Bis dahin bleibt alles aktiv, und du kannst den Antrag " +
                        "jederzeit zurückziehen.",
                )
                SecondaryButton("Aufhebung beantragen") { viewModel.request(CodeAction.RequestRemoval) }
            }
            state.nowMs < settings.removalEffectiveAtEpochMs -> {
                BodyText(
                    "Beantragt. Bestätigen kannst du ab ${formatTime(settings.removalEffectiveAtEpochMs)} " +
                        "(noch ${formatRemaining(settings.removalEffectiveAtEpochMs, state.nowMs)}).",
                    color = TextPrimary,
                )
                PrimaryButton("Antrag zurückziehen", onClick = viewModel::cancelRemoval)
            }
            else -> {
                BodyText("Die Wartezeit ist abgelaufen.", color = TextPrimary)
                SecondaryButton("Aufhebung bestätigen") { viewModel.request(CodeAction.ConfirmRemoval) }
                PrimaryButton("Antrag zurückziehen", onClick = viewModel::cancelRemoval)
            }
        }

        SectionSpacer()
        SectionHeader("Neue Codes")
        BodyText(
            "Erzeugt 10 neue Codes und macht alle alten ungültig. Kostet einen Code. " +
                "Die neuen Codes nur der Vertrauensperson zeigen.",
        )
        SecondaryButton("Neue Codes erzeugen") { viewModel.request(CodeAction.RegenerateCodes) }
        Spacer(Modifier.height(Spacing.lg))
    }
}
