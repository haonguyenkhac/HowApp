package com.example.howapp

import com.example.howapp.data.BleAuthHandshake
import com.example.howapp.data.MiWearAesCcm
import com.example.howapp.data.MiWearProtobuf
import com.example.howapp.data.MiWearSessionCipher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiWearProtocolCryptoTest {

    @Test
    fun aesCcmMatchesRfc3610PacketVector1() {
        val key = hex("C0C1C2C3C4C5C6C7C8C9CACBCCCDCECF")
        val nonce = hex("00000003020100A0A1A2A3A4A5")
        val aad = hex("0001020304050607")
        val plaintext = hex("08090A0B0C0D0E0F101112131415161718191A1B1C1D1E")
        val expectedCtAndTag = hex(
            "588C979A61C663D2F066D0C2C0F989806D5F6B61DAC38417E8D12CFDF926E0"
        )

        val actual = MiWearAesCcm.encrypt(key, nonce, plaintext, aad, tagBytes = 8)
        assertArrayEquals(expectedCtAndTag, actual)

        val decrypted = MiWearAesCcm.decrypt(key, nonce, actual, aad, tagBytes = 8)
        assertArrayEquals(plaintext, decrypted)

        val tampered = actual.copyOf().also { it[0] = (it[0].toInt() xor 0x80).toByte() }
        assertNull(MiWearAesCcm.decrypt(key, nonce, tampered, aad, tagBytes = 8))

        val badAad = aad.copyOf().also { it[0] = 0xFF.toByte() }
        assertNull(MiWearAesCcm.decrypt(key, nonce, actual, badAad, tagBytes = 8))
    }

    @Test
    fun hkdfExpandMatchesRfc5869TestCase1() {
        val prk = hex("077709362C2E32DF0DDC3F0DC47BBA6390B6C73BB50F9C3122EC844AD7C2B3E5")
        val info = hex("F0F1F2F3F4F5F6F7F8F9")
        val expectedOkm = hex(
            "3CB25F25FAACD57A90434F64D0362F2A2D2D0A90CF1A5A4C5DB02D56ECC4C5BF34007208D5B887185865"
        )

        val okm = BleAuthHandshake.hkdfExpand(prk, info, length = 42)
        assertArrayEquals(expectedOkm, okm)
    }

    @Test
    fun deriveMiWearSessionKeysProducesDistinctDeterministicKeysAndNonces() {
        val authKey = hex("00112233445566778899AABBCCDDEEFF")
        val phoneNonce = hex("101112131415161718191A1B1C1D1E1F")
        val watchNonce = hex("202122232425262728292A2B2C2D2E2F")

        val k1 = BleAuthHandshake.deriveMiWearSessionKeys(authKey, phoneNonce, watchNonce)
        val k2 = BleAuthHandshake.deriveMiWearSessionKeys(authKey, phoneNonce, watchNonce)
        val kOther = BleAuthHandshake.deriveMiWearSessionKeys(
            authKey,
            phoneNonce,
            watchNonce.copyOf().also { it[0] = 0x99.toByte() }
        )

        assertEquals(16, k1.decKey.size)
        assertEquals(16, k1.encKey.size)
        assertEquals(4, k1.decNonce.size)
        assertEquals(4, k1.encNonce.size)
        assertArrayEquals(k1.decKey, k2.decKey)
        assertArrayEquals(k1.encKey, k2.encKey)
        assertArrayEquals(k1.decNonce, k2.decNonce)
        assertArrayEquals(k1.encNonce, k2.encNonce)
        assertFalse(k1.decKey.contentEquals(k1.encKey))
        assertFalse(k1.encKey.contentEquals(kOther.encKey))
    }

    @Test
    fun fullSimulatedMiWearV2HandshakeAndEncryptedSessionRoundTrip() {
        val authKey = hex("0123456789ABCDEF0123456789ABCDEF")
        val phoneNonce = hex("A1A2A3A4A5A6A7A8A9AAABACADAEAF01")
        val watchNonce = hex("B1B2B3B4B5B6B7B8B9BABBBCBDBEBFC2")

        // Step 1: Phone -> Watch AuthAppVerify wrapped in A5 A5 + CRC16
        val appVerifyProto = MiWearProtobuf.encodeAuthAppVerify(phoneNonce, id = 1)
        val appVerifyFrame = BleAuthHandshake.buildFramedMiWearPacket(0x01, appVerifyProto)
        val (_, receivedAppVerifyProto) = BleAuthHandshake.verifyAndUnframeMiWearPacket(appVerifyFrame)!!
        val env1 = MiWearProtobuf.parseEnvelope(receivedAppVerifyProto)!!
        assertEquals(MiWearProtobuf.TYPE_ACCOUNT, env1.type)
        assertEquals(1, env1.id)

        // Step 2: Watch derives session keys & returns AuthDeviceVerify
        val phoneKeys = BleAuthHandshake.deriveMiWearSessionKeys(authKey, phoneNonce, watchNonce)
        val watchSign = BleAuthHandshake.computeDeviceVerifySign(phoneKeys.decKey, phoneNonce, watchNonce)
        val deviceVerifyProto = MiWearProtobuf.Writer()
            .writeVarintField(MiWearProtobuf.FIELD_WEAR_TYPE, MiWearProtobuf.TYPE_ACCOUNT.toLong())
            .writeVarintField(MiWearProtobuf.FIELD_WEAR_ID, 2L)
            .writeMessageField(MiWearProtobuf.FIELD_WEAR_ACCOUNT) {
                writeMessageField(MiWearProtobuf.FIELD_AUTH_DEVICE_VERIFY) {
                    writeBytesField(MiWearProtobuf.FIELD_VERIFY_NONCE, watchNonce)
                    writeBytesField(MiWearProtobuf.FIELD_VERIFY_SIGN, watchSign)
                }
            }
            .toByteArray()

        val parsedVerify = MiWearProtobuf.parseAuthDeviceVerify(deviceVerifyProto)
        assertNotNull(parsedVerify)
        assertTrue(
            BleAuthHandshake.verifyDeviceVerifySign(
                phoneKeys.decKey,
                phoneNonce,
                parsedVerify!!.watchNonce,
                parsedVerify.watchSign
            )
        )
        assertFalse(
            BleAuthHandshake.verifyDeviceVerifySign(
                phoneKeys.decKey,
                phoneNonce,
                parsedVerify.watchNonce,
                parsedVerify.watchSign.copyOfRange(0, 4)
            )
        )

        // Mirrored watch cipher (watch.dec == phone.enc, watch.enc == phone.dec)
        val watchKeys = BleAuthHandshake.SessionKeys(
            decKey = phoneKeys.encKey.copyOf(),
            encKey = phoneKeys.decKey.copyOf(),
            decNonce = phoneKeys.encNonce.copyOf(),
            encNonce = phoneKeys.decNonce.copyOf()
        )
        val phoneCipher = MiWearSessionCipher(phoneKeys)
        val watchCipher = MiWearSessionCipher(watchKeys)

        // Step 3: Phone sends AES-128-CCM encrypted AuthAppConfirm
        val confirmPlain = watchNonce + phoneNonce
        val confirmCipher = phoneCipher.encryptOutgoing(confirmPlain)
        val appConfirmProto = MiWearProtobuf.encodeAuthAppConfirm(confirmCipher, id = 3)
        val envConfirm = MiWearProtobuf.parseEnvelope(appConfirmProto)!!
        val confirmInner = MiWearProtobuf.decodeFields(envConfirm.accountBytes!!)!!
        val confirmMsgBytes = (confirmInner.first() as MiWearProtobuf.WireField.Bytes).value
        val confirmFieldBytes = (MiWearProtobuf.decodeFields(confirmMsgBytes)!!.first() as MiWearProtobuf.WireField.Bytes).value
        assertArrayEquals(confirmPlain, watchCipher.decryptIncoming(confirmFieldBytes))

        // Step 4: Watch sends AuthDeviceConfirm status=0
        val deviceConfirmProto = MiWearProtobuf.Writer()
            .writeVarintField(MiWearProtobuf.FIELD_WEAR_TYPE, MiWearProtobuf.TYPE_ACCOUNT.toLong())
            .writeVarintField(MiWearProtobuf.FIELD_WEAR_ID, 4L)
            .writeMessageField(MiWearProtobuf.FIELD_WEAR_ACCOUNT) {
                writeMessageField(MiWearProtobuf.FIELD_AUTH_DEVICE_CONFIRM) {
                    writeVarintField(MiWearProtobuf.FIELD_CONFIRM_STATUS, 0L)
                }
            }
            .toByteArray()
        assertEquals(0, MiWearProtobuf.parseAuthDeviceConfirm(deviceConfirmProto)?.status)

        // Post-auth encrypted command & replay rejection
        val navPayload = """{"t":"S","nd":45,"na":"↗"}""".toByteArray(Charsets.UTF_8)
        val encCmd = phoneCipher.encryptOutgoing(navPayload)
        val cmdProto = MiWearProtobuf.encodeEncryptedCommand(MiWearProtobuf.TYPE_NOTIFICATION, encCmd, id = 5)
        val parsedEnv = MiWearProtobuf.parseEnvelope(cmdProto)!!
        assertEquals(MiWearProtobuf.TYPE_NOTIFICATION, parsedEnv.type)
        assertArrayEquals(navPayload, watchCipher.decryptIncoming(parsedEnv.encryptedPayload!!))
        // Replay with old counter 0 must be rejected
        assertNull(watchCipher.decryptIncoming(encCmd, explicitCounter = 0L))
    }

    @Test
    fun protobufDecoderRejectsTruncatedInput() {
        assertNull(MiWearProtobuf.decodeFields(hex("0A10AABB")))
        assertNull(MiWearProtobuf.decodeFields(hex("80")))
    }

    @Test
    fun navigationAndFileTransferProtobufRoundTrip() {
        val navBytes = MiWearProtobuf.encodeNavigationCue(
            targetName = "⛩ Linh Tuyền",
            arrow = "↗",
            distanceMeters = 65,
            etaMinutes = 1,
            milestone = "APPROACHING"
        )
        val navFields = MiWearProtobuf.decodeFields(navBytes)
        assertNotNull(navFields)
        assertEquals(5, navFields!!.size)

        val sha = ByteArray(32) { it.toByte() }
        val start = MiWearProtobuf.encodeFileTransferStart("howapp_miband9.rpk", 25000, 140, sha)
        val chunk = MiWearProtobuf.encodeFileTransferChunk(0, ByteArray(10) { 0x42 })
        val finish = MiWearProtobuf.encodeFileTransferFinish("howapp_miband9.rpk", 25000, sha)
        assertEquals(5, MiWearProtobuf.decodeFields(start)?.size)
        assertEquals(3, MiWearProtobuf.decodeFields(chunk)?.size)
        assertEquals(4, MiWearProtobuf.decodeFields(finish)?.size)
    }

    private fun hex(s: String): ByteArray {
        val clean = s.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
