package com.dopamindetox.feature.adultblock

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.dopamindetox.feature.adultblock.dns.DnsMessage
import com.dopamindetox.feature.adultblock.dns.IpUdpPacket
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * VpnService, der nur DNS-Traffic abfängt und gegen [DomainBlocklist]
 * prüft.
 *
 * Architektur:
 *
 *  1. Wir bauen das virtuelle Tunnel-Interface mit einer einzigen Route
 *     nach `10.7.0.1` (unser fiktiver DNS-Server) und stellen Android via
 *     [addDnsServer] die `10.7.0.1` als System-DNS. Damit sieht der
 *     Tunnel NUR DNS-Pakete — der Rest des Traffics geht außen herum am
 *     VPN vorbei (Android routet nur explizit benannte IPs durch uns).
 *  2. Im Worker-Coroutine-Scope lesen wir IP-Pakete aus dem Tunnel-FD,
 *     parsen IPv4+UDP, extrahieren die DNS-Frage.
 *  3. Wenn die abgefragte Domain in der Blocklist steht → bauen wir eine
 *     NXDOMAIN-Response, wickeln sie in UDP/IP zurück und schreiben sie
 *     in den Tunnel.
 *  4. Sonst → forwarden wir die Query an Cloudflare (1.1.1.1:53) über
 *     einen `protect`-ten DatagramSocket (sonst würde der Forwarding-
 *     Socket wieder im Tunnel landen → Endlos-Schleife). Antwort kommt
 *     zurück, wir wickeln sie analog zurück.
 *
 * Foreground-Service-Modus: Android 14+ verlangt
 * `foregroundServiceType="specialUse"` für VPN-artige Services außerhalb
 * der System-Apps. Wir starten Foreground im onStartCommand, mit einer
 * LOW-Importance-Notification.
 *
 * Lifecycle: START_STICKY, damit Android uns nach OOM/Crash wieder hochbringt
 * (der [AdultBlockController]-Watchdog dreht uns bei Crash-Loops dann
 * komplett ab — siehe dort).
 */
@AndroidEntryPoint
class AdultDomainBlockService : VpnService() {

    @Inject lateinit var blocklist: DomainBlocklist
    @Inject lateinit var controller: AdultBlockController

    private var tunnel: ParcelFileDescriptor? = null
    private val supervisorJob: Job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + supervisorJob)
    private var workerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        // Watchdog informieren — der Controller zählt Boots in einem
        // Sliding-Window und schaltet uns ab, wenn wir crash-loopen.
        // Vor startForegroundCompat, damit ein Crash im Foreground-Setup
        // ebenfalls mitgezählt wird.
        runCatching { controller.notifyServiceStarted() }
        startForegroundCompat()
        // Warm-up-Cache: liest die Asset-Liste vor dem ersten Paket in
        // den Speicher, damit der Hot-Loop keinen Disk-Stall sieht.
        scope.launch { blocklist.warmUp() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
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
            workerJob = scope.launch { runPacketLoop(fd) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        workerJob?.cancel()
        scope.cancel()
        runCatching { tunnel?.close() }
        tunnel = null
        super.onDestroy()
    }

    override fun onRevoke() {
        // User hat in den System-Settings die VPN-Berechtigung entzogen
        // (Quick-Settings-Disconnect, System-Settings → VPN → Toggle off,
        // Always-on-Setting abgeschaltet, oder eine andere VPN-App hat die
        // Permission übernommen).
        //
        // Vor Phase 4d war hier nur stopSelf() — der [AdultBlockController]
        // observed [adultBlockEnabled] via distinctUntilChanged, und weil
        // sich der User-Intent-Flag NICHT änderte (Toggle steht in der App
        // weiter auf "an"), re-emittete der Flow nichts. Folge: State-Desync,
        // Adult-Block lief ins Leere, UI zeigte trotzdem "aktiv".
        //
        // Jetzt signalisieren wir es explizit. Der Controller setzt seinen
        // permissionMissing-StateFlow auf true und postet die Recovery-
        // Notification. Die UI (Phase 4d Card) reagiert mit einem
        // "Wieder verbinden"-Button.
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
            Builder()
                .setSession("DopaminDetox Adult Block")
                .addAddress(TUN_LOCAL_ADDRESS, 32)
                .addDnsServer(TUN_DNS_ADDRESS)
                // Nur die DNS-Server-IP routen → alles andere bleibt außen.
                .addRoute(TUN_DNS_ADDRESS, 32)
                .also { builder ->
                    // Phase 4c: bekannte DoH-/DoT-Provider-IPs als /32 in den
                    // Tunnel ziehen. Die Pakete (DoH = TCP/443, DoT = TCP/853)
                    // sind kein UDP, also liefert `IpUdpPacket.parse` `null`
                    // und der Packet-Loop dropt sie still. Der Browser-
                    // Resolver timed out und fällt auf den System-DNS-Pfad
                    // zurück — den wir kontrollieren.
                    //
                    // Einzelne addRoute-Calls in `runCatching`, falls
                    // Android eine IP wider Erwarten ablehnt (z.B. wenn sie
                    // schon implizit anders geroutet wird). Eine
                    // fehlgeschlagene Route soll den Tunnel-Aufbau nicht
                    // killen.
                    DOH_BLOCKED_IPS_V4.forEach { ip ->
                        runCatching { builder.addRoute(ip, 32) }
                    }
                    // Wir selbst sollen uns NICHT durch unseren eigenen
                    // Tunnel routen — sonst kann der Settings-Screen die
                    // Status-Notification nicht lesen, und das ist eh
                    // Bandbreiten-Verschwendung.
                    runCatching { builder.addDisallowedApplication(packageName) }
                }
                .apply { configureIntent?.let { setConfigureIntent(it) } }
                .establish()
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
                // Kein Datagramm — kurz schlafen, damit wir keinen
                // Busy-Loop fahren, falls der FD im non-blocking-Modus
                // sitzt (kommt vor, je nach Android-Version).
                kotlinx.coroutines.delay(IDLE_DELAY_MS)
                continue
            }
            val packet = IpUdpPacket.parse(buffer, read) ?: continue
            // Wir routen NUR Port 53 in den Tunnel. Falls trotzdem etwas
            // anderes ankommt: ignorieren (kein Forward, kein NXDOMAIN —
            // schweigender Drop, der Stack timed out und fragt erneut).
            if (packet.dstPort != DNS_PORT) continue

            val domain = DnsMessage.extractFirstQuestionName(
                buffer, packet.payloadOffset, packet.payloadLength,
            )
            val blocked = domain != null && blocklist.isBlockedSync(domain)

            // Beide Pfade in runCatching: ein einzelner kaputter Query (z.B.
            // Network kurz weg, Upstream-Timeout, malformed DNS-Reply) darf
            // NIE den Packet-Loop killen. Wenn er das täte, würde die
            // Exception via SupervisorJob → Dispatchers.IO an den Process-
            // Default-Handler durchgereicht und die ganze App stürbe — der
            // Service lebt im selben Prozess wie die UI. Auf einem Phone
            // gemessen 2026-05-18 (EPERM ohne INTERNET-Permission, was
            // separat gefixt wurde). Silent-Drop ist hier korrekt: der
            // Resolver wiederholt die Query nach Standard-Backoff.
            val responsePayload: ByteArray? = runCatching {
                if (blocked) {
                    DnsMessage.buildNxDomainResponse(
                        buffer, packet.payloadOffset, packet.payloadLength,
                    )
                } else {
                    forwardUpstream(buffer, packet)
                }
            }.getOrNull()

            if (responsePayload != null) {
                runCatching {
                    val response = IpUdpPacket.buildResponse(buffer, packet, responsePayload)
                    output.write(response)
                }
            }
        }
    }

    /**
     * Schickt die DNS-Query an den Upstream und liest die Antwort. Der
     * Socket wird `protect`-ed, damit Android ihn am eigenen Tunnel
     * vorbeischickt — sonst würde der Forwarding-Socket wieder im Tunnel
     * landen und wir hätten eine Endlos-Schleife.
     *
     * Nuance Phase 4c: [UPSTREAM_DNS] (1.1.1.1) ist auch in
     * [DOH_BLOCKED_IPS_V4] und somit per `/32` in den Tunnel geroutet. Das
     * ist KEIN Konflikt: `protect(socket)` exempted unseren spezifischen
     * Socket explizit aus dem VPN-Routing. Zusätzlich nehmen wir uns selbst
     * via `addDisallowedApplication(packageName)` komplett aus dem Tunnel
     * raus — Lockdown-konform, Android exempted disallowed apps unabhängig
     * vom Lockdown-Modus. Falls `protect()` aus irgendeinem Grund `false`
     * liefert, returnen wir hier `null` statt blind in den Loop zu rennen.
     */
    private fun forwardUpstream(
        requestBuffer: ByteArray,
        packet: IpUdpPacket.Parsed,
    ): ByteArray? {
        val socket = DatagramSocket()
        return try {
            if (!protect(socket)) return null
            val queryPayload = requestBuffer.copyOfRange(
                packet.payloadOffset,
                packet.payloadOffset + packet.payloadLength,
            )
            val upstream = InetAddress.getByName(UPSTREAM_DNS)
            val send = DatagramPacket(queryPayload, queryPayload.size, upstream, DNS_PORT)
            socket.send(send)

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
            this, AdultBlockNotificationChannels.CHANNEL_ID_FOREGROUND,
        )
            .setContentTitle("Adult-Block aktiv")
            .setContentText("DNS-Sinkhole läuft im Hintergrund.")
            .setSmallIcon(android.R.drawable.stat_sys_warning)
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
        /**
         * Reservierte Intent-Action für externe Soft-Stops (z.B. eine
         * "Stop"-Aktion auf der Foreground-Notification in einer späteren
         * Phase). Der [AdultBlockController] selbst nutzt direkt
         * [android.content.Context.stopService].
         */
        const val ACTION_STOP: String = "com.dopamindetox.feature.adultblock.ACTION_STOP"

        // Adress-/Routing-Konstanten für den Tunnel. /32 auf beiden Seiten,
        // weil wir kein echtes Subnetz wollen — nur einen einzigen
        // virtuellen Endpunkt.
        private const val TUN_LOCAL_ADDRESS: String = "10.7.0.2"
        private const val TUN_DNS_ADDRESS: String = "10.7.0.1"

        private const val DNS_PORT: Int = 53
        private const val UPSTREAM_DNS: String = "1.1.1.1"
        private const val UPSTREAM_TIMEOUT_MS: Int = 3000

        private const val MAX_PACKET_LEN: Int = 32_767
        private const val MAX_DNS_REPLY_LEN: Int = 4096
        private const val IDLE_DELAY_MS: Long = 20L

        private const val FOREGROUND_NOTIFICATION_ID: Int = 0xADB1

        /**
         * Phase 4c — bekannte DoH-/DoT-Provider-IPs (IPv4).
         *
         * Diese werden als `/32`-Routes in den Tunnel gezogen. Da unser
         * Packet-Loop nur UDP/53 verarbeitet und alles andere silent dropt,
         * landen Browser-DoH-Requests (TCP/443) im schwarzen Loch und der
         * Resolver fällt auf System-DNS = unseren Sinkhole zurück.
         *
         * Bewusst NICHT enthalten:
         *  - IPv6-Equivalente. Unser Tunnel pusht keine IPv6-Routes; bei
         *    aktiviertem Lockdown (Phase 4b) ist IPv6 dann global tot, also
         *    kein Bypass-Vektor. Ohne Lockdown wäre IPv6-DoH der Bypass,
         *    aber das ist explizit der "User opt-out vom Lockdown"-Fall.
         *  - NextDNS, Mullvad-DNS, ControlD. Die nutzen Pro-Account-IPs
         *    aus großen Pools, eine statische Liste wird sie nicht alle
         *    erwischen. Wer DopaminDetox umgehen will, indem er sich extra
         *    einen privaten DoH-Resolver einrichtet, ist nicht mehr in
         *    unserem Adressaten-Cluster.
         *  - Cloudflares mozilla.cloudflare-dns.com (CDN-IPs 104.16.x.x).
         *    Die teilen sich Cloudflare's gesamtes CDN — wir können sie
         *    nicht routen, ohne tausende harmlose Sites mitzunehmen. Statt
         *    dessen erschlagen wir den Firefox-Pfad über den Canary
         *    `use-application-dns.net` in `DomainBlocklist`.
         */
        private val DOH_BLOCKED_IPS_V4: List<String> = listOf(
            // Cloudflare 1.1.1.1
            "1.1.1.1",
            "1.0.0.1",
            // Google Public DNS
            "8.8.8.8",
            "8.8.4.4",
            // Quad9
            "9.9.9.9",
            "149.112.112.112",
            // AdGuard DNS
            "94.140.14.14",
            "94.140.15.15",
            // OpenDNS / Cisco
            "208.67.222.222",
            "208.67.220.220",
            // CleanBrowsing
            "185.228.168.9",
            "185.228.169.9",
        )
    }
}

