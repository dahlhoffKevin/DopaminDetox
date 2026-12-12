package com.dopamindetox.feature.blocking.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BgSurface
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextTertiary
import com.dopamindetox.core.ui.theme.Typography

/**
 * Dispatcher-Composable: bekommt eine [Challenge] und rendert die passende
 * Teil-View. Für [Challenge.Combined] führt er die Liste sequenziell aus
 * und meldet erst nach Erfolg aller Schritte `Success`. Wird ein Schritt
 * abgebrochen, ist die ganze Combo abgebrochen (Modell: alles oder nichts).
 *
 * Das ist die zentrale Abstraktion zwischen [ChallengeEngine.next] und der
 * tatsächlichen UI. Wer hier neue Challenge-Typen einsteckt, ändert nur
 * den `when`-Branch und die sealed-Variante in [Challenge].
 */
@Composable
fun ChallengeHost(
    challenge: Challenge,
    onResult: (ChallengeResult) -> Unit,
) {
    when (challenge) {
        is Challenge.Math -> MathChallengeView(challenge, onResult)
        is Challenge.Breathing -> BreathingChallengeView(challenge, onResult)
        is Challenge.Reflection -> ReflectionChallengeView(
            challenge = challenge,
            onResult = onResult,
        )
        is Challenge.Wait -> WaitChallengeView(challenge, onResult)
        is Challenge.Combined -> CombinedChallengeView(challenge, onResult)
    }
}

@Composable
private fun CombinedChallengeView(
    challenge: Challenge.Combined,
    onResult: (ChallengeResult) -> Unit,
) {
    var currentIndex by remember(challenge) { mutableIntStateOf(0) }
    val current = challenge.steps[currentIndex]

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StepIndicator(
            total = challenge.steps.size,
            currentIndex = currentIndex,
        )
        Spacer(Modifier.height(Spacing.lg))

        // `key` über currentIndex, damit jeder Step seinen eigenen
        // remember()-Scope bekommt — sonst würden zwei aufeinanderfolgende
        // Math-Steps ihren State teilen.
        key(currentIndex) {
            ChallengeHost(
                challenge = current,
                onResult = { stepResult ->
                    when (stepResult) {
                        is ChallengeResult.Success -> {
                            if (currentIndex + 1 >= challenge.steps.size) {
                                onResult(ChallengeResult.Success)
                            } else {
                                currentIndex += 1
                            }
                        }
                        is ChallengeResult.Cancelled -> onResult(ChallengeResult.Cancelled)
                    }
                },
            )
        }
    }
}

/**
 * Dot-Reihe für Combined-Challenges: erledigte und aktueller Schritt in
 * Ember, kommende dezent in BgSurface. Plus a11y-Text darunter.
 */
@Composable
private fun StepIndicator(
    total: Int,
    currentIndex: Int,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md),
            horizontalArrangement = Arrangement.Center,
        ) {
            for (i in 0 until total) {
                val color = if (i <= currentIndex) AccentEmber else BgSurface
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(8.dp)
                        .background(color, CircleShape),
                )
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = "Schritt ${currentIndex + 1} von $total",
            style = Typography.label,
            color = TextTertiary,
            textAlign = TextAlign.Center,
        )
    }
}
