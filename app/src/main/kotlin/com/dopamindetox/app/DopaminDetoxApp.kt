package com.dopamindetox.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.dopamindetox.feature.filter.FilterController
import com.dopamindetox.feature.filter.FilterNotificationChannels
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Application-Einstieg. Startet Filterregeln und den [ProtectionCoordinator].
 *
 * Mit aktivem Always-on-VPN startet Android den Filterdienst (und damit
 * diesen Prozess) nach jedem Neustart selbst, der Schutz ist also ohne
 * Zutun wieder aktiv.
 */
@HiltAndroidApp
class DopaminDetoxApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var filterController: FilterController
    @Inject lateinit var coordinator: ProtectionCoordinator

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        FilterNotificationChannels.register(this)
        ReconcileWorker.registerChannel(this)
        filterController.start()
        coordinator.start()
    }
}
