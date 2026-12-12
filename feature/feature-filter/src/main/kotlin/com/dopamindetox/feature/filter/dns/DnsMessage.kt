package com.dopamindetox.feature.filter.dns

/**
 * Minimaler DNS-Parser/-Builder für den Filter-Hot-Path.
 *
 * Wir lesen nur die erste Frage einer Anfrage (Name + Typ) und bauen drei
 * Arten von Antworten, jeweils als Kopie von Header + Frage:
 *
 *  - **NXDOMAIN** (`rcode = 3`) für gesperrte Domains,
 *  - **NODATA** (`rcode = 0`, keine Antworten), z. B. für AAAA-Anfragen auf
 *    SafeSearch-Domains, damit der Client die IPv4-Umleitung nutzt,
 *  - **A-Antworten** mit festen IPv4-Adressen für die SafeSearch-Umleitung.
 *
 * Alle Offsets beziehen sich auf das DNS-Payload innerhalb des
 * IP/UDP-Pakets (`offset`, `length`).
 */
object DnsMessage {

    const val HEADER_LEN: Int = 12
    const val TYPE_A: Int = 1
    const val TYPE_AAAA: Int = 28
    const val RCODE_NOERROR: Int = 0
    const val RCODE_NXDOMAIN: Int = 3

    private const val QR_BIT_MASK: Int = 0x8000
    private const val RA_BIT_MASK: Int = 0x0080
    private const val RCODE_MASK: Int = 0x000F
    private const val LABEL_POINTER_MASK: Int = 0xC0
    private const val MAX_POINTER_HOPS = 16

    /** Name und Typ der ersten Frage, oder `null` bei kaputten Paketen. */
    fun readQuestion(packet: ByteArray, offset: Int, length: Int): Question? = runCatching {
        if (length < HEADER_LEN) return@runCatching null
        val qdCount = readShort(packet, offset + 4)
        if (qdCount == 0) return@runCatching null
        val (name, nameEnd) = readName(packet, offset, length, offset + HEADER_LEN)
            ?: return@runCatching null
        if (nameEnd + 4 > offset + length) return@runCatching null
        Question(name = name, type = readShort(packet, nameEnd), questionEnd = nameEnd + 4)
    }.getOrNull()

    /** Antwort ohne Records mit dem gegebenen [rcode] (NXDOMAIN oder NODATA). */
    fun buildEmptyResponse(
        query: ByteArray,
        offset: Int,
        question: Question,
        rcode: Int,
    ): ByteArray = buildResponse(query, offset, question, rcode, emptyList(), ttlSeconds = 0)

    /** A-Antwort mit [ipv4Addresses] (je 4 Byte) für den Namen der Frage. */
    fun buildAddressResponse(
        query: ByteArray,
        offset: Int,
        question: Question,
        ipv4Addresses: List<ByteArray>,
        ttlSeconds: Int,
    ): ByteArray = buildResponse(query, offset, question, RCODE_NOERROR, ipv4Addresses, ttlSeconds)

    // --- internals ---------------------------------------------------------

    private fun buildResponse(
        query: ByteArray,
        offset: Int,
        question: Question,
        rcode: Int,
        answers: List<ByteArray>,
        ttlSeconds: Int,
    ): ByteArray {
        val headerAndQuestionLen = question.questionEnd - offset
        val response = ByteArray(headerAndQuestionLen + answers.size * ANSWER_RECORD_LEN)
        System.arraycopy(query, offset, response, 0, headerAndQuestionLen)

        var flags = readShort(response, 2)
        flags = flags or QR_BIT_MASK or RA_BIT_MASK
        flags = (flags and RCODE_MASK.inv()) or rcode
        writeShort(response, 2, flags)
        writeShort(response, 4, 1) // QDCOUNT
        writeShort(response, 6, answers.size) // ANCOUNT
        writeShort(response, 8, 0) // NSCOUNT
        writeShort(response, 10, 0) // ARCOUNT

        var cursor = headerAndQuestionLen
        for (address in answers) {
            // Name als Zeiger auf die Frage (Offset 12 im DNS-Paket).
            response[cursor] = 0xC0.toByte()
            response[cursor + 1] = HEADER_LEN.toByte()
            writeShort(response, cursor + 2, TYPE_A)
            writeShort(response, cursor + 4, 1) // CLASS IN
            writeInt(response, cursor + 6, ttlSeconds)
            writeShort(response, cursor + 10, 4) // RDLENGTH
            System.arraycopy(address, 0, response, cursor + 12, 4)
            cursor += ANSWER_RECORD_LEN
        }
        return response
    }

    /** Liest einen (ggf. komprimierten) Namen; liefert Name und Ende im Paket. */
    private fun readName(
        packet: ByteArray,
        dnsOffset: Int,
        dnsLength: Int,
        position: Int,
    ): Pair<String, Int>? {
        val builder = StringBuilder()
        var cursor = position
        var firstHopEnd = -1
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
                val pointer = ((labelLen and 0x3F) shl 8) or (packet[cursor + 1].toInt() and 0xFF)
                if (firstHopEnd == -1) firstHopEnd = cursor + 2
                cursor = dnsOffset + pointer
                continue
            }

            val labelStart = cursor + 1
            val labelEnd = labelStart + labelLen
            if (labelEnd > dnsOffset + dnsLength) return null
            if (builder.isNotEmpty()) builder.append('.')
            for (i in labelStart until labelEnd) {
                val b = packet[i].toInt() and 0xFF
                builder.append(if (b in 'A'.code..'Z'.code) (b + 32).toChar() else b.toChar())
            }
            cursor = labelEnd
        }
        return builder.toString() to firstHopEnd
    }

    private fun readShort(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 8) or (buf[off + 1].toInt() and 0xFF)

    private fun writeShort(buf: ByteArray, off: Int, value: Int) {
        buf[off] = ((value ushr 8) and 0xFF).toByte()
        buf[off + 1] = (value and 0xFF).toByte()
    }

    private fun writeInt(buf: ByteArray, off: Int, value: Int) {
        writeShort(buf, off, (value ushr 16) and 0xFFFF)
        writeShort(buf, off + 2, value and 0xFFFF)
    }

    /** Name(2) + Typ(2) + Klasse(2) + TTL(4) + Länge(2) + IPv4(4). */
    private const val ANSWER_RECORD_LEN = 16

    class Question(
        val name: String,
        val type: Int,
        /** Position direkt hinter QTYPE/QCLASS im Paket. */
        val questionEnd: Int,
    )
}
