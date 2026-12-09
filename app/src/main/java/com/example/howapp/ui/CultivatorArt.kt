package com.example.howapp.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.howapp.R
import com.example.howapp.data.CultivationPath
import com.example.howapp.ui.sprite.MonsterVisual
import com.example.howapp.ui.sprite.SpriteRegistry
import com.example.howapp.ui.sprite.SpriteState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hình tu sĩ toạ thiền, vẽ lại từ đầu.
 *
 * Hai điều khác hẳn bản trước:
 *
 * 1. **Mọi kích thước tính theo [unit] = cạnh ngắn / 200**, không còn `.dp.toPx()` cố định.
 *    Bản trước khoá cứng theo dp nên hình chỉ đúng tỉ lệ ở đúng một cỡ khung, đổi cỡ là lệch.
 * 2. **Ba con đường có tạo hình riêng biệt**, không chỉ đổi màu: Tiên Đạo có vầng hào quang
 *    và đài sen, Ma Đạo có sừng và gai huyết khí, Song Tu chia đôi thân áo đen trắng.
 */

/** Bộ dạng theo con đường tu hành. */
private data class PathArt(
    val robeLight: Color,
    val robeDark: Color,
    val robeTrim: Color,
    val sash: Color,
    val accent: Color,
    val hair: Color,
    val skin: Color,
    val crown: Crown,
    val pedestal: Pedestal,
    val aura: Aura
)

private enum class Crown { HALO, HORNS, SPLIT }
private enum class Pedestal { LOTUS, JAGGED, TAIJI_DISC }
private enum class Aura { CALM, VIOLENT, DUAL }

private val SKIN = Color(0xFFF6D8C0)

private fun artFor(path: CultivationPath): PathArt = when (path) {
    // Tiên Đạo: bạch y kim tuyến, thanh tĩnh.
    CultivationPath.ORTHODOX -> PathArt(
        robeLight = Color(0xFFF7F4EC),
        robeDark = Color(0xFFD9D2C0),
        robeTrim = Color(0xFFE8C36B),
        sash = Color(0xFFC9A227),
        accent = Color(0xFFFFD86B),
        hair = Color(0xFF20242B),
        skin = SKIN,
        crown = Crown.HALO,
        pedestal = Pedestal.LOTUS,
        aura = Aura.CALM
    )
    // Ma Đạo: hắc bào huyết văn, hung tợn.
    // robeLight phải sáng hơn hẳn robeDark, nếu không cả thân áo, tay áo và vạt dưới đều cùng
    // một độ tối và nhân vật thành một khối đen không đọc ra hình.
    CultivationPath.DEMONIC -> PathArt(
        robeLight = Color(0xFF5B2A33),
        robeDark = Color(0xFF1C0E12),
        robeTrim = Color(0xFFB3202C),
        sash = Color(0xFF7A1420),
        accent = Color(0xFFFF3B4E),
        hair = Color(0xFF0B0709),
        skin = Color(0xFFE9C3B4),
        crown = Crown.HORNS,
        pedestal = Pedestal.JAGGED,
        aura = Aura.VIOLENT
    )
    // Song Tu: nửa đen nửa trắng, âm dương đồng thể.
    CultivationPath.CHAOS -> PathArt(
        robeLight = Color(0xFFF2F4F8),
        robeDark = Color(0xFF14181F),
        robeTrim = Color(0xFF9BA7BD),
        sash = Color(0xFF6E7A90),
        accent = Color(0xFFDDE4EF),
        hair = Color(0xFF11141A),
        skin = SKIN,
        crown = Crown.SPLIT,
        pedestal = Pedestal.TAIJI_DISC,
        aura = Aura.DUAL
    )
}

/**
 * Mã sprite cho từng con đường. Thả tranh vẽ tay vào `assets/sprites/` theo đúng quy ước
 * (ví dụ `cultivator_orthodox_idle_4x2.png`) là nhân vật vector dưới đây **tự động được thay
 * thế** bằng tranh, không cần sửa một dòng code nào.
 *
 * Đây là con đường duy nhất để đạt tới chất lượng hình ảnh của các game tu tiên vẽ tay: hình
 * vector vẽ bằng Canvas dù tinh chỉnh đến đâu cũng không thành tranh vẽ được.
 */
private fun spriteIdFor(path: CultivationPath): String = when (path) {
    CultivationPath.ORTHODOX -> "cultivator_orthodox"
    CultivationPath.DEMONIC -> "cultivator_demonic"
    CultivationPath.CHAOS -> "cultivator_chaos"
}

private val cultivatorPortraitCache = ConcurrentHashMap<Int, ImageBitmap>()

private suspend fun loadCultivatorPortrait(context: Context, resId: Int): ImageBitmap? {
    cultivatorPortraitCache[resId]?.let { return it }
    return withContext(Dispatchers.IO) {
        cultivatorPortraitCache[resId]?.let { return@withContext it }
        runCatching {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeResource(context.resources, resId, opts)?.asImageBitmap()
        }.getOrNull()?.also { bmp ->
            cultivatorPortraitCache[resId] = bmp
        }
    }
}

@Composable
fun CultivatorFigure(
    path: CultivationPath,
    isSyncing: Boolean,
    modifier: Modifier = Modifier
) {
    val art = artFor(path)
    val context = LocalContext.current
    val spriteId = spriteIdFor(path)

    val hasArt by produceState(
        initialValue = SpriteRegistry.hasSprite(spriteId, SpriteState.IDLE),
        key1 = spriteId
    ) {
        SpriteRegistry.ensureScannedAsync(context)
        value = SpriteRegistry.hasSprite(spriteId, SpriteState.IDLE)
    }

    val transition = rememberInfiniteTransition(label = "Cultivator")

    // Thở: cả thân nhấc lên hạ xuống rất nhẹ.
    val breath by transition.animateFloat(
        initialValue = -6f, targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    val orbPulse by transition.animateFloat(
        initialValue = 0.88f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(if (isSyncing) 700 else 1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "orbPulse"
    )
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (isSyncing) 3200 else 11000, easing = LinearEasing)),
        label = "spin"
    )
    val counterSpin by transition.animateFloat(
        initialValue = 360f, targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(if (isSyncing) 4200 else 14000, easing = LinearEasing)),
        label = "counterSpin"
    )

    val imageRes = when (path) {
        CultivationPath.ORTHODOX -> R.drawable.img_cultivator_orthodox
        CultivationPath.DEMONIC -> R.drawable.img_cultivator_demonic
        CultivationPath.CHAOS -> R.drawable.img_cultivator_chaos
    }

    val portraitBitmap by produceState(
        initialValue = cultivatorPortraitCache[imageRes],
        key1 = imageRes,
        key2 = hasArt
    ) {
        if (!hasArt && value == null) {
            value = loadCultivatorPortrait(context, imageRes)
        }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        // Hào quang năng lượng phía sau
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.minDimension / 200f
            val cx = size.width / 2f
            val baseY = size.height * 0.55f + breath * 0.4f

            drawAura(art, cx, baseY, unit, spin, counterSpin, isSyncing)
            drawPedestal(art, cx, baseY, unit)
        }

        // Nhân vật tu sĩ (Dùng Sprite Sheet nếu có, fallback về ảnh chân thần)
        Box(
            modifier = Modifier
                .fillMaxSize(0.85f)
                .graphicsLayer {
                    translationY = breath
                },
            contentAlignment = Alignment.Center
        ) {
            if (hasArt) {
                MonsterVisual(
                    defId = spriteId,
                    emojiFallback = "🧘",
                    sizeDp = 220,
                    state = if (isSyncing) SpriteState.ATTACK else SpriteState.IDLE,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val bmp = portraitBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "Chân Thân Tu Sĩ ${path.name}",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .border(2.dp, art.accent.copy(alpha = 0.7f), CircleShape)
                            .background(Color.Black.copy(alpha = 0.25f)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .border(2.dp, art.accent.copy(alpha = 0.7f), CircleShape)
                            .background(Color.Black.copy(alpha = 0.25f))
                    )
                }
            }
        }

        // Linh đan / Khí trận Đan Điền xoay tròn phía trước
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.minDimension / 200f
            val cx = size.width / 2f
            val baseY = size.height * 0.55f + breath * 0.4f
            drawDantian(art, cx, baseY, unit, orbPulse, spin, isSyncing)
        }
    }
}

// ---------------------------------------------------------------- Aura

private fun DrawScope.drawAura(
    art: PathArt,
    cx: Float,
    baseY: Float,
    unit: Float,
    spin: Float,
    counterSpin: Float,
    isSyncing: Boolean
) {
    val core = Offset(cx, baseY - unit * 12f)

    // Quầng sáng nền, chung cho cả ba con đường.
    drawCircle(
        brush = Brush.radialGradient(
            0f to art.accent.copy(alpha = if (isSyncing) 0.30f else 0.18f),
            0.55f to art.accent.copy(alpha = 0.06f),
            1f to Color.Transparent,
            center = core,
            radius = unit * 92f
        ),
        radius = unit * 92f,
        center = core
    )

    when (art.aura) {
        // Tiên Đạo: hai vòng tròn trơn, một liền một nét đứt, quay chậm và cùng chiều.
        Aura.CALM -> {
            rotate(spin, pivot = core) {
                drawCircle(
                    color = art.accent.copy(alpha = 0.34f),
                    radius = unit * 78f,
                    center = core,
                    style = Stroke(width = unit * 0.9f)
                )
                drawCircle(
                    color = art.accent.copy(alpha = 0.22f),
                    radius = unit * 66f,
                    center = core,
                    style = Stroke(
                        width = unit * 0.8f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(unit * 5f, unit * 7f))
                    )
                )
            }
        }

        // Ma Đạo: gai huyết khí đâm ra ngoài, dài ngắn không đều — cố ý phá thế đối xứng.
        Aura.VIOLENT -> {
            rotate(spin * 0.6f, pivot = core) {
                val spikes = 14
                for (i in 0 until spikes) {
                    val angle = (i.toFloat() / spikes) * 6.2832f
                    val inner = unit * 58f
                    val outer = inner + unit * (10f + (i % 3) * 7f)
                    drawLine(
                        color = art.accent.copy(alpha = if (i % 2 == 0) 0.5f else 0.26f),
                        start = Offset(core.x + cos(angle) * inner, core.y + sin(angle) * inner),
                        end = Offset(core.x + cos(angle) * outer, core.y + sin(angle) * outer),
                        strokeWidth = unit * 1.4f,
                        cap = StrokeCap.Round
                    )
                }
            }
            // Vòng nứt: cung hở thay cho vòng kín, gợi cảm giác quy luật bị phá.
            rotate(counterSpin, pivot = core) {
                for (start in listOf(10f, 130f, 250f)) {
                    drawArc(
                        color = art.accent.copy(alpha = 0.4f),
                        startAngle = start,
                        sweepAngle = 74f,
                        useCenter = false,
                        topLeft = Offset(core.x - unit * 72f, core.y - unit * 72f),
                        size = Size(unit * 144f, unit * 144f),
                        style = Stroke(width = unit * 1.3f, cap = StrokeCap.Round)
                    )
                }
            }
        }

        // Song Tu: hai nửa vòng ngược chiều, một sáng một tối.
        Aura.DUAL -> {
            rotate(spin, pivot = core) {
                drawArc(
                    color = Color.White.copy(alpha = 0.42f),
                    startAngle = 0f, sweepAngle = 178f, useCenter = false,
                    topLeft = Offset(core.x - unit * 76f, core.y - unit * 76f),
                    size = Size(unit * 152f, unit * 152f),
                    style = Stroke(width = unit * 1.2f, cap = StrokeCap.Round)
                )
            }
            rotate(counterSpin, pivot = core) {
                drawArc(
                    color = Color(0xFF3A4152).copy(alpha = 0.85f),
                    startAngle = 180f, sweepAngle = 178f, useCenter = false,
                    topLeft = Offset(core.x - unit * 64f, core.y - unit * 64f),
                    size = Size(unit * 128f, unit * 128f),
                    style = Stroke(width = unit * 1.6f, cap = StrokeCap.Round)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Đài toạ

private fun DrawScope.drawPedestal(art: PathArt, cx: Float, baseY: Float, unit: Float) {
    val y = baseY + unit * 34f

    // Bóng đổ dưới đài, giữ cho hình không bị "trôi".
    drawOval(
        brush = Brush.radialGradient(
            0f to Color.Black.copy(alpha = 0.45f),
            1f to Color.Transparent,
            center = Offset(cx, y + unit * 3f),
            radius = unit * 52f
        ),
        topLeft = Offset(cx - unit * 52f, y - unit * 6f),
        size = Size(unit * 104f, unit * 20f)
    )

    when (art.pedestal) {
        // Đài sen: bảy cánh xoè ra, cánh giữa cao nhất.
        Pedestal.LOTUS -> {
            val petals = 7
            for (i in 0 until petals) {
                val t = i / (petals - 1f) - 0.5f
                val px = cx + t * unit * 46f
                val lift = (1f - kotlin.math.abs(t) * 1.6f).coerceAtLeast(0.25f)
                val petal = Path().apply {
                    moveTo(px, y)
                    cubicTo(
                        px - unit * 9f, y - unit * 8f * lift,
                        px - unit * 4f, y - unit * 15f * lift,
                        px, y - unit * 16f * lift
                    )
                    cubicTo(
                        px + unit * 4f, y - unit * 15f * lift,
                        px + unit * 9f, y - unit * 8f * lift,
                        px, y
                    )
                }
                drawPath(petal, color = art.robeLight.copy(alpha = 0.9f))
                drawPath(petal, color = art.robeTrim.copy(alpha = 0.7f), style = Stroke(width = unit * 0.7f))
            }
        }

        // Ma Đạo: khối đá nứt, các đỉnh nhô lên không đều.
        Pedestal.JAGGED -> {
            val rock = Path().apply {
                moveTo(cx - unit * 48f, y + unit * 2f)
                lineTo(cx - unit * 34f, y - unit * 13f)
                lineTo(cx - unit * 18f, y - unit * 5f)
                lineTo(cx - unit * 4f, y - unit * 17f)
                lineTo(cx + unit * 12f, y - unit * 6f)
                lineTo(cx + unit * 30f, y - unit * 14f)
                lineTo(cx + unit * 48f, y + unit * 2f)
                close()
            }
            drawPath(rock, color = art.robeDark)
            drawPath(rock, color = art.robeTrim.copy(alpha = 0.75f), style = Stroke(width = unit * 0.9f))
        }

        // Song Tu: đĩa thái cực nằm ngang dưới chân.
        Pedestal.TAIJI_DISC -> {
            val rx = unit * 46f
            val ry = unit * 12f
            drawOval(
                color = Color(0xFFEFF2F7),
                topLeft = Offset(cx - rx, y - ry),
                size = Size(rx * 2f, ry * 2f)
            )
            drawArc(
                color = Color(0xFF14181F),
                startAngle = 0f, sweepAngle = 180f, useCenter = true,
                topLeft = Offset(cx - rx, y - ry),
                size = Size(rx * 2f, ry * 2f)
            )
            drawOval(
                color = art.robeTrim.copy(alpha = 0.8f),
                topLeft = Offset(cx - rx, y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = unit * 0.9f)
            )
        }
    }
}

// ---------------------------------------------------------------- Thân

private fun DrawScope.drawBody(art: PathArt, cx: Float, baseY: Float, unit: Float) {
    val shoulderY = baseY - unit * 22f
    val lapY = baseY + unit * 26f

    // Vạt áo phủ chân xếp bằng — vẽ trước để tay áo nằm đè lên trên.
    val skirt = Path().apply {
        moveTo(cx - unit * 24f, shoulderY + unit * 14f)
        cubicTo(
            cx - unit * 44f, baseY + unit * 8f,
            cx - unit * 46f, lapY,
            cx - unit * 40f, lapY + unit * 4f
        )
        cubicTo(
            cx - unit * 14f, lapY + unit * 11f,
            cx + unit * 14f, lapY + unit * 11f,
            cx + unit * 40f, lapY + unit * 4f
        )
        cubicTo(
            cx + unit * 46f, lapY,
            cx + unit * 44f, baseY + unit * 8f,
            cx + unit * 24f, shoulderY + unit * 14f
        )
        close()
    }
    drawPath(skirt, color = art.robeDark)
    // Viền sáng quanh vạt áo: nền phía sau nhân vật cũng tối, thiếu viền thì silhouette tan
    // vào nền và chỉ còn thấy cái đầu lơ lửng.
    drawPath(skirt, color = art.robeTrim.copy(alpha = 0.5f), style = Stroke(width = unit * 0.9f))

    // Thân áo: vai tròn, thắt lại ở eo.
    val torso = Path().apply {
        moveTo(cx - unit * 15f, shoulderY - unit * 6f)
        cubicTo(
            cx - unit * 27f, shoulderY - unit * 2f,
            cx - unit * 30f, baseY + unit * 2f,
            cx - unit * 24f, baseY + unit * 14f
        )
        lineTo(cx + unit * 24f, baseY + unit * 14f)
        cubicTo(
            cx + unit * 30f, baseY + unit * 2f,
            cx + unit * 27f, shoulderY - unit * 2f,
            cx + unit * 15f, shoulderY - unit * 6f
        )
        close()
    }
    drawPath(torso, color = art.robeLight)

    // Song Tu: che nửa phải bằng màu tối để thân áo chia đôi đen trắng.
    if (art.crown == Crown.SPLIT) {
        val rightHalf = Path().apply {
            moveTo(cx, shoulderY - unit * 8f)
            lineTo(cx + unit * 32f, shoulderY - unit * 8f)
            lineTo(cx + unit * 44f, lapY + unit * 14f)
            lineTo(cx, lapY + unit * 14f)
            close()
        }
        clipPath(torso) { drawPath(rightHalf, color = art.robeDark) }
        clipPath(skirt) { drawPath(rightHalf, color = Color(0xFF0C0F14)) }
    }

    // Tay áo thụng rủ xuống, hai bàn tay chắp lại ở đan điền.
    listOf(-1f, 1f).forEach { side ->
        val sleeve = Path().apply {
            moveTo(cx + side * unit * 17f, shoulderY - unit * 3f)
            cubicTo(
                cx + side * unit * 40f, shoulderY + unit * 8f,
                cx + side * unit * 38f, baseY + unit * 16f,
                cx + side * unit * 20f, baseY + unit * 19f
            )
            cubicTo(
                cx + side * unit * 12f, baseY + unit * 14f,
                cx + side * unit * 16f, baseY + unit * 2f,
                cx + side * unit * 17f, shoulderY - unit * 3f
            )
            close()
        }
        // Song Tu: tay áo phải theo nửa tối, để phần chia đôi liền mạch từ thân xuống tay.
        val sleeveColor = if (art.crown == Crown.SPLIT && side > 0f) art.robeDark else art.robeLight
        drawPath(sleeve, color = sleeveColor)
        drawPath(sleeve, color = art.robeTrim.copy(alpha = 0.55f), style = Stroke(width = unit * 0.8f))
    }

    // Cổ áo giao lĩnh — nét đặc trưng của áo Hán, hai vạt chéo nhau.
    val collar = Path().apply {
        moveTo(cx - unit * 13f, shoulderY - unit * 5f)
        lineTo(cx + unit * 2f, baseY - unit * 4f)
        lineTo(cx + unit * 13f, shoulderY - unit * 5f)
    }
    drawPath(collar, color = art.skin.copy(alpha = 0.95f))
    drawPath(collar, color = art.robeTrim, style = Stroke(width = unit * 1.3f))

    // Đai lưng
    drawRect(
        color = art.sash,
        topLeft = Offset(cx - unit * 25f, baseY + unit * 8f),
        size = Size(unit * 50f, unit * 7f)
    )
    drawRect(
        color = art.robeTrim.copy(alpha = 0.8f),
        topLeft = Offset(cx - unit * 25f, baseY + unit * 8f),
        size = Size(unit * 50f, unit * 7f),
        style = Stroke(width = unit * 0.6f)
    )
}

// ---------------------------------------------------------------- Đầu

private fun DrawScope.drawHeadAndCrown(art: PathArt, cx: Float, baseY: Float, unit: Float, spin: Float) {
    val headR = unit * 13f
    val headC = Offset(cx, baseY - unit * 42f)

    // Hào quang / sừng vẽ trước để nằm sau đầu.
    when (art.crown) {
        Crown.HALO -> {
            drawCircle(
                color = art.accent.copy(alpha = 0.5f),
                radius = headR * 1.75f,
                center = headC,
                style = Stroke(width = unit * 1.4f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0f to art.accent.copy(alpha = 0.28f),
                    1f to Color.Transparent,
                    center = headC,
                    radius = headR * 2.1f
                ),
                radius = headR * 2.1f,
                center = headC
            )
        }
        Crown.HORNS -> {
            listOf(-1f, 1f).forEach { side ->
                val horn = Path().apply {
                    moveTo(headC.x + side * headR * 0.72f, headC.y - headR * 0.55f)
                    cubicTo(
                        headC.x + side * headR * 1.5f, headC.y - headR * 1.5f,
                        headC.x + side * headR * 1.35f, headC.y - headR * 2.5f,
                        headC.x + side * headR * 0.75f, headC.y - headR * 2.7f
                    )
                    cubicTo(
                        headC.x + side * headR * 1.0f, headC.y - headR * 1.9f,
                        headC.x + side * headR * 0.95f, headC.y - headR * 1.1f,
                        headC.x + side * headR * 0.72f, headC.y - headR * 0.55f
                    )
                    close()
                }
                drawPath(horn, color = Color(0xFF1A0E12))
                drawPath(horn, color = art.accent.copy(alpha = 0.7f), style = Stroke(width = unit * 0.8f))
            }
        }
        Crown.SPLIT -> {
            // Nửa trái hào quang, nửa phải sừng — âm dương trên cùng một người.
            drawArc(
                color = Color.White.copy(alpha = 0.55f),
                startAngle = 100f, sweepAngle = 160f, useCenter = false,
                topLeft = Offset(headC.x - headR * 1.75f, headC.y - headR * 1.75f),
                size = Size(headR * 3.5f, headR * 3.5f),
                style = Stroke(width = unit * 1.3f, cap = StrokeCap.Round)
            )
            val horn = Path().apply {
                moveTo(headC.x + headR * 0.72f, headC.y - headR * 0.55f)
                cubicTo(
                    headC.x + headR * 1.5f, headC.y - headR * 1.5f,
                    headC.x + headR * 1.3f, headC.y - headR * 2.3f,
                    headC.x + headR * 0.75f, headC.y - headR * 2.5f
                )
                cubicTo(
                    headC.x + headR * 1.12f, headC.y - headR * 1.8f,
                    headC.x + headR * 1.02f, headC.y - headR * 1.1f,
                    headC.x + headR * 0.72f, headC.y - headR * 0.55f
                )
                close()
            }
            drawPath(horn, color = Color(0xFF14181F))
            // Viền bạc: không có nó thì sừng mảnh quá và đọc ra như một lọn tóc bay.
            drawPath(horn, color = art.robeTrim.copy(alpha = 0.85f), style = Stroke(width = unit * 0.9f))
        }
    }

    // Cổ: hình thang bo tròn thay cho hình chữ nhật cứng của bản trước.
    val neck = Path().apply {
        moveTo(cx - unit * 5f, headC.y + headR * 0.5f)
        lineTo(cx - unit * 6.5f, baseY - unit * 26f)
        lineTo(cx + unit * 6.5f, baseY - unit * 26f)
        lineTo(cx + unit * 5f, headC.y + headR * 0.5f)
        close()
    }
    drawPath(neck, color = art.skin)
    // Bóng dưới hàm cho cổ tách khỏi mặt.
    drawPath(neck, color = Color.Black.copy(alpha = 0.16f))

    // Búi tóc trên đỉnh + trâm cài
    drawCircle(color = art.hair, radius = unit * 7f, center = Offset(cx, headC.y - headR * 1.28f))
    drawLine(
        color = art.robeTrim,
        start = Offset(cx - unit * 10f, headC.y - headR * 1.35f),
        end = Offset(cx + unit * 10f, headC.y - headR * 1.15f),
        strokeWidth = unit * 1.2f,
        cap = StrokeCap.Round
    )

    // Mặt
    drawCircle(color = art.skin, radius = headR, center = headC)

    // Tóc: vòm trên đầu cộng hai lọn rủ hai bên má.
    val hairCap = Path().apply {
        moveTo(cx - headR, headC.y + headR * 0.05f)
        cubicTo(
            cx - headR * 1.05f, headC.y - headR * 1.15f,
            cx + headR * 1.05f, headC.y - headR * 1.15f,
            cx + headR, headC.y + headR * 0.05f
        )
        cubicTo(
            cx + headR * 0.7f, headC.y - headR * 0.32f,
            cx - headR * 0.7f, headC.y - headR * 0.32f,
            cx - headR, headC.y + headR * 0.05f
        )
        close()
    }
    drawPath(hairCap, color = art.hair)

    listOf(-1f, 1f).forEach { side ->
        val lock = Path().apply {
            moveTo(cx + side * headR * 0.95f, headC.y - headR * 0.15f)
            cubicTo(
                cx + side * headR * 1.25f, headC.y + headR * 0.7f,
                cx + side * headR * 1.1f, headC.y + headR * 1.5f,
                cx + side * headR * 0.8f, headC.y + headR * 1.7f
            )
            cubicTo(
                cx + side * headR * 0.78f, headC.y + headR * 0.9f,
                cx + side * headR * 0.85f, headC.y + headR * 0.3f,
                cx + side * headR * 0.95f, headC.y - headR * 0.15f
            )
            close()
        }
        drawPath(lock, color = art.hair)
    }

    // Mắt nhắm: hai cung nhỏ hướng xuống.
    // Ma Đạo được nhấc **đuôi mắt phía ngoài** lên cho ra vẻ xếch lạnh; hai đường khác nhau ở
    // đầu ngoài chứ không phải cả hai đầu, nên phải tách riêng hai toạ độ y.
    val eyeY = headC.y + headR * 0.18f
    val outerLift = if (art.crown == Crown.HORNS) unit * 2.2f else 0f
    listOf(-1f, 1f).forEach { side ->
        val path = Path().apply {
            moveTo(cx + side * headR * 0.62f, eyeY - outerLift)
            quadraticTo(
                cx + side * headR * 0.34f, eyeY + unit * 2.2f,
                cx + side * headR * 0.12f, eyeY
            )
        }
        drawPath(path, color = art.hair, style = Stroke(width = unit * 1.1f, cap = StrokeCap.Round))
    }

    // Ma Đạo: vệt huyết văn dưới mắt.
    if (art.crown == Crown.HORNS) {
        listOf(-1f, 1f).forEach { side ->
            drawLine(
                color = art.accent.copy(alpha = 0.75f),
                start = Offset(cx + side * headR * 0.5f, eyeY + unit * 4f),
                end = Offset(cx + side * headR * 0.62f, eyeY + unit * 8f),
                strokeWidth = unit * 0.9f,
                cap = StrokeCap.Round
            )
        }
    }
}

// ---------------------------------------------------------------- Đan điền

private fun DrawScope.drawDantian(
    art: PathArt,
    cx: Float,
    baseY: Float,
    unit: Float,
    pulse: Float,
    spin: Float,
    isSyncing: Boolean
) {
    val center = Offset(cx, baseY + unit * 2f)
    val r = unit * 13f * pulse

    drawCircle(
        brush = Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.95f),
            0.35f to art.accent.copy(alpha = 0.85f),
            0.75f to art.accent.copy(alpha = 0.25f),
            1f to Color.Transparent,
            center = center,
            radius = r * 2.4f
        ),
        radius = r * 2.4f,
        center = center,
        blendMode = BlendMode.Screen
    )

    drawCircle(color = Color.White.copy(alpha = 0.9f), radius = r * 0.5f, center = center)

    rotate(spin * 2f, pivot = center) {
        drawCircle(
            color = Color.White.copy(alpha = if (isSyncing) 0.9f else 0.55f),
            radius = r,
            center = center,
            style = Stroke(
                width = unit * 0.8f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(unit * 3f, unit * 4f))
            )
        )
    }
}
