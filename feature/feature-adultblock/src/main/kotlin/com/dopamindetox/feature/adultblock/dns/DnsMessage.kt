package com.dopamindetox.feature.adultblock.dns

import java.nio.ByteBuffer

/**
 * Minimaler DNS-Wire-Format-Helfer für unseren Sinkhole-Use-Case.
 *
 * Wir implementieren NUR was nötig ist:
 *  - Domain-Namen aus der ersten Question-Section auslesen, mit
 *    Decompression-Support (RFC 1035 §4.1.4).
 *  - NXDOMAIN-Response aus einer Query bauen (Header kopieren, QR-Bit
 *    setzen, RCODE auf 3, Counts nullen, Question echoen).
 *
 * Was wir NICHT machen:
 *  - Mehrere Questions parsen (>1 ist im echten Traffic praktisch nie zu
 *    sehen, RFC erlaubt es theoretisch).
 *  - Answer/Authority/Additional-Sections lesen.
 *  - DNSSEC / EDNS0 / sonstige Extensions außer dass wir die Bits
 *    unangetastet weiterreichen, wenn wir Upstream-Forwarding machen.
 *
 * Alle Längen sind in Bytes, alle Integers Big-Endian (Network-Byte-Order).
 *
 * Referenz: RFC 1035 §4.1.
 */
object DnsMessage {

    /** Mindestlänge einer DNS-Nachricht: 12-Byte-Header. */
    const val HEADER_LEN: Int = 12

    /** Bit-Maske für das QR-Flag im zweiten Header-Byte-Paar. */
    private const val QR_BIT_MASK: Int = 0x8000

    /** Bit-Maske für RA (Recursion-Available) im Flags-Wort. */
    private const val RA_BIT_MASK: Int = 0x0080

    /** Bit-Maske für die unteren 4 RCODE-Bits. */
    private const val RCODE_MASK: Int = 0x000F

    /** Domain-Label-Längen ≥ 0xC0 sind Compression-Pointer (RFC 1035 §4.1.4). */
    private const val LABEL_POINTER_MASK: Int = 0xC0

    /** RCODE-Wert für NXDOMAIN. */
    const val RCODE_NXDOMAIN: Int = 3

    /**
     * Liest den Domain-Namen aus der ersten Question der DNS-Nachricht
     * [packet] und liefert ihn lowercase, ohne Trailing-Dot. Gibt `null`
     * zurück, wenn das Paket zu kurz oder kaputt ist oder QDCOUNT == 0.
     *
     * [offset] zeigt auf den Anfang des DNS-Headers (NICHT auf den Anfang
     * des IP-Pakets). [length] ist die Länge des DNS-Payloads.
     */
    fun extractFirstQuestionName(
        packet: ByteArray,
        offset: Int,
        length: Int,
    ): String? = runCatching {
        if (length < HEADER_LEN) return@runCatching null
        val qdCount = ((packet[offset + 4].toInt() and 0xFF) shl 8) or
            (packet[offset + 5].toInt() and 0xFF)
        if (qdCount == 0) return@runCatching null

        val nameStart = offset + HEADER_LEN
        readName(packet, offset, length, nameStart)?.first
    }.getOrNull()

    /**
     * Baut eine NXDOMAIN-Response in einen neu allokierten ByteArray.
     *
     * Header-Bytes:
     *  - ID, Opcode, RD: aus Query übernommen
     *  - QR=1, AA=0, TC=0, RA=1, Z=0, RCODE=3
     *  - QDCOUNT=1 (Question wird mit-echoet)
     *  - ANCOUNT=NSCOUNT=ARCOUNT=0
     *
     * Body: bis zum Ende der ersten Question-Section (inklusive QTYPE und
     * QCLASS) wird 1:1 echoed. Alles dahinter wird verworfen.
     */
    fun buildNxDomainResponse(
        query: ByteArray,
        offset: Int,
        length: Int,
    ): ByteArray? {
        if (length < HEADER_LEN) return null
        // Position hinter QNAME ermitteln, dann +4 für QTYPE+QCLASS überspringen.
        val nameStart = offset + HEADER_LEN
        val parsed = readName(query, offset, length, nameStart) ?: return null
        val questionEnd = parsed.second + 4 // QTYPE(2) + QCLASS(2)
        if (questionEnd > offset + length) return null

        val responseLen = questionEnd - offset
        val response = ByteArray(responseLen)
        System.arraycopy(query, offset, response, 0, responseLen)

        // Flags-Wort liegt bei Bytes 2..3 des Headers.
        val flagsHi = response[2].toInt() and 0xFF
        val flagsLo = response[3].toInt() and 0xFF
        var flags = (flagsHi shl 8) or flagsLo
        flags = flags or QR_BIT_MASK
        flags = flags or RA_BIT_MASK
        flags = (flags and RCODE_MASK.inv()) or RCODE_NXDOMAIN
        response[2] = ((flags shr 8) and 0xFF).toByte()
        response[3] = (flags and 0xFF).toByte()

        // QDCOUNT auf 1, alle anderen Counts auf 0.
        response[4] = 0; response[5] = 1
        response[6] = 0; response[7] = 0
        response[8] = 0; response[9] = 0
        response[10] = 0; response[11] = 0

        return response
    }

    /**
     * Liest einen Domain-Namen ab [position] im [packet]-Buffer und liefert
     * (lowercase-Name, Position direkt hinter dem Namen). Folgt
     * Compression-Pointern; gibt `null` zurück, wenn der Buffer kaputt ist
     * oder Pointer-Schleifen entstehen.
     *
     * Wichtig: für die Längenrechnung danach (z.B. Question-Section-Ende)
     * brauchen wir die *flache* Position hinter dem Namen — die ist nach
     * dem ersten Pointer-Hop fix (Pointer ist immer 2 Bytes), nicht hinter
     * dem aufgelösten Ziel.
     */
    private fun readName(
        packet: ByteArray,
        dnsOffset: Int,
        dnsLength: Int,
        position: Int,
    ): Pair<String, Int>? {
        val builder = StringBuilder()
        var cursor = position
        var firstHopEnd: Int = -1
        var hopBudget = MAX_POINTER_HOPS

        while (true) {
            if (cursor < dnsOffset || cursor >= dnsOffset + dnsLength) return null
            val labelLen = packet[cursor].toInt() and 0xFF

            if (labelLen == 0) {
                cursor += 1
                if (firstHopEnd == -1) firstHopEnd = cursor
                break
            }

            if ((labelLen and LABEL_POINTER_MASK) == LABEL_POINTER_MASK) {
                if (cursor + 1 >= dnsOffset + dnsLength) return null
                if (--hopBudget < 0) return null
                val pointerLo = packet[cursor + 1].toInt() and 0xFF
                val pointerOffsetInDns = ((labelLen and 0x3F) shl 8) or pointerLo
                if (firstHopEnd == -1) firstHopEnd = cursor + 2
                cursor = dnsOffset + pointerOffsetInDns
                continue
            }

            // Reguläres Label.
            val labelStart = cursor + 1
            val labelEnd = labelStart + labelLen
            if (labelEnd > dnsOffset + dnsLength) return null
            if (builder.isNotEmpty()) builder.append('.')
            for (i in labelStart until labelEnd) {
                val b = packet[i].toInt() and 0xFF
                val c = if (b in 'A'.code..'Z'.code) (b + 32).toChar() else b.toChar()
                builder.append(c)
            }
            cursor = labelEnd
        }

        return builder.toString() to firstHopEnd
    }

    private const val MAX_POINTER_HOPS = 16
}

/**
 * Wickelt einen DNS-Header in eine Mini-DSL, damit Tests den Inhalt
 * inspizieren können, ohne magic-byte-Indices zu wiederholen. Nur lesend,
 * keine Mutation.
 */
class DnsHeaderView(private val packet: ByteArray, private val offset: Int) {
    val id: Int
        get() = readShort(0)
    val isResponse: Boolean
        get() = (readShort(2) and 0x8000) != 0
    val rcode: Int
        get() = readShort(2) and 0x000F
    val qdCount: Int
        get() = readShort(4)

    private fun readShort(byteOffset: Int): Int {
        val hi = packet[offset + byteOffset].toInt() and 0xFF
        val lo = packet[offset + byteOffset + 1].toInt() and 0xFF
        return (hi shl 8) or lo
    }
}

/** Convenience-Helper für ByteBuffer-zentrierte Aufrufer. */
fun ByteBuffer.dnsQuestionName(): String? {
    val arr = ByteArray(remaining())
    val pos = position()
    get(arr)
    position(pos)
    return DnsMessage.extractFirstQuestionName(arr, 0, arr.size)
}
