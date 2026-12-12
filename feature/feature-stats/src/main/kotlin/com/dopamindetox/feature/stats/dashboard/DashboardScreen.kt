package com.dopamindetox.feature.stats.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.AccentSage
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.TextTertiary
import com.dopamindetox.core.ui.theme.Typography

/**
 * Dashboard. Im Zentrum: die ehrliche Wochen-Statistik.
 *
 * Visuell:
 *   - Großer Hero-Block: "X Pausen diese Woche" + Sub-Text mit Aufschlüsselung
 *   - Liste pro App (Top-3+) — nur sichtbar, wenn Daten da sind
 *   - Link zum Journal Mode
 *
 * Wir nutzen *keine* prozentualen Erfolgsquoten, keine Streaks. Pure Zahlen,
 * pure Sprache. Der User soll nicht zu mehr "Performance" getrieben werden.
 */
@Composable
fun DashboardScreen(
    onOpenJournal: () -> Unit,
    onBack: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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
                .padding(bottom = Spacing.threeXl),
        ) {
            Header(onBack = onBack)

            HeroStat(
                total = state.totalLastWeek,
                cancelled = state.cancelledLastWeek,
                solved = state.solvedLastWeek,
            )

            if (state.byApp.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xl))
                Text(
                    text = "Nach App",
                    style = Typography.label,
                    color = TextTertiary,
                    modifier = Modifier.padding(horizontal = Spacing.lg),
                )
                Spacer(Modifier.height(Spacing.md))
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    state.byApp.take(MAX_APPS_SHOWN).forEach { app ->
                        AppBreakdownRow(app)
                    }
                }
            }

            Spacer(Modifier.height(Spacing.xl))
            TextButton(
                onClick = onOpenJournal,
                contentPadding = PaddingValues(
                    horizontal = Spacing.lg,
                    vertical = Spacing.md,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Journal öffnen",
                    style = Typography.label,
                    color = AccentEmber,
                )
            }
        }
    }
}

private const val MAX_APPS_SHOWN: Int = 5

@Composable
private fun Header(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TextButton(
            onClick = onBack,
            contentPadding = PaddingValues(
                horizontal = Spacing.lg,
                vertical = Spacing.sm,
            ),
        ) {
            Text(
                text = "‹ Zurück",
                style = Typography.label,
                color = TextSecondary,
            )
        }
        Text(
            text = "Diese Woche",
            style = Typography.display,
            color = TextPrimary,
            modifier = Modifier.padding(
                horizontal = Spacing.lg,
                vertical = Spacing.sm,
            ),
        )
        Spacer(Modifier.height(Spacing.lg))
    }
}

@Composable
private fun HeroStat(total: Int, cancelled: Int, solved: Int) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg)
            .background(BgElevated, shape)
            .border(1.dp, BorderSubtle, shape)
            .padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "$total",
            style = Typography.displayL,
            color = AccentEmber,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = if (total == 1) "Pause diese Woche" else "Pausen diese Woche",
            style = Typography.body,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        if (total > 0) {
            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                BreakdownChip(label = "nüchtern", value = cancelled, accent = AccentSage)
                BreakdownChip(label = "durchgelöst", value = solved, accent = AccentEmber)
            }
        }
    }
}

@Composable
private fun BreakdownChip(label: String, value: Int, accent: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$value",
            style = Typography.display,
            color = accent,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = label,
            style = Typography.label,
            color = TextTertiary,
        )
    }
}

@Composable
private fun AppBreakdownRow(app: AppBreakdown) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = app.packageName.substringAfterLast('.'),
            style = Typography.body,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${app.cancelled} / ${app.total}",
            style = Typography.body,
            color = TextSecondary,
        )
    }
}
