package com.dopamindetox.feature.blocking.shield

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.dopamindetox.core.data.model.Outcome
import com.dopamindetox.core.data.repository.AttemptRepository
import com.dopamindetox.core.data.repository.BlockingRepository
import com.dopamindetox.core.ui.theme.BgBase
import com.dopamindetox.core.ui.theme.BgSleepBase
import com.dopamindetox.core.ui.theme.DopaminDetoxTheme
import com.dopamindetox.feature.blocking.AccessGrantStore
import com.dopamindetox.feature.blocking.AppMonitorService
import com.dopamindetox.feature.blocking.challenge.Challenge
import com.dopamindetox.feature.blocking.challenge.ChallengeEngine
import com.dopamindetox.feature.blocking.challenge.ChallengeResult
import com.dopamindetox.feature.blocking.sleepmode.SleepModeController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Vollbild-Activity, die der AccessibilityService über jede geblockte App
 * legt.
 *
 *  - Wird ohne Animation gestartet (manifest), damit der Wechsel
 *    übergangslos wirkt.
 *  - Erscheint auch über dem Lockscreen (selten relevant).
 *  - Bei Erfolg: Grant ausstellen + schließen.
 *  - Bei Abbruch: User landet auf dem Home-Screen.
 *
 * Phase 2B: Die konkrete Challenge wird vom [ChallengeEngine] erzeugt —
 * also abhängig von App-Konfig (enabledChallengeTypes), Schwierigkeit,
 * recentAttempts und Sleep-Mode. Sleep-Mode triggert zusätzlich ein
 * visuell anderes Shield (BgSleepBase + Mond-Glyph) und kürzere
 * Grant-Dauer (2min statt 5min, DESIGN §6.8).
 *
 * Der Activity hält die ausgewählte Challenge in einem StateFlow, damit
 * Recomposition bei spätem Engine-Load deterministisch funktioniert. Die
 * Engine-Auflösung blockiert nicht den Window-Setup — das Shield zeigt
 * solange einen Spinner.
 */
@AndroidEntryPoint
class ShieldActivity : ComponentActivity() {

    @Inject lateinit var accessGrantStore: AccessGrantStore
    @Inject lateinit var attemptRepository: AttemptRepository
    @Inject lateinit var blockingRepository: BlockingRepository
    @Inject lateinit var challengeEngine: ChallengeEngine
    @Inject lateinit var sleepModeController: SleepModeController

    private var blockedPackage: String = ""
    private var startTimeMs: Long = 0L

    private val challengeState = MutableStateFlow<Challenge?>(null)
    private var sleepActive: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        configureWindow()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        blockedPackage = intent.getStringExtra(AppMonitorService.EXTRA_BLOCKED_PACKAGE).orEmpty()
        startTimeMs = System.currentTimeMillis()

        loadChallenge()

        setContent {
            val challenge by challengeState.collectAsState()
            // Wir capturen sleepActive einmal beim Laden (nicht reaktiv) —
            // ein Wechsel zwischen Sleep- und Non-Sleep mitten in der
            // Challenge wäre verwirrend und ist auch selten relevant
            // (Shield steht typischerweise <2min auf dem Screen).
            val sleep = sleepActive
            DopaminDetoxTheme {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (sleep) BgSleepBase else BgBase),
                    color = if (sleep) BgSleepBase else BgBase,
                ) {
                    ShieldScreen(
                        blockedPackage = blockedPackage,
                        challenge = challenge,
                        sleepActive = sleep,
                        onResult = ::onChallengeResult,
                        onAbandoned = ::onAbandoned,
                    )
                }
            }
        }
    }

    /**
     * Erstellt asynchron die Challenge. Wir starten dafür in
     * lifecycleScope — das hält die Activity am Leben, solange wir lesen.
     */
    private fun loadChallenge() {
        lifecycleScope.launch {
            sleepActive = sleepModeController.isActiveNow()
            challengeState.value = challengeEngine.next(blockedPackage)
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        onAbandoned()
    }

    private fun onChallengeResult(result: ChallengeResult) {
        when (result) {
            is ChallengeResult.Success -> {
                grantAndFinish()
            }
            is ChallengeResult.Cancelled -> {
                onAbandoned()
            }
        }
    }

    /**
     * Grant-Dauer-Strategie:
     *   1. Sleep Mode aktiv ⇒ feste 2min (DESIGN §6.8, AccessGrantStore.SLEEP_GRANT_MS).
     *   2. Per-App-Override (BlockedAppEntity.grantDurationSeconds) ⇒ dieser Wert.
     *   3. Sonst: der globale Default aus AccessGrantStore (Settings-getrieben).
     */
    private fun grantAndFinish() {
        lifecycleScope.launch {
            val pkg = blockedPackage
            val grantMs = computeGrantMs(pkg)
            accessGrantStore.grant(pkg, grantMs)
            recordAttempt(Outcome.SUCCESS)
            finish()
        }
    }

    private suspend fun computeGrantMs(pkg: String): Long? {
        if (sleepActive) return AccessGrantStore.SLEEP_GRANT_MS
        val app = blockingRepository.get(pkg)
        return app?.grantDurationSeconds?.let { it * 1000L }
    }

    private fun onAbandoned() {
        recordAttempt(Outcome.CANCELLED)
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    /**
     * Schreibt einen AttemptEntity. Type+Difficulty stammen aus der
     * aktuell aktiven Challenge — wenn die noch nicht geladen ist (sehr
     * unwahrscheinlich, weil "Schließen" UI-seitig erst nach Spinner-Ende
     * angetippt werden kann), markieren wir defensiv als MATH/MEDIUM
     * (Phase-1-Default) damit der Insert nicht fehlschlägt.
     */
    private fun recordAttempt(outcome: Outcome) {
        val duration = System.currentTimeMillis() - startTimeMs
        val pkg = blockedPackage
        val challenge = challengeState.value
        val (type, difficulty) = if (challenge != null) {
            challenge.type to challenge.difficulty
        } else {
            com.dopamindetox.core.data.model.ChallengeType.MATH to
                com.dopamindetox.core.data.model.Difficulty.MEDIUM
        }
        lifecycleScope.launch {
            attemptRepository.record(
                packageName = pkg,
                challengeType = type,
                difficulty = difficulty,
                outcome = outcome,
                durationMs = duration,
            )
        }
    }

    private fun configureWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
            )
        }
    }
}
