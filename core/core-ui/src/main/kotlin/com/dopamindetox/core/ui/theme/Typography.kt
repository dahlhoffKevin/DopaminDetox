package com.dopamindetox.core.ui.theme

import androidx.compose.material3.Typography as M3Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Drei Schriftfamilien mit klaren Rollen:
 *  - Inter (Sans, UI-Standard)
 *  - Fraunces (Serif, rituelle Momente — Shield, Onboarding)
 *  - Geist Mono (Code/Zahlen — Mathe-Challenge)
 *
 * In Phase 1 nutzen wir System-Fallbacks. Phase 6 lädt die echten Variable
 * Fonts via Compose-Downloadable-Google-Fonts (Provider-Setup mit Cert-Array)
 * oder als gebündelte OFL-Assets in `res/font/`. Die Type-Skala bleibt
 * identisch — nur die FontFamily-Konstanten unten werden ausgetauscht.
 */
private val InterFamily: FontFamily = FontFamily.SansSerif       // TODO Phase 6: Inter Variable
private val FrauncesFamily: FontFamily = FontFamily.Serif        // TODO Phase 6: Fraunces Variable
private val MonoFamily: FontFamily = FontFamily.Monospace        // TODO Phase 6: Geist Mono

/**
 * Custom Type-Skala. Wird im Code direkt referenziert (z.B.
 * `Typography.displayL`). Die Material-Typography unten ist ein Mapping,
 * damit MaterialTheme.typography auch funktioniert.
 */
object Typography {
    val displayL = TextStyle(
        fontFamily = FrauncesFamily,
        fontSize = 56.sp,
        lineHeight = 64.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.02).em,
    )

    val display = TextStyle(
        fontFamily = FrauncesFamily,
        fontSize = 44.sp,
        lineHeight = 52.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.015).em,
    )

    val headline = TextStyle(
        fontFamily = InterFamily,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.01).em,
    )

    val title = TextStyle(
        fontFamily = InterFamily,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.em,
    )

    val bodyL = TextStyle(
        fontFamily = InterFamily,
        fontSize = 17.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.em,
    )

    val body = TextStyle(
        fontFamily = InterFamily,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.em,
    )

    val label = TextStyle(
        fontFamily = InterFamily,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.04.em,
    )

    val caption = TextStyle(
        fontFamily = InterFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.02.em,
    )

    /** Spezial-Style: Mathe-Aufgabe im Shield. */
    val math = TextStyle(
        fontFamily = MonoFamily,
        fontSize = 44.sp,
        lineHeight = 52.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.01).em,
    )
}

/** Mapping in Material 3-Typography, damit MaterialTheme korrekt zieht. */
val DopaminDetoxMaterialTypography = M3Typography(
    displayLarge = Typography.displayL,
    displayMedium = Typography.display,
    displaySmall = Typography.headline,
    headlineLarge = Typography.headline,
    headlineMedium = Typography.title,
    headlineSmall = Typography.title,
    titleLarge = Typography.title,
    titleMedium = Typography.bodyL,
    titleSmall = Typography.body,
    bodyLarge = Typography.bodyL,
    bodyMedium = Typography.body,
    bodySmall = Typography.caption,
    labelLarge = Typography.label,
    labelMedium = Typography.label,
    labelSmall = Typography.caption,
)
