package com.dopamindetox.feature.cooldown.ui.reconfirm

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dopamindetox.core.ui.theme.AccentDeep
import com.dopamindetox.core.ui.theme.AccentEmber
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
import java.text.DateFormat
import java.util.Date

/**
 * Compose-Content der [ReConfirmActivity].
 *
 * Layout:
 *  - Headline: "Bestätige diese Änderung"
 *  - Karte mit der `describe()`-Zusammenfassung des Pending
 *  - Passphrase-Input (Monospace, kein Auto-Correct)
 *  - "Bestätigen"-Button (Primary)
 *  - "Beantragung abbrechen"-TextButton (sekundäre, weil härter)
 *  - Inline-Outcome-Hinweise (Falsche Passphrase, Cooldown noch nicht
 *    abgelaufen, Pending unbekannt/korrupt)
 *
 * Bei [Outcome.APPLIED] und [Outcome.CANCELLED] wird via [onFinish] die
 * Activity geschlossen.
 */
@Composable
fun ReConfirmScreen(
    onFinish: () -> Unit,
    viewModel: ReConfirmViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.outcome) {
        when (state.outcome) {
            Outcome.APPLIED, Outcome.CANCELLED, Outcome.UNKNOWN -> onFinish()
            else -> Unit
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase),
    ) {
        if (state.loading) {
            CircularProgressIndicator(
                color = AccentEmber,
                modifier = Modifier.align(Alignment.Center),
            )
            return@Box
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = Spacing.lg, vertical = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl),
        ) {
            Header()
            DescriptionCard(state = state)
            PassphraseInput(
                value = state.passphraseInput,
                isError = state.outcome == Outcome.WRONG_PASSPHRASE,
                enabled = !state.busy,
                onValueChange = viewModel::onPassphraseChange,
            )

            OutcomeHint(outcome = state.outcome, effectiveAtMillis = state.effectiveAtMillis)

            PrimaryActionButton(
                label = if (state.busy) "Prüfe…" else "Bestätigen und anwenden",
                enabled = state.canSubmit,
                onClick = viewModel::confirm,
            )

            TextButton(
                onClick = viewModel::cancelPending,
                enabled = !state.busy,
            ) {
                Text(
                    text = "Beantragung abbrechen",
                    style = Typography.label,
                    color = TextTertiary,
                )
            }
        }
    }
}

@Composable
private fun Header() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = "Bestätige diese Änderung",
            style = Typography.display,
            color = TextPrimary,
        )
        Text(
            text = "Die Wartezeit ist vorbei. Gib deine Passphrase ein, um " +
                "die Änderung jetzt anzuwenden — oder brich sie ab.",
            style = Typography.bodyL,
            color = TextSecondary,
        )
    }
}

@Composable
private fun DescriptionCard(state: ReConfirmUiState) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgElevated, shape)
            .border(1.dp, BorderSubtle, shape)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = "Beantragt",
            style = Typography.label,
            color = TextTertiary,
        )
        Text(
            text = state.description,
            style = Typography.title,
            color = TextPrimary,
        )
        if (state.effectiveAtMillis > 0L) {
            Text(
                text = "Fällig seit ${formatDateTime(state.effectiveAtMillis)}",
                style = Typography.caption,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun PassphraseInput(
    value: String,
    isError: Boolean,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        enabled = enabled,
        isError = isError,
        placeholder = {
            Text(
                text = "Passphrase",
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
}

@Composable
private fun OutcomeHint(outcome: Outcome?, effectiveAtMillis: Long) {
    val text = when (outcome) {
        Outcome.WRONG_PASSPHRASE ->
            "Passphrase stimmt nicht. Versuche es noch einmal."

        Outcome.NOT_YET_EFFECTIVE -> {
            val due = formatDateTime(effectiveAtMillis)
            "Cooldown läuft noch — fällig am $due. Du kommst nicht früher dran."
        }

        Outcome.CORRUPT ->
            "Dieser Eintrag konnte nicht gelesen werden und wurde " +
                "automatisch verworfen."

        Outcome.UNKNOWN, Outcome.APPLIED, Outcome.CANCELLED, null -> null
    } ?: return

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(AccentDeep.copy(alpha = 0.10f), shape)
            .border(1.dp, AccentDeep.copy(alpha = 0.55f), shape)
            .padding(Spacing.lg),
    ) {
        Text(text = text, style = Typography.body, color = TextPrimary)
    }
}

@Composable
private fun PrimaryActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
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

/**
 * Datum + Uhrzeit im lokalen Format. Mit `SHORT` für beides bleibt der Text
 * kompakt genug für die kleinere Caption-Stelle und das größere
 * Outcome-Banner.
 */
private fun formatDateTime(millis: Long): String =
    DateFormat
        .getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(millis))
