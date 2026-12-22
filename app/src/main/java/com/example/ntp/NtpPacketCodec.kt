package com.example.ntp

import kotlin.math.floor

/**
 * Result of parsing and validating a single RFC 5905 SNTPv4 server response packet.
 */
data class ParsedNtpResponse(
    val clockOffsetMs: Double,
    val roundTripDelayMs: Double,
    val atomicEpochAtResponseMs: Double,
    val stratum: Int,
    val referenceId: String,
    val leapIndicator: Int
)

/**
 * Pure Kotlin RFC 5905 SNTPv4 packet encoder, decoder, and precision clock offset calculator.
 */
object NtpPacketCodec {
    const val NTP_PACKET_SIZE = 48
    const val NTP_PORT = 123

    // Seconds between 1900-01-01T00:00:00Z (NTP Epoch) and 1970-01-01T00:00:00Z (Unix Epoch).
    const val OFFSET_1900_TO_1970_SECONDS = 2_208_988_800L
    private const val TWO_POW_32 = 4_294_967_296.0
    private const val TWO_POW_32_LONG = 0x1_0000_0000L

    private const val ORIGINATE_TIME_OFFSET = 24
    private const val RECEIVE_TIME_OFFSET = 32
    private const val TRANSMIT_TIME_OFFSET = 40
    private const val REFERENCE_ID_OFFSET = 12

    private const val NTP_MODE_CLIENT = 3
    private const val NTP_MODE_SERVER = 4
    private const val NTP_MODE_BROADCAST = 5
    private const val NTP_VERSION_4 = 4
    private const val LEAP_NOSYNC = 3

    /**
     * Builds a 48-byte NTPv4 client request packet with the client's transmit timestamp (T1).
     */
    fun buildRequestPacket(transmitTimeUnixMs: Long): ByteArray {
        val buffer = ByteArray(NTP_PACKET_SIZE)
        // LI = 0 (no warning), VN = 4 (NTPv4), Mode = 3 (client) => 0x23
        buffer[0] = ((NTP_VERSION_4 shl 3) or NTP_MODE_CLIENT).toByte()
        writeTimestamp(buffer, TRANSMIT_TIME_OFFSET, transmitTimeUnixMs.toDouble())
        return buffer
    }

    /**
     * Validates and parses an RFC 5905 server response packet.
     *
     * @param responsePacket Raw UDP payload received from the NTP server.
     * @param requestPacket The exact request packet originally transmitted (used to match originate timestamp).
     * @param t1UnixMs Local client timestamp when request was sent (ms since Unix epoch).
     * @param t4UnixMs Local client timestamp when response arrived (computed via monotonic delta from T1).
     * @throws IllegalArgumentException if the packet violates RFC 5905 validity checks.
     */
    fun parseResponsePacket(
        responsePacket: ByteArray,
        requestPacket: ByteArray,
        t1UnixMs: Double,
        t4UnixMs: Double
    ): ParsedNtpResponse {
        require(responsePacket.size >= NTP_PACKET_SIZE) {
            "NTP packet too short: ${responsePacket.size} bytes"
        }
        require(requestPacket.size >= NTP_PACKET_SIZE) {
            "Request packet too short: ${requestPacket.size} bytes"
        }

        val firstByte = responsePacket[0].toInt() and 0xFF
        val leapIndicator = (firstByte ushr 6) and 0x03
        val mode = firstByte and 0x07
        val stratum = responsePacket[1].toInt() and 0xFF

        require(leapIndicator != LEAP_NOSYNC) {
            "Server clock is unsynchronized (LI=3)"
        }
        require(mode == NTP_MODE_SERVER || mode == NTP_MODE_BROADCAST) {
            "Unexpected NTP mode: $mode"
        }
        require(stratum in 1..15) {
            "Invalid NTP stratum: $stratum"
        }

        // Verify originate timestamp matches our transmitted T1 bytes to prevent stale/spoofed packets.
        for (i in 0 until 8) {
            if (responsePacket[ORIGINATE_TIME_OFFSET + i] != requestPacket[TRANSMIT_TIME_OFFSET + i]) {
                throw IllegalArgumentException("Originate timestamp mismatch")
            }
        }

        val t2UnixMs = readTimestampUnixMs(responsePacket, RECEIVE_TIME_OFFSET)
        val t3UnixMs = readTimestampUnixMs(responsePacket, TRANSMIT_TIME_OFFSET)

        require(t2UnixMs != 0.0 && t3UnixMs != 0.0) {
            "Server returned zero timestamp"
        }

        val roundTripDelayMs = ((t4UnixMs - t1UnixMs) - (t3UnixMs - t2UnixMs)).coerceAtLeast(0.0)
        val clockOffsetMs = ((t2UnixMs - t1UnixMs) + (t3UnixMs - t4UnixMs)) / 2.0
        val atomicEpochAtResponseMs = t4UnixMs + clockOffsetMs

        return ParsedNtpResponse(
            clockOffsetMs = clockOffsetMs,
            roundTripDelayMs = roundTripDelayMs,
            atomicEpochAtResponseMs = atomicEpochAtResponseMs,
            stratum = stratum,
            referenceId = decodeReferenceId(responsePacket, stratum),
            leapIndicator = leapIndicator
        )
    }

    /**
     * Writes a Unix millisecond timestamp as a 64-bit NTP timestamp (32-bit seconds + 32-bit fraction).
     */
    fun writeTimestamp(buffer: ByteArray, offset: Int, unixMs: Double) {
        val totalSeconds = floor(unixMs / 1000.0).toLong()
        val fractionalMs = unixMs - (totalSeconds * 1000.0)
        val ntpSeconds = (totalSeconds + OFFSET_1900_TO_1970_SECONDS) and 0xFFFFFFFFL
        val fraction = ((fractionalMs / 1000.0) * TWO_POW_32).toLong() and 0xFFFFFFFFL

        writeUInt32(buffer, offset, ntpSeconds)
        writeUInt32(buffer, offset + 4, fraction)
    }

    /**
     * Reads a 64-bit NTP timestamp into Unix epoch milliseconds with sub-millisecond precision.
     * Supports both NTP Era 0 (1970..2036) and NTP Era 1 (2036..2104).
     */
    fun readTimestampUnixMs(buffer: ByteArray, offset: Int): Double {
        val seconds = readUInt32(buffer, offset)
        val fraction = readUInt32(buffer, offset + 4)
        if (seconds == 0L && fraction == 0L) return 0.0

        val unixSeconds = if ((seconds and 0x8000_0000L) != 0L) {
            // Era 0: MSB is 1 (1968..2036)
            seconds - OFFSET_1900_TO_1970_SECONDS
        } else {
            // Era 1: MSB wrapped to 0 (2036..2104)
            seconds + (TWO_POW_32_LONG - OFFSET_1900_TO_1970_SECONDS)
        }

        return (unixSeconds * 1000.0) + (fraction.toDouble() * 1000.0 / TWO_POW_32)
    }

    private fun decodeReferenceId(buffer: ByteArray, stratum: Int): String {
        return if (stratum == 1) {
            val chars = StringBuilder(4)
            for (i in 0 until 4) {
                val b = buffer[REFERENCE_ID_OFFSET + i].toInt() and 0xFF
                if (b in 32..126) {
                    chars.append(b.toChar())
                }
            }
            chars.toString().ifBlank { "ATOM" }
        } else {
            val b0 = buffer[REFERENCE_ID_OFFSET].toInt() and 0xFF
            val b1 = buffer[REFERENCE_ID_OFFSET + 1].toInt() and 0xFF
            val b2 = buffer[REFERENCE_ID_OFFSET + 2].toInt() and 0xFF
            val b3 = buffer[REFERENCE_ID_OFFSET + 3].toInt() and 0xFF
            "$b0.$b1.$b2.$b3"
        }
    }

    private fun readUInt32(buffer: ByteArray, offset: Int): Long {
        val b0 = (buffer[offset].toInt() and 0xFF).toLong()
        val b1 = (buffer[offset + 1].toInt() and 0xFF).toLong()
        val b2 = (buffer[offset + 2].toInt() and 0xFF).toLong()
        val b3 = (buffer[offset + 3].toInt() and 0xFF).toLong()
        return (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }

    private fun writeUInt32(buffer: ByteArray, offset: Int, value: Long) {
        buffer[offset] = ((value ushr 24) and 0xFF).toByte()
        buffer[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buffer[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buffer[offset + 3] = (value and 0xFF).toByte()
    }
}
