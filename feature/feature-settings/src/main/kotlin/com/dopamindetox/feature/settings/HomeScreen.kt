package com.dopamindetox.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.lockdown.ProtectionManager
import com.dopamindetox.feature.settings.components.ScreenColumn
import com.dopamindetox.feature.settings.components.SectionHeader
import com.dopamindetox.feature.settings.components.SectionSpacer
import com.dopamindetox.feature.settings.components.SecondaryButton
import com.dopamindetox.feature.settings.components.SettingsCard
import com.dopamindetox.feature.settings.components.SettingsDivider
import com.dopamindetox.feature.settings.components.SettingsRow
import com.dopamindetox.feature.settings.components.SettingsToggleRow
import com.dopamindetox.feature.settings.components.StatusCard

@Composable
fun HomeScreen(
    state: ProtectionUiState,
    viewModel: ProtectionViewModel,
    onOpenDomains: () -> Unit,
    onOpenUrlPatterns: () -> Unit,
    onOpenEmergency: () -> Unit,
) {
    val settings = state.settings
    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { viewModel.onVpnPermissionResult() }

    ScreenColumn(title = "DopaminDetox") {
        ProtectionStatus(state)

        if (state.permissionMissing) {
            SecondaryButton("VPN-Erlaubnis erteilen") {
                viewModel.vpnPermissionIntent()?.let { vpnLauncher.launch(it) }
                    ?: viewModel.onVpnPermissionResult()
            }
        }
        if (settings.isPaused(state.nowMs)) {
            SecondaryButton("Pause jetzt beenden", onClick = viewModel::endPauseNow)
        }

        SectionSpacer()
        SectionHeader("Gesperrt")
        SettingsCard {
            SettingsRow(
                title = "Domains",
                subtitle = "${formatCount(state.baseDomainCount)} mitgeliefert, " +
                    "${settings.customBlockedDomains.size} eigene. Wirkt in allen Apps.",
                onClick = onOpenDomains,
            )
            SettingsDivider()
            SettingsRow(
                title = "Einzelne Seiten (Chrome)",
                subtitle = "${settings.blockedUrlPatterns.size} Einträge, z. B. reddit.com/r/…",
                onClick = onOpenUrlPatterns,
            )
        }

        SectionSpacer()
        SectionHeader("Suche & Video")
        SettingsCard {
            SettingsToggleRow(
                title = "SafeSearch erzwingen",
                subtitle = "Google, Bing, DuckDuckGo",
                checked = settings.safeSearchEnforced,
                onCheckedChange = { on ->
                    if (on) viewModel.enableSafeSearch() else viewModel.request(CodeAction.SafeSearchOff)
                },
            )
            SettingsDivider()
            SettingsToggleRow(
                title = "YouTube eingeschränkt",
                subtitle = "Eingeschränkter Modus (moderat), auch in der App",
                checked = settings.youtubeRestricted,
                onCheckedChange = { on ->
                    if (on) viewModel.enableYoutubeRestriction() else viewModel.request(CodeAction.YoutubeRestrictionOff)
                },
            )
        }

        SectionSpacer()
        SectionHeader("Android Auto")
        SettingsCard {
            SettingsToggleRow(
                title = "Filter während Android Auto pausieren",
                subtitle = "Nur einschalten, wenn Android Auto trotz Ausnahme nicht verbindet.",
                checked = settings.pauseDuringAndroidAuto,
                onCheckedChange = { on ->
                    if (on) viewModel.request(CodeAction.AndroidAutoPauseOn) else viewModel.disableAndroidAutoPause()
                },
            )
        }

        SectionSpacer()
        SectionHeader("Entwicklung")
        SettingsCard {
            SettingsToggleRow(
                title = "Entwicklermodus",
                subtitle = "Erlaubt ADB und Entwickleroptionen. Der Filter bleibt aktiv.",
                checked = settings.developerMode,
                onCheckedChange = { on ->
                    if (on) viewModel.request(CodeAction.DeveloperModeOn) else viewModel.disableDeveloperMode()
                },
            )
        }

        SectionSpacer()
        SectionHeader("Notfall")
        SettingsCard {
            SettingsRow(
                title = "Pausieren oder aufheben",
                subtitle = "${state.remainingCodes} Notfallcodes übrig",
                onClick = onOpenEmergency,
            )
        }
        Spacer(Modifier.height(Spacing.lg))
    }
}

@Composable
private fun ProtectionStatus(state: ProtectionUiState) {
    val settings = state.settings
    when {
        !state.isDeviceOwner -> StatusCard(
            "Device Owner fehlt",
            "Der Filter läuft, lässt sich aber umgehen. Device Owner per ADB neu setzen (siehe README).",
            ok = false,
        )
        settings.isPaused(state.nowMs) -> StatusCard(
            "Pausiert",
            "Noch ${formatRemaining(settings.pauseUntilEpochMs, state.nowMs)}, " +
                "danach ist der Filter automatisch wieder aktiv.",
            ok = false,
        )
        settings.pauseDuringAndroidAuto && !state.tunnelUp -> StatusCard(
            "Pausiert für Android Auto",
            "Der Filter startet wieder, sobald die Verbindung zum Auto endet.",
            ok = false,
        )
        state.permissionMissing || !state.tunnelUp -> StatusCard(
            "Filter startet …",
            "Falls das so bleibt: VPN-Erlaubnis erteilen oder die App neu öffnen.",
            ok = false,
        )
        else -> StatusCard(
            "Geschützt",
            "Filter aktiv, Umgehungswege gesperrt.",
            ok = true,
        )
    }
    if (state.testBuild) {
        Text(
            "Testmodus (Debug-Build): ADB und Zurücksetzen bleiben erlaubt.",
            style = Typography.caption,
            color = AccentEmber,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs),
        )
    }
    if (settings.isRemovalPending()) {
        Text(
            text = if (state.nowMs >= settings.removalEffectiveAtEpochMs) {
                "Aufhebung bestätigbar (unter Notfall)."
            } else {
                "Aufhebung beantragt, bestätigbar ab ${formatTime(settings.removalEffectiveAtEpochMs)}."
            },
            style = Typography.caption,
            color = AccentEmber,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs),
        )
    }
    if (state.remainingCodes in 1..LOW_CODES) {
        Text(
            "Nur noch ${state.remainingCodes} Notfallcodes. Unter Notfall kannst du neue erzeugen.",
            style = Typography.caption,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs),
        )
    }
}

private const val LOW_CODES = 3

private fun formatCount(n: Int): String =
    if (n == 0) "…" else "%,d".format(n).replace(',', '.')

/** Nur für die Anzeige; die eigentliche Prüfung macht der [ProtectionManager]. */
internal fun needsCode(addedAtMs: Long, nowMs: Long): Boolean =
    !ProtectionManager.isInUndoWindow(addedAtMs, nowMs)
