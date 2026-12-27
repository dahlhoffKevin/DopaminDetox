package com.dopamindetox.feature.filter

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.dopamindetox.core.data.model.ExemptPackages
import com.dopamindetox.feature.filter.dns.DnsMessage
import com.dopamindetox.feature.filter.dns.IpUdpPacket
import dagger.hilt.android.AndroidEntryPoint
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lokaler DNS-Filter als VpnService.
 *
 *  1. Das Tunnel-Interface bekommt nur eine Route zu unserem fiktiven
 *     DNS-Server `10.7.0.1` (plus bekannte öffentliche DNS-Server-IPs).
 *     Android trägt `10.7.0.1` als System-DNS ein; normaler Datenverkehr
 *     läuft am Tunnel vorbei.
 *  2. Jede DNS-Anfrage wird geprüft:
 *     - gesperrte Domain → NXDOMAIN,
 *     - SafeSearch-Domain → A-Antwort mit der Adresse der Umleitung
 *       (AAAA-Anfragen → leere Antwort, damit IPv4 genommen wird),
 *     - sonst → Weiterleitung an Cloudflare über einen `protect`-ten Socket.
 *
 * Android Auto ([ExemptPackages.ANDROID_AUTO]) und diese App selbst laufen am
 * Tunnel vorbei. Android Auto verweigert sonst die Verbindung, weil es ein
 * aktives VPN erkennt.
 *
 * Gestartet wird der Dienst vom [FilterController] und, sobald der Device
 * Owner ihn als Always-on-VPN eingetragen hat, zusätzlich vom System.
 */
@AndroidEntryPoint
class FilterVpnService : VpnService() {

    @Inject lateinit var blocklist: DomainBlocklist
    @Inject lateinit var safeSearch: SafeSearch
    @Inject lateinit var controller: FilterController

    private var tunnel: ParcelFileDescriptor? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var workerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat()
        scope.launch { blocklist.warmUp() }
        scope.launch { safeSearch.warmUp() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Jeder startForegroundService()-Aufruf verlangt ein startForeground();
        // die Notification-ID bleibt gleich, also kein Flackern.
        startForegroundCompat()
        if (intent?.action == ACTION_STOP) {
            // Ein VpnService ist vom System gebunden; stopService() allein
            // beendet ihn nicht. Erst das Schließen des Tunnels trennt das VPN.
            closeTunnel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (tunnel == null) {
            val fd = establishTunnel()
            if (fd == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            tunnel = fd
            controller.notifyTunnelUp()
            workerJob = scope.launch { runPacketLoop(fd) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        closeTunnel()
        scope.cancel()
        super.onDestroy()
    }

    private fun closeTunnel() {
        workerJob?.cancel()
        workerJob = null
        runCatching { tunnel?.close() }
        tunnel = null
        controller.notifyTunnelDown()
    }

    override fun onRevoke() {
        // Ohne Device Owner kann der Nutzer das VPN in den Systemeinstellungen
        // trennen. Mit Device Owner ist das gesperrt; der Fall bleibt für die
        // Zeit vor der Einrichtung bzw. bei fehlender Berechtigung.
        runCatching { controller.notifyPermissionRevoked() }
        stopSelf()
        super.onRevoke()
    }

    // --- tunnel setup ------------------------------------------------------

    private fun establishTunnel(): ParcelFileDescriptor? {
        val configureIntent = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(
                this, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        return runCatching {
            val builder = Builder()
                .setSession("DopaminDetox Inhaltsfilter")
                .addAddress(TUN_LOCAL_ADDRESS, 32)
                .addDnsServer(TUN_DNS_ADDRESS)
                .addRoute(TUN_DNS_ADDRESS, 32)
                // Ohne diese Zeile gilt jedes App-VPN als getaktet, auch im
                // WLAN; Apps wie Immich stellen dann ihre Synchronisation ein.
                // `false` heißt "wie das Netz darunter": WLAN ungetaktet,
                // Mobilfunk bleibt getaktet.
                .setMetered(false)
            // Öffentliche DNS-Server ebenfalls in den Tunnel ziehen: fest
            // eingetragene UDP/53-Anfragen landen so trotzdem im Filter, und
            // DoH/DoT-Verbindungen zu diesen IPs (TCP) laufen ins Leere.
            PUBLIC_DNS_IPS_V4.forEach { ip -> runCatching { builder.addRoute(ip, 32) } }
            runCatching { builder.addDisallowedApplication(packageName) }
            ExemptPackages.ANDROID_AUTO.forEach { pkg ->
                // Wirft NameNotFoundException, wenn die App nicht installiert ist.
                runCatching { builder.addDisallowedApplication(pkg) }
            }
            configureIntent?.let { builder.setConfigureIntent(it) }
            builder.establish()
        }.getOrNull()
    }

    // --- packet loop -------------------------------------------------------

    private suspend fun runPacketLoop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buffer = ByteArray(MAX_PACKET_LEN)

        while (scope.isActive) {
            val read = runCatching { input.read(buffer) }.getOrNull() ?: break
            if (read <= 0) {
                delay(IDLE_DELAY_MS)
                continue
            }
            val packet = IpUdpPacket.parse(buffer, read) ?: continue
            if (packet.dstPort != DNS_PORT) continue

            // Ein einzelnes kaputtes Paket darf nie den Loop beenden: ohne
            // Loop gäbe es keine DNS-Auflösung und damit kein Internet mehr.
            val response = runCatching { answer(buffer, packet) }.getOrNull() ?: continue
            runCatching { output.write(IpUdpPacket.buildResponse(buffer, packet, response)) }
        }
    }

    private fun answer(buffer: ByteArray, packet: IpUdpPacket.Parsed): ByteArray? {
        val offset = packet.payloadOffset
        val question = DnsMessage.readQuestion(buffer, offset, packet.payloadLength)
            ?: return forwardUpstream(buffer, packet)

        if (blocklist.isBlocked(question.name)) {
            return DnsMessage.buildEmptyResponse(buffer, offset, question, DnsMessage.RCODE_NXDOMAIN)
        }

        val target = safeSearch.redirectTargetFor(question.name)
        if (target != null) {
            return when (question.type) {
                DnsMessage.TYPE_A -> {
                    val addresses = safeSearch.addressesFor(target)
                    if (addresses == null) {
                        DnsMessage.buildEmptyResponse(buffer, offset, question, DnsMessage.RCODE_NXDOMAIN)
                    } else {
                        DnsMessage.buildAddressResponse(
                            buffer, offset, question, addresses, SafeSearch.ANSWER_TTL_SECONDS,
                        )
                    }
                }
                // AAAA, HTTPS/SVCB usw.: leer antworten, damit der Client die
                // umgeleitete IPv4-Adresse nimmt und keine Abkürzung findet.
                else -> DnsMessage.buildEmptyResponse(buffer, offset, question, DnsMessage.RCODE_NOERROR)
            }
        }

        return forwardUpstream(buffer, packet)
    }

    /**
     * Schickt die Anfrage an [UPSTREAM_DNS]. Der Socket wird `protect`-et,
     * damit er nicht wieder im eigenen Tunnel landet.
     */
    private fun forwardUpstream(buffer: ByteArray, packet: IpUdpPacket.Parsed): ByteArray? {
        val socket = DatagramSocket()
        return try {
            if (!protect(socket)) return null
            val query = buffer.copyOfRange(packet.payloadOffset, packet.payloadOffset + packet.payloadLength)
            socket.send(DatagramPacket(query, query.size, InetAddress.getByName(UPSTREAM_DNS), DNS_PORT))
            val replyBuf = ByteArray(MAX_DNS_REPLY_LEN)
            val reply = DatagramPacket(replyBuf, replyBuf.size)
            socket.soTimeout = UPSTREAM_TIMEOUT_MS
            runCatching { socket.receive(reply) }.getOrElse { return null }
            replyBuf.copyOf(reply.length)
        } finally {
            runCatching { socket.close() }
        }
    }

    // --- foreground notification ------------------------------------------

    private fun startForegroundCompat() {
        val notification: Notification = NotificationCompat.Builder(
            this, FilterNotificationChannels.CHANNEL_ID_FOREGROUND,
        )
            .setContentTitle("Inhaltsfilter aktiv")
            .setContentText("Gesperrte Seiten werden blockiert.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                FOREGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(FOREGROUND_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val ACTION_STOP: String = "com.dopamindetox.feature.filter.ACTION_STOP"

        private const val TUN_LOCAL_ADDRESS = "10.7.0.2"
        private const val TUN_DNS_ADDRESS = "10.7.0.1"
        private const val DNS_PORT = 53
        private const val UPSTREAM_DNS = "1.1.1.1"
        private const val UPSTREAM_TIMEOUT_MS = 3000
        private const val MAX_PACKET_LEN = 32_767
        private const val MAX_DNS_REPLY_LEN = 4096
        private const val IDLE_DELAY_MS = 20L
        private const val FOREGROUND_NOTIFICATION_ID = 0xADB1

        /**
         * Öffentliche DNS-Resolver (IPv4). Werden als /32 in den Tunnel
         * geroutet. [UPSTREAM_DNS] steht auch hier drin; unser eigener
         * Weiterleitungs-Socket ist per `protect()` davon ausgenommen.
         */
        private val PUBLIC_DNS_IPS_V4: List<String> = listOf(
            "1.1.1.1", "1.0.0.1", // Cloudflare
            "8.8.8.8", "8.8.4.4", // Google
            "9.9.9.9", "149.112.112.112", // Quad9
            "94.140.14.14", "94.140.15.15", // AdGuard
            "208.67.222.222", "208.67.220.220", // OpenDNS
            "185.228.168.9", "185.228.169.9", // CleanBrowsing
        )
    }
}
