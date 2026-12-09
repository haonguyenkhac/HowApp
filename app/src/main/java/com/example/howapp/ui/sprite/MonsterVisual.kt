package com.example.howapp.ui.sprite

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Cách hiển thị **duy nhất** cho mọi linh thú, yêu thú và pet trong app.
 *
 * Có sprite thì chạy hoạt ảnh, không có thì hiện emoji. Gom về một composable để khi asset về
 * thì không phải đi sửa từng chỗ hiển thị (bản đồ, chiến đấu, AR, Linh Thú Các, Túi Đồ) — chỉ
 * cần thả file vào `assets/sprites/`.
 *
 * [emojiFallback] là bắt buộc chứ không có giá trị mặc định: mọi chỗ gọi phải nói rõ hiển thị
 * gì khi chưa có sprite, để không bao giờ có ô trống.
 */
@Composable
fun MonsterVisual(
    defId: String,
    emojiFallback: String,
    sizeDp: Int,
    state: SpriteState = SpriteState.IDLE,
    /** Cho phép tạm dừng hoạt ảnh, ví dụ khi thực thể đã bị hạ. */
    animating: Boolean = true,
    blendMode: BlendMode? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val frames by produceState<List<ImageBitmap>>(
        initialValue = SpriteRegistry.sheetFor(defId, state)?.let { SpriteRegistry.cachedFramesFor(it) } ?: emptyList(),
        key1 = defId,
        key2 = state
    ) {
        SpriteRegistry.ensureScannedAsync(context)
        val resolved = SpriteRegistry.sheetFor(defId, state)
        value = if (resolved != null) {
            SpriteRegistry.framesForAsync(context, resolved)
        } else {
            emptyList()
        }
    }
    val sheet = remember(defId, state, frames.size) { SpriteRegistry.sheetFor(defId, state) }

    if (frames.isEmpty()) {
        // Đường lùi: emoji. Đây là trạng thái mặc định của project cho tới khi có asset.
        Box(modifier.size(sizeDp.dp), contentAlignment = Alignment.Center) {
            Text(emojiFallback, fontSize = (sizeDp * 0.72f).sp)
        }
        return
    }

    var frameIndex by remember(sheet) { mutableStateOf(0) }
    LaunchedEffect(sheet, animating, frames.size) {
        if (!animating || frames.size <= 1) return@LaunchedEffect
        val durationMs = sheet?.frameDurationMs?.toLong() ?: 100L
        while (true) {
            delay(durationMs)
            frameIndex = (frameIndex + 1) % frames.size
        }
    }

    Image(
        bitmap = frames[frameIndex.coerceIn(frames.indices)],
        contentDescription = null,
        modifier = modifier.size(sizeDp.dp),
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.Medium
    )
}
