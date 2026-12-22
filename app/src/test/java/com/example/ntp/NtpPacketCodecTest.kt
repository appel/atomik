package com.example.ntp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NtpPacketCodecTest {

    @Test
    fun buildAndReadTimestamp_preservesMillisecondPrecision() {
        val sampleUnixMs = 1_764_784_462_750L // 2025-12-03T...750Z
        val request = NtpPacketCodec.buildRequestPacket(sampleUnixMs)

        assertEquals(NtpPacketCodec.NTP_PACKET_SIZE, request.size)
        // VN = 4, Mode = 3 => 0x23
        assertEquals(0x23, request[0].toInt() and 0xFF)

        val decodedMs = NtpPacketCodec.readTimestampUnixMs(request, 40)
        assertEquals(sampleUnixMs.toDouble(), decodedMs, 0.001)
    }

    @Test
    fun parseResponsePacket_computesAccurateOffsetAndRtt() {
        // Suppose true atomic time is 500 ms AHEAD of the local device clock (+500 ms offset).
        // Network takes 20 ms outbound, server processes for 2 ms, network takes 20 ms return.
        // Local T1 = 1_764_784_462_000.0
        // Server T2 = T1 + 500 + 20 = 1_764_784_462_520.0
        // Server T3 = T2 + 2        = 1_764_784_462_522.0
        // Local T4 = T1 + 20 + 2 + 20 = 1_764_784_462_042.0
        // Expected RTT = (42) - (2) = 40.0 ms
        // Expected Offset = ((520) + (480)) / 2 = +500.0 ms
        val t1 = 1_764_784_462_000L
        val t2 = 1_764_784_462_520.0
        val t3 = 1_764_784_462_522.0
        val t4 = 1_764_784_462_042.0

        val request = NtpPacketCodec.buildRequestPacket(t1)
        val response = ByteArray(NtpPacketCodec.NTP_PACKET_SIZE)
        // LI = 0, VN = 4, Mode = 4 (server) => 0x24
        response[0] = 0x24
        // Stratum 1
        response[1] = 1
        // Reference ID = "GOOG"
        response[12] = 'G'.code.toByte()
        response[13] = 'O'.code.toByte()
        response[14] = 'O'.code.toByte()
        response[15] = 'G'.code.toByte()
        // Copy T1 into Originate Timestamp (bytes 24..31)
        System.arraycopy(request, 40, response, 24, 8)
        // Write T2 (bytes 32..39) and T3 (bytes 40..47)
        NtpPacketCodec.writeTimestamp(response, 32, t2)
        NtpPacketCodec.writeTimestamp(response, 40, t3)

        val parsed = NtpPacketCodec.parseResponsePacket(
            responsePacket = response,
            requestPacket = request,
            t1UnixMs = t1.toDouble(),
            t4UnixMs = t4
        )

        assertEquals(500.0, parsed.clockOffsetMs, 0.01)
        assertEquals(40.0, parsed.roundTripDelayMs, 0.01)
        assertEquals(t4 + 500.0, parsed.atomicEpochAtResponseMs, 0.01)
        assertEquals(1, parsed.stratum)
        assertEquals("GOOG", parsed.referenceId)
    }

    @Test
    fun parseResponsePacket_rejectsKissOfDeathStratumZero() {
        val t1 = 1_764_784_462_000L
        val request = NtpPacketCodec.buildRequestPacket(t1)
        val response = ByteArray(NtpPacketCodec.NTP_PACKET_SIZE)
        response[0] = 0x24
        response[1] = 0 // Stratum 0 KoD
        System.arraycopy(request, 40, response, 24, 8)
        NtpPacketCodec.writeTimestamp(response, 32, t1 + 10.0)
        NtpPacketCodec.writeTimestamp(response, 40, t1 + 11.0)

        assertThrows(IllegalArgumentException::class.java) {
            NtpPacketCodec.parseResponsePacket(response, request, t1.toDouble(), t1 + 25.0)
        }
    }

    @Test
    fun parseResponsePacket_rejectsOriginateMismatch() {
        val t1 = 1_764_784_462_000L
        val request = NtpPacketCodec.buildRequestPacket(t1)
        val response = ByteArray(NtpPacketCodec.NTP_PACKET_SIZE)
        response[0] = 0x24
        response[1] = 1
        // Wrong originate timestamp
        NtpPacketCodec.writeTimestamp(response, 24, t1 - 5000.0)
        NtpPacketCodec.writeTimestamp(response, 32, t1 + 10.0)
        NtpPacketCodec.writeTimestamp(response, 40, t1 + 11.0)

        assertThrows(IllegalArgumentException::class.java) {
            NtpPacketCodec.parseResponsePacket(response, request, t1.toDouble(), t1 + 25.0)
        }
    }
}
