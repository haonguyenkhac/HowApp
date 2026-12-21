package com.example.howapp.data

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Triển khai thuần Kotlin thuật toán AES-128-CCM theo chuẩn RFC 3610
 * dựa trên `AES/ECB/NoPadding` có sẵn trên cả Android API 26+ lẫn JVM test,
 * không kéo thêm dependency BouncyCastle.
 */
object MiWearAesCcm {

    const val KEY_BYTES = 16
    const val NONCE_BYTES = 12
    const val DEFAULT_TAG_BYTES = 4
    private const val BLOCK_SIZE = 16

    fun encrypt(
        key16: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray = ByteArray(0),
        tagBytes: Int = DEFAULT_TAG_BYTES
    ): ByteArray {
        require(key16.size == KEY_BYTES) { "AES-128-CCM key must be 16 bytes" }
        require(nonce.size in 7..13) { "CCM nonce length must be between 7 and 13 bytes" }
        require(tagBytes in setOf(4, 6, 8, 10, 12, 14, 16)) { "Invalid CCM tag length: $tagBytes" }

        val lengthFieldSize = 15 - nonce.size
        require(plaintext.size.toLong() < (1L shl (lengthFieldSize * 8))) { "Plaintext too large for nonce length" }

        val cipher = newAesEcbEncryptCipher(key16)
        val tag = computeCbcMac(cipher, nonce, aad, plaintext, tagBytes, lengthFieldSize)
        val s0 = cipher.doFinal(buildCounterBlock(nonce, lengthFieldSize, 0))

        val out = ByteArray(plaintext.size + tagBytes)
        applyCtrStream(cipher, nonce, lengthFieldSize, plaintext, out)
        for (i in 0 until tagBytes) {
            out[plaintext.size + i] = (tag[i].toInt() xor s0[i].toInt()).toByte()
        }
        return out
    }

    /**
     * Giải mã và xác thực tag theo thời gian hằng (constant-time).
     * Trả về `null` nếu gói tin bị sửa đổi, sai khóa hoặc sai nonce/counter.
     */
    fun decrypt(
        key16: ByteArray,
        nonce: ByteArray,
        ciphertextWithTag: ByteArray,
        aad: ByteArray = ByteArray(0),
        tagBytes: Int = DEFAULT_TAG_BYTES
    ): ByteArray? {
        if (key16.size != KEY_BYTES || nonce.size !in 7..13) return null
        if (tagBytes !in setOf(4, 6, 8, 10, 12, 14, 16)) return null
        if (ciphertextWithTag.size < tagBytes) return null

        val lengthFieldSize = 15 - nonce.size
        val ctLen = ciphertextWithTag.size - tagBytes
        val ciphertext = ciphertextWithTag.copyOfRange(0, ctLen)
        val encryptedTag = ciphertextWithTag.copyOfRange(ctLen, ciphertextWithTag.size)

        val cipher = newAesEcbEncryptCipher(key16)
        val plaintext = ByteArray(ctLen)
        applyCtrStream(cipher, nonce, lengthFieldSize, ciphertext, plaintext)

        val s0 = cipher.doFinal(buildCounterBlock(nonce, lengthFieldSize, 0))
        val receivedTag = ByteArray(tagBytes) { i ->
            (encryptedTag[i].toInt() xor s0[i].toInt()).toByte()
        }
        val expectedTag = computeCbcMac(cipher, nonce, aad, plaintext, tagBytes, lengthFieldSize)
        return if (MessageDigest.isEqual(expectedTag, receivedTag)) plaintext else null
    }

    /**
     * Dựng nonce 12 byte chuẩn MiWear V2: `[baseNonce(4) | 00 00 00 00 | counterLE(4)]`.
     */
    fun buildMiWearNonce(baseNonce4: ByteArray, counter: Long): ByteArray {
        require(baseNonce4.size == 4) { "MiWear base nonce must be 4 bytes" }
        val nonce = ByteArray(NONCE_BYTES)
        baseNonce4.copyInto(nonce, destinationOffset = 0)
        val c = counter and 0xFFFFFFFFL
        nonce[8] = (c and 0xFFL).toByte()
        nonce[9] = ((c ushr 8) and 0xFFL).toByte()
        nonce[10] = ((c ushr 16) and 0xFFL).toByte()
        nonce[11] = ((c ushr 24) and 0xFFL).toByte()
        return nonce
    }

    private fun newAesEcbEncryptCipher(key16: ByteArray): Cipher {
        return Cipher.getInstance("AES/ECB/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key16, "AES"))
        }
    }

    private fun computeCbcMac(
        cipher: Cipher,
        nonce: ByteArray,
        aad: ByteArray,
        plaintext: ByteArray,
        tagBytes: Int,
        lengthFieldSize: Int
    ): ByteArray {
        val b0 = ByteArray(BLOCK_SIZE)
        val aadFlag = if (aad.isNotEmpty()) 1 else 0
        val mPrime = (tagBytes - 2) / 2
        val lPrime = lengthFieldSize - 1
        b0[0] = ((aadFlag shl 6) or (mPrime shl 3) or lPrime).toByte()
        nonce.copyInto(b0, destinationOffset = 1)
        var msgLen = plaintext.size.toLong()
        for (i in BLOCK_SIZE - 1 downTo 1 + nonce.size) {
            b0[i] = (msgLen and 0xFFL).toByte()
            msgLen = msgLen ushr 8
        }

        var x = cipher.doFinal(b0)
        if (aad.isNotEmpty()) {
            val encodedAad = encodeAad(aad)
            x = absorbBlocks(cipher, x, encodedAad)
        }
        if (plaintext.isNotEmpty()) {
            x = absorbBlocks(cipher, x, plaintext)
        }
        return x.copyOfRange(0, tagBytes)
    }

    private fun encodeAad(aad: ByteArray): ByteArray {
        return if (aad.size < 0xFF00) {
            val out = ByteArray(2 + aad.size)
            out[0] = ((aad.size ushr 8) and 0xFF).toByte()
            out[1] = (aad.size and 0xFF).toByte()
            aad.copyInto(out, destinationOffset = 2)
            out
        } else {
            val out = ByteArray(6 + aad.size)
            out[0] = 0xFF.toByte()
            out[1] = 0xFE.toByte()
            out[2] = ((aad.size ushr 24) and 0xFF).toByte()
            out[3] = ((aad.size ushr 16) and 0xFF).toByte()
            out[4] = ((aad.size ushr 8) and 0xFF).toByte()
            out[5] = (aad.size and 0xFF).toByte()
            aad.copyInto(out, destinationOffset = 6)
            out
        }
    }

    private fun absorbBlocks(cipher: Cipher, initialX: ByteArray, data: ByteArray): ByteArray {
        var x = initialX
        val block = ByteArray(BLOCK_SIZE)
        var offset = 0
        while (offset < data.size) {
            block.fill(0)
            val count = (data.size - offset).coerceAtMost(BLOCK_SIZE)
            for (i in 0 until count) {
                block[i] = (x[i].toInt() xor data[offset + i].toInt()).toByte()
            }
            for (i in count until BLOCK_SIZE) {
                block[i] = x[i]
            }
            x = cipher.doFinal(block)
            offset += BLOCK_SIZE
        }
        return x
    }

    private fun applyCtrStream(
        cipher: Cipher,
        nonce: ByteArray,
        lengthFieldSize: Int,
        input: ByteArray,
        output: ByteArray
    ) {
        var counter = 1L
        var offset = 0
        while (offset < input.size) {
            val keystream = cipher.doFinal(buildCounterBlock(nonce, lengthFieldSize, counter))
            val count = (input.size - offset).coerceAtMost(BLOCK_SIZE)
            for (i in 0 until count) {
                output[offset + i] = (input[offset + i].toInt() xor keystream[i].toInt()).toByte()
            }
            offset += count
            counter += 1L
        }
    }

    private fun buildCounterBlock(nonce: ByteArray, lengthFieldSize: Int, counter: Long): ByteArray {
        val block = ByteArray(BLOCK_SIZE)
        block[0] = (lengthFieldSize - 1).toByte()
        nonce.copyInto(block, destinationOffset = 1)
        var c = counter
        for (i in BLOCK_SIZE - 1 downTo 1 + nonce.size) {
            block[i] = (c and 0xFFL).toByte()
            c = c ushr 8
        }
        return block
    }
}

/**
 * Bộ mã hóa/giải mã phiên hai chiều cho MiWear V2: quản lý bộ đếm TX/RX tách biệt,
 * tự tăng đơn điệu sau mỗi gói thành công và chặn phát lại gói lỗi/cũ.
 */
class MiWearSessionCipher(
    private val keys: BleAuthHandshake.SessionKeys,
    private val tagBytes: Int = MiWearAesCcm.DEFAULT_TAG_BYTES
) {
    private var txCounter: Long = 0L
    private var rxCounter: Long = 0L

    fun currentTxCounter(): Long = txCounter
    fun currentRxCounter(): Long = rxCounter

    @Synchronized
    fun encryptOutgoing(plaintext: ByteArray, aad: ByteArray = ByteArray(0)): ByteArray {
        val nonce = MiWearAesCcm.buildMiWearNonce(keys.encNonce, txCounter)
        val encrypted = MiWearAesCcm.encrypt(keys.encKey, nonce, plaintext, aad, tagBytes)
        txCounter += 1L
        return encrypted
    }

    @Synchronized
    fun decryptIncoming(
        ciphertextWithTag: ByteArray,
        aad: ByteArray = ByteArray(0),
        explicitCounter: Long? = null
    ): ByteArray? {
        val counter = explicitCounter ?: rxCounter
        if (explicitCounter != null && explicitCounter < rxCounter) {
            return null
        }
        val nonce = MiWearAesCcm.buildMiWearNonce(keys.decNonce, counter)
        val plain = MiWearAesCcm.decrypt(keys.decKey, nonce, ciphertextWithTag, aad, tagBytes) ?: return null
        rxCounter = counter + 1L
        return plain
    }

    @Synchronized
    fun wipe() {
        keys.encKey.fill(0)
        keys.decKey.fill(0)
        keys.encNonce.fill(0)
        keys.decNonce.fill(0)
        txCounter = 0L
        rxCounter = 0L
    }
}
