package com.example.howapp.data.map

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Cổng duy nhất đi ra Overpass API.
 *
 * Lý do phải có lớp này: Overpass công cộng giới hạn khoảng 2 khe truy vấn cho mỗi IP và trả
 * **429 Too Many Requests** rất nhanh khi bị dồn. Bản trước tôi bắn 1 request hình học cộng 9
 * request POI liên tiếp trong vài giây — bị chặn là chắc chắn, và vì mã cũ không đọc mã trạng
 * thái nên lỗi hiện ra dưới dạng "không tải được" chung chung, không cách nào chẩn đoán.
 *
 * Lớp này giải quyết cả ba:
 * 1. **Xếp hàng + giãn nhịp** — mọi truy vấn đi qua một mutex, cách nhau tối thiểu [MIN_GAP_MS].
 * 2. **Retry theo backoff** — 429 và 504 là lỗi tạm thời, chờ rồi thử lại chứ không bỏ luôn.
 * 3. **Báo lỗi cụ thể** — trả về mã trạng thái và thân lỗi để hiện được nguyên nhân thật.
 */
object OverpassClient {

    private const val TAG = "OverpassClient"

    private const val PRIMARY = "https://overpass-api.de/api/interpreter"
    private const val MIRROR = "https://overpass.kumi.systems/api/interpreter"

    /**
     * Thứ tự thử: **máy chủ chính hai lần trước, gương chỉ dùng cuối cùng.**
     *
     * Đo thực tế: overpass-api.de trả về trong ~5 giây, còn gương kumi.systems có lúc treo hẳn
     * tới quá 60 giây. Vì 429 ở máy chủ chính thường nhả khe chỉ sau vài giây, chờ rồi thử lại
     * chính nó nhanh hơn nhiều so với nhảy sang một gương có thể đang chết.
     *
     * (Đã bỏ overpass.osm.jp: chứng chỉ TLS của nó không được tin cậy, nên mỗi lần thử là một
     * lần chắc chắn thất bại.)
     */
    private val ATTEMPT_ENDPOINTS = listOf(PRIMARY, PRIMARY, MIRROR)

    /**
     * Khoảng cách tối thiểu giữa hai truy vấn. Đo thực tế: một truy vấn hình học ở khu trung
     * tâm mất ~6 giây, nên giãn 1.8 giây là đủ lịch sự mà không làm người chơi phải chờ lâu.
     */
    private const val MIN_GAP_MS = 1_800L

    /** Overpass yêu cầu User-Agent mô tả được ứng dụng; thiếu thì dễ bị từ chối. */
    private const val USER_AGENT = "ThienDaoGO/1.0 (Android; cultivation GPS game)"

    private val MAX_ATTEMPTS = ATTEMPT_ENDPOINTS.size

    private val gate = Mutex()
    private var lastRequestAtMillis = 0L

    /**
     * Kết quả lần gọi gần nhất, để hiện được trong dialog chẩn đoán trên bản đồ.
     * Không có chỗ này thì lỗi mạng chỉ nằm trong logcat — mà lỗi chỉ xảy ra khi đang đi ngoài
     * đường thì gần như không ai cắm máy vào xem logcat được.
     */
    @Volatile
    var lastDiagnostic: String = "chưa gọi lần nào"
        private set

    sealed interface Result {
        data class Success(val body: String) : Result
        /** Lỗi có thể thử lại: bị chặn tần suất hoặc server quá tải. */
        data class Retryable(val statusCode: Int, val detail: String) : Result
        data class Failure(val statusCode: Int, val detail: String) : Result
    }

    /**
     * Chạy một truy vấn Overpass. Trả về [Result.Success] hoặc lỗi đã kèm nguyên nhân.
     * [label] chỉ dùng cho log, giúp phân biệt truy vấn hình học với truy vấn POI.
     */
    suspend fun query(query: String, label: String): Result = withContext(Dispatchers.IO) {
        var lastError: Result = Result.Failure(-1, "Chưa thực hiện được truy vấn nào")

        for (attempt in 1..MAX_ATTEMPTS) {
            val endpoint = ATTEMPT_ENDPOINTS[attempt - 1]

            val result = gate.withLock {
                val sinceLast = System.currentTimeMillis() - lastRequestAtMillis
                if (sinceLast < MIN_GAP_MS) delay(MIN_GAP_MS - sinceLast)
                lastRequestAtMillis = System.currentTimeMillis()
                execute(endpoint, query)
            }

            when (result) {
                is Result.Success -> {
                    lastDiagnostic = "$label OK (lần thử $attempt)"
                    return@withContext result
                }
                is Result.Retryable -> {
                    lastError = result
                    lastDiagnostic = "$label lỗi ${result.statusCode} (lần $attempt/$MAX_ATTEMPTS): ${result.detail.take(80)}"
                    if (attempt < MAX_ATTEMPTS) {
                        // 2s, rồi 6s. Overpass thường nhả khe trong khoảng này.
                        val backoff = 2_000L * attempt * attempt
                        Log.w(TAG, "$label bị ${result.statusCode}, chờ ${backoff}ms rồi thử lại (lần $attempt)")
                        delay(backoff)
                    }
                }
                is Result.Failure -> {
                    // Lỗi cú pháp hay lỗi cấu hình thì thử lại vô nghĩa.
                    lastDiagnostic = "$label thất bại ${result.statusCode}: ${result.detail.take(80)}"
                    Log.e(TAG, "$label thất bại: ${result.statusCode} ${result.detail}")
                    return@withContext result
                }
            }
        }
        lastError
    }

    private fun execute(endpoint: String, query: String): Result {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 12_000
                // Truy vấn đo được mất ~5 giây; 35 giây là dư dả cho lúc máy chủ tải nặng, mà
                // vẫn chặn được trường hợp một gương chết treo người chơi cả phút.
                readTimeout = 35_000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            connection.outputStream.use {
                it.write("data=${URLEncoder.encode(query, "UTF-8")}".toByteArray())
            }

            when (val code = connection.responseCode) {
                in 200..299 ->
                    Result.Success(connection.inputStream.bufferedReader().use { it.readText() })

                // 429 chặn tần suất, 504 gateway timeout, 503 quá tải — đều tạm thời.
                429, 502, 503, 504 ->
                    Result.Retryable(code, readError(connection))

                else -> Result.Failure(code, readError(connection))
            }
        } catch (e: IOException) {
            // Mất mạng hoặc hết thời gian chờ — đáng thử lại ở endpoint khác.
            Result.Retryable(-1, e.message ?: "Lỗi mạng")
        } catch (e: Exception) {
            Result.Failure(-1, e.message ?: "Lỗi không xác định")
        } finally {
            connection?.disconnect()
        }
    }

    private fun readError(connection: HttpURLConnection): String =
        runCatching {
            connection.errorStream?.bufferedReader()?.use { it.readText() }
                ?.lineSequence()
                ?.filter { it.isNotBlank() }
                ?.take(3)
                ?.joinToString(" ")
                ?.take(240)
        }.getOrNull().orEmpty().ifBlank { connection.responseMessage ?: "" }

    /** Câu giải thích cho người chơi, tuỳ theo loại lỗi. */
    fun describe(result: Result): String = when (result) {
        is Result.Success -> ""
        is Result.Retryable -> when (result.statusCode) {
            429 -> "Máy chủ bản đồ đang giới hạn truy vấn. Chờ khoảng một phút rồi thử lại."
            -1 -> "Không kết nối được máy chủ bản đồ. Kiểm tra mạng."
            else -> "Máy chủ bản đồ đang quá tải (mã ${result.statusCode}). Thử lại sau."
        }
        is Result.Failure ->
            if (result.statusCode > 0) "Máy chủ bản đồ từ chối truy vấn (mã ${result.statusCode})."
            else "Lỗi khi đọc dữ liệu bản đồ: ${result.detail}"
    }
}
