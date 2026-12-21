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
    private const val MIWEAR_AUTH_INFO = "miwear-auth"
    private const val MIWEAR_OKM_LENGTH = 64

    data class SessionKeys(
        val decKey: ByteArray,
        val encKey: ByteArray,
        val decNonce: ByteArray,
        val encNonce: ByteArray
    )

    sealed class LinkState {
        data object Idle : LinkState()
        data object Connecting : LinkState()
        data object DiscoveringServices : LinkState()
        data object NegotiatingMtu : LinkState()
        data object Authenticating : LinkState()
        data class Handshaking(val step: String) : LinkState()
        data class Authenticated(
            val protocol: String,
            val keyValid: Boolean,
            val mtu: Int,
            val encrypted: Boolean = false
        ) : LinkState()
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
     * Dẫn xuất bộ khóa phiên MiWear V2 / Vela-v5 theo chuẩn RFC 5869 HKDF-Expand:
     *   hmacKey = HMAC-SHA256(key = phoneNonce || watchNonce, msg = authKey16)
     *   OKM     = HKDF-Expand(prk = hmacKey, info = "miwear-auth", length = 64)
     *   decKey  = OKM[0..15], encKey = OKM[16..31], decNonce = OKM[32..35], encNonce = OKM[36..39]
     */
    fun deriveMiWearSessionKeys(
        authKey16: ByteArray,
        phoneNonce: ByteArray,
        watchNonce: ByteArray
    ): SessionKeys {
        require(authKey16.size == AUTH_KEY_LENGTH) { "Auth Key must be 16 bytes" }
        require(phoneNonce.isNotEmpty() && watchNonce.isNotEmpty()) { "Nonces must not be empty" }
        val salt = phoneNonce + watchNonce
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(salt, HMAC_ALGORITHM))
        val hmacKey = mac.doFinal(authKey16)
        val okm = hkdfExpand(hmacKey, MIWEAR_AUTH_INFO.toByteArray(Charsets.UTF_8), MIWEAR_OKM_LENGTH)
        return SessionKeys(
            decKey = okm.copyOfRange(0, 16),
            encKey = okm.copyOfRange(16, 32),
            decNonce = okm.copyOfRange(32, 36),
            encNonce = okm.copyOfRange(36, 40)
        )
    }

    /**
     * Chữ ký đối chiếu từ đồng hồ trong bước `AuthDeviceVerify`:
     *   HMAC-SHA256(key = decKey, msg = watchNonce || phoneNonce)
     */
    fun computeDeviceVerifySign(
        decKey16: ByteArray,
        phoneNonce: ByteArray,
        watchNonce: ByteArray
    ): ByteArray {
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(decKey16, HMAC_ALGORITHM))
        mac.update(watchNonce)
        mac.update(phoneNonce)
        return mac.doFinal()
    }

    fun verifyDeviceVerifySign(
        decKey16: ByteArray,
        phoneNonce: ByteArray,
        watchNonce: ByteArray,
        receivedSign: ByteArray
    ): Boolean {
        if (decKey16.size != AUTH_KEY_LENGTH) return false
        if (receivedSign.size != 32 && receivedSign.size != 16) return false
        val expected = computeDeviceVerifySign(decKey16, phoneNonce, watchNonce)
        return MessageDigest.isEqual(expected.copyOfRange(0, receivedSign.size), receivedSign)
    }

    fun hkdfExpand(prk: ByteArray, info: ByteArray, length: Int): ByteArray {
        require(length in 1..(255 * 32)) { "Invalid HKDF output length: $length" }
        val okm = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(prk, HMAC_ALGORITHM))
        while (offset < length) {
            mac.reset()
            if (t.isNotEmpty()) mac.update(t)
            if (info.isNotEmpty()) mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            val copyLen = (length - offset).coerceAtMost(t.size)
            t.copyInto(okm, destinationOffset = offset, startIndex = 0, endIndex = copyLen)
            offset += copyLen
            counter += 1
        }
        return okm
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
