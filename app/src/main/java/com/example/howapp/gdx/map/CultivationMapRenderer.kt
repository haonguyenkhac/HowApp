package com.example.howapp.gdx.map

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector3
import java.util.concurrent.atomic.AtomicReference

/**
 * Bản đồ 3D tự dựng bằng libGDX, thay cho tile raster phẳng của osmdroid.
 *
 * Vì sao tự vẽ mà không dùng thư viện map 3D: toàn quyền về bảng màu và hình khối. Đường lộ
 * thành Long Mạch phát sáng, mặt nước thành Linh Tuyền, công trình thành khối kiến trúc tiên
 * môn — không thể làm được bằng cách lọc màu ảnh tile.
 *
 * Vì sao dùng Mesh + shader tự viết thay cho ModelBatch: cảnh này chỉ cần **tô màu phẳng
 * theo đỉnh**, không cần đèn, không cần vật liệu. Shader 20 dòng thì chắc chắn biên dịch được
 * trên mọi GPU, còn DefaultShader của gdx nặng hơn và hay lỗi biên dịch trên GPU lạ.
 *
 * Toàn bộ hình học được dựng **một lần** mỗi khi dữ liệu bản đồ đổi, chứ không dựng lại mỗi
 * khung hình — mỗi lần dựng tốn vài chục ms.
 */
class CultivationMapRenderer : ApplicationListener {

    // --- Đầu vào, ghi từ luồng UI, đọc từ luồng render ---

    /** Dữ liệu OSM mới; renderer sẽ tự phát hiện và dựng lại mesh. */
    val pendingMapData = AtomicReference<WorldMapData?>(null)

    /** Vị trí Đạo Hữu và hướng đang nhìn. */
    @Volatile var playerLat: Double = 0.0
    @Volatile var playerLng: Double = 0.0
    @Volatile var headingDeg: Float = 0f
    @Volatile var cameraPitchDeg: Float = 52f
    @Volatile var cameraDistanceMeters: Float = 150f

    /** Thực thể cần chiếu ra toạ độ màn hình để Compose vẽ đè lên. */
    val pendingEntities = AtomicReference<List<MapEntityAnchor>>(emptyList())

    /** Kết quả chiếu, Compose đọc mỗi khung hình. */
    val projectedEntities = AtomicReference<List<ProjectedEntity>>(emptyList())

    /** Kích thước khung vẽ, để Compose quy đổi pixel sang dp. */
    @Volatile var viewportWidth: Int = 0
        private set
    @Volatile var viewportHeight: Int = 0
        private set

    // --- Nội bộ ---

    private var shader: ShaderProgram? = null
    private var camera: PerspectiveCamera? = null
    private var projection: GeoProjection? = null

    private var groundMesh: Mesh? = null
    private var waterMesh: Mesh? = null
    private var greenMesh: Mesh? = null
    private var roadMesh: Mesh? = null
    private var buildingMesh: Mesh? = null

    private var builtForData: WorldMapData? = null
    private var time = 0f
    private val scratch = Vector3()

    override fun create() {
        // create() có thể được gọi lại nếu surface bị tạo lại (đổi tab, đổi hướng máy).
        // Nhả tài nguyên cũ trước, nếu không mỗi lần tạo lại là một shader bị rò.
        shader?.dispose()
        disposeMeshes()
        builtForData = null

        shader = ShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER).also {
            if (!it.isCompiled) Gdx.app?.error("CultivationMapRenderer", "Shader lỗi: ${it.log}")
        }
        camera = PerspectiveCamera(58f, 1f, 1f).apply {
            near = 1f
            far = 2_000f
        }
    }

    override fun resize(width: Int, height: Int) {
        viewportWidth = width
        viewportHeight = height
        camera?.apply {
            viewportWidth = width.toFloat()
            viewportHeight = height.toFloat()
            update()
        }
    }

    override fun render() {
        val shader = this.shader ?: return
        val camera = this.camera ?: return
        time += Gdx.graphics.deltaTime

        rebuildIfNeeded()
        updateCamera(camera)

        Gdx.gl.glClearColor(SKY.r, SKY.g, SKY.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthFunc(GL20.GL_LEQUAL)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        shader.bind()
        shader.setUniformMatrix("u_projTrans", camera.combined)

        // Thứ tự vẽ từ dưới lên: đất → vùng phẳng → đường → khối cao.
        groundMesh?.render(shader, GL20.GL_TRIANGLES)
        greenMesh?.render(shader, GL20.GL_TRIANGLES)
        waterMesh?.render(shader, GL20.GL_TRIANGLES)
        roadMesh?.render(shader, GL20.GL_TRIANGLES)
        buildingMesh?.render(shader, GL20.GL_TRIANGLES)

        Gdx.gl.glDisable(GL20.GL_BLEND)
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)

        projectEntities(camera)
    }

    // --- Camera ---

    private fun updateCamera(camera: PerspectiveCamera) {
        val projection = this.projection ?: return
        val px = projection.toWorldX(playerLng)
        val pz = projection.toWorldZ(playerLat)

        // Camera đứng phía sau Đạo Hữu theo hướng đang nhìn, chúi xuống một góc cố định —
        // đúng cách Pokémon GO đặt camera: thấy được phía trước mà vẫn thấy mình ở đâu.
        val pitch = cameraPitchDeg * MathUtils.degreesToRadians
        val yaw = headingDeg * MathUtils.degreesToRadians
        val horizontal = cameraDistanceMeters * MathUtils.cos(pitch)
        val height = cameraDistanceMeters * MathUtils.sin(pitch)

        camera.position.set(
            px - MathUtils.sin(yaw) * horizontal,
            height,
            pz + MathUtils.cos(yaw) * horizontal
        )
        // Ngắm hơi vượt lên phía trước Đạo Hữu để phần lớn khung hình là đường đang đi tới.
        camera.lookAt(
            px + MathUtils.sin(yaw) * cameraDistanceMeters * 0.28f,
            0f,
            pz - MathUtils.cos(yaw) * cameraDistanceMeters * 0.28f
        )
        camera.up.set(0f, 1f, 0f)
        camera.update()
    }

    // --- Chiếu thực thể ra toạ độ màn hình ---

    private fun projectEntities(camera: PerspectiveCamera) {
        val projection = this.projection ?: return
        val anchors = pendingEntities.get()
        if (anchors.isEmpty()) {
            if (projectedEntities.get().isNotEmpty()) projectedEntities.set(emptyList())
            return
        }

        val result = ArrayList<ProjectedEntity>(anchors.size)
        anchors.forEach { anchor ->
            scratch.set(
                projection.toWorldX(anchor.lng),
                anchor.heightMeters,
                projection.toWorldZ(anchor.lat)
            )
            val distance = camera.position.dst(scratch)
            camera.project(scratch)
            // Gdx.project cho gốc toạ độ ở góc dưới-trái; Compose dùng góc trên-trái.
            val screenY = viewportHeight - scratch.y
            val onScreen = scratch.z in 0f..1f &&
                scratch.x > -200f && scratch.x < viewportWidth + 200f &&
                screenY > -200f && screenY < viewportHeight + 200f
            result.add(
                ProjectedEntity(
                    id = anchor.id,
                    screenX = scratch.x,
                    screenY = screenY,
                    distanceMeters = distance,
                    visible = onScreen
                )
            )
        }
        // Xa vẽ trước, gần vẽ sau để thực thể gần nằm trên.
        result.sortByDescending { it.distanceMeters }
        projectedEntities.set(result)
    }

    // --- Dựng mesh ---

    private fun rebuildIfNeeded() {
        val data = pendingMapData.get() ?: return
        if (data === builtForData) return

        projection = GeoProjection(data.centerLat, data.centerLng)
        val proj = projection ?: return

        disposeMeshes()
        val radius = data.radiusMeters.toFloat()

        groundMesh = buildGround(radius)
        greenMesh = buildAreas(proj, data.greens, GREEN, yOffset = 0.25f)
        waterMesh = buildAreas(proj, data.water, WATER, yOffset = 0.4f)
        roadMesh = buildRoads(proj, data.roads)
        buildingMesh = buildBuildings(proj, data.buildings)

        builtForData = data
    }

    /** Mặt đất: một tấm lớn màu ngọc thâm, có gradient nhẹ ra rìa cho cảm giác sương xa. */
    private fun buildGround(radius: Float): Mesh {
        val extent = radius * 2.2f
        val builder = MeshData()
        builder.quad(
            -extent, 0f, -extent,
            extent, 0f, -extent,
            extent, 0f, extent,
            -extent, 0f, extent,
            GROUND_FAR, GROUND_FAR, GROUND_NEAR, GROUND_NEAR
        )
        return builder.toMesh()
    }

    private fun buildAreas(
        proj: GeoProjection,
        areas: List<AreaWay>,
        color: Color,
        yOffset: Float
    ): Mesh? {
        if (areas.isEmpty()) return null
        val builder = MeshData()
        areas.forEach { area ->
            val ring = area.points.map {
                floatArrayOf(proj.toWorldX(it.lng), proj.toWorldZ(it.lat))
            }
            builder.polygonFan(ring, yOffset, color)
        }
        return builder.toMeshOrNull()
    }

    /**
     * Đường lộ dựng thành dải: mỗi đoạn được đùn vuông góc sang hai bên nửa bề rộng.
     * Không xử lý mối nối ở khúc quanh (sẽ hở một chút ở góc gấp) — chấp nhận được ở góc
     * camera nghiêng này, và tránh phải làm phép nối đường phức tạp.
     */
    private fun buildRoads(proj: GeoProjection, roads: List<RoadWay>): Mesh? {
        if (roads.isEmpty()) return null
        val builder = MeshData()
        roads.forEach { road ->
            val half = road.roadClass.widthMeters / 2f
            val color = Color(
                LONG_MACH.r, LONG_MACH.g, LONG_MACH.b,
                0.35f + road.roadClass.glow * 0.55f
            )
            for (i in 0 until road.points.size - 1) {
                val ax = proj.toWorldX(road.points[i].lng)
                val az = proj.toWorldZ(road.points[i].lat)
                val bx = proj.toWorldX(road.points[i + 1].lng)
                val bz = proj.toWorldZ(road.points[i + 1].lat)

                val dx = bx - ax
                val dz = bz - az
                val length = kotlin.math.sqrt(dx * dx + dz * dz)
                if (length < 0.01f) continue
                // Pháp tuyến trong mặt phẳng XZ
                val nx = -dz / length * half
                val nz = dx / length * half

                val y = 0.6f
                builder.quad(
                    ax + nx, y, az + nz,
                    bx + nx, y, bz + nz,
                    bx - nx, y, bz - nz,
                    ax - nx, y, az - nz,
                    color, color, color, color
                )
            }
        }
        return builder.toMeshOrNull()
    }

    /**
     * Công trình đùn thành khối: bốn tường quanh mỗi cạnh + mái. Tường dưới tối hơn mái để
     * khối đọc ra hình dáng dù không có đèn — đây là lý do dùng màu theo đỉnh thay vì shading.
     */
    private fun buildBuildings(proj: GeoProjection, buildings: List<BuildingWay>): Mesh? {
        if (buildings.isEmpty()) return null
        val builder = MeshData()

        buildings.forEach { building ->
            val ring = building.points.map {
                floatArrayOf(proj.toWorldX(it.lng), proj.toWorldZ(it.lat))
            }
            if (ring.size < 3) return@forEach

            val height = building.heightMeters ?: estimateHeight(ring)
            val roofColor = Color(ROOF.r, ROOF.g, ROOF.b, ROOF.a)
            val wallTop = Color(WALL_TOP.r, WALL_TOP.g, WALL_TOP.b, WALL_TOP.a)
            val wallBottom = Color(WALL_BOTTOM.r, WALL_BOTTOM.g, WALL_BOTTOM.b, WALL_BOTTOM.a)

            // Tường
            for (i in ring.indices) {
                val a = ring[i]
                val b = ring[(i + 1) % ring.size]
                builder.quad(
                    a[0], 0f, a[1],
                    b[0], 0f, b[1],
                    b[0], height, b[1],
                    a[0], height, a[1],
                    wallBottom, wallBottom, wallTop, wallTop
                )
            }
            // Mái
            builder.polygonFan(ring, height, roofColor)
        }
        return builder.toMeshOrNull()
    }

    /** Nhà không ghi chiều cao: đoán theo chu vi, nhà càng lớn càng cao, chặn trong 6–34m. */
    private fun estimateHeight(ring: List<FloatArray>): Float {
        var perimeter = 0f
        for (i in ring.indices) {
            val a = ring[i]
            val b = ring[(i + 1) % ring.size]
            perimeter += kotlin.math.sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[1] - a[1]) * (b[1] - a[1]))
        }
        return (perimeter * 0.10f).coerceIn(6f, 34f)
    }

    private fun disposeMeshes() {
        groundMesh?.dispose(); groundMesh = null
        waterMesh?.dispose(); waterMesh = null
        greenMesh?.dispose(); greenMesh = null
        roadMesh?.dispose(); roadMesh = null
        buildingMesh?.dispose(); buildingMesh = null
    }

    override fun pause() {}
    override fun resume() {}

    override fun dispose() {
        disposeMeshes()
        shader?.dispose()
        shader = null
    }

    /**
     * Gom đỉnh trước khi nạp lên GPU. Mỗi đỉnh gồm vị trí (3 float) + màu đóng gói (1 float),
     * đúng định dạng mà shader ở dưới mong đợi.
     */
    private class MeshData {
        private val vertices = ArrayList<Float>(4096)
        private var count = 0

        fun vertex(x: Float, y: Float, z: Float, color: Color) {
            vertices.add(x); vertices.add(y); vertices.add(z)
            vertices.add(color.toFloatBits())
            count++
        }

        /** Một tứ giác thành hai tam giác, mỗi đỉnh một màu riêng để tạo gradient. */
        fun quad(
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            x4: Float, y4: Float, z4: Float,
            c1: Color, c2: Color, c3: Color, c4: Color
        ) {
            vertex(x1, y1, z1, c1); vertex(x2, y2, z2, c2); vertex(x3, y3, z3, c3)
            vertex(x1, y1, z1, c1); vertex(x3, y3, z3, c3); vertex(x4, y4, z4, c4)
        }

        /**
         * Đa giác vẽ bằng quạt tam giác từ đỉnh đầu. Chỉ đúng với đa giác lồi; với đa giác lõm
         * sẽ hơi lệch, nhưng ranh giới nhà và công viên trong OSM gần lồi, và cái giá của một
         * bộ tam giác hoá đầy đủ không xứng ở mức chi tiết này.
         */
        fun polygonFan(ring: List<FloatArray>, y: Float, color: Color) {
            if (ring.size < 3) return
            val origin = ring[0]
            for (i in 1 until ring.size - 1) {
                val a = ring[i]
                val b = ring[i + 1]
                vertex(origin[0], y, origin[1], color)
                vertex(a[0], y, a[1], color)
                vertex(b[0], y, b[1], color)
            }
        }

        fun toMeshOrNull(): Mesh? = if (count == 0) null else toMesh()

        fun toMesh(): Mesh {
            val mesh = Mesh(
                true, count, 0,
                VertexAttribute(VertexAttributes.Usage.Position, 3, ShaderProgram.POSITION_ATTRIBUTE),
                VertexAttribute(VertexAttributes.Usage.ColorPacked, 4, ShaderProgram.COLOR_ATTRIBUTE)
            )
            mesh.setVertices(vertices.toFloatArray())
            return mesh
        }
    }

    companion object {
        // Bảng màu Linh Giới. Chọn sáng hơn hẳn bản lọc màu tile: đây là màu tự đặt nên
        // tương phản kiểm soát được, không sợ chữ bị lẫn vào nền.
        private val SKY = Color(0.055f, 0.075f, 0.125f, 1f)
        private val GROUND_NEAR = Color(0.10f, 0.20f, 0.20f, 1f)
        private val GROUND_FAR = Color(0.05f, 0.09f, 0.14f, 1f)
        private val WATER = Color(0.16f, 0.48f, 0.72f, 0.78f)
        private val GREEN = Color(0.10f, 0.34f, 0.26f, 0.85f)
        private val LONG_MACH = Color(0.95f, 0.82f, 0.38f, 1f)
        private val ROOF = Color(0.42f, 0.36f, 0.58f, 1f)
        private val WALL_TOP = Color(0.28f, 0.25f, 0.42f, 1f)
        private val WALL_BOTTOM = Color(0.10f, 0.11f, 0.20f, 1f)

        private const val VERTEX_SHADER = """
            attribute vec4 a_position;
            attribute vec4 a_color;
            uniform mat4 u_projTrans;
            varying vec4 v_color;
            void main() {
                v_color = a_color;
                gl_Position = u_projTrans * a_position;
            }
        """

        private const val FRAGMENT_SHADER = """
            #ifdef GL_ES
            precision mediump float;
            #endif
            varying vec4 v_color;
            void main() {
                gl_FragColor = v_color;
            }
        """
    }
}

/** Thực thể cần chiếu: giữ toạ độ địa lý, renderer tự quy sang màn hình. */
data class MapEntityAnchor(
    val id: String,
    val lat: Double,
    val lng: Double,
    /** Nâng lên khỏi mặt đất bao nhiêu mét — dùng để thực thể lơ lửng trên Long Mạch. */
    val heightMeters: Float = 6f
)

/** Kết quả chiếu, đơn vị pixel theo gốc góc trên-trái để Compose dùng trực tiếp. */
data class ProjectedEntity(
    val id: String,
    val screenX: Float,
    val screenY: Float,
    val distanceMeters: Float,
    val visible: Boolean
)
