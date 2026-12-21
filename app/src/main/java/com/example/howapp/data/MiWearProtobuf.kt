package com.example.howapp.data

import java.io.ByteArrayOutputStream

/**
 * Bộ mã hóa/giải mã Protobuf wire format tối giản (không kéo thư viện protobuf nặng)
 * và các gói lệnh khung MiWear V2 (`WearPacket` + `Account` xác thực 4 bước).
 *
 * Lưu ý minh bạch: số field `type` / `id` / `account` khớp bố cục cộng đồng MiWear V2,
 * tuy nhiên một số phiên bản firmware Mi Band 9 có thể dùng chỉ số wrapper khác nhau —
 * mọi hằng số được gom tại đây để dễ tinh chỉnh khi bắt gói trên thiết bị thật.
 */
object MiWearProtobuf {

    private const val WIRE_VARINT = 0
    private const val WIRE_64BIT = 1
    private const val WIRE_LENGTH_DELIMITED = 2
    private const val WIRE_32BIT = 5

    // Domain types trong WearPacket.type (field 1)
    const val TYPE_ACCOUNT = 1
    const val TYPE_SYSTEM = 2
    const val TYPE_NOTIFICATION = 7
    const val TYPE_FILE_TRANSFER = 16

    // File transfer commands (thử nghiệm gửi gói .rpk)
    const val FILE_CMD_START = 1
    const val FILE_CMD_CHUNK = 2
    const val FILE_CMD_FINISH = 3

    // Field numbers của WearPacket
    const val FIELD_WEAR_TYPE = 1
    const val FIELD_WEAR_ID = 2
    const val FIELD_WEAR_ACCOUNT = 3
    const val FIELD_WEAR_ENCRYPTED_PAYLOAD = 7

    // Sub-messages trong Account payload oneof
    const val FIELD_AUTH_APP_VERIFY = 1
    const val FIELD_AUTH_DEVICE_VERIFY = 2
    const val FIELD_AUTH_APP_CONFIRM = 3
    const val FIELD_AUTH_DEVICE_CONFIRM = 4

    // Field numbers trong AuthAppVerify / AuthDeviceVerify / AuthAppConfirm / AuthDeviceConfirm
    const val FIELD_VERIFY_NONCE = 1
    const val FIELD_VERIFY_SIGN = 2
    const val FIELD_CONFIRM_ENCRYPTED = 1
    const val FIELD_CONFIRM_STATUS = 1

    sealed class WireField(val number: Int) {
        class Varint(number: Int, val value: Long) : WireField(number)
        class Bytes(number: Int, val value: ByteArray) : WireField(number)
        class Fixed64(number: Int, val value: Long) : WireField(number)
        class Fixed32(number: Int, val value: Int) : WireField(number)
    }

    data class WearPacketEnvelope(
        val type: Int,
        val id: Int,
        val accountBytes: ByteArray?,
        val encryptedPayload: ByteArray?
    )

    data class AuthDeviceVerify(
        val watchNonce: ByteArray,
        val watchSign: ByteArray
    )

    data class AuthDeviceConfirm(
        val status: Int
    )

    class Writer {
        private val out = ByteArrayOutputStream()

        fun writeVarintField(fieldNumber: Int, value: Long): Writer {
            writeTag(fieldNumber, WIRE_VARINT)
            writeVarint(value)
            return this
        }

        fun writeBytesField(fieldNumber: Int, value: ByteArray): Writer {
            writeTag(fieldNumber, WIRE_LENGTH_DELIMITED)
            writeVarint(value.size.toLong())
            out.write(value)
            return this
        }

        fun writeStringField(fieldNumber: Int, value: String): Writer =
            writeBytesField(fieldNumber, value.toByteArray(Charsets.UTF_8))

        fun writeMessageField(fieldNumber: Int, build: Writer.() -> Unit): Writer {
            val nested = Writer().apply(build).toByteArray()
            return writeBytesField(fieldNumber, nested)
        }

        fun toByteArray(): ByteArray = out.toByteArray()

        private fun writeTag(fieldNumber: Int, wireType: Int) {
            writeVarint(((fieldNumber shl 3) or wireType).toLong())
        }

        private fun writeVarint(raw: Long) {
            var v = raw
            while ((v and 0x7FL.inv()) != 0L) {
                out.write(((v and 0x7FL) or 0x80L).toInt())
                v = v ushr 7
            }
            out.write((v and 0x7FL).toInt())
        }
    }

    /**
     * Giải mã tuyến tính một message Protobuf; trả về `null` nếu độ dài/varint hỏng.
     */
    fun decodeFields(data: ByteArray): List<WireField>? {
        val fields = ArrayList<WireField>()
        var pos = 0
        while (pos < data.size) {
            val tagRes = readVarint(data, pos) ?: return null
            val tag = tagRes.first
            pos = tagRes.second
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            if (fieldNumber <= 0) return null

            when (wireType) {
                WIRE_VARINT -> {
                    val vRes = readVarint(data, pos) ?: return null
                    fields.add(WireField.Varint(fieldNumber, vRes.first))
                    pos = vRes.second
                }
                WIRE_64BIT -> {
                    if (pos + 8 > data.size) return null
                    var v = 0L
                    for (i in 0 until 8) {
                        v = v or ((data[pos + i].toLong() and 0xFFL) shl (i * 8))
                    }
                    fields.add(WireField.Fixed64(fieldNumber, v))
                    pos += 8
                }
                WIRE_LENGTH_DELIMITED -> {
                    val lenRes = readVarint(data, pos) ?: return null
                    val len = lenRes.first
                    pos = lenRes.second
                    if (len < 0L || len > (data.size - pos).toLong()) return null
                    val end = pos + len.toInt()
                    fields.add(WireField.Bytes(fieldNumber, data.copyOfRange(pos, end)))
                    pos = end
                }
                WIRE_32BIT -> {
                    if (pos + 4 > data.size) return null
                    var v = 0
                    for (i in 0 until 4) {
                        v = v or ((data[pos + i].toInt() and 0xFF) shl (i * 8))
                    }
                    fields.add(WireField.Fixed32(fieldNumber, v))
                    pos += 4
                }
                else -> return null
            }
        }
        return fields
    }

    fun encodeAuthAppVerify(phoneNonce: ByteArray, id: Int = 1): ByteArray {
        return Writer()
            .writeVarintField(FIELD_WEAR_TYPE, TYPE_ACCOUNT.toLong())
            .writeVarintField(FIELD_WEAR_ID, id.toLong())
            .writeMessageField(FIELD_WEAR_ACCOUNT) {
                writeMessageField(FIELD_AUTH_APP_VERIFY) {
                    writeBytesField(FIELD_VERIFY_NONCE, phoneNonce)
                }
            }
            .toByteArray()
    }

    fun encodeAuthAppConfirm(encryptedConfirm: ByteArray, id: Int = 2): ByteArray {
        return Writer()
            .writeVarintField(FIELD_WEAR_TYPE, TYPE_ACCOUNT.toLong())
            .writeVarintField(FIELD_WEAR_ID, id.toLong())
            .writeMessageField(FIELD_WEAR_ACCOUNT) {
                writeMessageField(FIELD_AUTH_APP_CONFIRM) {
                    writeBytesField(FIELD_CONFIRM_ENCRYPTED, encryptedConfirm)
                }
            }
            .toByteArray()
    }

    fun encodeEncryptedCommand(type: Int, encryptedPayload: ByteArray, id: Int): ByteArray {
        return Writer()
            .writeVarintField(FIELD_WEAR_TYPE, type.toLong())
            .writeVarintField(FIELD_WEAR_ID, id.toLong())
            .writeBytesField(FIELD_WEAR_ENCRYPTED_PAYLOAD, encryptedPayload)
            .toByteArray()
    }

    /**
     * Payload chỉ dẫn dẫn đường gọn gửi qua kênh BLE mã hóa sau khi hoàn tất bắt tay.
     */
    fun encodeNavigationCue(
        targetName: String,
        arrow: String,
        distanceMeters: Int,
        etaMinutes: Int,
        milestone: String
    ): ByteArray {
        return Writer()
            .writeStringField(1, targetName.take(32))
            .writeStringField(2, arrow.take(4))
            .writeVarintField(3, distanceMeters.coerceAtLeast(0).toLong())
            .writeVarintField(4, etaMinutes.coerceAtLeast(0).toLong())
            .writeStringField(5, milestone.take(16))
            .toByteArray()
    }

    /**
     * Khung Protobuf thử nghiệm cho quá trình truyền file `.rpk` (START / CHUNK / FINISH).
     * Lưu ý: cần kiểm chứng mã command / field ID trên firmware Mi Band 9 thật.
     */
    fun encodeFileTransferStart(
        fileName: String,
        totalBytes: Int,
        totalChunks: Int,
        sha256: ByteArray
    ): ByteArray {
        return Writer()
            .writeVarintField(1, FILE_CMD_START.toLong())
            .writeStringField(2, fileName.take(64))
            .writeVarintField(3, totalBytes.coerceAtLeast(0).toLong())
            .writeVarintField(4, totalChunks.coerceAtLeast(0).toLong())
            .writeBytesField(5, sha256)
            .toByteArray()
    }

    fun encodeFileTransferChunk(chunkIndex: Int, chunkData: ByteArray): ByteArray {
        return Writer()
            .writeVarintField(1, FILE_CMD_CHUNK.toLong())
            .writeVarintField(2, chunkIndex.coerceAtLeast(0).toLong())
            .writeBytesField(3, chunkData)
            .toByteArray()
    }

    fun encodeFileTransferFinish(fileName: String, totalBytes: Int, sha256: ByteArray): ByteArray {
        return Writer()
            .writeVarintField(1, FILE_CMD_FINISH.toLong())
            .writeStringField(2, fileName.take(64))
            .writeVarintField(3, totalBytes.coerceAtLeast(0).toLong())
            .writeBytesField(4, sha256)
            .toByteArray()
    }

    fun parseEnvelope(packetBytes: ByteArray): WearPacketEnvelope? {
        val fields = decodeFields(packetBytes) ?: return null
        val type = fields.firstVarint(FIELD_WEAR_TYPE)?.toInt() ?: return null
        val id = fields.firstVarint(FIELD_WEAR_ID)?.toInt() ?: 0
        val account = fields.firstBytes(FIELD_WEAR_ACCOUNT)
        val encrypted = fields.firstBytes(FIELD_WEAR_ENCRYPTED_PAYLOAD)
        return WearPacketEnvelope(type = type, id = id, accountBytes = account, encryptedPayload = encrypted)
    }

    fun parseAuthDeviceVerify(packetBytes: ByteArray): AuthDeviceVerify? {
        val env = parseEnvelope(packetBytes) ?: return null
        if (env.type != TYPE_ACCOUNT) return null
        val accountBytes = env.accountBytes ?: return null
        val accountFields = decodeFields(accountBytes) ?: return null
        val verifyBytes = accountFields.firstBytes(FIELD_AUTH_DEVICE_VERIFY) ?: return null
        val verifyFields = decodeFields(verifyBytes) ?: return null
        val watchNonce = verifyFields.firstBytes(FIELD_VERIFY_NONCE) ?: return null
        val watchSign = verifyFields.firstBytes(FIELD_VERIFY_SIGN) ?: return null
        if (watchNonce.isEmpty() || watchSign.isEmpty()) return null
        return AuthDeviceVerify(watchNonce = watchNonce, watchSign = watchSign)
    }

    fun parseAuthDeviceConfirm(packetBytes: ByteArray): AuthDeviceConfirm? {
        val env = parseEnvelope(packetBytes) ?: return null
        if (env.type != TYPE_ACCOUNT) return null
        val accountBytes = env.accountBytes ?: return null
        val accountFields = decodeFields(accountBytes) ?: return null
        val confirmBytes = accountFields.firstBytes(FIELD_AUTH_DEVICE_CONFIRM) ?: return null
        val confirmFields = decodeFields(confirmBytes) ?: return null
        val status = confirmFields.firstVarint(FIELD_CONFIRM_STATUS)?.toInt() ?: 0
        return AuthDeviceConfirm(status = status)
    }

    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var pos = start
        while (pos < data.size && shift < 64) {
            val b = data[pos].toInt() and 0xFF
            pos += 1
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) {
                return result to pos
            }
            shift += 7
        }
        return null
    }

    private fun List<WireField>.firstVarint(fieldNumber: Int): Long? =
        firstOrNull { it is WireField.Varint && it.number == fieldNumber }?.let { (it as WireField.Varint).value }

    private fun List<WireField>.firstBytes(fieldNumber: Int): ByteArray? =
        firstOrNull { it is WireField.Bytes && it.number == fieldNumber }?.let { (it as WireField.Bytes).value }
}
