package com.dopamindetox.feature.blocking.vpn

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dopamindetox.core.ui.theme.AccentEmber
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BorderSubtle
import com.dopamindetox.core.ui.theme.DopaminDetoxTheme
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextPrimary
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography

/**
 * Phase-4e-VPN-Settings-Hijack — Vollbild-Aufklärungsschirm, strukturell
 * identisch zu [com.dopamindetox.feature.blocking.accessibility.AccessibilitySettingsHijackActivity].
 *
 * Wird von [com.dopamindetox.feature.blocking.AppMonitorService] gelaunched,
 * wenn:
 *  1. User in eine Settings-VPN-Page navigiert (className contains "vpn"
 *     oder text equals "VPN"), UND
 *  2. der Adult-Block-Intent-Flag auf `true` steht (Service soll laufen), UND
 *  3. die 5-Minuten-Grace-Period nach dem letzten App-internen Tap auf
 *     "VPN-Systemeinstellungen öffnen" abgelaufen ist (oder nie gesetzt
 *     wurde), UND
 *  4. die VPN-Permission da ist (sonst wäre der User dabei, sie über die
 *     Recovery-Card neu zu erteilen — Phase 4d-Pfad).
 *
 * Inhalt: Erklärung "Du wolltest den Adult-Block-VPN deaktivieren" + zwei
 * Buttons. Antrag stellen führt durch den 48h-Cooldown-Pfad
 * (`DisableAdultBlock`); Verstanden schließen springt Home.
 *
 * Activity-Lifecycle / Manifest-Setup: `excludeFromRecents`,
 * `launchMode="singleTask"`, `taskAffinity=""`, `showOnLockScreen`,
 * Shield-Theme — alles identisch zur Accessibility-Variante, damit die
 * Hijack-UX konsistent bleibt und die Manifest-Hardening-Properties
 * dieselben Bypass-Pfade abdecken (kein Recents, kein Stack-Doubling).
 *
 * **Was die Activity NICHT macht:** Sie hindert den User nicht physisch
 * daran, in die VPN-Settings zurückzunavigieren — Detection passiert wieder
 * im Service. Fallback bei "User-Speedrun": Phase 4d (sticky Recovery-
 * Notification + In-App-Recovery-Card nach erfolgtem Disconnect).
 */
class VpnSettingsHijackActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        configureWindow()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            DopaminDetoxTheme {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BgBase),
                    color = BgBase,
                ) {
                    HijackScreen(
                        onOpenAppForRequest = ::openAppForRequest,
                        onDismiss = ::dismiss,
                    )
                }
            }
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        // Back = Verstanden, schließen. System-Back darf NICHT zurück
        // in die System-VPN-Settings führen.
        dismiss()
    }

    private fun openAppForRequest() {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) {
            launch.flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            startActivity(launch)
        }
        finish()
    }

    private fun dismiss() {
        // Home-Hop, dann finish — analog zur Accessibility-Hijack-Activity.
        // Sonst landet der User durch launchMode=singleTask via Recents
        // wieder im Hijack-Stack-Top.
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(home) }
        finish()
    }

    private fun configureWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }
}

@Composable
private fun HijackScreen(
    onOpenAppForRequest: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBase)
            .safeDrawingPadding()
            .padding(horizontal = Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Versuch erkannt",
                style = Typography.display,
                color = TextPrimary,
            )

            Spacer(Modifier.height(Spacing.lg))

            Text(
                text = "Du wolltest gerade den Adult-Block-VPN deaktivieren. " +
                    "Das ist genau die Friktion, die du selbst eingebaut hast — " +
                    "und sie macht jetzt ihren Job.",
                style = Typography.bodyL,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )

            Spacer(Modifier.height(Spacing.md))

            Text(
                text = "Der einzige Weg, den Adult-Block legitim auszuschalten, ist " +
                    "der 48h-Cooldown-Antrag im Settings-Tab. Falls du nur Always-on " +
                    "konfigurieren willst: in der App auf \"VPN-Systemeinstellungen " +
                    "öffnen\" tippen — das gibt dir 5 Minuten ohne diesen Schirm.",
                style = Typography.body,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )

            Spacer(Modifier.height(Spacing.threeXl))

            Button(
                onClick = onOpenAppForRequest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentEmber,
                    contentColor = BgBase,
                ),
            ) {
                Text(
                    text = "Antrag stellen (in der App)",
                    style = Typography.label,
                )
            }

            Spacer(Modifier.height(Spacing.md))

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BorderSubtle),
            ) {
                Text(
                    text = "Verstanden, schließen",
                    style = Typography.label,
                    color = TextSecondary,
                )
            }
        }
    }
}
