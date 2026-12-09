package com.example.howapp.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.pointerInput
import android.view.Surface
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.howapp.ar.ArOrientationTracker
import com.example.howapp.ui.theme.BgDark
import com.example.howapp.ui.theme.GoldTien
import kotlinx.coroutines.delay

/** Góc nhìn giả định của camera sau, dùng để chiếu hướng thực thể lên màn hình. */
const val AR_HORIZONTAL_FOV_DEG = 62f
const val AR_VERTICAL_FOV_DEG = 48f

/** Hướng thiết bị, cập nhật ~30fps — đủ mượt mà không recompose vô ích. */
class ArOrientationState internal constructor() {
    var azimuthDeg by mutableStateOf(0f)
        internal set
    var pitchDeg by mutableStateOf(0f)
        internal set
    var isSupported by mutableStateOf(true)
        internal set
    var hasReading by mutableStateOf(false)
        internal set
}

/**
 * Neo thực thể **ngay trước mặt Đạo Hữu** tại thời điểm mở Cảnh Giới AR, giống cách
 * Pokémon GO đặt Pokémon vào khung hình thay vì bắt người chơi đi tìm.
 *
 * Trước đây hướng neo được suy tất định từ `spawnId`, nghĩa là thực thể có thể nằm ngay sau
 * lưng và phải quay nửa vòng mới thấy — đúng như phản hồi "quái cứ chạy lung tung". Sau khi
 * neo, thực thể vẫn **đứng yên trong không gian thật** (đó mới là cảm giác AR), chỉ là điểm
 * bắt đầu luôn nằm trong khung hình.
 *
 * [ArAnchor.recenter] cho phép đặt lại về trước mặt bất cứ lúc nào — cửa thoát khi người chơi
 * bị mất dấu.
 */
class ArAnchor internal constructor(initialAzimuth: Float) {
    var azimuthDeg by mutableStateOf(initialAzimuth)
        internal set

    fun recenter(currentDeviceAzimuth: Float) {
        azimuthDeg = ArOrientationTracker.normalizeDegrees(currentDeviceAzimuth)
    }
}

/**
 * Chờ lần đọc cảm biến đầu tiên rồi neo thực thể vào đúng hướng máy đang chỉ. Nếu thiết bị
 * không có cảm biến hướng, neo về 0 và thực thể sẽ luôn nằm giữa khung hình.
 */
@Composable
fun rememberArAnchor(orientation: ArOrientationState): ArAnchor {
    val anchor = remember { ArAnchor(0f) }
    var anchored by remember { mutableStateOf(false) }

    LaunchedEffect(orientation.hasReading) {
        if (!anchored && orientation.hasReading) {
            anchor.recenter(orientation.azimuthDeg)
            anchored = true
        }
    }
    return anchor
}

@Composable
fun rememberArOrientation(): ArOrientationState {
    val context = LocalContext.current
    val state = remember { ArOrientationState() }
    val tracker = remember { ArOrientationTracker(context) }

    // App không khoá hướng màn hình, nên phải bù trục theo hướng thật của màn hình;
    // thiếu bước này thì cầm ngang máy sẽ ra azimuth/pitch sai hoàn toàn.
    val configuration = LocalConfiguration.current
    val displayRotation = remember(configuration) {
        runCatching { ContextCompat.getDisplayOrDefault(context).rotation }.getOrDefault(Surface.ROTATION_0)
    }

    DisposableEffect(displayRotation) {
        tracker.displayRotation = displayRotation
        state.isSupported = tracker.isSupported
        tracker.start()
        onDispose { tracker.stop() }
    }

    LaunchedEffect(Unit) {
        while (true) {
            state.azimuthDeg = tracker.azimuthDeg
            state.pitchDeg = tracker.pitchDeg
            state.hasReading = tracker.hasReading
            delay(33)
        }
    }

    return state
}

/** Vị trí một thực thể neo trong không gian thật, sau khi chiếu lên màn hình. */
data class ArProjection(
    val azimuthDeltaDeg: Float,
    val pitchDeltaDeg: Float,
    val visible: Boolean,
    val onTarget: Boolean,
    val offsetXPx: Float,
    val offsetYPx: Float
)

/**
 * Lệch bao nhiêu độ so với tâm ống kính → lệch bấy nhiêu pixel trên màn hình.
 * [aimToleranceDeg] là vòng ngắm: trong khoảng này thì coi như đang nhắm vào thực thể.
 */
fun projectArEntity(
    deviceAzimuth: Float,
    devicePitch: Float,
    anchorAzimuth: Float,
    anchorPitch: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    aimToleranceDeg: Float
): ArProjection {
    val azimuthDelta = ArOrientationTracker.signedDelta(deviceAzimuth, anchorAzimuth)
    val pitchDelta = anchorPitch - devicePitch
    return ArProjection(
        azimuthDeltaDeg = azimuthDelta,
        pitchDeltaDeg = pitchDelta,
        visible = kotlin.math.abs(azimuthDelta) <= AR_HORIZONTAL_FOV_DEG / 2f &&
            kotlin.math.abs(pitchDelta) <= AR_VERTICAL_FOV_DEG / 2f,
        onTarget = kotlin.math.abs(azimuthDelta) <= aimToleranceDeg &&
            kotlin.math.abs(pitchDelta) <= aimToleranceDeg,
        offsetXPx = (azimuthDelta / (AR_HORIZONTAL_FOV_DEG / 2f)) * (viewportWidthPx / 2f),
        offsetYPx = (pitchDelta / (AR_VERTICAL_FOV_DEG / 2f)) * (viewportHeightPx / 2f)
    )
}

/**
 * Lớp hình ảnh camera thật. Chỉ dùng use-case Preview (không ImageAnalysis/ImageCapture)
 * vì Cảnh Giới AR không cần xử lý từng khung hình — đây là cấu hình rẻ pin nhất.
 *
 * [ProcessCameraProvider.bindToLifecycle] neo vào lifecycle của Activity, nên bắt buộc phải
 * tự `unbindAll()` khi rời màn hình; nếu không camera vẫn chạy sau khi đóng AR.
 */
@Composable
fun ArCameraLayer(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var disposed by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        disposed = false
        onDispose {
            disposed = true
            runCatching { cameraProvider?.unbindAll() }
            cameraProvider = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                bindPreview(ctx, this, lifecycleOwner, isDisposed = { disposed }) { provider ->
                    if (!disposed) {
                        cameraProvider = provider
                    } else {
                        runCatching { provider.unbindAll() }
                    }
                }
            }
        }
    )
}

private fun bindPreview(
    context: Context,
    previewView: PreviewView,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    isDisposed: () -> Boolean,
    onBound: (ProcessCameraProvider) -> Unit
) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
        return
    }
    val providerFuture = ProcessCameraProvider.getInstance(context)
    providerFuture.addListener({
        runCatching {
            val provider = providerFuture.get()
            if (isDisposed()) return@runCatching
            if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) return@runCatching
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
            onBound(provider)
        }
    }, ContextCompat.getMainExecutor(context))
}

/** Cổng xin quyền camera, dùng chung cho mọi màn hình AR. */
@Composable
fun ArCameraPermissionGate(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    if (hasPermission) {
        content()
        return
    }

    Box(Modifier.fillMaxSize().background(BgDark), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.CameraAlt, null, tint = GoldTien, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(12.dp))
            Text("Khai Mở Thiên Nhãn", color = GoldTien, fontWeight = FontWeight.Black, fontSize = 18.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                "Cảnh Giới AR cần quyền camera để nhìn xuyên linh giới, thấy yêu thú và pháp trận " +
                    "hiện ra ngay trước mắt Đạo Hữu. Không cấp quyền vẫn chơi được toàn bộ phần còn lại.",
                color = Color.Gray, textAlign = TextAlign.Center, fontSize = 13.sp
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { runCatching { launcher.launch(Manifest.permission.CAMERA) } },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = GoldTien)
            ) {
                Text("CẤP QUYỀN CAMERA", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onDismiss) { Text("QUAY LẠI", color = Color.Gray) }
        }
    }
}

/** Trạng thái các nét đang vẽ trên màn hình AR. */
class TalismanCanvasState {
    val strokes = mutableStateListOf<List<Offset>>()
    var activeStroke by mutableStateOf<List<Offset>>(emptyList())

    fun clear() {
        strokes.clear()
        activeStroke = emptyList()
    }
}

@Composable
fun rememberTalismanCanvas(): TalismanCanvasState = remember { TalismanCanvasState() }

/**
 * Vùng vẽ phù chú. [enabled] tắt khi chưa nhắm được vào mục tiêu, để người chơi buộc phải
 * hướng máy vào yêu thú trước rồi mới vẽ được.
 */
@Composable
fun TalismanDrawLayer(
    state: TalismanCanvasState,
    enabled: Boolean,
    strokeColor: Color = GoldTien,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val position = event.changes.firstOrNull()?.position ?: continue
                        if (event.changes.any { it.pressed }) {
                            state.activeStroke = state.activeStroke + position
                        } else if (state.activeStroke.isNotEmpty()) {
                            state.strokes.add(state.activeStroke)
                            state.activeStroke = emptyList()
                        }
                    }
                }
            }
            .drawBehind {
                (state.strokes + listOf(state.activeStroke)).forEach { stroke ->
                    if (stroke.size < 2) return@forEach
                    val path = Path().apply {
                        moveTo(stroke.first().x, stroke.first().y)
                        stroke.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(path, strokeColor, style = Stroke(width = 10f, cap = StrokeCap.Round))
                }
            }
    )
}
