package com.example.howapp.ar

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Nhận dạng phù chú do người chơi vẽ bằng ngón tay trong Cảnh Giới AR.
 *
 * Cố ý không dùng machine learning: bốn loại phù dưới đây phân biệt được bằng vài đặc trưng
 * hình học (độ khép kín, số lần đổi hướng, tỉ lệ khung, độ thẳng), vừa đủ tin cậy, chạy tức
 * thì và không thêm dependency. Ngưỡng được chọn rộng tay vì vẽ bằng ngón tay trên màn hình
 * trong lúc giơ máy lên vốn đã khó chính xác.
 */
object TalismanRecognizer {

    enum class Talisman(val displayName: String, val hint: String, val glyph: String) {
        /** Một nét dọc từ trên xuống — phù cơ bản, dùng để trấn áp. */
        TRAN_YEU("Trấn Yêu Phù", "Vạch một nét dọc dứt khoát từ trên xuống", "丨"),

        /** Đường khép kín — vòng trận, dùng để phong ấn/thu phục. */
        PHONG_AN("Phong Ấn Phù", "Vẽ một vòng tròn khép kín quanh mục tiêu", "◯"),

        /** Đường gấp khúc như tia sét — phù công kích. */
        LOI_DINH("Lôi Đình Phù", "Vẽ đường gấp khúc như tia sét (ít nhất 3 khúc)", "乙"),

        /** Hai nét cắt nhau — phù khai mở bí cảnh. */
        KHAI_MON("Khai Môn Phù", "Vẽ một nét chéo, rồi nét chéo thứ hai cắt qua", "✕")
    }

    data class Result(val talisman: Talisman?, val accuracy: Float)

    private const val MIN_POINTS = 5
    private const val MIN_PATH_LENGTH = 70f

    /**
     * [strokes] là các nét đã vẽ (mỗi nét là chuỗi điểm liên tục khi ngón tay chạm màn hình).
     * Trả về phù khớp nhất kèm độ chuẩn 0..1, hoặc talisman = null nếu không nhận ra.
     *
     * Ngưỡng ở đây đã được nới rộng sau khi thử chơi thật: vẽ bằng ngón tay trong lúc một tay
     * giơ máy lên rất khó chính xác, nên nguyên tắc là **thà nhận sai loại phù còn hơn không
     * nhận ra gì cả** — nhận sai thì người chơi còn thấy mình vẽ ra cái gì mà sửa, không nhận
     * ra gì thì chỉ thấy "phù văn tán loạn" và không biết phải làm sao.
     */
    fun recognize(strokes: List<List<Offset>>): Result {
        val usable = strokes.filter { it.size >= MIN_POINTS }
        if (usable.isEmpty()) return Result(null, 0f)

        val totalLength = usable.sumOf { pathLength(it).toDouble() }.toFloat()
        if (totalLength < MIN_PATH_LENGTH) return Result(null, 0f)

        // Từ hai nét trở lên: cắt nhau thì là Khai Môn, còn không thì vẫn xét nét cuối như
        // một nét đơn (bản đầu trả null luôn, nên vẽ tròn thành hai nét là mất công vô ích).
        if (usable.size >= 2) {
            val a = usable[usable.size - 2]
            val b = usable[usable.size - 1]
            if (strokesIntersect(a, b)) {
                val straightness = (straightness(a) + straightness(b)) / 2f
                return Result(Talisman.KHAI_MON, straightness.coerceIn(0.5f, 1f))
            }
        }

        val stroke = usable.last()
        val start = stroke.first()
        val end = stroke.last()
        val span = boundingSpan(stroke)
        val closingGap = hypot((end.x - start.x).toDouble(), (end.y - start.y).toDouble()).toFloat()
        val maxSpan = max(span.first, span.second)
        if (maxSpan <= 1f) return Result(null, 0f)

        // Khép kín (điểm cuối về gần điểm đầu, và có bề rộng cả hai chiều) → Phong Ấn.
        // Nới rất nhiều: vòng tròn vẽ nhanh thường hở khá to và bị méo thành bầu dục.
        val minSpan = min(span.first, span.second)
        if (closingGap < maxSpan * 0.6f && minSpan > maxSpan * 0.28f) {
            val closeness = 1f - (closingGap / (maxSpan * 0.6f))
            return Result(Talisman.PHONG_AN, closeness.coerceIn(0.5f, 1f))
        }

        val turns = countDirectionChanges(stroke)

        // Gấp khúc nhiều lần → Lôi Đình.
        if (turns >= 2) {
            return Result(Talisman.LOI_DINH, (0.6f + turns * 0.12f).coerceIn(0.6f, 1f))
        }

        // Một nét tương đối thẳng và dài theo chiều dọc → Trấn Yêu.
        val straightness = straightness(stroke)
        if (straightness > 0.68f && span.second > span.first * 1.1f) {
            return Result(Talisman.TRAN_YEU, straightness.coerceIn(0.6f, 1f))
        }

        // Không khớp mẫu nào nhưng đã vẽ một nét dài: coi là Trấn Yêu (đòn cơ bản, không tốn
        // chân khí) thay vì bắt vẽ lại. Người chơi luôn ra được đòn gì đó.
        if (totalLength > MIN_PATH_LENGTH * 2f) {
            return Result(Talisman.TRAN_YEU, 0.5f)
        }

        return Result(null, 0f)
    }

    private fun pathLength(points: List<Offset>): Float {
        var length = 0f
        for (i in 1 until points.size) {
            length += hypot(
                (points[i].x - points[i - 1].x).toDouble(),
                (points[i].y - points[i - 1].y).toDouble()
            ).toFloat()
        }
        return length
    }

    /** Tỉ lệ giữa khoảng cách đầu-cuối và độ dài đường đi: 1 là thẳng tuyệt đối. */
    private fun straightness(points: List<Offset>): Float {
        val length = pathLength(points)
        if (length <= 0f) return 0f
        val direct = hypot(
            (points.last().x - points.first().x).toDouble(),
            (points.last().y - points.first().y).toDouble()
        ).toFloat()
        return (direct / length).coerceIn(0f, 1f)
    }

    private fun boundingSpan(points: List<Offset>): Pair<Float, Float> {
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        points.forEach {
            minX = min(minX, it.x); maxX = max(maxX, it.x)
            minY = min(minY, it.y); maxY = max(maxY, it.y)
        }
        return (maxX - minX) to (maxY - minY)
    }

    /**
     * Đếm số lần hướng vẽ đảo chiều rõ rệt. Lấy mẫu thưa để bỏ qua rung tay,
     * và chỉ tính khi góc đổi hướng vượt ~60 độ.
     */
    private fun countDirectionChanges(points: List<Offset>): Int {
        val step = max(1, points.size / 16)
        val sampled = points.filterIndexed { index, _ -> index % step == 0 }
        if (sampled.size < 3) return 0

        var changes = 0
        var previousAngle: Float? = null
        for (i in 1 until sampled.size) {
            val dx = sampled[i].x - sampled[i - 1].x
            val dy = sampled[i].y - sampled[i - 1].y
            if (abs(dx) < 4f && abs(dy) < 4f) continue
            val angle = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
            previousAngle?.let { prev ->
                if (abs(ArOrientationTracker.signedDelta(prev, angle)) > 50f) changes++
            }
            previousAngle = angle
        }
        return changes
    }

    /** Kiểm tra hai nét có cắt nhau — dấu hiệu của Khai Môn Phù. */
    private fun strokesIntersect(a: List<Offset>, b: List<Offset>): Boolean {
        val stepA = max(1, a.size / 24)
        val stepB = max(1, b.size / 24)
        var i = stepA
        while (i < a.size) {
            var j = stepB
            while (j < b.size) {
                if (segmentsIntersect(a[i - stepA], a[i], b[j - stepB], b[j])) return true
                j += stepB
            }
            i += stepA
        }
        return false
    }

    private fun segmentsIntersect(p1: Offset, p2: Offset, p3: Offset, p4: Offset): Boolean {
        fun cross(o: Offset, a: Offset, b: Offset): Float =
            (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

        val d1 = cross(p3, p4, p1)
        val d2 = cross(p3, p4, p2)
        val d3 = cross(p1, p2, p3)
        val d4 = cross(p1, p2, p4)
        return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) &&
            ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0))
    }
}
