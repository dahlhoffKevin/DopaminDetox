package com.dopamindetox.feature.blocking.challenge

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.AppMotion
import com.dopamindetox.core.ui.theme.BgSurface
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.Typography
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * Mathe-Aufgabe. Stufen-Mapping siehe DESIGN.md §7.1 — wir interpretieren
 * pragmatisch und konsistent mit dem Schema-Kommentar in [Difficulty]:
 *
 *  - EASY:   einstellig × zweistellig  (z.B. 8 × 47)
 *  - MEDIUM: zweistellig × zweistellig (z.B. 47 × 13)
 *  - HARD:   zweistellig × dreistellig (z.B. 27 × 138)
 *
 * Bei Fehlversuch: zweiter Versuch erlaubt, dann generieren wir eine
 * neue Aufgabe (Anti-Brute-Force durch Frust, nicht durch Locking).
 */
data class MathProblem(val a: Int, val b: Int) {
    val result: Int = a * b
    val display: String = "$a × $b"
}

private fun generateProblem(
    difficulty: Difficulty,
    random: Random = Random.Default,
): MathProblem = when (difficulty) {
    Difficulty.EASY -> MathProblem(
        a = random.nextInt(2, 10),
        b = random.nextInt(11, 100),
    )
    Difficulty.MEDIUM -> MathProblem(
        a = random.nextInt(11, 100),
        b = random.nextInt(11, 100),
    )
    Difficulty.HARD -> MathProblem(
        a = random.nextInt(11, 100),
        b = random.nextInt(101, 1000),
    )
}

@Composable
fun MathChallengeView(
    challenge: Challenge.Math,
    onResult: (ChallengeResult) -> Unit,
) {
    var problem by remember(challenge) {
        mutableStateOf(generateProblem(challenge.difficulty))
    }
    var input by remember(challenge) { mutableStateOf("") }
    var attemptsOnProblem by remember(challenge) { mutableIntStateOf(0) }
    var shakeKey by remember(challenge) { mutableIntStateOf(0) }

    val haptics = LocalHapticFeedback.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        EquationBox(
            problem = problem,
            input = input,
            shakeKey = shakeKey,
        )

        Spacer(Modifier.height(Spacing.xl))

        NumPad(
            onDigit = { digit ->
                if (input.length < MAX_INPUT_LEN) {
                    input += digit
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
            onBackspace = {
                if (input.isNotEmpty()) {
                    input = input.dropLast(1)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
        )

        Spacer(Modifier.height(Spacing.xl))

        Button(
            onClick = {
                val typed = input.toIntOrNull()
                attemptsOnProblem += 1
                if (typed == problem.result) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onResult(ChallengeResult.Success)
                } else {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (attemptsOnProblem >= 2) {
                        problem = generateProblem(challenge.difficulty)
                        attemptsOnProblem = 0
                    }
                    input = ""
                    shakeKey += 1
                }
            },
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentEmber,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = BgSurface,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            enabled = input.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text(
                text = "Bestätigen",
                style = Typography.label,
            )
        }
    }
}

/** Maximal eingebbare Ziffernanzahl. 7 reicht für HARD (zweistellig×dreistellig ⇒ max ~99×999 ≈ 99k → 5-stellig). */
private const val MAX_INPUT_LEN = 7

@Composable
private fun EquationBox(
    problem: MathProblem,
    input: String,
    shakeKey: Int,
) {
    var offsetX by remember { mutableStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = AppMotion.quick,
        label = "shake",
    )

    LaunchedEffect(shakeKey) {
        if (shakeKey == 0) return@LaunchedEffect
        offsetX = 24f
        delay(70)
        offsetX = -18f
        delay(70)
        offsetX = 10f
        delay(70)
        offsetX = 0f
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = animatedOffset },
    ) {
        Text(
            text = "${problem.display} =",
            style = Typography.math,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.md))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(BgSurface, RoundedCornerShape(16.dp))
                .border(1.dp, BorderSubtle, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = input.ifEmpty { "—" },
                style = Typography.math,
                color = if (input.isEmpty()) BorderSubtle else TextPrimary,
                modifier = Modifier
                    .padding(horizontal = Spacing.lg)
                    .alpha(if (input.isEmpty()) 0.5f else 1f),
            )
        }
    }
}
