package com.example.howapp

import com.example.howapp.data.BleAuthHandshake
import com.example.howapp.data.WatchSyncProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class BleAuthHandshakeTest {

    @Test
    fun parseAuthKeyAcceptsHexWithSeparatorsAndBase64() {
        val hex = "00112233445566778899aabbccddeeff"
        val expected = byteArrayOf(
            0x00, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77,
            0x88.toByte(), 0x99.toByte(), 0xAA.toByte(), 0xBB.toByte(),
            0xCC.toByte(), 0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte()
        )
        assertArrayEquals(expected, BleAuthHandshake.parseAuthKey(hex))
        assertArrayEquals(
            expected,
            BleAuthHandshake.parseAuthKey("00:11:22:33 44-55-66-77:88:99:AA:BB:CC:DD:EE:FF")
        )

        val b64 = Base64.getEncoder().encodeToString(expected)
        assertArrayEquals(expected, BleAuthHandshake.parseAuthKey(b64))

        val b64UrlNoPad = Base64.getUrlEncoder().withoutPadding().encodeToString(expected)
        assertArrayEquals(expected, BleAuthHandshake.parseAuthKey(b64UrlNoPad))

        assertNull(BleAuthHandshake.parseAuthKey(""))
        assertNull(BleAuthHandshake.parseAuthKey("0011223344"))
        assertNull(BleAuthHandshake.parseAuthKey("zz112233445566778899aabbccddeeff"))
    }

    @Test
    fun sessionProofIsDeterministicAndRejectsTampering() {
        val key = BleAuthHandshake.parseAuthKey("0123456789abcdef0123456789abcdef")!!
        val otherKey = BleAuthHandshake.parseAuthKey("fedcba9876543210fedcba9876543210")!!
        val appNonce = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val bandNonce = byteArrayOf(9, 10, 11, 12, 13, 14, 15, 16)

        val proof = BleAuthHandshake.deriveSessionProof(key, appNonce, bandNonce)
        assertTrue(BleAuthHandshake.verifySessionProof(key, appNonce, bandNonce, proof))

        val tamperedNonce = bandNonce.copyOf().also { it[0] = (it[0].toInt() xor 0xFF).toByte() }
        assertFalse(BleAuthHandshake.verifySessionProof(key, appNonce, tamperedNonce, proof))
        assertFalse(BleAuthHandshake.verifySessionProof(otherKey, appNonce, bandNonce, proof))
        assertFalse(BleAuthHandshake.verifySessionProof(key, appNonce, bandNonce, byteArrayOf()))
    }

    @Test
    fun miWearFrameRoundTripsAndRejectsCorruptedCrc() {
        val opcode: Byte = 0x1A
        val payload = "HOWAPP-SYNC".toByteArray(Charsets.UTF_8)
        val frame = BleAuthHandshake.buildFramedMiWearPacket(opcode, payload)

        val decoded = BleAuthHandshake.verifyAndUnframeMiWearPacket(frame)
        assertNotNull(decoded)
        assertEquals(opcode, decoded!!.first)
        assertArrayEquals(payload, decoded.second)

        val corrupted = frame.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x01).toByte() }
        assertNull(BleAuthHandshake.verifyAndUnframeMiWearPacket(corrupted))
    }

    @Test
    fun reconnectBackoffFollowsExponentialScheduleAndStopsAfterMax() {
        assertEquals(2_000L, BleAuthHandshake.computeReconnectDelayMs(1))
        assertEquals(4_000L, BleAuthHandshake.computeReconnectDelayMs(2))
        assertEquals(8_000L, BleAuthHandshake.computeReconnectDelayMs(3))
        assertEquals(16_000L, BleAuthHandshake.computeReconnectDelayMs(4))
        assertEquals(30_000L, BleAuthHandshake.computeReconnectDelayMs(5))
        assertEquals(30_000L, BleAuthHandshake.computeReconnectDelayMs(6))
        assertNull(BleAuthHandshake.computeReconnectDelayMs(0))
        assertNull(BleAuthHandshake.computeReconnectDelayMs(7))
    }

    @Test
    fun chunkPayloadForMtuRespectsAttHeaderOverhead() {
        val data = ByteArray(500) { (it % 127).toByte() }

        val defaultChunks = BleAuthHandshake.chunkPayloadForMtu(data, negotiatedMtu = 23)
        assertEquals(25, defaultChunks.size)
        assertTrue(defaultChunks.all { it.size <= 20 })
        assertArrayEquals(data, defaultChunks.fold(ByteArray(0)) { acc, c -> acc + c })

        val negotiatedChunks = BleAuthHandshake.chunkPayloadForMtu(data, negotiatedMtu = 247)
        assertEquals(3, negotiatedChunks.size)
        assertEquals(244, negotiatedChunks[0].size)
        assertEquals(244, negotiatedChunks[1].size)
        assertEquals(12, negotiatedChunks[2].size)
        assertArrayEquals(data, negotiatedChunks.fold(ByteArray(0)) { acc, c -> acc + c })
    }

    @Test
    fun shouldTransmitDeduplicatesAndThrottlesUnlessUrgent() {
        assertTrue(
            WatchSyncProtocol.shouldTransmit(
                previousSignature = null,
                newSignature = "abc123",
                lastSentMs = 0L,
                nowMs = 1_000L
            )
        )
        assertFalse(
            WatchSyncProtocol.shouldTransmit(
                previousSignature = "abc123",
                newSignature = "abc123",
                lastSentMs = 1_000L,
                nowMs = 60_000L
            )
        )
        assertFalse(
            WatchSyncProtocol.shouldTransmit(
                previousSignature = "abc123",
                newSignature = "def456",
                lastSentMs = 1_000L,
                nowMs = 2_500L
            )
        )
        assertTrue(
            WatchSyncProtocol.shouldTransmit(
                previousSignature = "abc123",
                newSignature = "def456",
                lastSentMs = 1_000L,
                nowMs = 4_000L
            )
        )
        assertTrue(
            WatchSyncProtocol.shouldTransmit(
                previousSignature = "abc123",
                newSignature = "abc123",
                lastSentMs = 1_000L,
                nowMs = 1_100L,
                urgent = true
            )
        )
    }
}
