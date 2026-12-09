package com.example.howapp.ar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.abs

/**
 * Neo thực thể vào không gian thật bằng cảm biến hướng, không dùng ARCore.
 *
 * Lý do không dùng ARCore: nó đòi Google Play Services for AR, chỉ chạy trên danh sách
 * máy được hỗ trợ, kéo theo hàng chục MB và cần asset 3D thật. Với mục đích trong tài liệu
 * gốc — "triệu hồi linh thú trước mắt", "mở bí cảnh", "vẽ phù chú" — thứ cần thiết chỉ là
 * thực thể **đứng yên tại một hướng trong thế giới thực** khi người chơi quay máy. Vector
 * quay của thiết bị làm được đúng việc đó, chạy trên mọi máy có gyroscope hoặc chỉ cần
 * accelerometer + từ kế.
 *
 * Hệ quy chiếu: [azimuthDeg] là hướng la bàn (0 = Bắc), [pitchDeg] là độ ngẩng/chúi
 * (0 = ngang, dương = ngẩng lên).
 */
class ArOrientationTracker(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)

    val isSupported: Boolean get() = rotationSensor != null

    @Volatile var azimuthDeg: Float = 0f; private set
    @Volatile var pitchDeg: Float = 0f; private set

    /**
     * Đã nhận được ít nhất một lần đọc thật từ cảm biến. Cần biết điều này vì lúc chưa có
     * số liệu, azimuth vẫn là 0 (= hướng Bắc) — nếu neo thực thể ngay lúc đó thì nó sẽ bị
     * đặt về phía Bắc chứ không phải trước mặt Đạo Hữu.
     */
    @Volatile var hasReading: Boolean = false; private set

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    /** Xoay màn hình để bù trục khi máy nằm ngang. */
    var displayRotation: Int = Surface.ROTATION_0

    fun start() {
        val mgr = sensorManager ?: return
        val sensor = rotationSensor ?: return
        runCatching {
            mgr.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        runCatching {
            sensorManager?.unregisterListener(this)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR &&
            event.sensor.type != Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR
        ) return

        val rawValues = event.values
        if (rawValues.size < 3) return
        val vector = if (rawValues.size > 4) rawValues.copyOf(4) else rawValues
        for (v in vector) {
            if (!v.isFinite()) return
        }

        val computed = try {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, vector)

            // Máy đang giơ lên như đang chụp ảnh: trục camera là -Z, nên remap để "ngẩng lên"
            // ra giá trị pitch dương thay vì lẫn vào roll.
            val (axisX, axisY) = when (displayRotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Z to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Z to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
            }
            SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix)
            SensorManager.getOrientation(remappedMatrix, orientation)
            true
        } catch (_: Exception) {
            false
        }
        if (!computed) return

        val rawAzimuth = Math.toDegrees(orientation[0].toDouble()).toFloat()
        val rawPitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
        if (!rawAzimuth.isFinite() || !rawPitch.isFinite()) return

        // orientation[1] âm khi ngẩng máy lên, nên đảo dấu cho trực giác.
        val targetAzimuth = normalizeDegrees(rawAzimuth)
        val targetPitch = (-rawPitch).coerceIn(-90f, 90f)

        if (!hasReading) {
            azimuthDeg = targetAzimuth
            pitchDeg = targetPitch
            hasReading = true
            return
        }

        // Lọc thông thấp. Từ kế dao động vài độ dù máy đứng yên, và vì FOV ngang chỉ ~62°
        // trải hết bề rộng màn hình nên nhiễu đó biến thành thực thể rung liên tục —
        // đúng cảm giác "quái cứ chạy lung tung". Cộng dồn qua signedDelta để không vỡ
        // khi azimuth vòng qua mốc 360°.
        azimuthDeg = normalizeDegrees(azimuthDeg + signedDelta(azimuthDeg, targetAzimuth) * SMOOTHING_ALPHA)
        pitchDeg = pitchDeg + (targetPitch - pitchDeg) * SMOOTHING_ALPHA
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        /** Càng nhỏ càng mượt nhưng càng trễ. 0.18 ở nhịp SENSOR_DELAY_GAME cho trễ ~50ms. */
        private const val SMOOTHING_ALPHA = 0.18f

        fun normalizeDegrees(deg: Float): Float {
            var d = deg % 360f
            if (d < 0f) d += 360f
            return d
        }

        /**
         * Chênh lệch góc ngắn nhất từ [from] đến [to], trong khoảng (-180, 180].
         * Dùng để biết thực thể lệch sang trái hay phải so với hướng máy đang nhìn.
         */
        fun signedDelta(from: Float, to: Float): Float {
            var d = (to - from) % 360f
            if (d > 180f) d -= 360f
            if (d < -180f) d += 360f
            return d
        }

        fun isWithin(from: Float, to: Float, toleranceDeg: Float): Boolean =
            abs(signedDelta(from, to)) <= toleranceDeg
    }
}
