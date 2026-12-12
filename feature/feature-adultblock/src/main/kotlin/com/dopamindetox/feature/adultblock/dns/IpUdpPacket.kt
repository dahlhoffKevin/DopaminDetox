package com.dopamindetox.feature.adultblock.dns

/**
 * Layer-3+4-Wrapping für unseren DNS-Sinkhole.
 *
 * Der VpnService bekommt rohe IP-Pakete aus dem Tunnel. Wir interessieren
 * uns nur für IPv4 + UDP + Dest-Port 53. Alles andere wird im Service
 * verworfen (passiert in der Praxis kaum, weil wir nur die DNS-Route in
 * den Tunnel pushen).
 *
 * Diese Klasse parst eingehende Pakete in Felder und kann Antworten in den
 * Buffer schreiben (IP-Adressen und UDP-Ports swappen, neue Längen,
 * Header-Checksum + UDP-Checksum neu berechnen).
 *
 * IPv6 wird bewusst NICHT unterstützt — Phase 4a. Wenn der Tunnel später
 * auch IPv6-DNS-Routes pusht, kommt eine eigene v6-Variante dazu.
 *
 * Referenzen: RFC 791 (IPv4), RFC 768 (UDP).
 */
object IpUdpPacket {

    const val IPV4_HEADER_MIN: Int = 20
    const val UDP_HEADER_LEN: Int = 8
    const val PROTOCOL_UDP: Int = 17
    private const val IP_VERSION_IPV4: Int = 4

    /**
     * Parst die wichtigsten Felder eines IPv4+UDP-Pakets. Liefert `null`,
     * wenn das Paket nicht IPv4+UDP ist oder zu kurz für sinnvolle
     * Auswertung.
     */
    fun parse(buffer: ByteArray, length: Int): Parsed? = runCatching {
        if (length < IPV4_HEADER_MIN + UDP_HEADER_LEN) return@runCatching null
        val versionAndIhl = buffer[0].toInt() and 0xFF
        val version = versionAndIhl ushr 4
        if (version != IP_VERSION_IPV4) return@runCatching null
        val ihl = (versionAndIhl and 0x0F) * 4
        if (ihl < IPV4_HEADER_MIN) return@runCatching null
        val protocol = buffer[9].toInt() and 0xFF
        if (protocol != PROTOCOL_UDP) return@runCatching null

        val totalLength = readShort(buffer, 2)
        if (totalLength > length) return@runCatching null

        val srcIp = buffer.copyOfRange(12, 16)
        val dstIp = buffer.copyOfRange(16, 20)

        val udpStart = ihl
        val srcPort = readShort(buffer, udpStart)
        val dstPort = readShort(buffer, udpStart + 2)
        val udpLength = readShort(buffer, udpStart + 4)
        if (udpLength < UDP_HEADER_LEN) return@runCatching null

        val payloadOffset = udpStart + UDP_HEADER_LEN
        val payloadLength = udpLength - UDP_HEADER_LEN
        if (payloadOffset + payloadLength > totalLength) return@runCatching null

        Parsed(
            ihl = ihl,
            totalLength = totalLength,
            srcIp = srcIp,
            dstIp = dstIp,
            udpStart = udpStart,
            srcPort = srcPort,
            dstPort = dstPort,
            payloadOffset = payloadOffset,
            payloadLength = payloadLength,
        )
    }.getOrNull()

    /**
     * Baut ein Response-Paket: IP-Adressen geswappt, Ports geswappt, neuer
     * UDP-Payload eingesetzt, alle Längen und Checksums neu gerechnet.
     * Kopiert den IPv4-Header (inkl. eventueller Options) aus [request].
     *
     * Liefert ein frisches Byte-Array mit der gesamten Paketlänge — kann
     * direkt in den VpnService-Tunnel geschrieben werden.
     */
    fun buildResponse(
        request: ByteArray,
        parsedRequest: Parsed,
        responsePayload: ByteArray,
    ): ByteArray {
        val totalLen = parsedRequest.ihl + UDP_HEADER_LEN + responsePayload.size
        val out = ByteArray(totalLen)

        // 1. IP-Header kopieren.
        System.arraycopy(request, 0, out, 0, parsedRequest.ihl)
        // 2. Total-Length im IP-Header aktualisieren.
        writeShort(out, 2, totalLen)
        // 3. IP-Identification frisch setzen (random reicht — wir reusen
        // nichts, sonst würden Fragment-Reassemblies kollidieren). Kein
        // Krypto, hier reicht ein simpler Hash.
        val id = (System.nanoTime() and 0xFFFF).toInt()
        writeShort(out, 4, id)
        // 4. TTL auf einen frischen Wert (64 ist Standard).
        out[8] = 64
        // 5. IP-Adressen swappen.
        System.arraycopy(parsedRequest.dstIp, 0, out, 12, 4)
        System.arraycopy(parsedRequest.srcIp, 0, out, 16, 4)
        // 6. IP-Header-Checksum neu rechnen.
        writeShort(out, 10, 0)
        val ipChecksum = checksum(out, 0, parsedRequest.ihl)
        writeShort(out, 10, ipChecksum)

        // 7. UDP-Header schreiben. Ports geswappt, Länge = UDP_HEADER+payload.
        val udpStart = parsedRequest.ihl
        writeShort(out, udpStart, parsedRequest.dstPort)
        writeShort(out, udpStart + 2, parsedRequest.srcPort)
        val udpLength = UDP_HEADER_LEN + responsePayload.size
        writeShort(out, udpStart + 4, udpLength)
        // UDP-Checksum erstmal auf 0 (IPv4 erlaubt das — der Empfänger
        // ignoriert dann die Prüfung). Wir setzen sie aber korrekt, weil
        // einige Stacks unprüfbare UDP-Pakete verwerfen.
        writeShort(out, udpStart + 6, 0)
        // 8. Payload kopieren.
        System.arraycopy(responsePayload, 0, out, udpStart + UDP_HEADER_LEN, responsePayload.size)
        // 9. UDP-Checksum nachträglich rechnen.
        val udpChecksum = udpChecksum(out, parsedRequest.ihl, udpLength)
        writeShort(out, udpStart + 6, udpChecksum)

        return out
    }

    // --- internals ---------------------------------------------------------

    /**
     * 16-Bit-Internet-Checksum nach RFC 1071. Liest Halb-Wörter aus
     * [data]+[offset]..[offset+length-1], summiert, klappt Übertrag, gibt
     * Einerkomplement zurück.
     */
    private fun checksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            val hi = data[i].toInt() and 0xFF
            val lo = data[i + 1].toInt() and 0xFF
            sum += ((hi shl 8) or lo).toLong()
            i += 2
        }
        if (i < end) {
            val hi = data[i].toInt() and 0xFF
            sum += (hi shl 8).toLong()
        }
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    /**
     * UDP-Checksum nach RFC 768 inklusive Pseudo-Header (Src-IP, Dst-IP,
     * Zero, Protocol, UDP-Length). [out] muss das fertige Paket sein —
     * inklusive IP-Header mit korrekten Adressen — und die UDP-Checksum
     * im Header darf VORHER auf 0 stehen.
     */
    private fun udpChecksum(out: ByteArray, ipHeaderLen: Int, udpLength: Int): Int {
        var sum = 0L
        // Pseudo-Header: Src-IP (4), Dst-IP (4), 0 (1), Protocol (1),
        // UDP-Length (2). Wir lesen Src/Dst direkt aus dem IP-Header.
        for (i in 12 until 20 step 2) {
            val hi = out[i].toInt() and 0xFF
            val lo = out[i + 1].toInt() and 0xFF
            sum += ((hi shl 8) or lo).toLong()
        }
        sum += PROTOCOL_UDP.toLong()
        sum += udpLength.toLong()

        // UDP-Header + Payload.
        var i = ipHeaderLen
        val end = ipHeaderLen + udpLength
        while (i + 1 < end) {
            val hi = out[i].toInt() and 0xFF
            val lo = out[i + 1].toInt() and 0xFF
            sum += ((hi shl 8) or lo).toLong()
            i += 2
        }
        if (i < end) {
            val hi = out[i].toInt() and 0xFF
            sum += (hi shl 8).toLong()
        }
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        val cs = (sum.inv() and 0xFFFF).toInt()
        // UDP-Sonderregel: 0 darf nicht stehen (würde "ungeprüft" bedeuten),
        // also auf 0xFFFF mappen.
        return if (cs == 0) 0xFFFF else cs
    }

    private fun readShort(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 8) or (buf[off + 1].toInt() and 0xFF)

    private fun writeShort(buf: ByteArray, off: Int, value: Int) {
        buf[off] = ((value ushr 8) and 0xFF).toByte()
        buf[off + 1] = (value and 0xFF).toByte()
    }

    /**
     * Schmaler Container für die geparsten Felder eines IPv4+UDP-Pakets.
     * Bewusst keine data class — Performance + wir brauchen kein equals.
     */
    class Parsed(
        val ihl: Int,
        val totalLength: Int,
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val udpStart: Int,
        val srcPort: Int,
        val dstPort: Int,
        val payloadOffset: Int,
        val payloadLength: Int,
    )
}
