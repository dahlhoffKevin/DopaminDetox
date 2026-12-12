package com.dopamindetox.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dopamindetox.core.ui.theme.DopaminDetoxTheme
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.core.ui.theme.TextSecondary
import com.dopamindetox.core.ui.theme.Typography
import com.dopamindetox.feature.blocking.accessibility.AccessibilityLockScreen
import com.dopamindetox.feature.cooldown.setup.PassphraseSetupScreen
import com.dopamindetox.feature.settings.SettingsRoutes
import com.dopamindetox.feature.settings.settingsGraph
import com.dopamindetox.feature.stats.StatsRoutes
import com.dopamindetox.feature.stats.statsGraph
import dagger.hilt.android.AndroidEntryPoint

/**
 * Host-Activity der App.
 *
 * Phase 1: nur Home-Screen mit Permission-Buttons.
 * Phase 2A: echte Navigation Home → Einstellungen → Blocklist.
 * Phase 3: PassphraseGate beim Start. Bevor irgendetwas anderes geladen
 * wird, prüfen wir via [AppGateViewModel], ob eine Passphrase existiert.
 * Falls nicht, sehen Nutzer:innen einmalig den PassphraseSetupScreen, statt
 * direkt nach Home zu springen — sonst hätten sie keine Möglichkeit, später
 * Pendings zu bestätigen.
 *
 * POST_NOTIFICATIONS-Permission (Android 13+) holen wir ab, sobald der Gate
 * auf [GateState.Ready] flippt — Cooldown-Re-Confirm-Notifications sind das
 * Herz von Phase 3, ohne die Permission wäre der Cooldown-Worker nutzlos.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Switch vom Splash-Theme zurück zum normalen Theme.
        setTheme(R.style.Theme_DopaminDetox)

        setContent {
            DopaminDetoxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppRoot()
                }
            }
        }
    }
}

/**
 * Wurzel-Composable, die zwischen Setup-Screen und Haupt-Navigation
 * entscheidet. Bleibt absichtlich state-arm — der eigentliche State lebt
 * im [AppGateViewModel].
 */
@Composable
private fun AppRoot(
    viewModel: AppGateViewModel = hiltViewModel(),
) {
    val gate by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    when (gate) {
        GateState.Loading -> Box(modifier = Modifier.fillMaxSize())
        GateState.NeedsSetup -> {
            PassphraseSetupScreen(
                onSetupComplete = viewModel::markSetupCompleted,
            )
        }
        GateState.AccessibilityLocked -> {
            // Phase 5: Hard-Mode-Sperre. Nichts außer dem Lockscreen — kein
            // NavHost, kein Notification-Request, kein Pending-Sheet. Sobald
            // der Controller den Gate auf false flippt (Accessibility wieder
            // an, oder 1h-Pause-Fenster aktiv), rendert der Branch automatisch
            // wieder den Ready-Pfad.
            AccessibilityLockScreen(
                onOpenAccessibilitySettings = {
                    // Deep-Link in die System-Accessibility-Einstellungen.
                    // FLAG_ACTIVITY_NEW_TASK, weil wir aus einem Composable
                    // ohne Activity-Stack-Annahmen launchen.
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                onRequestPause = viewModel::requestAccessibilityPause,
            )
        }
        GateState.Ready -> {
            NotificationPermissionRequester()
            AppNavHost()
        }
    }
}

/**
 * Stellt einmalig die POST_NOTIFICATIONS-Permission an, sobald wir im
 * Ready-State sind. Auf Pre-Android-13 ist die Permission implizit
 * gewährt — dann tut der Composable nichts.
 *
 * Wir fragen einmal und ignorieren das Ergebnis: wenn der Nutzer ablehnt,
 * ist das seine Entscheidung. Notifications sind Quality-of-Life, der
 * eigentliche Block läuft auch ohne. (Bei Bedarf hätten wir später einen
 * Hinweistext im Settings-Screen.)
 */
@Composable
private fun NotificationPermissionRequester() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* result wird ignoriert — siehe KDoc */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        val already = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!already) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

private object AppRoutes {
    const val HOME = "home"
}

@Composable
private fun AppNavHost() {
    val navController: NavHostController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = AppRoutes.HOME,
    ) {
        composable(AppRoutes.HOME) {
            HomeScreen(
                onOpenSettings = { navController.navigate(SettingsRoutes.SETTINGS) },
                onOpenStats = { navController.navigate(StatsRoutes.DASHBOARD) },
            )
        }
        settingsGraph(navController)
        statsGraph(navController)
    }
}

@Composable
private fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit,
) {
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .padding(horizontal = Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "DopaTox",
                style = Typography.displayL,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(Spacing.lg))
            Text(
                text = "Die Friktion wacht im Hintergrund.\n" +
                    "Erlaube die zwei Berechtigungen,\n" +
                    "der Rest passiert beim Öffnen.",
                style = Typography.body,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Normal,
            )

            Spacer(Modifier.height(Spacing.threeXl))

            Button(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                    )
                },
                shape = RoundedCornerShape(100),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.size(width = 280.dp, height = 56.dp),
            ) {
                Text("Accessibility erlauben", style = Typography.label)
            }

            Spacer(Modifier.height(Spacing.md))

            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:${context.packageName}"),
                        ),
                    )
                },
                shape = RoundedCornerShape(100),
                modifier = Modifier.size(width = 280.dp, height = 56.dp),
            ) {
                Text("Overlay erlauben", style = Typography.label)
            }

            Spacer(Modifier.height(Spacing.xl))

            TextButton(onClick = onOpenSettings) {
                Text(
                    text = "Einstellungen",
                    style = Typography.label,
                    color = TextSecondary,
                )
            }

            TextButton(onClick = onOpenStats) {
                Text(
                    text = "Diese Woche",
                    style = Typography.label,
                    color = TextSecondary,
                )
            }
        }
    }
}
