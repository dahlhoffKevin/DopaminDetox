package com.dopamindetox.feature.stats.journal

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.dopamindetox.core.data.db.entity.ReflectionEntity
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.TextTertiary
import com.dopamindetox.core.ui.theme.Typography
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Journal Mode — Liste aller Reflexionen mit Volltext-Suche.
 *
 * Layout:
 *   - Kopfbereich: Zurück + Titel
 *   - Such-Feld (leer = alle Einträge)
 *   - LazyColumn aus [ReflectionCard]s, neueste zuerst
 *   - Leer-Zustand mit weichem Hinweis
 *
 * Wir zeigen Datum, Prompt (kursiv), Response (Body). Tap auf Karte:
 * nichts (kein Detail-Screen in Phase 2B — Re-Lesen reicht).
 */
@Composable
fun JournalScreen(
    onBack: () -> Unit,
    viewModel: JournalViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
            .safeDrawingPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Header(onBack = onBack)
            SearchField(query = state.query, onChange = viewModel::onQueryChange)
            Spacer(Modifier.height(Spacing.md))

            if (state.entries.isEmpty() && !state.isLoading) {
                EmptyHint(hasQuery = state.query.isNotBlank())
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        bottom = Spacing.threeXl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    items(items = state.entries, key = { it.id }) { entry ->
                        ReflectionCard(entry)
                    }
                }
            }
        }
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
            text = "Journal",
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
private fun SearchField(
    query: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg),
        placeholder = {
            Text(
                text = "Suchen — Frage oder Antwort",
                style = Typography.body,
                color = TextTertiary,
            )
        },
        singleLine = true,
        textStyle = Typography.body,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedBorderColor = AccentEmber,
            unfocusedBorderColor = BorderSubtle,
            cursorColor = AccentEmber,
            focusedContainerColor = BgElevated,
            unfocusedContainerColor = BgElevated,
        ),
        shape = RoundedCornerShape(16.dp),
    )
}

@Composable
private fun ReflectionCard(entry: ReflectionEntity) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgElevated, shape)
            .border(1.dp, BorderSubtle, shape)
            .padding(Spacing.lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatDate(entry.timestamp),
                style = Typography.label,
                color = TextTertiary,
            )
            Text(
                text = entry.packageName.substringAfterLast('.'),
                style = Typography.label,
                color = TextTertiary,
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = entry.prompt,
            style = Typography.body,
            color = TextSecondary,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = entry.response,
            style = Typography.body,
            color = TextPrimary,
        )
    }
}

@Composable
private fun EmptyHint(hasQuery: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (hasQuery) {
                "Nichts gefunden zu deiner Suche."
            } else {
                "Noch keine Reflexionen. Bei aktivierter Reflection-Challenge " +
                    "landen sie hier."
            },
            style = Typography.body,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

private val dateFormat = SimpleDateFormat("EEE, dd. MMM yyyy · HH:mm", Locale.GERMAN)

private fun formatDate(timestamp: Long): String = dateFormat.format(Date(timestamp))
