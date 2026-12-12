package com.dopamindetox.feature.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.settings.components.BodyText
import com.dopamindetox.feature.settings.components.ScreenColumn
import com.dopamindetox.feature.settings.components.SectionHeader
import com.dopamindetox.feature.settings.components.SettingsCard
import com.dopamindetox.feature.settings.components.SettingsDivider
import com.dopamindetox.feature.settings.components.SettingsRow

enum class BlocklistKind { DOMAINS, URL_PATTERNS }

/**
 * Eigene Sperrliste bearbeiten. Hinzufügen geht immer sofort; Entfernen
 * in den ersten 10 Minuten ohne Code (Tippfehler), danach mit Notfallcode.
 */
@Composable
fun BlocklistScreen(
    kind: BlocklistKind,
    state: ProtectionUiState,
    viewModel: ProtectionViewModel,
    onBack: () -> Unit,
) {
    val entries = when (kind) {
        BlocklistKind.DOMAINS -> state.settings.customBlockedDomains
        BlocklistKind.URL_PATTERNS -> state.settings.blockedUrlPatterns
    }.entries.sortedByDescending { it.value }

    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        val ok = when (kind) {
            BlocklistKind.DOMAINS -> viewModel.addDomain(input)
            BlocklistKind.URL_PATTERNS -> viewModel.addUrlPattern(input)
        }
        if (ok) {
            input = ""
            error = null
        } else {
            error = when (kind) {
                BlocklistKind.DOMAINS -> "Keine gültige Domain, z. B. beispiel.de"
                BlocklistKind.URL_PATTERNS -> "Kein gültiges Muster, z. B. reddit.com/r/beispiel"
            }
        }
    }

    ScreenColumn(
        title = if (kind == BlocklistKind.DOMAINS) "Gesperrte Domains" else "Gesperrte Seiten",
        onBack = onBack,
    ) {
        BodyText(
            when (kind) {
                BlocklistKind.DOMAINS ->
                    "Gilt für das ganze Handy, inklusive aller Subdomains. Die mitgelieferte " +
                        "Liste mit ${state.baseDomainCount} Erwachsenen-Seiten ist immer aktiv."
                BlocklistKind.URL_PATTERNS ->
                    "Sperrt einzelne Seiten oder Pfade in Chrome, z. B. reddit.com/r/xyz oder " +
                        "x.com/search. Andere Browser sperrst du in Brick. Wirksamkeit prüfen: " +
                        "chrome://policy in Chrome öffnen."
            },
        )

        val currentError = error
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it; error = null },
                singleLine = true,
                label = { Text(if (kind == BlocklistKind.DOMAINS) "Domain" else "Seite oder Pfad") },
                isError = currentError != null,
                supportingText = currentError?.let { message -> @Composable { Text(message) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { submit() }, enabled = input.isNotBlank()) {
                Text("Sperren", color = AccentEmber)
            }
        }

        SectionHeader("Eigene Einträge")
        if (entries.isEmpty()) {
            BodyText("Noch keine.")
        } else {
            SettingsCard {
                entries.forEachIndexed { index, (value, addedAt) ->
                    if (index > 0) SettingsDivider()
                    val codeNeeded = needsCode(addedAt, state.nowMs)
                    SettingsRow(
                        title = value,
                        subtitle = if (codeNeeded) null else "Gerade hinzugefügt, noch ohne Code entfernbar",
                        trailing = {
                            TextButton(onClick = {
                                viewModel.request(
                                    when (kind) {
                                        BlocklistKind.DOMAINS -> CodeAction.RemoveDomain(value)
                                        BlocklistKind.URL_PATTERNS -> CodeAction.RemoveUrlPattern(value)
                                    },
                                )
                            }) {
                                Text(if (codeNeeded) "Entsperren…" else "Entfernen", color = TextSecondary)
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        Text(
            "Entsperren braucht einen Notfallcode, außer in den ersten 10 Minuten nach dem Hinzufügen.",
            style = Typography.caption,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = Spacing.xl),
        )
    }
}
