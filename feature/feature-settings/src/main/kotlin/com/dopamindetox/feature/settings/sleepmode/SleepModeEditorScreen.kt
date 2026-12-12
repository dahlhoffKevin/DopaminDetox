package com.dopamindetox.feature.settings.sleepmode

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dopamindetox.core.ui.theme.AccentDeep
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.cooldown.ui.reconfirm.openReConfirm
import com.dopamindetox.feature.settings.components.SectionHeader
import com.dopamindetox.feature.settings.components.SectionSpacer
import com.dopamindetox.feature.settings.components.SettingsCard
import com.dopamindetox.feature.settings.components.SettingsDivider
import com.dopamindetox.feature.settings.components.SettingsRow
import com.dopamindetox.feature.settings.components.SettingsToggleRow
import com.dopamindetox.feature.settings.pendings.ConfirmRequestSheet
import com.dopamindetox.feature.settings.pendings.PendingChangesSection

/**
 * Editor für den Sleep Mode.
 *
 * Layout:
 *   - "Sleep Mode" Headline + erklärender Banner
 *   - Toggle "Aktivieren"
 *   - Startzeit + Endzeit (jeweils TimePickerDialog beim Tap)
 *   - Hinweis-Banner bei Über-Mitternacht-Fenster
 *
 * Cooldown-Pfad (DESIGN §6.5): Phase 3. Bis dahin sofortig wirksam, mit
 * sichtbarem Hinweistext, dass das später anders wird.
 */
@Composable
fun SleepModeEditorScreen(
    onBack: () -> Unit,
    viewModel: SleepModeEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pending by viewModel.pendingRequest.collectAsStateWithLifecycle()
    val context = LocalContext.current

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

            PendingChangesSection(
                onReConfirm = { id -> context.openReConfirm(id) },
            )

            InfoBanner(text = if (state.enabled) {
                "Sleep Mode ist aktiv im Fenster ${state.windowLabel}.\n" +
                    "Challenges sind in dieser Zeit härter, Grant-Dauer ist kürzer."
            } else {
                "Sleep Mode ist deaktiviert. In den späten Stunden gilt " +
                    "der normale Block."
            })

            SectionSpacer()

            SectionHeader(text = "Fenster")
            SettingsCard {
                SettingsToggleRow(
                    title = "Sleep Mode aktivieren",
                    subtitle = "Schaltet die Abendhärtung an oder aus.",
                    checked = state.enabled,
                    onCheckedChange = viewModel::setEnabled,
                )
                SettingsDivider()
                SettingsRow(
                    title = "Start",
                    subtitle = "Ab wann Sleep Mode greift.",
                    onClick = {
                        showTimePicker(
                            context = context,
                            initialMinutes = state.startMinutes,
                            onPicked = viewModel::setStart,
                        )
                    },
                    trailing = {
                        Text(
                            text = SleepModeUiState.formatMinutes(state.startMinutes),
                            style = Typography.body,
                            color = AccentEmber,
                        )
                    },
                )
                SettingsDivider()
                SettingsRow(
                    title = "Ende",
                    subtitle = "Bis wann Sleep Mode greift.",
                    onClick = {
                        showTimePicker(
                            context = context,
                            initialMinutes = state.endMinutes,
                            onPicked = viewModel::setEnd,
                        )
                    },
                    trailing = {
                        Text(
                            text = SleepModeUiState.formatMinutes(state.endMinutes),
                            style = Typography.body,
                            color = AccentEmber,
                        )
                    },
                )
            }

            if (state.wrapsMidnight) {
                SectionSpacer()
                InfoBanner(
                    text = "Das Fenster geht über Mitternacht — Sleep Mode " +
                        "ist von ${SleepModeUiState.formatMinutes(state.startMinutes)} " +
                        "bis ${SleepModeUiState.formatMinutes(state.endMinutes)} " +
                        "am nächsten Tag aktiv.",
                )
            }

            SectionSpacer()

            InfoBanner(
                text = "Aufweichende Änderungen (kleineres Fenster) brauchen " +
                    "24h Cooldown. Sleep Mode komplett ausschalten — 48h.",
                accent = false,
            )
        }

        ConfirmRequestSheet(
            pendingRequest = pending,
            onConfirm = viewModel::confirmRequest,
            onDismiss = viewModel::dismissRequest,
        )
    }
}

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
            text = "Sleep Mode",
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
private fun InfoBanner(text: String, accent: Boolean = true) {
    val borderColor = if (accent) AccentDeep else BorderSubtle
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg)
            .background(
                color = if (accent) AccentDeep.copy(alpha = 0.10f) else BgBase,
                shape = RoundedCornerShape(16.dp),
            )
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(Spacing.lg),
    ) {
        Text(
            text = text,
            style = Typography.body,
            color = if (accent) TextPrimary else TextSecondary,
        )
    }
}

/**
 * System-TimePickerDialog. Material3 hat seit kurzem eine eigene
 * TimePicker-Composable, die ist aber experimentell und ihr Look passt
 * nicht zur Friction-Ästhetik (zu verspielt). Wir nehmen den System-Dialog —
 * funktional, vertraut, kein Eigenbau-State-Management.
 */
private fun showTimePicker(
    context: android.content.Context,
    initialMinutes: Int,
    onPicked: (hour: Int, minute: Int) -> Unit,
) {
    val initialH = initialMinutes / 60
    val initialM = initialMinutes % 60
    TimePickerDialog(
        context,
        { _, hour, minute -> onPicked(hour, minute) },
        initialH,
        initialM,
        true, // 24-Stunden-Format
    ).show()
}
