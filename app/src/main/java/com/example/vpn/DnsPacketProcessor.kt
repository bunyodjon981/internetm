package com.example.vpn

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

data class ParsedUdpDnsPacket(
    val ihlBytes: Int,
    val srcIp: ByteArray,
    val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val dnsPayload: ByteArray,
    val question: DnsQuestion?,
)

data class DnsQuestion(
    val txIdBytes: ByteArray,
    val qname: String,
    val qtype: Int,
    val qclass: Int,
)

data class DnsCacheKey(
    val qname: String,
    val qtype: Int,
    val qclass: Int,
)

data class CachedDnsEntry(
    val responseBytes: ByteArray,
    val expiresAtMs: Long,
    val resolver: String,
)

class DnsPacketProcessor {

    private val cache = ConcurrentHashMap<DnsCacheKey, CachedDnsEntry>()

    fun clearCache() {
        cache.clear()
    }

    fun cacheSize(): Int = cache.size

    fun getCachedResponse(question: DnsQuestion, nowMs: Long = System.currentTimeMillis()): CachedDnsEntry? {
        val key = DnsCacheKey(question.qname, question.qtype, question.qclass)
        val entry = cache[key] ?: return null
        if (nowMs > entry.expiresAtMs) {
            cache.remove(key)
            return null
        }
        val cloned = entry.responseBytes.copyOf()
        if (cloned.size >= 2 && question.txIdBytes.size == 2) {
            cloned[0] = question.txIdBytes[0]
            cloned[1] = question.txIdBytes[1]
        }
        return entry.copy(responseBytes = cloned)
    }

    fun putCachedResponse(
        question: DnsQuestion,
        responseBytes: ByteArray,
        ttlSeconds: Long,
        resolver: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (responseBytes.size < 12) return
        // Only cache standard NOERROR (RCODE == 0) responses
        val rcode = responseBytes[3].toInt() and 0x0F
        if (rcode != 0) return
        val key = DnsCacheKey(question.qname, question.qtype, question.qclass)
        cache[key] = CachedDnsEntry(
            responseBytes = responseBytes.copyOf(),
            expiresAtMs = nowMs + ttlSeconds * 1000L,
            resolver = resolver,
        )
        // Evict stale entries if cache grows large
        if (cache.size > 512) {
            cache.entries.removeIf { it.value.expiresAtMs < nowMs }
        }
    }

    fun parseIpv4UdpDns(packet: ByteArray, length: Int): ParsedUdpDnsPacket? {
        if (length < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null

        val ihlBytes = (packet[0].toInt() and 0x0F) * 4
        if (ihlBytes < 20 || ihlBytes + 8 > length) return null

        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return null // UDP only

        val totalLen = ((packet[2].toInt() and 0xFF) shl 8) or (packet[3].toInt() and 0xFF)
        val boundedLen = minOf(totalLen, length)
        if (ihlBytes + 8 > boundedLen) return null

        val srcPort = ((packet[ihlBytes].toInt() and 0xFF) shl 8) or (packet[ihlBytes + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihlBytes + 2].toInt() and 0xFF) shl 8) or (packet[ihlBytes + 3].toInt() and 0xFF)
        if (dstPort != 53) return null

        val dnsOffset = ihlBytes + 8
        val dnsLength = boundedLen - dnsOffset
        if (dnsLength < 12) return null

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val dnsPayload = packet.copyOfRange(dnsOffset, dnsOffset + dnsLength)
        val question = parseDnsQuestion(dnsPayload)

        return ParsedUdpDnsPacket(
            ihlBytes = ihlBytes,
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            question = question,
        )
    }

    fun parseDnsQuestion(dnsPayload: ByteArray): DnsQuestion? {
        if (dnsPayload.size < 12) return null
        val txId = byteArrayOf(dnsPayload[0], dnsPayload[1])
        val qdCount = ((dnsPayload[4].toInt() and 0xFF) shl 8) or (dnsPayload[5].toInt() and 0xFF)
        if (qdCount < 1) return null

        val nameBuilder = StringBuilder()
        var pos = 12
        var steps = 0
        while (pos < dnsPayload.size && steps < 128) {
            steps++
            val labelLen = dnsPayload[pos].toInt() and 0xFF
            if (labelLen == 0) {
                pos++
                break
            }
            if ((labelLen and 0xC0) == 0xC0) {
                pos += 2
                break
            }
            pos++
            if (pos + labelLen > dnsPayload.size) return null
            if (nameBuilder.isNotEmpty()) nameBuilder.append('.')
            for (i in 0 until labelLen) {
                nameBuilder.append((dnsPayload[pos + i].toInt() and 0xFF).toChar())
            }
            pos += labelLen
        }
        if (pos + 4 > dnsPayload.size) return null
        val qtype = ((dnsPayload[pos].toInt() and 0xFF) shl 8) or (dnsPayload[pos + 1].toInt() and 0xFF)
        val qclass = ((dnsPayload[pos + 2].toInt() and 0xFF) shl 8) or (dnsPayload[pos + 3].toInt() and 0xFF)

        return DnsQuestion(
            txIdBytes = txId,
            qname = nameBuilder.toString().lowercase(),
            qtype = qtype,
            qclass = qclass,
        )
    }

    fun buildIpv4UdpResponse(
        request: ParsedUdpDnsPacket,
        dnsResponse: ByteArray,
    ): ByteArray {
        val udpLength = 8 + dnsResponse.size
        val totalLength = 20 + udpLength
        val out = ByteArray(totalLength)

        // IPv4 Header (20 bytes)
        out[0] = 0x45.toByte()
        out[1] = 0x00
        out[2] = ((totalLength ushr 8) and 0xFF).toByte()
        out[3] = (totalLength and 0xFF).toByte()
        out[4] = dnsResponse.getOrElse(0) { 0 }
        out[5] = dnsResponse.getOrElse(1) { 1 }
        out[6] = 0x40.toByte() // Don't fragment
        out[7] = 0x00
        out[8] = 64.toByte() // TTL
        out[9] = 17.toByte() // UDP
        out[10] = 0x00
        out[11] = 0x00
        // Swap src/dst IPs
        System.arraycopy(request.dstIp, 0, out, 12, 4)
        System.arraycopy(request.srcIp, 0, out, 16, 4)

        val ipChecksum = computeChecksum(out, 0, 20)
        out[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        out[11] = (ipChecksum and 0xFF).toByte()

        // UDP Header (8 bytes)
        out[20] = 0x00
        out[21] = 53.toByte() // Src port = 53
        out[22] = ((request.srcPort ushr 8) and 0xFF).toByte()
        out[23] = (request.srcPort and 0xFF).toByte()
        out[24] = ((udpLength ushr 8) and 0xFF).toByte()
        out[25] = (udpLength and 0xFF).toByte()
        out[26] = 0x00
        out[27] = 0x00

        System.arraycopy(dnsResponse, 0, out, 28, dnsResponse.size)

        val udpChecksum = computeUdpChecksum(
            srcIp = request.dstIp,
            dstIp = request.srcIp,
            udpSegment = out,
            udpOffset = 20,
            udpLength = udpLength,
        )
        out[26] = ((udpChecksum ushr 8) and 0xFF).toByte()
        out[27] = (udpChecksum and 0xFF).toByte()

        return out
    }

    fun buildDnsQueryPayload(domain: String, txId: Int, qtype: Int = 1): ByteArray {
        val baos = ByteArrayOutputStream()
        // Header (12 bytes)
        baos.write((txId ushr 8) and 0xFF)
        baos.write(txId and 0xFF)
        baos.write(0x01) // RD = 1
        baos.write(0x00)
        baos.write(0x00)
        baos.write(0x01) // QDCOUNT = 1
        baos.write(0x00)
        baos.write(0x00) // ANCOUNT = 0
        baos.write(0x00)
        baos.write(0x00) // NSCOUNT = 0
        baos.write(0x00)
        baos.write(0x00) // ARCOUNT = 0

        domain.trimEnd('.').split('.').filter { it.isNotEmpty() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            baos.write(bytes.size.coerceAtMost(63))
            baos.write(bytes, 0, bytes.size.coerceAtMost(63))
        }
        baos.write(0x00) // Root label
        baos.write((qtype ushr 8) and 0xFF)
        baos.write(qtype and 0xFF)
        baos.write(0x00)
        baos.write(0x01) // QCLASS = IN
        return baos.toByteArray()
    }

    private fun computeChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        if (i < end) {
            sum += (data[i].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun computeUdpChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        udpSegment: ByteArray,
        udpOffset: Int,
        udpLength: Int,
    ): Int {
        val pseudo = ByteBuffer.allocate(12 + udpLength)
        pseudo.put(srcIp, 0, 4)
        pseudo.put(dstIp, 0, 4)
        pseudo.put(0.toByte())
        pseudo.put(17.toByte())
        pseudo.putShort(udpLength.toShort())
        pseudo.put(udpSegment, udpOffset, udpLength)
        val raw = pseudo.array()
        val checksum = computeChecksum(raw, 0, raw.size)
        return if (checksum == 0) 0xFFFF else checksum
    }
}
