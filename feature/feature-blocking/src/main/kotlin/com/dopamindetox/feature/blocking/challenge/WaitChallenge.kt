package com.dopamindetox.feature.blocking.challenge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.data.model.Difficulty
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography

/**
 * Reine Wartezeit gemäß DESIGN §7.4.
 *
 *  - EASY:   15s
 *  - MEDIUM: 30s
 *  - HARD:   60s
 *
 *  - Anzeige: nur ein langsam füllender Kreis, keine Zahlen.
 *  - Kein Skip — fertig wird er von alleine.
 */
@Composable
fun WaitChallengeView(
    challenge: Challenge.Wait,
    onResult: (ChallengeResult) -> Unit,
) {
    val totalMs = remember(challenge) { totalSeconds(challenge.difficulty) * 1000 }

    val progress = remember { Animatable(0f) }

    LaunchedEffect(challenge) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = totalMs, easing = LinearEasing),
        )
        onResult(ChallengeResult.Success)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "Einen Moment.",
            style = Typography.bodyL,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(Spacing.xl))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(RING_BOX_DP.dp),
        ) {
            ProgressRing(progress.value)
        }
    }
}

private const val RING_BOX_DP: Int = 200

@Composable
private fun ProgressRing(progress: Float) {
    Canvas(modifier = Modifier.size(RING_BOX_DP.dp)) {
        val strokeWidth = STROKE_PX
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        // Rückseite des Rings (dezent).
        drawArc(
            color = BorderSubtle,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokeWidth),
        )
        // Gefüllter Anteil.
        drawArc(
            color = AccentEmber,
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokeWidth),
        )
        // Innerer Schimmer.
        drawCircle(
            color = AccentEmber.copy(alpha = 0.08f * progress),
            radius = (size.minDimension / 2f) - strokeWidth,
            center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f),
        )
        // Cap, damit die Linie weicher endet.
        if (progress > 0f) {
            // (Cap wird durch StrokeCap.Round normalerweise gehandhabt; wir
            // halten es schlicht, weil das mit der Stroke-Default-API
            // konsistent bleibt.)
            @Suppress("UNUSED_VARIABLE")
            val _color = Color.Transparent
        }
    }
}

private const val STROKE_PX: Float = 12f

private fun totalSeconds(difficulty: Difficulty): Int = when (difficulty) {
    Difficulty.EASY -> 15
    Difficulty.MEDIUM -> 30
    Difficulty.HARD -> 60
}
