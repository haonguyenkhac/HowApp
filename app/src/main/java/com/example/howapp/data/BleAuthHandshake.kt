package com.example.howapp.data

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Các hàm thuần túy (không phụ thuộc Android SDK) cho xác thực Auth Key,
 * đóng khung gói tin MiWear, tính chu kỳ tự kết nối lại (exponential backoff)
 * và chia mảnh gói tin theo kích thước ATT MTU để chống rớt gói BLE.
 */
object BleAuthHandshake {

    const val AUTH_KEY_LENGTH = 16
    const val DEFAULT_MTU = 23
    const val TARGET_MTU = 247
    const val ATT_HEADER_BYTES = 3
    const val MAX_RECONNECT_ATTEMPTS = 6

    private const val FRAME_MAGIC_0: Byte = 0xA5.toByte()
    private const val FRAME_MAGIC_1: Byte = 0xA5.toByte()
    private const val BASE_RECONNECT_DELAY_MS = 2_000L
    private const val MAX_RECONNECT_DELAY_MS = 30_000L
    private const val HMAC_ALGORITHM = "HmacSHA256"

    sealed class LinkState {
        data object Idle : LinkState()
        data object Connecting : LinkState()
        data object DiscoveringServices : LinkState()
        data object NegotiatingMtu : LinkState()
        data object Authenticating : LinkState()
        data class Authenticated(val protocol: String, val keyValid: Boolean, val mtu: Int) : LinkState()
        data class Reconnecting(val attempt: Int, val delayMs: Long, val reason: String) : LinkState()
        data class Failed(val reason: String) : LinkState()
    }

    /**
     * Chấp nhận cả chuỗi 32 ký tự hex (cho phép có dấu ':'/'-'/khoảng trắng)
     * lẫn chuỗi Base64 (chuẩn hoặc URL-safe) giải mã đúng 16 byte.
     */
    fun parseAuthKey(raw: String): ByteArray? {
        val cleaned = raw.trim().replace(":", "").replace("-", "").replace(" ", "")
        if (cleaned.isEmpty()) return null

        // 1. Thử parse 32 ký tự hex
        if (cleaned.length == AUTH_KEY_LENGTH * 2 && cleaned.all { it.isHexDigit() }) {
            return ByteArray(AUTH_KEY_LENGTH) { idx ->
                cleaned.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        }

        // 2. Thử parse Base64 (chuẩn hoặc URL-safe, có hoặc không có padding)
        return runCatching {
            val normalized = cleaned.replace('-', '+').replace('_', '/')
            val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
            val decoded = Base64.getDecoder().decode(padded)
            if (decoded.size == AUTH_KEY_LENGTH) decoded else null
        }.getOrNull()
    }

    fun maskAuthKey(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.length >= 10) "${trimmed.take(4)}••••${trimmed.takeLast(4)}" else "****"
    }

    fun generateClientNonce(length: Int = 16): ByteArray {
        val safeLen = length.coerceIn(8, 32)
        return ByteArray(safeLen).also { SecureRandom().nextBytes(it) }
    }

    /**
     * Tính bằng chứng phiên HMAC-SHA256 từ Auth Key 16 byte và cặp nonce hai phía.
     * Dùng chuẩn JCA có sẵn trên JVM/Android, không thêm dependency.
     */
    fun deriveSessionProof(authKey16: ByteArray, appNonce: ByteArray, bandNonce: ByteArray): ByteArray {
        require(authKey16.size == AUTH_KEY_LENGTH) { "Auth Key must be 16 bytes" }
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(authKey16, HMAC_ALGORITHM))
        mac.update(appNonce)
        mac.update(bandNonce)
        return mac.doFinal()
    }

    fun verifySessionProof(
        authKey16: ByteArray,
        appNonce: ByteArray,
        bandNonce: ByteArray,
        receivedProof: ByteArray
    ): Boolean {
        if (authKey16.size != AUTH_KEY_LENGTH || receivedProof.isEmpty()) return false
        val expected = deriveSessionProof(authKey16, appNonce, bandNonce)
        return MessageDigest.isEqual(expected, receivedProof)
    }

    /**
     * Đóng khung gói tin theo định dạng [A5 A5 | lenLE(2) | opcode(1) | payload(N) | crc16LE(2)].
     */
    fun buildFramedMiWearPacket(opcode: Byte, payload: ByteArray): ByteArray {
        val bodyLen = 1 + payload.size
        require(bodyLen <= 0xFFFF) { "Payload exceeds 16-bit frame length" }
        val frame = ByteArray(4 + bodyLen + 2)
        frame[0] = FRAME_MAGIC_0
        frame[1] = FRAME_MAGIC_1
        frame[2] = (bodyLen and 0xFF).toByte()
        frame[3] = ((bodyLen ushr 8) and 0xFF).toByte()
        frame[4] = opcode
        payload.copyInto(frame, destinationOffset = 5)
        val crc = crc16Ccitt(frame, offset = 4, length = bodyLen)
        frame[4 + bodyLen] = (crc and 0xFF).toByte()
        frame[5 + bodyLen] = ((crc ushr 8) and 0xFF).toByte()
        return frame
    }

    fun verifyAndUnframeMiWearPacket(frame: ByteArray): Pair<Byte, ByteArray>? {
        if (frame.size < 7) return null
        if (frame[0] != FRAME_MAGIC_0 || frame[1] != FRAME_MAGIC_1) return null
        val bodyLen = (frame[2].toInt() and 0xFF) or ((frame[3].toInt() and 0xFF) shl 8)
        if (bodyLen < 1 || frame.size != 4 + bodyLen + 2) return null
        val expectedCrc = (frame[4 + bodyLen].toInt() and 0xFF) or ((frame[5 + bodyLen].toInt() and 0xFF) shl 8)
        val actualCrc = crc16Ccitt(frame, offset = 4, length = bodyLen)
        if (expectedCrc != actualCrc) return null
        val opcode = frame[4]
        val payload = frame.copyOfRange(5, 4 + bodyLen)
        return opcode to payload
    }

    /**
     * Lịch tự kết nối lại theo hàm mũ: 2s → 4s → 8s → 16s → 30s → 30s.
     * Trả về null khi đã vượt quá [MAX_RECONNECT_ATTEMPTS].
     */
    fun computeReconnectDelayMs(attempt: Int): Long? {
        if (attempt < 1 || attempt > MAX_RECONNECT_ATTEMPTS) return null
        val shift = (attempt - 1).coerceAtMost(5)
        return (BASE_RECONNECT_DELAY_MS shl shift).coerceAtMost(MAX_RECONNECT_DELAY_MS)
    }

    /**
     * Chia gói tin nhị phân theo kích thước ATT usable payload (MTU - 3 byte header).
     */
    fun chunkPayloadForMtu(payload: ByteArray, negotiatedMtu: Int): List<ByteArray> {
        if (payload.isEmpty()) return emptyList()
        val maxChunk = (negotiatedMtu - ATT_HEADER_BYTES).coerceAtLeast(DEFAULT_MTU - ATT_HEADER_BYTES)
        if (payload.size <= maxChunk) return listOf(payload)
        val chunks = ArrayList<ByteArray>((payload.size + maxChunk - 1) / maxChunk)
        var offset = 0
        while (offset < payload.size) {
            val end = (offset + maxChunk).coerceAtMost(payload.size)
            chunks.add(payload.copyOfRange(offset, end))
            offset = end
        }
        return chunks
    }

    private fun crc16Ccitt(data: ByteArray, offset: Int, length: Int): Int {
        var crc = 0xFFFF
        for (i in offset until offset + length) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc
    }

    private fun Char.isHexDigit(): Boolean =
        this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
}
