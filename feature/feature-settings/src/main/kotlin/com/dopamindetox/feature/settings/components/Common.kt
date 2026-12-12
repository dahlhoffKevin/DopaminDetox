package com.dopamindetox.feature.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.AccentSage
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.settings.CodeDialogState

/** Scrollbarer Bildschirm mit Titel und optionalem Zurück-Button. */
@Composable
fun ScreenColumn(
    title: String,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Spacing.threeXl),
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack, modifier = Modifier.padding(start = Spacing.sm, top = Spacing.sm)) {
                Text("← Zurück", style = Typography.label, color = TextSecondary)
            }
        } else {
            Spacer(Modifier.height(Spacing.xl))
        }
        Text(
            text = title,
            style = Typography.headline,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md),
        )
        content()
    }
}

/** Fließtext mit Standard-Einzug. */
@Composable
fun BodyText(text: String, color: Color = TextSecondary) {
    Text(
        text = text,
        style = Typography.body,
        color = color,
        modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs),
    )
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        colors = ButtonDefaults.buttonColors(containerColor = AccentEmber, contentColor = BgBase),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.xs)
            .height(52.dp),
    ) {
        Text(text, style = Typography.label)
    }
}

@Composable
fun SecondaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.xs)
            .height(52.dp),
    ) {
        Text(text, style = Typography.label, color = TextPrimary)
    }
}

/** Farbige Statuskarte (grün = ok, orange = Achtung). */
@Composable
fun StatusCard(title: String, detail: String, ok: Boolean) {
    val shape = RoundedCornerShape(20.dp)
    val accent = if (ok) AccentSage else AccentEmber
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
            .background(BgElevated, shape)
            .border(1.dp, accent.copy(alpha = 0.5f), shape)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(title, style = Typography.title, color = accent)
        Text(detail, style = Typography.body, color = TextSecondary)
    }
}

/** Die Notfallcodes groß und gut abschreibbar. */
@Composable
fun CodeList(codes: List<String>) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .background(BgElevated, shape)
            .border(1.dp, BorderSubtle, shape)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        codes.forEachIndexed { index, code ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}.".padStart(3), style = Typography.body, color = TextSecondary)
                Spacer(Modifier.padding(horizontal = Spacing.sm))
                Text(code, style = Typography.title.copy(fontFamily = Typography.math.fontFamily), color = TextPrimary)
            }
        }
    }
}

/** Dialog zur Eingabe eines Notfallcodes. */
@Composable
fun CodeEntryDialog(
    state: CodeDialogState,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var code by remember(state.action) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgElevated,
        title = { Text(state.action.title, style = Typography.title, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(state.action.explanation, style = Typography.body, color = TextSecondary)
                Text(
                    "Dafür brauchst du einen Notfallcode deiner Vertrauensperson. Jeder Code gilt nur einmal.",
                    style = Typography.caption,
                    color = TextSecondary,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.take(20) },
                    singleLine = true,
                    label = { Text("Notfallcode") },
                    placeholder = { Text("XXXX-XXXX-XXXX") },
                    isError = state.error != null,
                    supportingText = if (state.error != null) {
                        { Text(state.error) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (code.isNotBlank()) onSubmit(code) }),
                    enabled = !state.busy,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(code) }, enabled = !state.busy && code.isNotBlank()) {
                Text("Bestätigen", color = AccentEmber)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.busy) {
                Text("Abbrechen", color = TextSecondary)
            }
        },
    )
}
