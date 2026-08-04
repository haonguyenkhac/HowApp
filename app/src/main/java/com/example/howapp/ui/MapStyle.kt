package com.example.howapp.ui

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
import org.osmdroid.views.MapView
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hai lớp da cho bản đồ. Bản đồ raster của osmdroid không cho đổi màu từng lớp đối tượng
 * (đường, nước, công trình) như vector tile, nhưng đổi được **toàn bộ bảng màu** bằng
 * ColorMatrix trên tile overlay — đủ để biến Mapnik sáng chói thành một thế giới u tịch.
 */
enum class MapSkin(val label: String, val description: String) {
    PHAM_GIOI("Phàm Giới", "Bản đồ nguyên bản, dễ nhìn đường"),
    LINH_GIOI("Linh Giới", "Thế giới sau khi Linh Khí hồi sinh")
}

/**
 * Ma trận night-mode chuẩn: **đảo âm bản rồi quay sắc 180°**.
 *
 * Bản trước tôi tự bịa hệ số và hạ tương phản, kết quả là bản đồ tối đến mức không đọc được
 * chữ. Cách đúng là hai bước riêng biệt:
 *
 * 1. Đảo âm bản — nền sáng của Mapnik hoá tối, và chữ đen hoá sáng nên **đọc được**.
 * 2. Quay sắc 180° — sau khi đảo, mặt nước xanh biến thành nâu đỏ trông rất sai; quay sắc
 *    kéo nó về lại sắc lam.
 *
 * Rồi mới nâng sáng nhẹ để chữ nổi hẳn lên. Giữ nguyên tương phản, không nén nữa.
 */
private val LINH_GIOI_MATRIX = ColorMatrix().apply {
    // 1. Đảo âm bản
    set(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    // 2. Quay sắc 180° (công thức chuẩn với cos180 = -1, sin180 = 0)
    postConcat(
        ColorMatrix(
            floatArrayOf(
                -0.574f, 1.430f, 0.144f, 0f, 0f,
                0.426f, 0.430f, 0.144f, 0f, 0f,
                0.426f, 1.430f, -0.856f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    // 3. Nâng sáng + hơi ngả lam cho ra chất linh giới, vẫn giữ tương phản để đọc được chữ
    postConcat(
        ColorMatrix(
            floatArrayOf(
                1.06f, 0f, 0f, 0f, 12f,
                0f, 1.08f, 0f, 0f, 16f,
                0f, 0f, 1.12f, 0f, 26f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}

fun applyMapSkin(mapView: MapView, skin: MapSkin) {
    mapView.overlayManager.tilesOverlay.setColorFilter(
        when (skin) {
            MapSkin.PHAM_GIOI -> null
            MapSkin.LINH_GIOI -> ColorMatrixColorFilter(LINH_GIOI_MATRIX)
        }
    )
    mapView.invalidate()
}

/**
 * Lớp khí quyển vẽ **đè lên** bản đồ, không đụng tới tile.
 *
 * Đây là chỗ tạo phần lớn cảm giác chiều sâu: Pokémon GO có được vẻ 3D không chỉ vì camera
 * nghiêng mà còn vì rìa khung tối lại và có sương ở xa. Vignette + dải mờ phía trên mô phỏng
 * đúng hai thứ đó trên một bản đồ phẳng, và không hề ảnh hưởng tới việc chạm vào marker.
 */
@Composable
fun MapAtmosphereOverlay(
    modifier: Modifier = Modifier,
    accent: Color = CyanEnergyAtmosphere,
    wispCount: Int = 22
) {
    val transition = rememberInfiniteTransition(label = "MapAtmosphere")
    val drift by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing)),
        label = "drift"
    )

    // Sinh cố định một lần để sương không nhảy chỗ mỗi lần recompose.
    val wisps = remember(wispCount) {
        val rng = Random(20_240_607)
        List(wispCount) {
            MapWisp(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                radius = 12f + rng.nextFloat() * 34f,
                speed = 0.3f + rng.nextFloat() * 0.9f,
                phase = rng.nextFloat()
            )
        }
    }

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Sương linh khí trôi ngang, mờ dần về phía trên khung cho cảm giác xa gần.
        wisps.forEach { wisp ->
            val progress = (drift * wisp.speed + wisp.phase) % 1f
            val cx = progress * (w + 200f) - 100f
            val cy = wisp.y * h + sin((progress + wisp.phase) * 6.28f) * 14f
            val depthFade = 0.25f + (wisp.y * 0.75f)
            drawCircle(
                color = accent.copy(alpha = 0.05f * depthFade),
                radius = wisp.radius,
                center = Offset(cx, cy)
            )
        }

        // Sương xa: dải tối ở đỉnh khung, giả đường chân trời. Đã hạ mạnh so với bản đầu —
        // cộng dồn với tile đã tối sẵn thì che mất cả tên đường.
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.28f),
                    Color.Black.copy(alpha = 0.06f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = h * 0.30f
            ),
            size = Size(w, h * 0.30f)
        )

        // Vignette: chỉ gợi ý rìa khung, không được đậm tới mức làm mất thông tin bản đồ.
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.20f)),
                center = Offset(w / 2f, h * 0.58f),
                radius = maxOf(w, h) * 0.80f
            )
        )
    }
}

private data class MapWisp(
    val x: Float,
    val y: Float,
    val radius: Float,
    val speed: Float,
    val phase: Float
)

private val CyanEnergyAtmosphere = Color(0xFF7FE8FF)
