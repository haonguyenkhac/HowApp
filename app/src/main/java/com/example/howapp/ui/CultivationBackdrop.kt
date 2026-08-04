package com.example.howapp.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.howapp.data.CultivationPath
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Nền tu luyện nhiều lớp: trời, mặt trăng, ba dãy núi, mây trôi, sương và hoa bay.
 *
 * Đây là thứ tạo ra phần lớn "cảm giác" của các game tu tiên vẽ tay như Nhất Niệm Tiêu Dao,
 * và cũng là phần **làm được hoàn toàn bằng code** — khác với nhân vật, thứ chỉ tranh vẽ tay
 * mới đạt được. Trước đây chỗ này chỉ có Starfield (các đốm sáng ngẫu nhiên) trên nền phẳng,
 * nên nhân vật như bị dán lên một mảng đen.
 *
 * Chiều sâu đến từ **thị sai**: ba dãy núi trôi ở ba tốc độ khác nhau, dãy xa thì mờ và nhạt,
 * dãy gần thì đậm và đi nhanh hơn. Mắt đọc chênh lệch tốc độ đó thành khoảng cách.
 */
private data class BackdropPalette(
    val skyTop: Color,
    val skyBottom: Color,
    val moon: Color,
    val ridgeFar: Color,
    val ridgeMid: Color,
    val ridgeNear: Color,
    val cloud: Color,
    val mist: Color,
    val petal: Color,
    /** Núi Ma Đạo nhọn và lởm chởm hơn núi Tiên Đạo. */
    val ridgeSharpness: Float
)

private fun paletteFor(path: CultivationPath): BackdropPalette = when (path) {
    // Tiên Đạo: đêm thanh, trăng sáng, núi xanh thẫm.
    CultivationPath.ORTHODOX -> BackdropPalette(
        skyTop = Color(0xFF0B1024),
        skyBottom = Color(0xFF1B2340),
        moon = Color(0xFFFFF3CF),
        ridgeFar = Color(0xFF223052),
        ridgeMid = Color(0xFF16203A),
        ridgeNear = Color(0xFF0C1223),
        cloud = Color(0xFF8FA6D8),
        mist = Color(0xFF9DB4E0),
        petal = Color(0xFFFFE6A8),
        ridgeSharpness = 0.55f
    )
    // Ma Đạo: trời huyết, núi nhọn như răng, sương đỏ.
    CultivationPath.DEMONIC -> BackdropPalette(
        skyTop = Color(0xFF16060A),
        skyBottom = Color(0xFF3A0B14),
        moon = Color(0xFFFF9A8A),
        ridgeFar = Color(0xFF4A1018),
        ridgeMid = Color(0xFF2C080E),
        ridgeNear = Color(0xFF160406),
        cloud = Color(0xFFB0505C),
        mist = Color(0xFFC05A64),
        petal = Color(0xFFFF6B78),
        ridgeSharpness = 1.0f
    )
    // Song Tu: đơn sắc bạc, như tranh thuỷ mặc.
    CultivationPath.CHAOS -> BackdropPalette(
        skyTop = Color(0xFF0D1016),
        skyBottom = Color(0xFF232833),
        moon = Color(0xFFF2F5FA),
        ridgeFar = Color(0xFF2E3542),
        ridgeMid = Color(0xFF1C212B),
        ridgeNear = Color(0xFF0E1116),
        cloud = Color(0xFFA8B2C2),
        mist = Color(0xFFB6C0CE),
        petal = Color(0xFFE6ECF5),
        ridgeSharpness = 0.75f
    )
}

@Composable
fun CultivationBackdrop(
    path: CultivationPath,
    modifier: Modifier = Modifier
) {
    val palette = paletteFor(path)
    val transition = rememberInfiniteTransition(label = "Backdrop")

    // Ba tốc độ trôi khác nhau — đây chính là thị sai tạo chiều sâu.
    val driftFar by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(120_000, easing = LinearEasing)),
        label = "driftFar"
    )
    val driftMid by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(70_000, easing = LinearEasing)),
        label = "driftMid"
    )
    val driftNear by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(42_000, easing = LinearEasing)),
        label = "driftNear"
    )
    val petalTime by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing)),
        label = "petalTime"
    )
    val mistBreath by transition.animateFloat(
        initialValue = 0.7f, targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(9_000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "mistBreath"
    )

    // Sinh một lần, giữ nguyên suốt vòng đời — hoa và núi không được nhảy chỗ mỗi frame.
    val petals = remember { List(18) { PetalSeed(Random(4700 + it)) } }
    val ridgeSeeds = remember { listOf(Random(11), Random(22), Random(33)) }

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // --- Trời ---
        drawRect(
            brush = Brush.verticalGradient(
                0f to palette.skyTop,
                1f to palette.skyBottom
            ),
            size = Size(w, h)
        )

        // --- Mặt trăng: đĩa cộng quầng mềm, lệch sang một bên cho khỏi đối xứng cứng.
        // Đặt lệch trái và cao: bên phải là chỗ của nút Độ Kiếp và Thuộc Tính, trăng nằm đó
        // thì quầng sáng loang vào sau nút và trông như lỗi hiển thị. ---
        val moonC = Offset(w * 0.21f, h * 0.13f)
        val moonR = h * 0.045f
        drawCircle(
            brush = Brush.radialGradient(
                0f to palette.moon.copy(alpha = 0.30f),
                0.35f to palette.moon.copy(alpha = 0.10f),
                1f to Color.Transparent,
                center = moonC,
                radius = moonR * 5.5f
            ),
            radius = moonR * 5.5f,
            center = moonC
        )
        drawCircle(color = palette.moon.copy(alpha = 0.88f), radius = moonR, center = moonC)

        // --- Mây: dải ngang trôi ở hai tầng, chồng mờ lên nhau ---
        drawCloudBand(palette.cloud, w, h, y = h * 0.24f, drift = driftFar, alpha = 0.07f, scale = 1.5f)
        drawCloudBand(palette.cloud, w, h, y = h * 0.34f, drift = driftMid, alpha = 0.05f, scale = 1.1f)

        // --- Ba dãy núi: xa mờ trôi chậm, gần đậm trôi nhanh ---
        drawRidge(palette.ridgeFar, w, h, baseY = h * 0.62f, amplitude = h * 0.13f,
            drift = driftFar, seed = ridgeSeeds[0], sharpness = palette.ridgeSharpness, alpha = 0.55f)
        drawRidge(palette.ridgeMid, w, h, baseY = h * 0.74f, amplitude = h * 0.11f,
            drift = driftMid, seed = ridgeSeeds[1], sharpness = palette.ridgeSharpness, alpha = 0.8f)
        drawRidge(palette.ridgeNear, w, h, baseY = h * 0.87f, amplitude = h * 0.08f,
            drift = driftNear, seed = ridgeSeeds[2], sharpness = palette.ridgeSharpness, alpha = 1f)

        // --- Sương chân núi: dải mờ nằm ngang, phồng xẹp theo nhịp thở ---
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.5f to palette.mist.copy(alpha = 0.10f * mistBreath),
                1f to Color.Transparent
            ),
            topLeft = Offset(0f, h * 0.66f),
            size = Size(w, h * 0.22f)
        )

        // --- Hoa bay: rơi chậm và lắc ngang, cỡ khác nhau tạo lớp gần xa ---
        petals.forEach { petal ->
            val progress = (petalTime * petal.speed + petal.phase) % 1f
            val py = progress * (h + 60f) - 30f
            val px = petal.x * w + sin((progress * 2f + petal.phase) * PI.toFloat() * 2f) * petal.sway * w
            drawCircle(
                color = palette.petal.copy(alpha = petal.alpha * (1f - progress * 0.35f)),
                radius = petal.radius,
                center = Offset(px, py)
            )
        }
    }
}

/**
 * Một dãy núi. Đỉnh sinh tất định từ [seed] nên hình dáng núi không đổi giữa các frame;
 * chỉ toàn bộ dãy trượt ngang theo [drift].
 *
 * [sharpness] 0 cho đồi tròn mềm, 1 cho răng núi nhọn — đó là điểm khác giữa Tiên Đạo và Ma Đạo.
 */
private fun DrawScope.drawRidge(
    color: Color,
    w: Float,
    h: Float,
    baseY: Float,
    amplitude: Float,
    drift: Float,
    seed: Random,
    sharpness: Float,
    alpha: Float
) {
    val peakCount = 7
    // Sinh lại cùng một chuỗi mỗi frame vì Random được khởi tạo bằng seed cố định ở ngoài;
    // nhưng Random có trạng thái, nên phải lấy danh sách một lần rồi dùng lại.
    val peaks = ridgePeaks(seed, peakCount)

    // Vẽ hai bản kề nhau để lúc trượt hết một vòng thì không hở mép.
    for (pass in 0..1) {
        val xOffset = -drift * w + pass * w
        val path = Path().apply {
            moveTo(xOffset, h)
            lineTo(xOffset, baseY)
            for (i in 0 until peakCount) {
                val x0 = xOffset + (i.toFloat() / peakCount) * w
                val x1 = xOffset + ((i + 1f) / peakCount) * w
                val peakX = (x0 + x1) / 2f
                val peakY = baseY - amplitude * peaks[i]

                if (sharpness > 0.8f) {
                    // Răng nhọn: đi thẳng lên đỉnh rồi thẳng xuống.
                    lineTo(peakX, peakY)
                    lineTo(x1, baseY - amplitude * 0.12f * peaks[i])
                } else {
                    // Đồi mềm: đường cong bậc hai.
                    quadraticTo(peakX, peakY, x1, baseY - amplitude * 0.18f * peaks[i])
                }
            }
            lineTo(xOffset + w, h)
            close()
        }
        drawPath(path, color = color.copy(alpha = alpha))
    }
}

/** Cache đỉnh núi theo seed để không phụ thuộc trạng thái Random giữa các frame. */
private val ridgeCache = HashMap<Int, List<Float>>()

private fun ridgePeaks(seed: Random, count: Int): List<Float> {
    val key = seed.hashCode()
    ridgeCache[key]?.let { if (it.size == count) return it }
    val list = List(count) { 0.45f + seed.nextFloat() * 0.55f }
    ridgeCache[key] = list
    return list
}

private fun DrawScope.drawCloudBand(
    color: Color,
    w: Float,
    h: Float,
    y: Float,
    drift: Float,
    alpha: Float,
    scale: Float
) {
    val blobCount = 5
    for (pass in 0..1) {
        val xOffset = -drift * w + pass * w
        for (i in 0 until blobCount) {
            val cx = xOffset + (i + 0.5f) / blobCount * w
            val rx = w * 0.16f * scale
            val ry = h * 0.022f * scale
            drawOval(
                brush = Brush.radialGradient(
                    0f to color.copy(alpha = alpha),
                    1f to Color.Transparent,
                    center = Offset(cx, y),
                    radius = rx
                ),
                topLeft = Offset(cx - rx, y - ry),
                size = Size(rx * 2f, ry * 2f)
            )
        }
    }
}

private class PetalSeed(rng: Random) {
    val x = rng.nextFloat()
    val phase = rng.nextFloat()
    val speed = 0.35f + rng.nextFloat() * 0.75f
    val sway = 0.015f + rng.nextFloat() * 0.05f
    val radius = 1.4f + rng.nextFloat() * 3.2f
    val alpha = 0.25f + rng.nextFloat() * 0.5f
}
