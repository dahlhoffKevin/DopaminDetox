package com.dopamindetox.feature.settings.blocklist

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dopamindetox.core.data.db.entity.BlockedAppEntity
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.TextTertiary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.cooldown.ui.reconfirm.openReConfirm
import com.dopamindetox.feature.settings.installedapps.InstalledApp
import com.dopamindetox.feature.settings.pendings.ConfirmRequestSheet
import com.dopamindetox.feature.settings.pendings.PendingChangesSection

/**
 * Editor für die Blocklist.
 *
 * Aufbau:
 *  - Header mit Zurück-Pfeil und Titel
 *  - Aktuell geblockte Apps (Card mit Entfernen-Buttons)
 *  - Suchfeld
 *  - Verfügbare Apps (LazyColumn, Tap = hinzufügen)
 *
 * Bewusst: kein Mehrfachselect, kein "alles auswählen". Jede
 * Blockierung soll eine kleine bewusste Geste sein.
 */
@Composable
fun BlocklistEditorScreen(
    onBack: () -> Unit,
    viewModel: BlocklistEditorViewModel = hiltViewModel(),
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
                .safeDrawingPadding(),
        ) {
            EditorHeader(onBack = onBack)

            // Pendings (z.B. "Instagram entsperren — in 18h") oben drüber,
            // damit der User direkt sieht, dass ein Antrag läuft, bevor er
            // einen zweiten stellt. Außerhalb der LazyColumn, weil deren
            // contentPadding die horizontalen Insets bereits beistellt — die
            // PendingChangesSection bringt ihre eigenen mit.
            PendingChangesSection(
                onReConfirm = { id -> context.openReConfirm(id) },
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    bottom = Spacing.threeXl,
                ),
            ) {
                item {
                    SectionLabel(text = "Geblockt")
                }
                if (state.blocked.isEmpty()) {
                    item { EmptyBlockedHint() }
                } else {
                    item {
                        BlockedAppsCard(
                            apps = state.blocked,
                            labelFor = viewModel::labelFor,
                            onRemove = viewModel::requestRemoveApp,
                        )
                    }
                }

                item { Spacer(Modifier.height(Spacing.xl)) }

                item {
                    SectionLabel(text = "Hinzufügen")
                }
                item {
                    SearchField(
                        value = state.query,
                        onChange = viewModel::setQuery,
                    )
                    Spacer(Modifier.height(Spacing.md))
                }

                if (state.isLoadingAvailable) {
                    item { LoadingHint() }
                } else if (state.filteredAvailable.isEmpty()) {
                    item { NoMatchesHint(query = state.query) }
                } else {
                    items(
                        items = state.filteredAvailable,
                        key = { it.packageName },
                    ) { app ->
                        AvailableAppRow(
                            app = app,
                            onAdd = { viewModel.addApp(app.packageName) },
                        )
                    }
                }
            }
        }

        // Stateless Sheet — Inhalt + Open-Zustand kommen aus dem ViewModel,
        // damit Konfig-Wechsel (Rotation, dark/light) den Sheet nicht zumacht.
        ConfirmRequestSheet(
            pendingRequest = pending,
            onConfirm = viewModel::confirmRequest,
            onDismiss = viewModel::dismissRequest,
        )
    }
}

@Composable
private fun EditorHeader(onBack: () -> Unit) {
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
            text = "Blocklist",
            style = Typography.display,
            color = TextPrimary,
            modifier = Modifier.padding(
                horizontal = Spacing.lg,
                vertical = Spacing.sm,
            ),
        )
        Spacer(Modifier.height(Spacing.md))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = Typography.label,
        color = TextTertiary,
        modifier = Modifier.padding(vertical = Spacing.md),
    )
}

@Composable
private fun BlockedAppsCard(
    apps: List<BlockedAppEntity>,
    labelFor: (String) -> String,
    onRemove: (String) -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(color = BgElevated, shape = shape)
            .border(width = 1.dp, color = BorderSubtle, shape = shape),
    ) {
        apps.forEachIndexed { index, app ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = Spacing.lg,
                        vertical = Spacing.md,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = labelFor(app.packageName),
                        style = Typography.body,
                        color = TextPrimary,
                    )
                    Text(
                        text = app.packageName,
                        style = Typography.caption,
                        color = TextTertiary,
                    )
                }
                TextButton(onClick = { onRemove(app.packageName) }) {
                    Text(
                        text = "Entfernen",
                        style = Typography.label,
                        color = AccentEmber,
                    )
                }
            }
            if (index != apps.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Spacing.lg)
                        .height(1.dp)
                        .background(BorderSubtle),
                )
            }
        }
    }
}

@Composable
private fun EmptyBlockedHint() {
    Text(
        text = "Noch keine App geblockt. Suche unten nach einer.",
        style = Typography.body,
        color = TextSecondary,
        modifier = Modifier.padding(vertical = Spacing.md),
    )
}

@Composable
private fun SearchField(
    value: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = {
            Text(
                text = "Suchen…",
                style = Typography.body,
                color = TextTertiary,
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedContainerColor = BgElevated,
            unfocusedContainerColor = BgElevated,
            cursorColor = AccentEmber,
            focusedBorderColor = AccentEmber,
            unfocusedBorderColor = BorderSubtle,
        ),
    )
}

@Composable
private fun LoadingHint() {
    Text(
        text = "Apps werden geladen…",
        style = Typography.body,
        color = TextSecondary,
        modifier = Modifier.padding(vertical = Spacing.md),
    )
}

@Composable
private fun NoMatchesHint(query: String) {
    val text = if (query.isBlank()) {
        "Keine weiteren installierten Apps gefunden."
    } else {
        "Nichts gefunden zu \"$query\"."
    }
    Text(
        text = text,
        style = Typography.body,
        color = TextSecondary,
        modifier = Modifier.padding(vertical = Spacing.md),
    )
}

@Composable
private fun AvailableAppRow(
    app: InstalledApp,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = Spacing.md)) {
            Text(
                text = app.label,
                style = Typography.body,
                color = TextPrimary,
            )
            Text(
                text = app.packageName,
                style = Typography.caption,
                color = TextTertiary,
            )
        }
        TextButton(onClick = onAdd) {
            Text(
                text = "Hinzufügen",
                style = Typography.label,
                color = AccentEmber,
            )
        }
    }
}
