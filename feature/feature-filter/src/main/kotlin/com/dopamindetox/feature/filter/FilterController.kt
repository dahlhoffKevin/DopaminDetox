package com.dopamindetox.feature.filter

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.dopamindetox.core.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Steuert den [FilterVpnService] und hält die Filterregeln aktuell.
 *
 * *Ob* der Filter läuft, entscheidet nicht der Controller, sondern der
 * `ProtectionCoordinator` in der App (Einrichtung, Pause, Android Auto,
 * Aufhebung) über [setRunning]. Der Controller setzt das nur um und meldet
 * den technischen Zustand zurück ([tunnelUp], [permissionMissing]).
 */
@Singleton
class FilterController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val blocklist: DomainBlocklist,
    private val safeSearch: SafeSearch,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var started = false

    @Volatile
    private var shouldRun = false

    private val _tunnelUp = MutableStateFlow(false)
    val tunnelUp: StateFlow<Boolean> = _tunnelUp.asStateFlow()

    private val _permissionMissing = MutableStateFlow(false)
    val permissionMissing: StateFlow<Boolean> = _permissionMissing.asStateFlow()

    /** Idempotent. Hält Sperrliste und SafeSearch mit den Einstellungen synchron. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            settingsRepository.settings.collect { settings ->
                blocklist.updateCustomDomains(settings.customBlockedDomains.keys)
                safeSearch.searchEnforced = settings.safeSearchEnforced
                safeSearch.youtubeRestricted = settings.youtubeRestricted
            }
        }
    }

    fun setRunning(run: Boolean) {
        shouldRun = run
        if (run) {
            if (VpnService.prepare(context) != null) {
                // Mit Device Owner erteilt das Always-on-VPN die Erlaubnis
                // automatisch. Davor (oder falls etwas schiefgeht) muss die UI
                // den System-Dialog zeigen.
                _permissionMissing.value = true
                runCatching { postPermissionMissingNotification() }
                return
            }
            clearPermissionMissing()
            if (!_tunnelUp.value) ContextCompat.startForegroundService(context, serviceIntent())
        } else {
            clearPermissionMissing()
            // Der Dienst muss den Tunnel selbst schließen (siehe ACTION_STOP).
            // Läuft er gar nicht, darf startService im Hintergrund scheitern.
            if (_tunnelUp.value) {
                runCatching {
                    context.startService(serviceIntent().setAction(FilterVpnService.ACTION_STOP))
                }
            }
            context.stopService(serviceIntent())
        }
    }

    /** `null`, wenn die VPN-Erlaubnis da ist; sonst der Intent für den System-Dialog. */
    fun prepareIntent(): Intent? = VpnService.prepare(context)

    /** Nach erteilter VPN-Erlaubnis aus der UI aufrufen. */
    fun retryAfterPermissionGranted() {
        if (shouldRun) setRunning(true)
    }

    internal fun notifyTunnelUp() {
        _tunnelUp.value = true
        // Bei der ersten Aktivierung startet das System den Dienst selbst,
        // nachdem setRunning() noch "Erlaubnis fehlt" gemeldet hat.
        clearPermissionMissing()
    }

    internal fun notifyTunnelDown() {
        _tunnelUp.value = false
    }

    internal fun notifyPermissionRevoked() {
        if (!shouldRun) return
        _permissionMissing.value = true
        runCatching { postPermissionMissingNotification() }
    }

    // --- internals ---------------------------------------------------------

    private fun serviceIntent(): Intent = Intent(context, FilterVpnService::class.java)

    private fun clearPermissionMissing() {
        _permissionMissing.value = false
        context.getSystemService<NotificationManager>()?.cancel(PERMISSION_NOTIFICATION_ID)
    }

    private fun postPermissionMissingNotification() {
        val manager = context.getSystemService<NotificationManager>() ?: return
        val tapIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notification = NotificationCompat.Builder(context, FilterNotificationChannels.CHANNEL_ID_STATUS)
            .setContentTitle("Inhaltsfilter nicht aktiv")
            .setContentText("Die VPN-Erlaubnis fehlt. Tippe, um sie zu erteilen.")
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .apply { tapIntent?.let { setContentIntent(it) } }
            .build()
        manager.notify(PERMISSION_NOTIFICATION_ID, notification)
    }

    private companion object {
        const val PERMISSION_NOTIFICATION_ID = 0xADB3
    }
}
