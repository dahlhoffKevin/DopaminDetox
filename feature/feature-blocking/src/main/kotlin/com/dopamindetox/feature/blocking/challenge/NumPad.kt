package com.dopamindetox.feature.blocking.challenge

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BgSurface
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography

/**
 * Custom NumPad — bewusst KEIN System-Keyboard.
 *
 * Begründung: das System-Keyboard zeigt Auto-Vorschläge, kann durch andere
 * Apps oder Keyboards ersetzt sein, und passt visuell nicht zur ruhigen
 * Ästhetik des Shields. Außerdem hilft eine fokussierte Eingabefläche
 * dabei, das System-1-Reflex-Verhalten zu unterbrechen.
 *
 * Layout:
 *   1 2 3
 *   4 5 6
 *   7 8 9
 *     0 ⌫
 */
@Composable
fun NumPad(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = listOf(
        listOf(KeySpec.Digit('1'), KeySpec.Digit('2'), KeySpec.Digit('3')),
        listOf(KeySpec.Digit('4'), KeySpec.Digit('5'), KeySpec.Digit('6')),
        listOf(KeySpec.Digit('7'), KeySpec.Digit('8'), KeySpec.Digit('9')),
        listOf(KeySpec.Empty, KeySpec.Digit('0'), KeySpec.Backspace),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                row.forEach { key ->
                    KeyButton(
                        spec = key,
                        onDigit = onDigit,
                        onBackspace = onBackspace,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private sealed interface KeySpec {
    data class Digit(val char: Char) : KeySpec
    data object Backspace : KeySpec
    data object Empty : KeySpec
}

@Composable
private fun KeyButton(
    spec: KeySpec,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (spec) {
        is KeySpec.Empty -> {
            Box(modifier = modifier.aspectRatio(1.4f))
        }
        is KeySpec.Digit -> {
            KeyShell(modifier = modifier, onClick = { onDigit(spec.char) }) {
                Text(
                    text = spec.char.toString(),
                    style = Typography.title.copy(fontSize = Typography.headline.fontSize),
                    color = TextPrimary,
                )
            }
        }
        is KeySpec.Backspace -> {
            KeyShell(modifier = modifier, onClick = onBackspace, subtle = true) {
                Text(
                    text = "⌫",
                    style = Typography.title,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun KeyShell(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    subtle: Boolean = false,
    content: @Composable () -> Unit,
) {
    val bg = if (subtle) Color.Transparent else BgElevated
    Box(
        modifier = modifier
            .aspectRatio(1.4f)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (subtle) Color.Transparent else BorderSubtle,
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(Spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
