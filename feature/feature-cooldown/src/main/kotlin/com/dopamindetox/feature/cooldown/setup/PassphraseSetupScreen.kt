package com.dopamindetox.feature.cooldown.setup

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dopamindetox.core.ui.theme.AccentDeep
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.AccentSage
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BgSurface
import com.dopamindetox.core.ui.theme.BorderEmphasis
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextDisabled
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.TextTertiary
import com.dopamindetox.core.ui.theme.Typography

/**
 * Onboarding-/Setup-Screen für die Passphrase.
 *
 * Zwei-Schritt-Flow ([PassphraseSetupUiState.Step]):
 *  1. Reveal — generierte 16-Zeichen-Passphrase im Klartext + Copy-Button.
 *     Der User wird gebeten, sie in seinen Password-Manager zu packen oder
 *     analog aufzuschreiben.
 *  2. Confirm — User muss die Passphrase einmal abtippen. Das verhindert,
 *     dass jemand "Weiter" tappt ohne sie wirklich gespeichert zu haben.
 *
 * Bei erfolgreichem Confirm + Persist ruft [onSetupComplete] auf, was den
 * PassphraseGate aus dem Stack nimmt und in die Main-Navigation springt
 * (siehe Task #39).
 *
 * Designprinzipien:
 *  - Bewusst "Fraunces" / Display-Type für den Onboarding-Charakter.
 *  - Karte mit Monospace-Schrift für die generierte Passphrase (kein
 *    Verwechseln zwischen `I`/`l`).
 *  - "Neu generieren" als TextButton — bewusst klein, weil 90% der User
 *    nur einmal generieren werden.
 *  - Keine Möglichkeit zum Skippen oder "Später" — Phase 3 ist nur sinnvoll,
 *    wenn die Passphrase existiert.
 */
@Composable
fun PassphraseSetupScreen(
    onSetupComplete: () -> Unit,
    viewModel: PassphraseSetupViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.done) {
        if (state.done) onSetupComplete()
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
                .padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.xl,
                ),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl),
        ) {
            Header(step = state.step)

            when (state.step) {
                PassphraseSetupUiState.Step.Reveal -> RevealStep(
                    generated = state.generated,
                    onRegenerate = viewModel::regenerate,
                    onProceed = viewModel::proceedToConfirm,
                )

                PassphraseSetupUiState.Step.Confirm -> ConfirmStep(
                    confirmInput = state.confirmInput,
                    mismatch = state.mismatch,
                    saving = state.saving,
                    canSubmit = state.canSubmit,
                    onInputChange = viewModel::onConfirmInputChange,
                    onSubmit = viewModel::submit,
                    onBack = viewModel::backToReveal,
                )
            }
        }
    }
}

@Composable
private fun Header(step: PassphraseSetupUiState.Step) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = when (step) {
                PassphraseSetupUiState.Step.Reveal -> "Deine Passphrase"
                PassphraseSetupUiState.Step.Confirm -> "Tippe sie einmal ab"
            },
            style = Typography.display,
            color = TextPrimary,
        )
        Text(
            text = when (step) {
                PassphraseSetupUiState.Step.Reveal ->
                    "Sie schützt Lockerungen deiner Schutz-Einstellungen. " +
                        "Speichere sie in deinem Passwort-Manager oder schreibe sie " +
                        "auf — DopaminDetox kann sie dir nicht wiederherstellen."

                PassphraseSetupUiState.Step.Confirm ->
                    "Zur Bestätigung gib die Passphrase exakt so ein, wie sie dir " +
                        "angezeigt wurde. Erst dann wird sie gespeichert."
            },
            style = Typography.bodyL,
            color = TextSecondary,
        )
    }
}

@Composable
private fun RevealStep(
    generated: String,
    onRegenerate: () -> Unit,
    onProceed: () -> Unit,
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        PassphraseCard(text = generated)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SecondaryActionButton(
                label = "Kopieren",
                modifier = Modifier.weight(1f),
                onClick = {
                    val clipboard = context.getSystemService<ClipboardManager>()
                    val clip = ClipData.newPlainText("DopaminDetox-Passphrase", generated)
                    clipboard?.setPrimaryClip(clip)
                },
            )
            SecondaryActionButton(
                label = "Neu generieren",
                modifier = Modifier.weight(1f),
                onClick = onRegenerate,
            )
        }

        InfoBanner(
            text = "Wenn du sie verlierst, kannst du Schutz-Einstellungen nicht " +
                "mehr aufweichen. Die App bleibt funktionsfähig, aber jede " +
                "Lockerung erfordert dann eine Neuinstallation — was alle " +
                "Daten löscht. Genau das ist die Idee.",
        )

        PrimaryActionButton(
            label = "Ich habe sie gespeichert",
            enabled = generated.isNotEmpty(),
            onClick = onProceed,
        )
    }
}

@Composable
private fun ConfirmStep(
    confirmInput: String,
    mismatch: Boolean,
    saving: Boolean,
    canSubmit: Boolean,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        OutlinedTextField(
            value = confirmInput,
            onValueChange = onInputChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !saving,
            isError = mismatch,
            placeholder = {
                Text(
                    text = "16 Zeichen",
                    style = Typography.body.copy(fontFamily = FontFamily.Monospace),
                    color = TextDisabled,
                )
            },
            textStyle = Typography.bodyL.copy(fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrect = false,
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                disabledTextColor = TextSecondary,
                cursorColor = AccentEmber,
                focusedBorderColor = AccentEmber,
                unfocusedBorderColor = BorderEmphasis,
                errorBorderColor = AccentEmber,
                errorCursorColor = AccentEmber,
                focusedContainerColor = BgSurface,
                unfocusedContainerColor = BgSurface,
                disabledContainerColor = BgSurface,
                errorContainerColor = BgSurface,
            ),
        )

        if (mismatch) {
            Text(
                text = "Stimmt nicht überein. Schau nochmal nach.",
                style = Typography.body,
                color = AccentEmber,
            )
        }

        PrimaryActionButton(
            label = if (saving) "Speichere…" else "Bestätigen",
            enabled = canSubmit,
            onClick = onSubmit,
        )

        TextButton(
            onClick = onBack,
            enabled = !saving,
        ) {
            Text(
                text = "‹ Passphrase noch einmal sehen",
                style = Typography.label,
                color = TextTertiary,
            )
        }
    }
}

/**
 * Karte mit der generierten Passphrase. Großer Monospace-Text mit
 * leichtem Letter-Spacing, damit man die einzelnen Zeichen klar
 * unterscheidet (auch beim Tippen mit Display-Glare).
 */
@Composable
private fun PassphraseCard(text: String) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgElevated, shape)
            .border(1.dp, BorderSubtle, shape)
            .padding(vertical = Spacing.xl, horizontal = Spacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = Typography.title.copy(fontFamily = FontFamily.Monospace),
            color = AccentSage,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun InfoBanner(text: String) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AccentDeep.copy(alpha = 0.10f), shape)
            .border(1.dp, AccentDeep.copy(alpha = 0.55f), shape)
            .padding(Spacing.lg),
    ) {
        Text(
            text = text,
            style = Typography.body,
            color = TextPrimary,
        )
    }
}

@Composable
private fun PrimaryActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = AccentEmber,
            contentColor = BgBase,
            disabledContainerColor = BgSurface,
            disabledContentColor = TextDisabled,
        ),
    ) {
        Text(text = label, style = Typography.bodyL)
    }
}

@Composable
private fun SecondaryActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(56.dp)
            .background(BgSurface, shape)
            .border(1.dp, BorderSubtle, shape),
        contentAlignment = Alignment.Center,
    ) {
        TextButton(
            onClick = onClick,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text(text = label, style = Typography.body, color = TextPrimary)
        }
    }
}
