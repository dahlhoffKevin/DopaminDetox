package com.dopamindetox.feature.stats

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dopamindetox.feature.stats.dashboard.DashboardScreen
import com.dopamindetox.feature.stats.journal.JournalScreen

/**
 * Stats-Routen. App-Schicht ruft [statsGraph], analog zu
 * `settingsGraph` aus dem feature-settings-Modul.
 */
object StatsRoutes {
    const val DASHBOARD = "stats/dashboard"
    const val JOURNAL = "stats/journal"
}

fun NavGraphBuilder.statsGraph(navController: NavController) {
    composable(StatsRoutes.DASHBOARD) {
        DashboardScreen(
            onOpenJournal = { navController.navigate(StatsRoutes.JOURNAL) },
            onBack = { navController.popBackStack() },
        )
    }
    composable(StatsRoutes.JOURNAL) {
        JournalScreen(
            onBack = { navController.popBackStack() },
        )
    }
}
