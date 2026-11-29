package com.example

import com.example.vpn.DnsPacketProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun dnsPacketProcessor_parsesAndBuildsValidIpv4UdpResponse() {
        val processor = DnsPacketProcessor()
        val dnsQuery = processor.buildDnsQueryPayload("cdn1.telegram-cdn.org", txId = 0x1234, qtype = 1)
        val parsedQuestion = processor.parseDnsQuestion(dnsQuery)
        assertNotNull(parsedQuestion)
        assertEquals("cdn1.telegram-cdn.org", parsedQuestion?.qname)
        assertEquals(1, parsedQuestion?.qtype)

        // Wrap DNS query in a synthetic IPv4 + UDP packet (src 10.255.0.2:45000 -> dst 10.255.0.1:53)
        val totalLen = 20 + 8 + dnsQuery.size
        val raw = ByteArray(totalLen)
        raw[0] = 0x45.toByte()
        raw[2] = ((totalLen ushr 8) and 0xFF).toByte()
        raw[3] = (totalLen and 0xFF).toByte()
        raw[8] = 64
        raw[9] = 17 // UDP
        // src IP 10.255.0.2
        raw[12] = 10; raw[13] = 255.toByte(); raw[14] = 0; raw[15] = 2
        // dst IP 10.255.0.1
        raw[16] = 10; raw[17] = 255.toByte(); raw[18] = 0; raw[19] = 1
        // src port 45000, dst port 53
        raw[20] = (45000 ushr 8).toByte(); raw[21] = (45000 and 0xFF).toByte()
        raw[22] = 0; raw[23] = 53
        val udpLen = 8 + dnsQuery.size
        raw[24] = (udpLen ushr 8).toByte(); raw[25] = (udpLen and 0xFF).toByte()
        System.arraycopy(dnsQuery, 0, raw, 28, dnsQuery.size)

        val parsedPacket = processor.parseIpv4UdpDns(raw, raw.size)
        assertNotNull(parsedPacket)
        assertEquals(45000, parsedPacket?.srcPort)
        assertEquals(53, parsedPacket?.dstPort)

        // Cache response and verify Transaction ID patching on subsequent query
        val fakeResponse = dnsQuery.copyOf()
        fakeResponse[2] = 0x81.toByte() // QR=1, RD=1
        fakeResponse[3] = 0x80.toByte() // RA=1, RCODE=0
        processor.putCachedResponse(parsedQuestion!!, fakeResponse, ttlSeconds = 120, resolver = "1.1.1.1")

        val secondQuery = processor.buildDnsQueryPayload("cdn1.telegram-cdn.org", txId = 0xABCD, qtype = 1)
        val secondQuestion = processor.parseDnsQuestion(secondQuery)!!
        val cached = processor.getCachedResponse(secondQuestion)
        assertNotNull(cached)
        assertEquals(0xAB.toByte(), cached!!.responseBytes[0])
        assertEquals(0xCD.toByte(), cached.responseBytes[1])

        val responseIpv4Packet = processor.buildIpv4UdpResponse(parsedPacket!!, cached.responseBytes)
        // Verify swapped source/dest IP and source port 53 -> dest port 45000
        assertArrayEquals(byteArrayOf(10, 255.toByte(), 0, 1), responseIpv4Packet.copyOfRange(12, 16))
        assertArrayEquals(byteArrayOf(10, 255.toByte(), 0, 2), responseIpv4Packet.copyOfRange(16, 20))
        assertEquals(53, ((responseIpv4Packet[20].toInt() and 0xFF) shl 8) or (responseIpv4Packet[21].toInt() and 0xFF))
        assertEquals(45000, ((responseIpv4Packet[22].toInt() and 0xFF) shl 8) or (responseIpv4Packet[23].toInt() and 0xFF))
    }

    @Test
    fun dnsPacketProcessor_rejectsNonDnsPorts() {
        val processor = DnsPacketProcessor()
        val raw = ByteArray(40)
        raw[0] = 0x45.toByte()
        raw[9] = 17
        raw[22] = 0x01; raw[23] = 0xBB.toByte() // port 443
        assertNull(processor.parseIpv4UdpDns(raw, raw.size))
    }

    @Test
    fun speedFormatters_displayKbPerSecondAccurately() {
        assertEquals("0 KB/s", com.example.model.formatSpeedKb(0L))
        assertEquals("250 KB/s", com.example.model.formatSpeedKb(250 * 1024L))
        assertEquals("1536 KB/s (1.5 MB/s)", com.example.model.formatSpeedKbWithMb((1.5 * 1024 * 1024).toLong()))
    }
}
