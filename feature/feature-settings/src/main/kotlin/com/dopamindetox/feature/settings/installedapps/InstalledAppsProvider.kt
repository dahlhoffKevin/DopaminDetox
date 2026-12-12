package com.dopamindetox.feature.settings.installedapps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Wrapper um [PackageManager], der ausschließlich die "launchbaren"
 * Apps zurückgibt — also alles, was im Launcher als Icon erscheint.
 *
 * Bewusst keine System-Apps ohne Launcher-Intent: der Nutzer soll seine
 * eigenen Apps wiedererkennen, nicht im Service-Manager wühlen.
 *
 * Sideload-Hinweis: Auf Android 11+ braucht die App entweder
 * `QUERY_ALL_PACKAGES` (im App-Manifest deklariert) oder ein
 * `<queries>`-Element, um andere User-Apps zu sehen. Wir setzen
 * Permission im :app-Manifest, weil wir explizit alles auflisten wollen.
 *
 * Aufrufe gehen auf [Dispatchers.IO] — der PackageManager liest aus dem
 * Package-Service und das kann auf älteren Geräten 100ms+ dauern.
 */
@Singleton
class InstalledAppsProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    suspend fun launchableApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        resolveInfos.asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .map { resolveInfo ->
                InstalledApp(
                    packageName = resolveInfo.activityInfo.packageName,
                    label = resolveInfo.loadLabel(pm).toString(),
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
    }
}
