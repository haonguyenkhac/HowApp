package com.example.howapp.ui.sprite

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Sổ đăng ký sprite: quét thư mục assets một lần rồi cache ảnh đã cắt frame.
 *
 * Điểm cốt lõi của thiết kế này là **không có asset thì không sao cả**. Toàn bộ game hiện đang
 * hiển thị thực thể bằng emoji hệ thống; sổ này chỉ trả lời được câu "có sprite cho con này
 * không", và chỗ gọi tự quyết định vẽ sprite hay lùi về emoji. Nhờ vậy có thể thả sprite vào
 * theo từng con, không cần làm đủ 13 con mới thấy kết quả.
 *
 * Vì sao Compose chứ không libGDX: mọi chỗ hiển thị linh thú/yêu thú hiện tại (bản đồ, chiến
 * đấu, AR, Linh Thú Các) đều là composable. Dựng đường ống trong libGDX thì sẽ không có chỗ
 * nào dùng được nó.
 */
object SpriteRegistry {

    private const val TAG = "SpriteRegistry"

    /** Sheet đã dò được từ assets. Rỗng nghĩa là chưa có asset nào — đó là trạng thái hợp lệ. */
    private val sheets = ConcurrentHashMap<SpriteKey, SpriteSheet>()

    /** Frame đã cắt sẵn, cache theo sheet để không cắt lại mỗi lần recompose. */
    private val frameCache = ConcurrentHashMap<String, List<ImageBitmap>>()

    @Volatile
    private var scanned = false

    suspend fun ensureScannedAsync(context: Context) {
        if (scanned) return
        withContext(Dispatchers.IO) { ensureScanned(context) }
    }

    /**
     * Quét `assets/sprites/`. Gọi nhiều lần vô hại — chỉ quét thật một lần.
     * An toàn khi thư mục không tồn tại: đó là tình trạng hiện tại của project.
     */
    fun ensureScanned(context: Context) {
        if (scanned) return
        synchronized(this) {
            if (scanned) return
            scanned = true

            val files = runCatching { context.assets.list(SpriteSheet.SPRITE_DIR) }
                .getOrNull()
                ?: run {
                    Log.i(TAG, "Chưa có thư mục assets/${SpriteSheet.SPRITE_DIR} — dùng emoji.")
                    return
                }

            files.forEach { fileName ->
                SpriteSheet.parseFileName(fileName)?.let { (key, sheet) ->
                    sheets[key] = sheet
                } ?: Log.w(TAG, "Bỏ qua '$fileName': không theo quy ước <defId>_<state>_<cols>x<rows>.png")
            }
            Log.i(TAG, "Đã nạp ${sheets.size} sprite sheet.")
        }
    }

    fun hasSprite(defId: String, state: SpriteState): Boolean =
        sheets.containsKey(SpriteKey(defId, state))

    /**
     * Sheet dùng cho một thực thể ở một trạng thái. Nếu thiếu trạng thái yêu cầu thì lùi về
     * IDLE — thà chạy hoạt ảnh đứng còn hơn nhảy về emoji giữa lúc đang đánh nhau.
     */
    fun sheetFor(defId: String, state: SpriteState): SpriteSheet? =
        sheets[SpriteKey(defId, state)] ?: sheets[SpriteKey(defId, SpriteState.IDLE)]

    fun cachedFramesFor(sheet: SpriteSheet): List<ImageBitmap>? = frameCache[sheet.assetPath]

    suspend fun framesForAsync(context: Context, sheet: SpriteSheet): List<ImageBitmap> {
        frameCache[sheet.assetPath]?.let { return it }
        return withContext(Dispatchers.IO) { framesFor(context, sheet) }
    }

    /** Cắt sheet thành danh sách frame, cache lại theo đường dẫn asset. */
    fun framesFor(context: Context, sheet: SpriteSheet): List<ImageBitmap> {
        frameCache[sheet.assetPath]?.let { return it }

        val frames = runCatching {
            val full = context.assets.open(sheet.assetPath).use { BitmapFactory.decodeStream(it) }
                ?: return emptyList()
            val frameWidth = full.width / sheet.columns
            val frameHeight = full.height / sheet.rows
            if (frameWidth <= 0 || frameHeight <= 0) {
                full.recycle()
                return emptyList()
            }

            var reusedFull = false
            val sliced = buildList {
                for (index in 0 until sheet.frameCount) {
                    val col = index % sheet.columns
                    val row = index / sheet.columns
                    if (row >= sheet.rows) break
                    val slice = Bitmap.createBitmap(
                        full, col * frameWidth, row * frameHeight, frameWidth, frameHeight
                    )
                    if (slice === full) reusedFull = true
                    add(slice.asImageBitmap())
                }
            }
            if (!reusedFull && !full.isRecycled) full.recycle()
            sliced
        }.getOrElse {
            Log.e(TAG, "Không cắt được ${sheet.assetPath}: ${it.message}")
            emptyList()
        }

        if (frames.isNotEmpty()) frameCache[sheet.assetPath] = frames
        return frames
    }

    /** Dùng khi cần nhả bộ nhớ (ví dụ onTrimMemory). Sheet vẫn giữ, chỉ bỏ frame đã cắt. */
    fun clearFrameCache() {
        frameCache.clear()
    }
}
