package com.dopamindetox.feature.blocking.challenge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography

/**
 * Atem-Challenge gemäß DESIGN §7.2.
 *
 *  - EASY:   60s  Box-Breathing 4-4-4-4 (2 Zyklen)
 *  - MEDIUM: 90s  Box-Breathing 4-4-4-4 (3 Zyklen)  // 16s × ~5.6 — wir gehen 6 Phasen × 15s = 90s? — siehe unten
 *  - HARD:  120s  4-7-8 (3 Zyklen × ~19s ≈ 57s)    // 4-7-8-7 ergibt 26s/Zyklus, 3 Zyklen ≈ 78s
 *
 * Wir bilden Schemas pragmatisch ab: ein Schema ist eine Sequenz aus
 * (Label, Dauer-in-Sekunden). Die Sequenz wird so oft wiederholt, dass die
 * Gesamtdauer der Schwierigkeit erreicht ist. Letzte Phase wird ggf.
 * angeschnitten (egal — der User sieht keine Restzeit-Anzeige).
 *
 *  - Kein Skip-Button (DESIGN §7.2).
 *  - Keine Zeitanzeige (würde drängeln).
 *  - Subtiles Audio ist Phase-3-Material (audioEnabled-Flag liegt schon vor,
 *    wird hier ignoriert — wir wollen erst die Audio-Pipeline bauen).
 */
@Composable
fun BreathingChallengeView(
    challenge: Challenge.Breathing,
    onResult: (ChallengeResult) -> Unit,
) {
    val schedule = remember(challenge) { scheduleFor(challenge.difficulty) }
    val totalSeconds = remember(challenge) { totalSeconds(challenge.difficulty) }

    // Aktuelle Phase im Plan. -1 = noch nicht gestartet.
    var phaseIndex by remember(challenge) { mutableStateOf(0) }

    // Aktuelle Phase als Snapshot — driver für das animierte Visual.
    val phase = remember(phaseIndex, schedule) {
        schedule[phaseIndex % schedule.size]
    }

    // Skala für den Kreis. 0.55 = Einatmen-Start, 1.0 = voll.
    val animatable = remember { Animatable(SCALE_MIN) }

    // Phasen-Loop: jede Phase animiert die Skala vom Start- zum Ziel-Wert
    // mit linearer Kurve über phase.seconds. Nach Erreichen: nächste Phase.
    LaunchedEffect(challenge) {
        var elapsed = 0
        var idx = 0
        while (elapsed < totalSeconds) {
            val current = schedule[idx % schedule.size]
            phaseIndex = idx
            animatable.animateTo(
                targetValue = current.target,
                animationSpec = tween(
                    durationMillis = current.seconds * 1000,
                    easing = LinearEasing,
                ),
            )
            elapsed += current.seconds
            idx += 1
        }
        onResult(ChallengeResult.Success)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = phase.label,
            style = Typography.bodyL,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(Spacing.xl))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(CIRCLE_BOX_DP.dp),
        ) {
            // Sanft pulsierender Kreis. Skala wird animiert, der Canvas
            // zeichnet einen ausgefüllten Kreis in Ember mit ~35% Alpha.
            BreathingCircle(scale = animatable.value)
        }
    }
}

private const val CIRCLE_BOX_DP: Int = 240
private const val SCALE_MIN: Float = 0.55f
private const val SCALE_MAX: Float = 1.0f

@Composable
private fun BreathingCircle(scale: Float) {
    // animateFloatAsState ist hier nicht nötig — wir nutzen den Wert aus
    // Animatable direkt. Aber wir routen ihn nochmal durch, damit kleine
    // Reactor-Loops abgefangen werden.
    val s by animateFloatAsState(targetValue = scale, label = "breath-scale")
    Canvas(modifier = Modifier.size(CIRCLE_BOX_DP.dp)) {
        val radius = (size.minDimension / 2f) * s
        drawCircle(
            color = AccentEmber.copy(alpha = 0.35f),
            radius = radius,
            center = Offset(size.width / 2f, size.height / 2f),
        )
        // Innerer kontrastreicher Kern für visuelle Tiefe.
        drawCircle(
            color = AccentEmber.copy(alpha = 0.55f),
            radius = radius * 0.55f,
            center = Offset(size.width / 2f, size.height / 2f),
        )
        // Optional dezenter Rand, damit der Kreis nicht in BgBase verschwimmt.
        drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = radius,
            center = Offset(size.width / 2f, size.height / 2f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f),
        )
    }
}

/**
 * Eine Phase im Atem-Schema: Label, Dauer in Sekunden, Ziel-Skala
 * für den Kreis (Einatmen → voll, Halten → bleibt, Ausatmen → klein,
 * Pause → bleibt).
 */
private data class BreathPhase(
    val label: String,
    val seconds: Int,
    val target: Float,
)

private fun scheduleFor(difficulty: Difficulty): List<BreathPhase> = when (difficulty) {
    // Box-Breathing 4-4-4-4
    Difficulty.EASY, Difficulty.MEDIUM -> listOf(
        BreathPhase("Einatmen", 4, SCALE_MAX),
        BreathPhase("Halten", 4, SCALE_MAX),
        BreathPhase("Ausatmen", 4, SCALE_MIN),
        BreathPhase("Halten", 4, SCALE_MIN),
    )
    // 4-7-8 (Dr. Andrew Weil) — Pause am Ende ausgelassen, der ist nicht Standard
    Difficulty.HARD -> listOf(
        BreathPhase("Einatmen", 4, SCALE_MAX),
        BreathPhase("Halten", 7, SCALE_MAX),
        BreathPhase("Ausatmen", 8, SCALE_MIN),
    )
}

private fun totalSeconds(difficulty: Difficulty): Int = when (difficulty) {
    Difficulty.EASY -> 60
    Difficulty.MEDIUM -> 90
    Difficulty.HARD -> 120
}
