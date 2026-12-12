package com.dopamindetox.core.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * Bewegungs-Tokens — Spring-basiert (Material 3 Expressive Idiom).
 *
 * Choreographie-Regeln:
 *   - Shield-Reveal: `emphasized` mit leichtem Overshoot
 *   - Standard-Interaktionen: `standard`
 *   - Tap-Feedback: `quick`
 *   - Atemübung, Onboarding-Reveals: `ritual` (langsam, sehr ruhig)
 *
 * Niemals zwei große Animationen gleichzeitig — eine nach der anderen.
 */
object AppMotion {

    val quick: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessHigh,
        dampingRatio = Spring.DampingRatioLowBouncy,
    )

    val standard: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessMediumLow,
        dampingRatio = Spring.DampingRatioLowBouncy,
    )

    val emphasized: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessLow,
        dampingRatio = Spring.DampingRatioMediumBouncy,
    )

    val ritual: SpringSpec<Float> = spring(
        stiffness = Spring.StiffnessVeryLow,
        dampingRatio = Spring.DampingRatioNoBouncy,
    )
}
