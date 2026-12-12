package com.dopamindetox.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Shape-Skala. Soft rounded überall — keine scharfen Ecken außer in
 * Mono-Bereichen (Mathe-Eingabe).
 */
object AppShapes {
    val xs = RoundedCornerShape(6.dp)
    val sm = RoundedCornerShape(12.dp)
    val md = RoundedCornerShape(16.dp)
    val lg = RoundedCornerShape(24.dp)
    val xl = RoundedCornerShape(32.dp)
    val pill = RoundedCornerShape(percent = 50)
}

/** Mapping in die Material 3 Shapes-Klasse. */
val DopaminDetoxShapes = Shapes(
    extraSmall = AppShapes.xs,
    small = AppShapes.sm,
    medium = AppShapes.md,
    large = AppShapes.lg,
    extraLarge = AppShapes.xl,
)
