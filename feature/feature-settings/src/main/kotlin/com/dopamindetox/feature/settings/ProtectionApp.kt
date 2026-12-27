package com.dopamindetox.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dopamindetox.core.ui.theme.Spacing
import com.dopamindetox.feature.settings.components.CodeEntryDialog
import com.dopamindetox.feature.settings.components.CodeList
import com.dopamindetox.feature.settings.components.BodyText
import com.dopamindetox.feature.settings.components.PrimaryButton
import com.dopamindetox.feature.settings.components.ScreenColumn
import com.dopamindetox.feature.settings.setup.SetupScreen

private object Routes {
    const val HOME = "home"
    const val DOMAINS = "domains"
    const val URL_PATTERNS = "url_patterns"
    const val EMERGENCY = "emergency"
}

/**
 * Einstieg der Oberfläche: Einrichtung, solange sie nicht abgeschlossen ist,
 * sonst Übersicht mit Unterseiten. Code-Dialog, neue Codes und Meldungen
 * liegen darüber, damit sie auf jeder Seite funktionieren.
 */
@Composable
fun ProtectionApp(viewModel: ProtectionViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val codeDialog by viewModel.codeDialog.collectAsStateWithLifecycle()
    val newCodes by viewModel.newCodes.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        viewModel.consumeMessage()
        snackbar.showSnackbar(text)
    }

    Box(Modifier.fillMaxSize()) {
        val codes = newCodes
        when {
            !state.loaded -> Unit
            codes != null -> NewCodesScreen(codes, onDone = viewModel::dismissNewCodes)
            !state.settings.setupCompleted -> SetupScreen(protectionRemoved = state.settings.protectionRemoved)
            else -> MainNavigation(state, viewModel)
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(Spacing.lg),
        )
    }

    codeDialog?.let { dialog ->
        CodeEntryDialog(
            state = dialog,
            onSubmit = viewModel::submitCode,
            onDismiss = viewModel::dismissCodeDialog,
        )
    }
}

@Composable
private fun MainNavigation(state: ProtectionUiState, viewModel: ProtectionViewModel) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                state = state,
                viewModel = viewModel,
                onOpenDomains = { nav.navigate(Routes.DOMAINS) },
                onOpenUrlPatterns = { nav.navigate(Routes.URL_PATTERNS) },
                onOpenEmergency = { nav.navigate(Routes.EMERGENCY) },
            )
        }
        composable(Routes.DOMAINS) {
            BlocklistScreen(BlocklistKind.DOMAINS, state, viewModel, onBack = { nav.popBackStack() })
        }
        composable(Routes.URL_PATTERNS) {
            BlocklistScreen(BlocklistKind.URL_PATTERNS, state, viewModel, onBack = { nav.popBackStack() })
        }
        composable(Routes.EMERGENCY) {
            EmergencyScreen(state, viewModel, onBack = { nav.popBackStack() })
        }
    }
}

@Composable
private fun NewCodesScreen(codes: List<String>, onDone: () -> Unit) {
    ScreenColumn(title = "Neue Notfallcodes") {
        BodyText("Nur für die Vertrauensperson. Die alten Codes gelten nicht mehr.")
        CodeList(codes)
        BodyText("Diese Codes werden nicht noch einmal angezeigt.")
        PrimaryButton("Abgeschrieben, schließen", onClick = onDone)
    }
}
