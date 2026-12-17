package com.example.howapp.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * Đọc tệp nhật ký `wearablelog` xuất từ Mi Fitness (cơ chế chạm logo 6 lần giống Gnavi)
 * để tự động trích xuất Auth Key (32 ký tự hex), địa chỉ Bluetooth MAC và tên thiết bị Mi Band.
 * Sử dụng SAF (`OpenDocument`) nên không cần xin quyền đọc bộ nhớ ngoài.
 */
object MiFitnessLogParser {

    data class ExtractedInfo(
        val deviceName: String,
        val macAddress: String?,
        val authKey: String?,
        val pickedFileName: String,
        val matchedEntryName: String
    )

    sealed class ParseResult {
        data class Success(val info: ExtractedInfo) : ParseResult()
        data class Error(val message: String) : ParseResult()
    }

    private const val MAX_ENTRIES = 96
    private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024 // 8 MB / file
    private const val MAX_NESTED_DEPTH = 2

    private val AUTH_KEY_LABELED_HEX = Regex(
        """(?i)(?:auth[_\s-]?key|encrypt[_\s-]?key|decrypt[_\s-]?key|secret[_\s-]?key|ble[_\s-]?key|device[_\s-]?token|bind[_\s-]?key|\btoken)\s*["'=:\s\[]+\s*(?:0x)?([0-9a-f]{32})\b"""
    )
    private val AUTH_KEY_BASE64 = Regex(
        """(?i)(?:auth[_\s-]?key|encrypt[_\s-]?key|secret[_\s-]?key)\s*["'=:\s]+\s*([A-Za-z0-9+/]{22}={0,2})"""
    )
    private val MAC_LABELED = Regex(
        """(?i)(?:bt_?mac|ble_?mac|device_?mac|mac|address)\s*["'=:\s]+\s*([0-9a-f]{2}(?::[0-9a-f]{2}){5})\b"""
    )
    private val MAC_GENERIC = Regex(
        """\b([0-9A-Fa-f]{2}(?::[0-9A-Fa-f]{2}){5})\b"""
    )
    private val DEVICE_NAME_LABELED = Regex(
        """(?i)(?:device[_\s-]?name|product[_\s-]?name|model)\s*["'=:\s]+\s*([^\r\n",;}{]{3,40})"""
    )

    /**
     * Gợi ý đường dẫn mở sẵn thư mục `Download/wearablelog` trong trình chọn tệp hệ thống (API 26+).
     */
    fun buildLogPickerIntent(): Intent {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("application/zip", "application/x-zip-compressed", "text/plain", "*/*")
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val initialUri = DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents",
                        "primary:Download/wearablelog"
                    )
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
                }
            }
        }
        return intent
    }

    fun parseFromUri(context: Context, uri: Uri): ParseResult {
        val displayName = queryDisplayName(context, uri) ?: "wearablelog.zip"
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return ParseResult.Error("Không thể mở tệp nhật ký đã chọn.")
            stream.use { parseStream(it, displayName) }
        } catch (e: Exception) {
            ParseResult.Error("Lỗi đọc tệp nhật ký (${e.javaClass.simpleName}): ${e.message ?: "không xác định"}")
        }
    }

    internal fun parseStream(input: InputStream, displayName: String): ParseResult {
        return try {
            val collector = MatchCollector()
            val buffered = BufferedInputStream(input)
            val head = ByteArray(4)
            buffered.mark(8)
            val readHead = buffered.read(head)
            buffered.reset()

            when {
                readHead >= 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() -> {
                    scanZipStream(buffered, displayName, depth = 0, collector = collector)
                }
                readHead >= 2 && head[0] == 0x1f.toByte() && head[1] == 0x8b.toByte() -> {
                    GZIPInputStream(buffered).use { gz ->
                        scanTextStream(gz, displayName, collector)
                    }
                }
                else -> {
                    scanTextStream(buffered, displayName, collector)
                }
            }

            if (collector.authKey == null && collector.macAddress == null) {
                ParseResult.Error(
                    "Không tìm thấy Auth Key hoặc địa chỉ MAC trong \"$displayName\". " +
                        "Hãy chắc chắn bạn chọn tệp *log.zip mới nhất trong Download/wearablelog " +
                        "sau khi đã kết nối Mi Band 9 trong Mi Fitness."
                )
            } else {
                val resolvedName = resolveDeviceName(collector)
                ParseResult.Success(
                    ExtractedInfo(
                        deviceName = resolvedName,
                        macAddress = collector.macAddress,
                        authKey = collector.authKey,
                        pickedFileName = displayName,
                        matchedEntryName = collector.matchedEntryName.ifBlank { displayName }
                    )
                )
            }
        } catch (e: Exception) {
            ParseResult.Error("Lỗi đọc tệp nhật ký (${e.javaClass.simpleName}): ${e.message ?: "không xác định"}")
        }
    }

    private class MatchCollector {
        var authKey: String? = null
        var authScore: Int = -1
        var macAddress: String? = null
        var macScore: Int = -1
        var deviceName: String? = null
        var sawBand9Token: Boolean = false
        var matchedEntryName: String = ""
        var entriesVisited: Int = 0
    }

    private fun scanZipStream(
        input: InputStream,
        containerName: String,
        depth: Int,
        collector: MatchCollector
    ) {
        if (depth > MAX_NESTED_DEPTH || collector.entriesVisited >= MAX_ENTRIES) return
        val zis = ZipInputStream(BufferedInputStream(input))
        var entry = zis.nextEntry
        while (entry != null && collector.entriesVisited < MAX_ENTRIES) {
            if (!entry.isDirectory) {
                collector.entriesVisited++
                val entryName = entry.name ?: "entry"
                val lower = entryName.lowercase()
                val rawBytes = readBoundedBytes(zis, MAX_ENTRY_BYTES)

                when {
                    lower.endsWith(".zip") && depth < MAX_NESTED_DEPTH -> {
                        scanZipStream(ByteArrayInputStream(rawBytes), entryName, depth + 1, collector)
                    }
                    lower.endsWith(".gz") && depth < MAX_NESTED_DEPTH -> {
                        runCatching {
                            GZIPInputStream(ByteArrayInputStream(rawBytes)).use { gz ->
                                scanTextStream(gz, entryName, collector)
                            }
                        }
                    }
                    isLikelyTextOrLog(lower, rawBytes) -> {
                        val text = String(rawBytes, StandardCharsets.UTF_8)
                        inspectTextContent(text, entryName, collector)
                    }
                }
            }
            zis.closeEntry()
            entry = zis.nextEntry
        }
    }

    private fun scanTextStream(
        input: InputStream,
        entryName: String,
        collector: MatchCollector
    ) {
        val rawBytes = readBoundedBytes(input, MAX_ENTRY_BYTES)
        val text = String(rawBytes, StandardCharsets.UTF_8)
        inspectTextContent(text, entryName, collector)
    }

    private fun readBoundedBytes(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < limit) {
            val toRead = minOf(buf.size, limit - total)
            val n = input.read(buf, 0, toRead)
            if (n <= 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    private fun isLikelyTextOrLog(lowerName: String, bytes: ByteArray): Boolean {
        if (lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".so") || lowerName.endsWith(".bin")) {
            return false
        }
        if (lowerName.endsWith(".log") || lowerName.endsWith(".txt") || lowerName.endsWith(".json") || lowerName.contains("log")) {
            return true
        }
        val sampleLen = minOf(bytes.size, 256)
        if (sampleLen == 0) return false
        var printable = 0
        for (i in 0 until sampleLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 9 || b == 10 || b == 13 || b in 32..126 || b >= 0x80) {
                printable++
            }
        }
        return printable * 100 / sampleLen >= 80
    }

    private fun inspectTextContent(text: String, entryName: String, collector: MatchCollector) {
        if (text.isBlank()) return
        val lowerEntry = entryName.lowercase()
        val filePriority = when {
            lowerEntry.contains("device") || lowerEntry.contains("ble") || lowerEntry.contains("wearable") -> 3
            lowerEntry.contains("fitness") || lowerEntry.contains("mi") -> 2
            else -> 1
        }

        if (text.contains("n66", ignoreCase = true) ||
            text.contains("M2345B1", ignoreCase = true) ||
            text.contains("Band 9", ignoreCase = true)
        ) {
            collector.sawBand9Token = true
        }

        // 1. Auth Key (32 hex)
        AUTH_KEY_LABELED_HEX.findAll(text).forEach { match ->
            val candidate = match.groupValues[1].lowercase()
            if (isPlausibleAuthKey(candidate)) {
                val score = filePriority * 10 + if (match.value.contains("auth", ignoreCase = true)) 5 else 2
                if (score > collector.authScore) {
                    collector.authKey = candidate
                    collector.authScore = score
                    collector.matchedEntryName = entryName
                }
            }
        }

        // 1b. Auth Key Base64 fallback (16-byte key encoded in Base64)
        if (collector.authKey == null) {
            AUTH_KEY_BASE64.findAll(text).forEach { match ->
                val b64 = match.groupValues[1]
                val decoded = runCatching { Base64.getDecoder().decode(b64) }.getOrNull()
                if (decoded != null && decoded.size == 16) {
                    val hex = decoded.joinToString("") { "%02x".format(it) }
                    if (isPlausibleAuthKey(hex) && filePriority > collector.authScore) {
                        collector.authKey = hex
                        collector.authScore = filePriority
                        collector.matchedEntryName = entryName
                    }
                }
            }
        }

        // 2. MAC address
        MAC_LABELED.findAll(text).forEach { match ->
            val mac = match.groupValues[1].uppercase()
            if (isPlausibleMac(mac)) {
                val score = filePriority * 10 + 5
                if (score > collector.macScore) {
                    collector.macAddress = mac
                    collector.macScore = score
                    if (collector.matchedEntryName.isBlank()) collector.matchedEntryName = entryName
                }
            }
        }
        if (collector.macAddress == null) {
            text.lineSequence().forEach { line ->
                if (line.contains("xiaomi", ignoreCase = true) ||
                    line.contains("band", ignoreCase = true) ||
                    line.contains("n66", ignoreCase = true) ||
                    line.contains("ble", ignoreCase = true)
                ) {
                    val macMatch = MAC_GENERIC.find(line)
                    val mac = macMatch?.groupValues?.get(1)?.uppercase()
                    if (mac != null && isPlausibleMac(mac) && filePriority > collector.macScore) {
                        collector.macAddress = mac
                        collector.macScore = filePriority
                        if (collector.matchedEntryName.isBlank()) collector.matchedEntryName = entryName
                    }
                }
            }
        }

        // 3. Device name
        if (collector.deviceName == null) {
            DEVICE_NAME_LABELED.findAll(text).forEach { match ->
                val raw = match.groupValues[1].trim()
                if (raw.contains("Band", ignoreCase = true) ||
                    raw.contains("Watch", ignoreCase = true) ||
                    raw.contains("Xiaomi", ignoreCase = true)
                ) {
                    collector.deviceName = raw
                }
            }
        }
    }

    private fun resolveDeviceName(collector: MatchCollector): String {
        val explicit = collector.deviceName
        if (!explicit.isNullOrBlank()) return explicit
        if (collector.sawBand9Token) return "Xiaomi Smart Band 9"
        return "Xiaomi Smart Band"
    }

    private fun isPlausibleAuthKey(hex: String): Boolean {
        if (hex.length != 32) return false
        return hex != "00000000000000000000000000000000" &&
            hex != "ffffffffffffffffffffffffffffffff"
    }

    private fun isPlausibleMac(mac: String): Boolean {
        return mac != "00:00:00:00:00:00" && mac != "FF:FF:FF:FF:FF:FF"
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }
}
