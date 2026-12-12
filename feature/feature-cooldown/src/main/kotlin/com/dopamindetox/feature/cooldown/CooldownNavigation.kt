package com.dopamindetox.feature.cooldown

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.dopamindetox.feature.cooldown.setup.PassphraseSetupScreen

/**
 * Navigation-Routen, die das Cooldown-Feature anbietet.
 *
 *  - [PASSPHRASE_SETUP] — Onboarding-Screen für die Passphrase. Wird vom
 *    PassphraseGate (App-Schicht, Task #39) als Start-Destination genutzt,
 *    solange [com.dopamindetox.core.data.security.PassphraseStore.isSetUp]
 *    `false` liefert.
 *
 * Weitere Cooldown-Screens (z.B. PendingChanges-Liste) leben in der
 * Settings-UI und nicht hier — der Cooldown-Manager redet direkt mit der
 * Settings-Schicht, ohne dass es eine separate Route gibt.
 */
object CooldownRoutes {
    const val PASSPHRASE_SETUP: String = "cooldown/passphrase-setup"
}

/**
 * Hängt Cooldown-Destinations an einen NavGraph.
 *
 * @param onSetupComplete wird nach erfolgreichem Persist gerufen. Der
 *  Aufrufer ist verantwortlich für `popUpTo` auf die Start-Destination der
 *  Haupt-App, damit der User nach Setup nicht zurück in den Setup-Screen
 *  navigieren kann.
 */
fun NavGraphBuilder.cooldownGraph(
    onSetupComplete: () -> Unit,
) {
    composable(CooldownRoutes.PASSPHRASE_SETUP) {
        PassphraseSetupScreen(onSetupComplete = onSetupComplete)
    }
}
