package com.dopamindetox.feature.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgElevated
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.TextTertiary
import com.dopamindetox.core.ui.theme.Typography

/**
 * Wiederverwendbare Bausteine für die Settings-Screens.
 *
 * Bewusst klein gehalten: SectionHeader, SettingsRow (mit/ohne Switch),
 * SettingsCard. Die Komponenten leben hier, weil sie spezifisch für
 * Settings-Layouts sind — sollten weitere Features sie brauchen, ziehen
 * wir sie in core-ui hoch.
 */

@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        style = Typography.label,
        color = TextTertiary,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
    )
}

/**
 * Karten-Container. Sammelt eine Reihe von Settings-Zeilen zu einer
 * visuell zusammengehörigen Gruppe.
 */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg)
            .background(color = BgElevated, shape = shape)
            .border(width = 1.dp, color = BorderSubtle, shape = shape),
    ) {
        content()
    }
}

/**
 * Zeile mit Titel, optionalem Untertitel und einer trailing Composable
 * (Switch, Wert-Anzeige, Chevron, etc.).
 */
@Composable
fun SettingsRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableModifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = Typography.body,
                color = TextPrimary,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = Typography.caption,
                    color = TextSecondary,
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * Zeile mit einem Material-Switch — die häufigste Settings-Variante.
 */
@Composable
fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BgBase,
                    checkedTrackColor = AccentEmber,
                    checkedBorderColor = AccentEmber,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = BgBase,
                    uncheckedBorderColor = BorderSubtle,
                ),
            )
        },
    )
}

@Composable
fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg)
            .height(1.dp)
            .background(BorderSubtle),
    )
}

@Composable
fun SectionSpacer() {
    Spacer(Modifier.height(Spacing.lg))
}
