package com.dopamindetox.feature.blocking.accessibility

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
 * Phase-5.7-Settings-Hijack — Vollbild-Aufklärungs-Bildschirm.
 *
 * Wird von [com.dopamindetox.feature.blocking.AppMonitorService] gelaunched,
 * wenn der User in `Settings → Accessibility` navigiert und unser Service
 * noch aktiv ist. Workflow:
 *
 *  1. Service detected `WINDOW_STATE_CHANGED` mit packageName==
 *     `com.android.settings` + className.contains("ccessibility").
 *  2. Service feuert `performGlobalAction(GLOBAL_ACTION_HOME)` — User
 *     wird aus den Settings raus, auf Home.
 *  3. Service startet diese Activity. Sie überlagert den Home-Screen.
 *
 * Inhalt der Activity: Aufklärung "Du wolltest den Schutz deaktivieren?
 * Das geht nur über den 48h-Cooldown-Antrag im Settings-Tab der App.
 * Anders wirst du wieder hier landen, jedes Mal." Plus zwei Buttons:
 *
 *  - **Antrag stellen** — öffnet MainActivity. User landet auf dem
 *    Settings-Tab (über bestehenden CooldownManager-Flow). Antrag stellen
 *    dauert 48h, ist die einzige Front-Tür zum Schutz-Deaktivieren.
 *  - **Verstanden, schließen** — finish(). User landet zurück auf Home.
 *
 * **KEIN direkter Pfad zurück in die Accessibility-Settings.** Wenn der
 * Schweinehund versucht durchzuklicken: er kommt nur über App-Antrag
 * oder Home-Screen wieder raus.
 *
 * **Activity-Lifecycle / Manifest-Setup:**
 *  - `excludeFromRecents` — kein App-Switcher-Pfad zurück.
 *  - `launchMode="singleTask"` — keine doppelten Stacks, wenn Service
 *    den Hijack nochmal feuert während die Activity schon offen ist.
 *  - `showOnLockScreen` (via [configureWindow]) — falls Phone gerade
 *    gelockt wird in der Sekunde des Hijacks, soll der Screen trotzdem
 *    drüberlegen.
 *
 * **Was die Activity NICHT macht:** Sie hindert den User nicht
 * physisch daran, nochmal in die Settings zu navigieren. Das Erkennen
 * passiert wieder im Service. Activity ist nur "Schweinehund-
 * Bewusstmach-Pop-Up", nicht Lockscreen-Gefängnis.
 */
class AccessibilitySettingsHijackActivity : ComponentActivity() {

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
        // Back = Verstanden, schließen. Wir wollen NICHT den
        // System-Back-Pfad in die Settings nehmen, die wir gerade
        // verlassen haben.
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
        // Auf Home springen, dann finish. Sonst landet User durch
        // launchMode=singleTask wieder im Hijack-Stack-Top, wenn er
        // die Recents nutzt.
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
                text = "Du wolltest gerade den Accessibility-Schutz deaktivieren. " +
                    "Das ist genau die Friktion, die du selbst eingebaut hast — " +
                    "und sie macht jetzt ihren Job.",
                style = Typography.bodyL,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )

            Spacer(Modifier.height(Spacing.md))

            Text(
                text = "Der einzige Weg, den Schutz legitim zu pausieren, " +
                    "ist ein 1h-Pause-Antrag mit 48h Wartezeit. Alles andere " +
                    "wird dich wieder hier landen.",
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
