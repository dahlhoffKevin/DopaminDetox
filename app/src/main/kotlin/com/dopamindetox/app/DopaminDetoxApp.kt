package com.dopamindetox.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.dopamindetox.core.data.seed.BlocklistSeeder
import com.dopamindetox.feature.adultblock.AdultBlockController
import com.dopamindetox.feature.adultblock.AdultBlockNotificationChannels
import com.dopamindetox.feature.blocking.accessibility.AccessibilityNotificationChannels
import com.dopamindetox.feature.blocking.accessibility.AccessibilityProtectionController
import com.dopamindetox.feature.cooldown.notification.CooldownNotificationChannels
import com.dopamindetox.feature.cooldown.scheduler.WorkManagerCooldownScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application-Klasse für DopaminDetox.
 *
 * Hilt-Root + WorkManager-Configuration-Provider.
 *
 * Phase 2A: Blocklist-Seed beim ersten Start.
 *
 * Phase 3:
 *  - Implementiert [Configuration.Provider] und liefert die
 *    [HiltWorkerFactory], damit @HiltWorker-annotierte Cooldown-Worker
 *    ihre Dependencies bekommen. Der Default-WorkManager-Initializer wurde
 *    im Manifest deaktiviert (siehe AndroidManifest.xml, tools:node="remove").
 *  - Registriert die Cooldown-Notification-Channels (Android 8+ braucht
 *    den Channel, bevor irgendeine Notification gepostet wird).
 *  - Meldet den periodischen Expiration-Worker an (24h, KEEP-Policy).
 *
 * Phase 4a:
 *  - Registriert die Adult-Block-Notification-Channels (Foreground +
 *    Watchdog).
 *  - Startet den [AdultBlockController], der ab jetzt das `adultBlockEnabled`-
 *    Settings-Flag beobachtet und den VpnService entsprechend hoch- oder
 *    runterfährt. Idempotent — Mehrfach-Aufrufe sind erlaubt, falls der
 *    Application-Prozess ohne Cold-Start wieder hochkommt.
 *
 * Phase 5:
 *  - Registriert den Accessibility-Gate-Notification-Channel (HIGH-Importance,
 *    feuert wenn der User Accessibility deaktiviert hat).
 *  - Startet den [AccessibilityProtectionController], der intern den
 *    [com.dopamindetox.feature.blocking.accessibility.AccessibilityWatchdog]
 *    aufzieht. Ab jetzt wird `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`
 *    reaktiv beobachtet — UI-State (AppGateViewModel) hängt direkt am Output.
 *
 * Hinweis: Das Hilt-Bootstrapping in [onCreate] passiert SYNCHRON vor
 * unserem `super.onCreate()`-Aufruf — die `@Inject`-Felder sind danach
 * verfügbar. WorkManager liest die Configuration lazy beim ersten
 * `getInstance()`-Aufruf, also reicht es, [workManagerConfiguration]
 * korrekt zu liefern.
 */
@HiltAndroidApp
class DopaminDetoxApp : Application(), Configuration.Provider {

    @Inject lateinit var blocklistSeeder: BlocklistSeeder
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var cooldownScheduler: WorkManagerCooldownScheduler
    @Inject lateinit var adultBlockController: AdultBlockController
    @Inject lateinit var accessibilityProtectionController: AccessibilityProtectionController

    // Process-gebundener Scope für Application-Level-Initialisierung.
    // SupervisorJob, damit ein Fehler im Seed nicht alles drumherum
    // killt. Dispatchers.IO, weil DAO + DataStore Disk-I/O machen.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()

        CooldownNotificationChannels.register(this)
        AdultBlockNotificationChannels.register(this)
        AccessibilityNotificationChannels.register(this)

        cooldownScheduler.ensureExpirationWorkerEnqueued()
        adultBlockController.start()
        accessibilityProtectionController.start()

        appScope.launch {
            blocklistSeeder.seedIfNeeded()
        }
    }
}
