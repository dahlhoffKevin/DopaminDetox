package com.dopamindetox.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * Root-Theme der App. Wickelt MaterialTheme mit unseren Tokens.
 *
 * Es gibt nur Dark Mode — Hellmodus ist bewusst nicht vorgesehen
 * (siehe DESIGN.md §3.1).
 */
@Composable
fun DopaminDetoxTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DopaminDetoxColorScheme,
        typography = DopaminDetoxMaterialTypography,
        shapes = DopaminDetoxShapes,
        content = content,
    )
}
