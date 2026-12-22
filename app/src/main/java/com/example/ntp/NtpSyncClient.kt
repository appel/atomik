package com.example.ntp

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Monotonically anchored atomic time snapshot from a successful NTP synchronization.
 *
 * Because [atomicEpochAtAnchorMs] is paired with [anchorElapsedRealtimeNanos], elapsed time
 * advances purely via Android's monotonic clock and remains immune to system wall-clock jumps.
 */
data class NtpSyncResult(
    val atomicEpochAtAnchorMs: Double,
    val anchorElapsedRealtimeNanos: Long,
    val clockOffsetMs: Double,
    val roundTripDelayMs: Double,
    val stratum: Int,
    val referenceId: String,
    val serverHost: String,
    val serverIp: String,
    val samplesEvaluated: Int,
    val syncedWallTimeMs: Long
) {
    /**
     * Computes the current high-precision atomic Unix epoch time in milliseconds.
     */
    fun currentAtomicTimeMs(nowElapsedRealtimeNanos: Long = SystemClock.elapsedRealtimeNanos()): Double {
        val elapsedMs = (nowElapsedRealtimeNanos - anchorElapsedRealtimeNanos) / 1_000_000.0
        return atomicEpochAtAnchorMs + elapsedMs
    }

    /**
     * Theoretical upper bound on synchronization error due to asymmetric network paths (±RTT/2).
     */
    val maxUncertaintyMs: Double
        get() = roundTripDelayMs / 2.0
}

/**
 * High-precision SNTPv4 client over UDP port 123.
 *
 * Uses multi-sample probing and selects the response with the minimum round-trip delay
 * (lowest path asymmetry error bound) to maximize clock precision.
 */
class NtpSyncClient(
    private val timeoutMs: Int = 2_500
) {
    /**
     * Synchronizes with the selected [NtpServerOption].
     *
     * In AUTO mode, probes all curated servers concurrently (2 samples per server) and selects
     * the single lowest-RTT valid response. For a specific server, collects 3 burst samples
     * spaced slightly apart and chooses the lowest-RTT sample.
     */
    suspend fun sync(option: NtpServerOption): Result<NtpSyncResult> = withContext(Dispatchers.IO) {
        val samples = mutableListOf<NtpSyncResult>()
        var lastError: Throwable? = null

        if (option == NtpServerOption.AUTO) {
            val probeResults = coroutineScope {
                option.hostsToQuery.map { host ->
                    async {
                        probeHostBurst(host = host, burstCount = 2)
                    }
                }.awaitAll()
            }
            for (batch in probeResults) {
                samples.addAll(batch.first)
                if (batch.second != null) lastError = batch.second
            }
        } else {
            val host = option.hostsToQuery.first()
            val (burstSamples, err) = probeHostBurst(host = host, burstCount = 3)
            samples.addAll(burstSamples)
            lastError = err
        }

        val best = samples.minByOrNull { it.roundTripDelayMs }
        if (best != null) {
            Result.success(best.copy(samplesEvaluated = samples.size))
        } else {
            Result.failure(lastError ?: IllegalStateException("Unable to reach NTP servers"))
        }
    }

    private suspend fun probeHostBurst(
        host: String,
        burstCount: Int
    ): Pair<List<NtpSyncResult>, Throwable?> {
        val collected = mutableListOf<NtpSyncResult>()
        var lastError: Throwable? = null

        val address = try {
            InetAddress.getByName(host)
        } catch (e: Exception) {
            return emptyList<NtpSyncResult>() to e
        }

        for (attempt in 0 until burstCount) {
            try {
                collected.add(querySingleSample(host, address))
            } catch (e: Exception) {
                lastError = e
            }
            if (attempt < burstCount - 1) {
                delay(75L)
            }
        }
        return collected to lastError
    }

    private fun querySingleSample(host: String, address: InetAddress): NtpSyncResult {
        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs

            val t1WallMs = System.currentTimeMillis()
            val requestBuffer = NtpPacketCodec.buildRequestPacket(t1WallMs)
            val requestPacket = DatagramPacket(
                requestBuffer,
                requestBuffer.size,
                address,
                NtpPacketCodec.NTP_PORT
            )

            val responseBuffer = ByteArray(NtpPacketCodec.NTP_PACKET_SIZE)
            val responsePacket = DatagramPacket(responseBuffer, responseBuffer.size)

            val requestNanos = SystemClock.elapsedRealtimeNanos()
            socket.send(requestPacket)
            socket.receive(responsePacket)
            val responseNanos = SystemClock.elapsedRealtimeNanos()

            val elapsedMs = (responseNanos - requestNanos) / 1_000_000.0
            val t1MsDouble = t1WallMs.toDouble()
            val t4MsDouble = t1MsDouble + elapsedMs

            val parsed = NtpPacketCodec.parseResponsePacket(
                responsePacket = responseBuffer,
                requestPacket = requestBuffer,
                t1UnixMs = t1MsDouble,
                t4UnixMs = t4MsDouble
            )

            return NtpSyncResult(
                atomicEpochAtAnchorMs = parsed.atomicEpochAtResponseMs,
                anchorElapsedRealtimeNanos = responseNanos,
                clockOffsetMs = parsed.clockOffsetMs,
                roundTripDelayMs = parsed.roundTripDelayMs,
                stratum = parsed.stratum,
                referenceId = parsed.referenceId,
                serverHost = host,
                serverIp = address.hostAddress ?: host,
                samplesEvaluated = 1,
                syncedWallTimeMs = parsed.atomicEpochAtResponseMs.toLong()
            )
        }
    }
}
