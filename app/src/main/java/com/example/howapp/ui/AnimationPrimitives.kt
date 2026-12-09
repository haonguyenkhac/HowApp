package com.example.howapp.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Bộ nguyên liệu hoạt ảnh dùng chung. Gom về một chỗ để mọi màn hình có cùng "nhịp" chuyển
 * động — thời lượng và đường cong giống nhau là thứ khiến app trông liền mạch, chứ không phải
 * mỗi chỗ một kiểu animation hoa mỹ riêng.
 */

/** Nhịp chuẩn của app: đủ nhanh để không chờ, đủ chậm để mắt kịp bắt. */
object Motion {
    const val QUICK = 180
    const val STANDARD = 320
    const val SLOW = 700
    /** Dùng cho số chạy và thanh tiến trình — cần cảm giác "tích lũy". */
    const val COUNT_UP = 1_100

    val EaseOut = FastOutSlowInEasing
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}

/**
 * Số đếm dần tới giá trị mới thay vì nhảy thẳng. Với một game tu luyện thì EXP và Lực Chiến
 * là phần thưởng chính, mà phần thưởng nhảy số tức thì thì không ai thấy nó tăng.
 *
 * Trả về chuỗi đã format sẵn dấu phân cách nghìn.
 */
@Composable
fun animatedCountText(target: Int, durationMs: Int = Motion.COUNT_UP): String {
    val animated by animateIntAsState(
        targetValue = target,
        animationSpec = tween(durationMs, easing = Motion.EaseOut),
        label = "animatedCount"
    )
    return remember(animated) { String.format(Locale.getDefault(), "%,d", animated) }
}

/** Bản số thực, dùng cho các chỉ số có phần thập phân (chỉ số thuộc tính). */
@Composable
fun animatedFloatText(target: Float, decimals: Int = 1, durationMs: Int = Motion.COUNT_UP): String {
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMs, easing = Motion.EaseOut),
        label = "animatedFloat"
    )
    return remember(animated, decimals) {
        String.format(Locale.getDefault(), "%.${decimals}f", animated)
    }
}

/**
 * Phản hồi khi nhấn: nút thu nhỏ lại rồi bật về. Thiếu thứ này thì mọi nút đều "chết", nhất là
 * trên màn hình tối nơi hiệu ứng ripple gần như không thấy.
 */
fun Modifier.pressScale(
    pressedScale: Float = 0.94f,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "pressScale"
    )

    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .then(
            if (onClick == null) Modifier
            else Modifier.pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onClick() }
                )
            }
        )
}

/** Dùng khi nút đã có clickable riêng — chỉ lấy phần co giãn theo interaction source. */
@Composable
fun rememberPressScaleModifier(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.94f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "pressScaleSource"
    )
    return Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
}

/**
 * Vệt sáng quét ngang, dùng cho thanh tiến trình tu vi. Chỉ quét khi [active] — thanh đứng yên
 * không nên phát sáng, vì như vậy thì lúc đang thật sự tu luyện lại chẳng nổi bật hơn gì.
 */
@Composable
fun rememberShimmerBrush(
    baseColor: Color,
    active: Boolean = true,
    widthFraction: Float = 0.35f
): Brush {
    if (!active) return Brush.horizontalGradient(listOf(baseColor, baseColor))

    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = -widthFraction,
        targetValue = 1f + widthFraction,
        animationSpec = infiniteRepeatable(
            tween(1_600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerProgress"
    )

    return Brush.horizontalGradient(
        colorStops = arrayOf(
            0f to baseColor,
            (progress - widthFraction).coerceIn(0f, 1f) to baseColor,
            progress.coerceIn(0f, 1f) to Color.White.copy(alpha = 0.55f),
            (progress + widthFraction).coerceIn(0f, 1f) to baseColor,
            1f to baseColor
        )
    )
}

/**
 * Hiện dần từ dưới lên khi phần tử xuất hiện lần đầu, lệch nhau theo [index] để các thẻ vào
 * màn hình thành đợt chứ không đồng loạt. Chỉ chạy một lần cho mỗi phần tử.
 */
fun Modifier.enterFromBottom(
    index: Int = 0,
    staggerMs: Int = 55,
    distance: Float = 28f
): Modifier = composed {
    var appeared by remember { mutableStateOf(false) }
    val delayMs = (index * staggerMs).coerceAtMost(400)

    LaunchedEffect(Unit) { appeared = true }

    val progress by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = tween(Motion.STANDARD, delayMillis = delayMs, easing = Motion.Emphasized),
        label = "enterFromBottom"
    )

    graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * distance * density
    }
}

/**
 * Nảy nhẹ một nhịp mỗi khi [trigger] đổi — dùng để báo "giá trị này vừa tăng" mà không cần
 * thêm chữ nào. Ví dụ: số Lực Chiến nảy lên khi vừa đột phá.
 */
@Composable
fun rememberBumpScale(trigger: Any?, magnitude: Float = 1.18f): Float {
    val scale = remember { Animatable(1f) }
    var isFirst by remember { mutableStateOf(true) }

    LaunchedEffect(trigger) {
        if (isFirst) {
            isFirst = false
            return@LaunchedEffect
        }
        scale.animateTo(magnitude, tween(Motion.QUICK, easing = Motion.EaseOut))
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }
    return scale.value
}

/** Làm tròn an toàn cho các giá trị hiển thị, tránh "-0" và NaN. */
fun Float.displayRound(): Int {
    if (!this.isFinite()) return 0
    val rounded = this.roundToInt()
    return if (rounded == 0 && abs(this) < 0.5f) 0 else rounded
}
