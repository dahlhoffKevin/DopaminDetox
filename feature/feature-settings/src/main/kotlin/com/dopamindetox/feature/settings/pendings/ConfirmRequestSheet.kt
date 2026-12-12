package com.dopamindetox.feature.settings.pendings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.data.model.ChangeImpact
import com.dopamindetox.core.ui.theme.AccentDeep
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.AccentSage
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BgSurface
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextDisabled
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.cooldown.domain.ChangeRequest
import com.dopamindetox.feature.cooldown.domain.CooldownManager
import java.text.DateFormat
import java.util.Date

/**
 * Bottom-Sheet, das aufpoppt, wenn der User eine aufweichende Änderung
 * anstößt — z.B. eine App aus der Blockliste entfernt, die Difficulty senkt
 * oder die Grant-Dauer hochsetzt.
 *
 * Zweck: Bewusstheit + zweite Bestätigung, BEVOR die 24h Cooldown losticken.
 * Wenn der User hier "Antrag stellen" tappt, geht die Aktion in den
 * PendingChange-Topf und kommt frühestens nach 24h zur Anwendung.
 *
 * Stateless — die offene/geschlossene Logik kontrolliert der Aufrufer via
 * `pendingRequest`-Param (null = zu, sonst auf).
 *
 * @param pendingRequest Das beantragte Change-Objekt; null = Sheet zu.
 * @param onConfirm Wird mit dem [ChangeRequest] aufgerufen, wenn der User
 *   "Antrag stellen" tappt. Der Aufrufer ruft dann den [CooldownManager.request].
 * @param onDismiss Wird gerufen, wenn der User abbricht oder das Sheet
 *   per Swipe schließt.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmRequestSheet(
    pendingRequest: ChangeRequest?,
    onConfirm: (ChangeRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    if (pendingRequest == null) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgBase,
        contentColor = TextPrimary,
        scrimColor = BgBase.copy(alpha = 0.65f),
    ) {
        SheetBody(
            request = pendingRequest,
            onConfirm = { onConfirm(pendingRequest) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun SheetBody(
    request: ChangeRequest,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cooldownHours = when (request.impact) {
        ChangeImpact.CRITICAL -> CooldownManager.CRITICAL_COOLDOWN_MS / (60L * 60 * 1000)
        else -> CooldownManager.DEFAULT_COOLDOWN_MS / (60L * 60 * 1000)
    }
    val effectiveAt = System.currentTimeMillis() + when (request.impact) {
        ChangeImpact.CRITICAL -> CooldownManager.CRITICAL_COOLDOWN_MS
        else -> CooldownManager.DEFAULT_COOLDOWN_MS
    }
    val critical = request.impact == ChangeImpact.CRITICAL

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = Spacing.lg,
                vertical = Spacing.xl,
            ),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Text(
            text = if (critical) "Kritische Änderung" else "Aufweichende Änderung",
            style = Typography.label,
            color = if (critical) AccentEmber else AccentSage,
        )
        Text(
            text = request.describe(),
            style = Typography.headline,
            color = TextPrimary,
        )

        InfoCard(
            label = "Wartezeit",
            value = "${cooldownHours}h",
            accent = if (critical) AccentEmber else AccentDeep,
        )

        InfoCard(
            label = "Wirksam ab",
            value = formatAbsolute(effectiveAt),
            accent = AccentDeep,
        )

        Text(
            text = if (critical) {
                "Nach ${cooldownHours}h Wartezeit musst du die Änderung mit deiner " +
                    "Passphrase noch einmal bestätigen. Bis dahin kannst du den " +
                    "Antrag jederzeit abbrechen."
            } else {
                "Nach ${cooldownHours}h kannst du die Änderung mit deiner Passphrase " +
                    "bestätigen. Bis dahin kannst du den Antrag abbrechen."
            },
            style = Typography.body,
            color = TextSecondary,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
            ) {
                Text(text = "Doch nicht", style = Typography.body, color = TextSecondary)
            }
            Button(
                onClick = onConfirm,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentEmber,
                    contentColor = BgBase,
                    disabledContainerColor = BgSurface,
                    disabledContentColor = TextDisabled,
                ),
            ) {
                Text(text = "Antrag stellen", style = Typography.bodyL)
            }
        }
    }
}

@Composable
private fun InfoCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgElevated, shape)
            .border(1.dp, BorderSubtle, shape)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = Typography.label, color = TextSecondary)
        Box(modifier = Modifier.weight(1f))
        Text(text = value, style = Typography.title, color = accent)
    }
}

private fun formatAbsolute(millis: Long): String =
    DateFormat
        .getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(millis))
