package com.dopamindetox.feature.blocking.shield

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.ui.theme.AccentDeep
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgSleepBase
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.TextTertiary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.blocking.challenge.Challenge
import com.dopamindetox.feature.blocking.challenge.ChallengeHost
import com.dopamindetox.feature.blocking.challenge.ChallengeResult

/**
 * Der Shield-Screen — wichtigster Moment der App.
 *
 * Layout-Aufbau (von oben nach unten):
 *   1. Optional Mond-Glyph oben rechts wenn Sleep Mode aktiv (§6.8).
 *   2. "Kurze Pause." headline in Ember.
 *   3. Kontext-Subtext "bevor du Instagram öffnest".
 *   4. Die Challenge selbst (via [ChallengeHost], dispatched aus [Challenge]).
 *   5. "Schließen" unten als dezenter TextButton.
 *
 * Hintergrund wechselt im Sleep Mode auf [BgSleepBase] (kühlerer Blau-Stich).
 */
@Composable
fun ShieldScreen(
    blockedPackage: String,
    challenge: Challenge?,
    sleepActive: Boolean,
    onResult: (ChallengeResult) -> Unit,
    onAbandoned: () -> Unit,
) {
    val appLabel = remember(blockedPackage) { humanizePackage(blockedPackage) }
    val bgColor = if (sleepActive) BgSleepBase else BgBase

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .safeDrawingPadding()
            .padding(horizontal = Spacing.xl),
    ) {
        // Mond-Glyph als dezenter Indikator für Sleep Mode.
        if (sleepActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = Spacing.lg)
                    .size(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                MoonGlyph()
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {

            // ── Oben: Headline + Kontext ──────────────────────────────────
            Column(
                modifier = Modifier
                    .padding(top = Spacing.fourXl)
                    .padding(horizontal = Spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Kurze Pause.",
                    style = Typography.displayL,
                    color = AccentEmber,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = "bevor du $appLabel öffnest",
                    style = Typography.bodyL,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }

            // ── Mitte: Challenge (oder Spinner) ───────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.xl),
                contentAlignment = Alignment.Center,
            ) {
                if (challenge == null) {
                    CircularProgressIndicator(color = AccentEmber)
                } else {
                    ChallengeHost(
                        challenge = challenge,
                        onResult = onResult,
                    )
                }
            }

            // ── Unten: Notausgang ─────────────────────────────────────────
            Box(
                modifier = Modifier.padding(bottom = Spacing.xl),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(onClick = onAbandoned) {
                    Text(
                        text = "Schließen",
                        style = Typography.label,
                        color = TextTertiary,
                    )
                }
            }
        }
    }
}

/**
 * Kleiner Mond als Crescent: ein voller Kreis in zartem Deep-Blau, davor
 * derselbe Kreis in der Background-Farbe leicht versetzt — Resultat ist
 * die Sichelform. Bewusst minimalistisch, ohne Smiley oder Strahlen.
 */
@Composable
private fun MoonGlyph() {
    Canvas(modifier = Modifier.size(28.dp)) {
        val radius = size.minDimension / 2f
        drawCircle(
            color = AccentDeep.copy(alpha = 0.55f),
            radius = radius,
            center = Offset(size.width / 2f, size.height / 2f),
        )
        drawCircle(
            color = BgSleepBase,
            radius = radius * 0.85f,
            center = Offset(size.width / 2f - radius * 0.30f, size.height / 2f),
        )
    }
}

/**
 * Macht aus `com.instagram.android` ein lesbares "Instagram".
 *
 * Phase 1: einfaches Mapping. Phase 6 zieht den echten App-Namen via
 * PackageManager (kann teuer sein, daher cachen).
 */
private fun humanizePackage(pkg: String): String = when (pkg) {
    "com.instagram.android", "com.instagram.lite" -> "Instagram"
    "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> "TikTok"
    "com.reddit.frontpage" -> "Reddit"
    "com.google.android.youtube" -> "YouTube"
    "com.twitter.android" -> "X"
    "com.snapchat.android" -> "Snapchat"
    "com.facebook.katana", "com.facebook.lite" -> "Facebook"
    "com.pinterest" -> "Pinterest"
    "com.linkedin.android" -> "LinkedIn"
    else -> pkg.substringAfterLast('.')
        .replaceFirstChar { it.uppercase() }
}
