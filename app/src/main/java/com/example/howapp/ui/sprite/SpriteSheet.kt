package com.example.howapp.ui.sprite

/** Các trạng thái hoạt ảnh một thực thể có thể có. */
enum class SpriteState(val fileSuffix: String) {
    IDLE("idle"),
    RUN("run"),
    ATTACK("attack"),
    SKILL("skill"),
    HURT("hurt"),
    DEATH("death")
}

/**
 * Mô tả một sprite sheet: ảnh gồm các frame xếp thành lưới, đọc từ trái sang phải rồi xuống dòng.
 *
 * Quy ước đặt tên file — đây là toàn bộ hợp đồng giữa hoạ sĩ và code:
 *
 * ```
 * assets/sprites/<monsterDefId>_<state>_<cols>x<rows>.png
 * ```
 *
 * Ví dụ: `assets/sprites/lt_bich_lang_tho_idle_4x2.png` = 8 frame, 4 cột 2 dòng.
 *
 * Nhúng số cột/dòng vào **tên file** thay vì khai báo trong code là có ý: thả file vào là chạy,
 * không phải sửa Kotlin. Hoạ sĩ thêm linh thú mới mà không cần lập trình viên can thiệp.
 */
data class SpriteSheet(
    val assetPath: String,
    val columns: Int,
    val rows: Int,
    val frameCount: Int = columns * rows,
    val framesPerSecond: Int = DEFAULT_FPS
) {
    val frameDurationMs: Int get() = (1000 / framesPerSecond).coerceAtLeast(16)

    companion object {
        const val DEFAULT_FPS = 10
        const val SPRITE_DIR = "sprites"

        /** Regex bắt đúng quy ước ở trên, dùng để dò file có sẵn trong assets. */
        private val NAME_PATTERN = Regex("""^(.+)_(idle|run|attack|skill|hurt|death)_(\d+)x(\d+)\.(png|jpg|jpeg)$""", RegexOption.IGNORE_CASE)

        /**
         * Đọc một tên file trong assets thành [SpriteSheet] cùng khoá tra cứu.
         * Trả về null nếu tên không theo quy ước — file lạ trong thư mục sẽ bị bỏ qua im lặng
         * chứ không làm sập app.
         */
        fun parseFileName(fileName: String): Pair<SpriteKey, SpriteSheet>? {
            val match = NAME_PATTERN.matchEntire(fileName) ?: return null
            val (defId, stateName, colsRaw, rowsRaw) = match.destructured
            val state = SpriteState.entries.firstOrNull { it.fileSuffix == stateName } ?: return null
            val cols = colsRaw.toIntOrNull()?.takeIf { it > 0 } ?: return null
            val rows = rowsRaw.toIntOrNull()?.takeIf { it > 0 } ?: return null

            return SpriteKey(defId, state) to SpriteSheet(
                assetPath = "$SPRITE_DIR/$fileName",
                columns = cols,
                rows = rows
            )
        }
    }
}

/** Khoá tra cứu sprite: thực thể nào, đang ở trạng thái nào. */
data class SpriteKey(val defId: String, val state: SpriteState)
