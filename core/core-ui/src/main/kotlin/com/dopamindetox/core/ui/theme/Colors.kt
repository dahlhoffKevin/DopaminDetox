package com.dopamindetox.core.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * "Twilight & Ember" — die App-Palette.
 *
 * Dark-First. Pure Schwarz und pure Weiß werden bewusst vermieden, weil sie
 * klinisch wirken. Akzente sparsam: ein warmes Ember als Hauptakzent,
 * ein gedeckter Sage-Ton für Bestätigung, ein tiefes Blau-Indigo für
 * informierende Zustände. Kein Rot — wir wollen keine Angst triggern.
 */

// ── Hintergründe ─────────────────────────────────────────────────────────────
val BgBase = Color(0xFF0B0C0F)        // App-Hintergrund, Shield
val BgElevated = Color(0xFF14161B)    // Karten, Sheets, Listen-Items
val BgSurface = Color(0xFF1C1F26)     // Inputs, Buttons, Chips
val BgOverlay = Color(0xD9080911)     // Modal-Scrim (rgb 8,9,11 @ 85%)

// ── Sleep-Mode-Hintergrund (Section 6.8) ─────────────────────────────────────
val BgSleepBase = Color(0xFF0F1015)   // gleicher Helligkeitsgrad, leichter Blau-Stich

// ── Rahmen ───────────────────────────────────────────────────────────────────
val BorderSubtle = Color(0xFF25282F)
val BorderEmphasis = Color(0xFF3B3F48)

// ── Text ─────────────────────────────────────────────────────────────────────
val TextPrimary = Color(0xFFF2EFEA)   // Warm-Off-White, niemals #FFF
val TextSecondary = Color(0xFFA19C94)
val TextTertiary = Color(0xFF6B665F)
val TextDisabled = Color(0xFF3A3833)

// ── Akzente ──────────────────────────────────────────────────────────────────
val AccentEmber = Color(0xFFE89070)
val AccentEmberSoft = Color(0x1FE89070)   // 12% Alpha über bg
val AccentSage = Color(0xFF8FB39B)
val AccentSageSoft = Color(0x1A8FB39B)    // 10% Alpha
val AccentDeep = Color(0xFF5870A8)

/**
 * Material 3 ColorScheme-Mapping.
 *
 * Wir nutzen Material primär als API-Brücke (Buttons, Surfaces etc. greifen
 * automatisch hier rein). Die semantischen Rollen sind so gewählt, dass die
 * App nirgends unbeabsichtigt grell wird.
 */
val DopaminDetoxColorScheme = darkColorScheme(
    primary = AccentEmber,
    onPrimary = BgBase,
    primaryContainer = AccentEmberSoft,
    onPrimaryContainer = AccentEmber,

    secondary = AccentSage,
    onSecondary = BgBase,
    secondaryContainer = AccentSageSoft,
    onSecondaryContainer = AccentSage,

    tertiary = AccentDeep,
    onTertiary = TextPrimary,

    background = BgBase,
    onBackground = TextPrimary,

    surface = BgElevated,
    onSurface = TextPrimary,
    surfaceVariant = BgSurface,
    onSurfaceVariant = TextSecondary,

    surfaceContainerLowest = BgBase,
    surfaceContainerLow = BgElevated,
    surfaceContainer = BgElevated,
    surfaceContainerHigh = BgSurface,
    surfaceContainerHighest = BgSurface,

    outline = BorderSubtle,
    outlineVariant = BorderEmphasis,

    // Wir nutzen *keine* roten Error-Töne — das würde Scham/Verbot triggern.
    // Stattdessen wird Ember in seiner abgedunkelten Form genutzt.
    error = AccentEmber,
    onError = BgBase,
    errorContainer = AccentEmberSoft,
    onErrorContainer = AccentEmber,

    scrim = BgOverlay,
)
