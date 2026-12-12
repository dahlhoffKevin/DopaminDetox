package com.dopamindetox.feature.settings.pendings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dopamindetox.core.data.model.ChangeImpact
import com.dopamindetox.core.ui.theme.AccentDeep
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.AccentSage
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.TextTertiary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.settings.components.SectionHeader
import com.dopamindetox.feature.settings.components.SectionSpacer
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Karten-Sektion oberhalb der eigentlichen Settings, die alle aktiven
 * Pendings anzeigt. Nur sichtbar, wenn mindestens ein Eintrag existiert
 * (sonst nimmt sie keinen Platz weg).
 *
 * Pro Eintrag:
 *  - Description ("Instagram aus der Blockliste entfernen" etc.)
 *  - Impact-Chip (Aufweichend / Kritisch)
 *  - Relative Zeit ("in 18h" / "fällig — tippe zum Bestätigen")
 *  - Tap auf den Eintrag, wenn fällig → Compose-Side ruft [onReConfirm],
 *    der die ReConfirmActivity öffnet (entweder via Notification-Tap-
 *    Equivalent oder direkt aus der Settings-UI).
 *  - "Abbrechen"-TextButton — Cancel ohne Passphrase, weil Cancel immer
 *    härter ist als Apply.
 *
 * Der Composable nutzt einen eigenen `hiltViewModel()`, damit er aus
 * verschiedenen Screens (Settings, Blocklist-Editor, …) genutzt werden
 * kann, ohne dass jeder umgebende ViewModel die Pending-Logik kennen muss.
 */
@Composable
fun PendingChangesSection(
    onReConfirm: (pendingId: Long) -> Unit,
    viewModel: PendingChangesViewModel = hiltViewModel(),
) {
    val rows by viewModel.uiState.collectAsStateWithLifecycle()
    if (rows.isEmpty()) return

    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(text = "Anstehende Änderungen")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            rows.forEach { row ->
                PendingCard(
                    row = row,
                    onTap = { onReConfirm(row.id) },
                    onCancel = { viewModel.cancel(row.id) },
                )
            }
        }
        SectionSpacer()
    }
}

@Composable
private fun PendingCard(
    row: PendingChangeRow,
    onTap: () -> Unit,
    onCancel: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val now = System.currentTimeMillis()
    val due = now >= row.effectiveAtMillis
    val accent = if (due) AccentEmber else AccentDeep

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgElevated, shape)
            .border(1.dp, BorderSubtle, shape)
            .clickable(enabled = due, onClick = onTap)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ImpactChip(impact = row.impact, modifier = Modifier.weight(1f, fill = false))
            Text(
                text = if (due) {
                    "Fällig — tippe zum Bestätigen"
                } else {
                    "In ${formatRelativeFuture(row.effectiveAtMillis - now)}"
                },
                style = Typography.label,
                color = accent,
                modifier = Modifier.padding(start = Spacing.md),
            )
        }
        Text(
            text = row.description,
            style = Typography.title,
            color = TextPrimary,
        )
        Text(
            text = "Wirksam ab ${formatAbsolute(row.effectiveAtMillis)}",
            style = Typography.caption,
            color = TextSecondary,
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f))
            Text(
                text = "Abbrechen",
                style = Typography.label,
                color = TextTertiary,
                modifier = Modifier
                    .clickable(onClick = onCancel)
                    .padding(vertical = Spacing.sm, horizontal = Spacing.md),
            )
        }
    }
}

@Composable
private fun ImpactChip(
    impact: ChangeImpact,
    modifier: Modifier = Modifier,
) {
    val (label, color) = when (impact) {
        ChangeImpact.SOFTENING -> "Aufweichend" to AccentSage
        ChangeImpact.CRITICAL -> "Kritisch" to AccentEmber
        // HARDENING sollte hier nie auftauchen, aber für Vollständigkeit:
        ChangeImpact.HARDENING -> "Verstärkend" to AccentDeep
    }
    Box(
        modifier = modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(horizontal = Spacing.md, vertical = 4.dp),
    ) {
        Text(text = label, style = Typography.label, color = color)
    }
}

/**
 * Relatives Format wie "18h 23m", "3d 4h" — bewusst grob, damit die UI
 * nicht wackelt durch Sekundenwechsel. Kein Recomposition-Trigger nötig,
 * weil die Pending-Liste wesentlich seltener ändert als 1/s.
 */
private fun formatRelativeFuture(deltaMillis: Long): String {
    if (deltaMillis <= 0) return "0m"
    val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(deltaMillis)
    val days = totalMinutes / (60 * 24)
    val hours = (totalMinutes / 60) % 24
    val minutes = totalMinutes % 60
    return when {
        days > 0 -> "${days}d ${hours}h"
        hours > 0 -> "${hours}h ${minutes}m"
        else -> "${minutes}m"
    }
}

private fun formatAbsolute(millis: Long): String =
    DateFormat
        .getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(millis))
