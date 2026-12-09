package com.example.howapp.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.howapp.gdx.map.CultivationMapRenderer
import com.example.howapp.gdx.map.MapEntityAnchor
import com.example.howapp.gdx.map.ProjectedEntity
import com.example.howapp.gdx.map.WorldMapData
import com.example.howapp.ui.theme.CyanEnergy
import com.example.howapp.ui.theme.GoldTien
import com.example.howapp.viewmodel.SpawnUiModel
import kotlinx.coroutines.delay
import org.osmdroid.util.GeoPoint
import kotlin.math.roundToInt

private const val PLAYER_ANCHOR_ID = "__dao_huu__"

/**
 * Bản đồ 3D: libGDX dựng thế giới (đất, Long Mạch, Linh Tuyền, kiến trúc), còn **toàn bộ
 * thực thể và nhãn do Compose vẽ đè lên** theo toạ độ đã được renderer chiếu ra.
 *
 * Cách chia việc này giải quyết luôn hai vấn đề khó nhất của một bản đồ 3D tự vẽ:
 *
 * 1. **Chữ và emoji**: libGDX cần BitmapFont dựng sẵn và không vẽ được emoji hệ thống. Compose
 *    thì vẽ thẳng. Nên nhãn nằm ở tầng Compose.
 * 2. **Chạm vào thực thể**: nếu thực thể nằm trong cảnh 3D thì phải bắn tia để chọn. Còn khi
 *    thực thể là composable đặt đúng chỗ đã chiếu, việc chạm trở lại thành chạm bình thường.
 */
@Composable
fun Map3DLayer(
    playerLocation: GeoPoint?,
    heading: Float,
    spawns: List<SpawnUiModel>,
    worldMapData: WorldMapData?,
    isLoadingGeometry: Boolean,
    onSpawnTapped: (String) -> Unit,
    modifier: Modifier = Modifier,
    azimuthProvider: (() -> Float)? = null
) {
    val renderer = remember { CultivationMapRenderer() }
    val density = LocalDensity.current
    var projected by remember { mutableStateOf<List<ProjectedEntity>>(emptyList()) }
    var viewSize by remember { mutableStateOf(IntOffset.Zero) }

    // Đẩy trạng thái sang luồng render. Các trường đều @Volatile / AtomicReference nên ghi
    // trực tiếp từ luồng UI là an toàn.
    LaunchedEffect(playerLocation?.latitude, playerLocation?.longitude) {
        playerLocation?.let {
            renderer.playerLat = it.latitude
            renderer.playerLng = it.longitude
        }
    }
    LaunchedEffect(heading) { if (azimuthProvider == null) renderer.headingDeg = heading }
    LaunchedEffect(worldMapData) { worldMapData?.let { renderer.pendingMapData.set(it) } }

    LaunchedEffect(spawns, playerLocation?.latitude, playerLocation?.longitude) {
        val anchors = buildList {
            playerLocation?.let {
                add(MapEntityAnchor(PLAYER_ANCHOR_ID, it.latitude, it.longitude, heightMeters = 1.5f))
            }
            spawns.forEach {
                add(MapEntityAnchor(it.spawnId, it.lat, it.lng, heightMeters = 7f))
            }
        }
        renderer.pendingEntities.set(anchors)
    }

    // Đọc kết quả chiếu ở ~30fps. Không cần 60: nhãn nhảy 30 lần/giây đã đủ mượt, mà nửa số
    // lần recompose thì đỡ hẳn cho một màn hình đang đồng thời chạy OpenGL.
    LaunchedEffect(Unit) {
        while (true) {
            if (azimuthProvider != null) renderer.headingDeg = azimuthProvider()
            projected = renderer.projectedEntities.get()
            delay(33)
        }
    }

    Box(modifier.onSizeChanged { viewSize = IntOffset(it.width, it.height) }) {

        GdxComposeView(listener = renderer, modifier = Modifier.fillMaxSize())

        // Nhãn thực thể đặt đúng chỗ đã chiếu.
        val byId = remember(projected) { projected.associateBy { it.id } }

        spawns.forEach { spawn ->
            val p = byId[spawn.spawnId] ?: return@forEach
            if (!p.visible) return@forEach
            Map3DEntityChip(
                spawn = spawn,
                projected = p,
                onTap = { onSpawnTapped(spawn.spawnId) },
                modifier = Modifier.offset {
                    // Neo đáy nhãn vào điểm đã chiếu để nó "đứng" đúng chỗ trong cảnh.
                    IntOffset(
                        (p.screenX - with(density) { 26.dp.toPx() }).roundToInt(),
                        (p.screenY - with(density) { 52.dp.toPx() }).roundToInt()
                    )
                }
            )
        }

        byId[PLAYER_ANCHOR_ID]?.let { p ->
            if (p.visible) {
                Map3DPlayerBeacon(
                    modifier = Modifier.offset {
                        IntOffset(
                            (p.screenX - with(density) { 22.dp.toPx() }).roundToInt(),
                            (p.screenY - with(density) { 22.dp.toPx() }).roundToInt()
                        )
                    }
                )
            }
        }

        if (isLoadingGeometry) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 118.dp)
                    .background(Color.Black.copy(0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text("Đang khai mở địa hình linh giới...", color = CyanEnergy, fontSize = 11.sp)
            }
        } else if (worldMapData == null) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 118.dp)
                    .background(Color.Black.copy(0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text("Chưa có địa hình — cần mạng để tải một lần", color = Color.Gray, fontSize = 11.sp)
            }
        }
    }
}

/**
 * Thực thể trong cảnh 3D. Kích thước co theo khoảng cách để bổ trợ cảm giác chiều sâu mà
 * hình học đã tạo ra — thiếu bước này thì mọi nhãn đều bằng nhau và cảnh lại phẳng trở lại.
 */
@Composable
private fun Map3DEntityChip(
    spawn: SpawnUiModel,
    projected: ProjectedEntity,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "entityBob")
    val bob by transition.animateFloat(
        initialValue = -3f, targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob"
    )

    // 60m là mốc "kích thước gốc"; xa hơn thì nhỏ dần, chặn dưới để không bao giờ bé quá mức chạm được.
    val scale = (60f / projected.distanceMeters.coerceAtLeast(18f)).coerceIn(0.55f, 1.35f)
    val color = rarityColor(spawn.monster.rarity)

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = bob
            }
            .clickable { onTap() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(52.dp)
                .background(color.copy(alpha = 0.22f), CircleShape)
                .border(2.dp, color, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            com.example.howapp.ui.sprite.MonsterVisual(
                defId = spawn.monster.id,
                emojiFallback = spawn.monster.emoji,
                sizeDp = 34
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            spawn.monster.displayName,
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .background(Color.Black.copy(0.5f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        )
        // Cuống nối xuống mặt đất, cùng vai trò với bóng đổ ở marker bản đồ 2D.
        Box(
            Modifier
                .width(1.5.dp)
                .height(14.dp)
                .background(color.copy(alpha = 0.5f))
        )
    }
}

@Composable
private fun Map3DPlayerBeacon(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "playerBeacon")
    val pulse by transition.animateFloat(
        initialValue = 0.9f, targetValue = 1.35f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    Box(modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(44.dp)
                .graphicsLayer { scaleX = pulse; scaleY = pulse }
                .background(CyanEnergy.copy(alpha = 0.16f), CircleShape)
        )
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(CyanEnergy)
                .border(2.dp, GoldTien.copy(0.8f), CircleShape)
        )
    }
}
