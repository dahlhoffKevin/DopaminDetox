package com.dopamindetox.feature.settings

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dopamindetox.feature.settings.blocklist.BlocklistEditorScreen
import com.dopamindetox.feature.settings.sleepmode.SleepModeEditorScreen

/**
 * Navigation-Routen, die das Settings-Feature anbietet. Die App-Schicht
 * komponiert den NavHost — wir liefern nur die Destinationen und ein
 * Convenience-Extension, um sie in einen Graph zu hängen.
 */
object SettingsRoutes {
    const val SETTINGS = "settings"
    const val BLOCKLIST = "settings/blocklist"
    const val SLEEP_MODE = "settings/sleep"
}

/**
 * Hängt die Settings-Destinationen an [this] [NavGraphBuilder] an.
 *
 *  - "settings"            → [SettingsScreen]
 *  - "settings/blocklist"  → [BlocklistEditorScreen]
 *  - "settings/sleep"      → [SleepModeEditorScreen]
 */
fun NavGraphBuilder.settingsGraph(navController: NavController) {
    composable(SettingsRoutes.SETTINGS) {
        SettingsScreen(
            onNavigateToBlocklist = { navController.navigate(SettingsRoutes.BLOCKLIST) },
            onNavigateToSleepMode = { navController.navigate(SettingsRoutes.SLEEP_MODE) },
            onBack = { navController.popBackStack() },
        )
    }
    composable(SettingsRoutes.BLOCKLIST) {
        BlocklistEditorScreen(
            onBack = { navController.popBackStack() },
        )
    }
    composable(SettingsRoutes.SLEEP_MODE) {
        SleepModeEditorScreen(
            onBack = { navController.popBackStack() },
        )
    }
}
