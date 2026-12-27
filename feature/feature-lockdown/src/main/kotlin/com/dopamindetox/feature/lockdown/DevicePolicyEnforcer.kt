package com.dopamindetox.feature.lockdown

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.Log
import androidx.core.content.getSystemService
import com.dopamindetox.core.data.model.AppSettings
import com.dopamindetox.core.data.model.ExemptPackages
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Setzt die Device-Owner-Richtlinien, die den Inhaltsfilter unumgehbar
 * machen. Ohne Device-Owner-Status ist jeder Aufruf ein No-op.
 *
 * Alle Methoden sind idempotent und werden bei jeder Zustandsänderung
 * erneut aufgerufen (App-Start, Einstellungsänderung, Pausen-Ende).
 */
@Singleton
class DevicePolicyEnforcer @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val dpm: DevicePolicyManager? = context.getSystemService()
    private val admin = ComponentName(context, ProtectionAdminReceiver::class.java)
    private val ownPackage: String = context.packageName

    /**
     * Testmodus: In Debug-Builds bleiben ADB und Zurücksetzen erlaubt, damit
     * ein Probelauf mit `adb shell dpm remove-active-admin` wieder
     * rückgängig gemacht werden kann. Release-Builds sperren alles.
     */
    val isTestBuild: Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private val restrictions: List<String> =
        if (isTestBuild) HARD_RESTRICTIONS - TEST_BUILD_EXCEPTIONS else HARD_RESTRICTIONS

    enum class Mode {
        /** Volle Sperre: Always-on-VPN (ohne Lockdown, siehe [apply]). */
        ENFORCED,

        /**
         * Per Notfallcode pausiert: nur das Always-on-VPN wird freigegeben.
         * Alle anderen Sperren bleiben. ADB hängt allein am Entwicklermodus
         * ([AppSettings.developerMode]), nicht an der Pause.
         */
        PAUSED,
    }

    fun isDeviceOwner(): Boolean = dpm?.isDeviceOwnerApp(ownPackage) == true

    /** Vollständiger Komponentenname für `dpm set-device-owner`. */
    fun adminComponentString(): String = "$ownPackage/${ProtectionAdminReceiver::class.java.name}"

    fun apply(mode: Mode, settings: AppSettings) {
        val dpm = dpm ?: return
        if (!isDeviceOwner()) return

        restrictions.forEach { key ->
            // Entwicklermodus: nur ADB/Entwickleroptionen frei, alles andere bleibt.
            if (key == UserManager.DISALLOW_DEBUGGING_FEATURES && settings.developerMode) {
                clearRestriction(dpm, key)
            } else {
                addRestriction(dpm, key)
            }
        }

        val protectedPackages = protectedPackages()
        protectedPackages.forEach { pkg ->
            step("uninstall block $pkg") { dpm.setUninstallBlocked(admin, pkg, true) }
        }
        // Kein "Beenden erzwingen" und kein "Daten löschen" für diese Apps.
        step("user control") { dpm.setUserControlDisabledPackages(admin, protectedPackages) }

        // Zeit nicht manipulierbar: sonst ließen sich Pausen und Wartezeiten
        // durch Vorstellen der Uhr abkürzen.
        step("auto time") { dpm.setAutoTimeEnabled(admin, true) }
        step("auto time zone") { dpm.setAutoTimeZoneEnabled(admin, true) }

        // Privates DNS auf "Automatisch" festnageln. Ein fest eingetragener
        // DoT-Server würde unseren Filter umgehen.
        step("private dns") { dpm.setGlobalPrivateDnsModeOpportunistic(admin) }

        when (mode) {
            Mode.ENFORCED -> step("always-on vpn") {
                // Always-on OHNE Lockdown: Der Tunnel transportiert nur DNS.
                // Lockdown würde allen übrigen Verkehr verwerfen (auf dem
                // S25 Ultra gemessen 2026-12-12: kein Internet mehr). Umgehen
                // lässt sich das VPN trotzdem nicht: DISALLOW_CONFIG_VPN
                // sperrt die VPN-Einstellungen, und das System startet den
                // Dienst nach einem Absturz sofort neu.
                // Nur setzen, wenn sich etwas ändert: ein erneutes Setzen kann
                // das VPN neu starten, und apply() läuft bei jeder Änderung.
                val unchanged = dpm.getAlwaysOnVpnPackage(admin) == ownPackage &&
                    !dpm.isAlwaysOnVpnLockdownEnabled(admin)
                if (!unchanged) dpm.setAlwaysOnVpnPackage(admin, ownPackage, false, null)
            }
            Mode.PAUSED -> step("always-on vpn off") {
                if (dpm.getAlwaysOnVpnPackage(admin) != null) {
                    dpm.setAlwaysOnVpnPackage(admin, null, false, null)
                }
            }
        }

        step("chrome policies") {
            dpm.setApplicationRestrictions(admin, ExemptPackages.CHROME, chromePolicies(settings))
        }
    }

    /**
     * Hebt alle Richtlinien auf und gibt den Device-Owner-Status ab. Danach
     * kann die App normal deinstalliert werden. Nur nach bestätigter
     * Aufhebung (Notfallcode + Wartezeit + Notfallcode) aufrufen.
     */
    fun removeAll() {
        val dpm = dpm ?: return
        if (!isDeviceOwner()) return

        HARD_RESTRICTIONS.forEach { clearRestriction(dpm, it) }
        protectedPackages().forEach { pkg ->
            step("uninstall unblock $pkg") { dpm.setUninstallBlocked(admin, pkg, false) }
        }
        step("user control") { dpm.setUserControlDisabledPackages(admin, emptyList()) }
        step("always-on vpn off") { dpm.setAlwaysOnVpnPackage(admin, null, false, null) }
        step("chrome policies") { dpm.setApplicationRestrictions(admin, ExemptPackages.CHROME, Bundle()) }
        @Suppress("DEPRECATION")
        step("clear device owner") { dpm.clearDeviceOwnerApp(ownPackage) }
    }

    // --- internals ---------------------------------------------------------

    private fun protectedPackages(): List<String> =
        listOf(ownPackage) + listOf(ExemptPackages.BRICK).filter { isInstalled(it) }

    /**
     * Chrome-Richtlinien (Managed Configuration). Die Schlüssel entsprechen
     * den Chrome-Enterprise-Policies; prüfbar in Chrome unter `chrome://policy`.
     */
    private fun chromePolicies(settings: AppSettings): Bundle = Bundle().apply {
        putString("DnsOverHttpsMode", "off")
        putInt("IncognitoModeAvailability", 1) // 1 = Inkognito deaktiviert
        putBoolean("ForceGoogleSafeSearch", settings.safeSearchEnforced)
        putInt("ForceYouTubeRestrict", if (settings.youtubeRestricted) 1 else 0) // 1 = moderat
        putInt("SafeSitesFilterBehavior", if (settings.safeSearchEnforced) 1 else 0)
        putStringArray("URLBlocklist", settings.blockedUrlPatterns.keys.sorted().toTypedArray())
    }

    private fun addRestriction(dpm: DevicePolicyManager, key: String) =
        step("add $key") { dpm.addUserRestriction(admin, key) }

    private fun clearRestriction(dpm: DevicePolicyManager, key: String) =
        step("clear $key") { dpm.clearUserRestriction(admin, key) }

    @Suppress("DEPRECATION") // PackageInfoFlags erst ab API 33, minSdk ist 31.
    private fun isInstalled(pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, 0)
    }.isSuccess

    /** Ein einzelner fehlgeschlagener Schritt darf die übrigen nicht verhindern. */
    private inline fun step(name: String, block: () -> Unit) {
        runCatching(block).onFailure { Log.w(TAG, "Policy step failed: $name", it) }
    }

    private companion object {
        const val TAG = "DevicePolicyEnforcer"

        /**
         * Gelten immer, auch während einer Pause. Einzige Ausnahme: ADB im
         * Entwicklermodus. Schlüssel für
         * neuere Android-Versionen als String, weil das Projekt gegen API 34
         * kompiliert; unbekannte Schlüssel ignoriert Android.
         */
        val HARD_RESTRICTIONS: List<String> = buildList {
            add(UserManager.DISALLOW_CONFIG_VPN) // kein anderes VPN, Always-on nicht änderbar
            add(UserManager.DISALLOW_CONFIG_PRIVATE_DNS)
            add(UserManager.DISALLOW_SAFE_BOOT) // abgesicherter Modus würde unsere App deaktivieren
            add(UserManager.DISALLOW_DEBUGGING_FEATURES) // kein ADB, keine Entwickleroptionen
            add(UserManager.DISALLOW_FACTORY_RESET) // Zurücksetzen über die Einstellungen
            add(UserManager.DISALLOW_ADD_USER) // Gast-/Zweitnutzer ohne Filter
            @Suppress("DEPRECATION") // als veraltet markiert, auf Android 17 aber weiterhin wirksam
            add(UserManager.DISALLOW_ADD_MANAGED_PROFILE) // Arbeitsprofil
            add(UserManager.DISALLOW_USER_SWITCH)
            add(UserManager.DISALLOW_CONFIG_DATE_TIME)
            add("no_add_clone_profile") // API 34: App-Klone (z. B. Dual Messenger)
            if (Build.VERSION.SDK_INT >= 35) add("no_add_private_profile") // Private Space
        }

        val TEST_BUILD_EXCEPTIONS: Set<String> = setOf(
            UserManager.DISALLOW_DEBUGGING_FEATURES,
            UserManager.DISALLOW_FACTORY_RESET,
        )
    }
}
