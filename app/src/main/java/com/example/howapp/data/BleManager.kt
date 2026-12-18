package com.example.howapp.data

import android.Manifest
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.*

class BleManager(
    private val context: Context,
    private val bluetoothAdapter: BluetoothAdapter?
) {
    private var bluetoothGatt: BluetoothGatt? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var stopScanRunnable: Runnable? = null
    private var connectTimeoutRunnable: Runnable? = null
    private var retriedAltTransport = false
    private var connectedModeSummary: String = ""

    var onDeviceDiscovered: ((BluetoothDevice) -> Unit)? = null
    var onConnectionStateChanged: ((String) -> Unit)? = null
    var onAuthSent: ((String) -> Unit)? = null

    private fun hasScanPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Manifest.permission.BLUETOOTH_SCAN
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun hasBluetoothConnectPermission(): Boolean = hasConnectPermission()

    fun isBluetoothEnabled(): Boolean = runCatching { bluetoothAdapter?.isEnabled == true }.getOrDefault(false)

    /**
     * Kiểm tra xem thiết bị có đang ở trạng thái kết nối GATT ở tầng hệ thống Android hay không
     * (ví dụ Mi Fitness đang giữ phiên kết nối).
     */
    fun isDeviceGattConnectedInSystem(macAddress: String): Boolean {
        if (!hasConnectPermission() || !BluetoothAdapter.checkBluetoothAddress(macAddress)) return false
        return runCatching {
            val adapter = bluetoothAdapter ?: return false
            val device = adapter.getRemoteDevice(macAddress)
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            btManager?.getConnectionState(device, BluetoothProfile.GATT) == BluetoothProfile.STATE_CONNECTED
        }.getOrDefault(false)
    }

    /**
     * Trả về danh sách thiết bị Bluetooth đã ghép đôi trên điện thoại (giống cách Gnavi nhận diện
     * Mi Band 9 đã kết nối qua Mi Fitness).
     */
    fun getBondedWearableDevices(): List<BluetoothDevice> {
        val adapter = bluetoothAdapter ?: return emptyList()
        if (!hasConnectPermission()) return emptyList()
        return runCatching {
            adapter.bondedDevices.orEmpty().sortedByDescending { device ->
                val name = runCatching { device.name.orEmpty() }.getOrDefault("")
                when {
                    name.contains("Band 9", ignoreCase = true) ||
                        name.contains("Xiaomi Smart Band", ignoreCase = true) -> 3
                    name.contains("Xiaomi", ignoreCase = true) ||
                        name.contains("Mi Band", ignoreCase = true) ||
                        name.contains("Smart Band", ignoreCase = true) -> 2
                    name.contains("Watch", ignoreCase = true) ||
                        name.contains("Band", ignoreCase = true) ||
                        name.contains("Redmi", ignoreCase = true) -> 1
                    else -> 0
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            result.device?.let { onDeviceDiscovered?.invoke(it) }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.w("BleManager", "BLE scan failed: $errorCode")
        }
    }

    fun startScan(isScanning: (Boolean) -> Unit) {
        if (bluetoothAdapter?.isEnabled != true || !hasScanPermission()) {
            isScanning(false)
            return
        }
        try {
            val scanner = bluetoothAdapter.bluetoothLeScanner
            if (scanner == null) {
                isScanning(false)
                return
            }
            stopScanRunnable?.let { mainHandler.removeCallbacks(it) }
            isScanning(true)
            scanner.startScan(scanCallback)
            val stopRunnable = Runnable {
                stopScan()
                isScanning(false)
            }
            stopScanRunnable = stopRunnable
            mainHandler.postDelayed(stopRunnable, 10000)
        } catch (e: Exception) {
            Log.e("BleManager", "startScan failed: ${e.message}")
            isScanning(false)
        }
    }

    fun stopScan() {
        stopScanRunnable?.let { mainHandler.removeCallbacks(it) }
        stopScanRunnable = null
        if (!hasScanPermission()) return
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (e: Exception) {
            Log.w("BleManager", "stopScan failed: ${e.message}")
        }
    }

    fun connectByAddress(macAddress: String, authKey: String): Boolean {
        val adapter = bluetoothAdapter ?: return false
        if (!hasConnectPermission() || !BluetoothAdapter.checkBluetoothAddress(macAddress)) {
            onConnectionStateChanged?.invoke("Chưa sẵn sàng kết nối BLE (kiểm tra quyền Bluetooth hoặc địa chỉ MAC).")
            return false
        }
        return runCatching {
            val device = adapter.getRemoteDevice(macAddress)
            connectToDevice(device, authKey)
            true
        }.getOrElse {
            onConnectionStateChanged?.invoke("Không thể khởi tạo kết nối BLE tới $macAddress.")
            false
        }
    }

    fun connectToDevice(device: BluetoothDevice, authKey: String) {
        retriedAltTransport = false
        connectToDeviceInternal(device, authKey, transport = BluetoothDevice.TRANSPORT_AUTO)
    }

    private fun cancelConnectTimeout() {
        connectTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        connectTimeoutRunnable = null
    }

    private fun connectToDeviceInternal(device: BluetoothDevice, authKey: String, transport: Int) {
        if (!hasConnectPermission()) {
            onConnectionStateChanged?.invoke("Thiếu quyền Thiết bị lân cận (Bluetooth).")
            return
        }

        cancelConnectTimeout()
        onConnectionStateChanged?.invoke("Đang kết nối BLE với vòng...")
        try {
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
        } catch (_: Exception) {}
        bluetoothGatt = null

        val gattCallback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                cancelConnectTimeout()
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    onConnectionStateChanged?.invoke("Đã kết nối GATT — đang kiểm tra dịch vụ Mi Band...")
                    if (hasConnectPermission()) {
                        runCatching { gatt.discoverServices() }
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    runCatching { gatt.close() }
                    if (bluetoothGatt === gatt) {
                        bluetoothGatt = null
                    }
                    if ((status == 133 || status == 8 || status == 19 || status == 257) && !retriedAltTransport) {
                        retriedAltTransport = true
                        val nextTransport = if (transport == BluetoothDevice.TRANSPORT_AUTO) {
                            BluetoothDevice.TRANSPORT_LE
                        } else {
                            BluetoothDevice.TRANSPORT_AUTO
                        }
                        onConnectionStateChanged?.invoke("Đang thử kết nối lại GATT (mã $status)...")
                        mainHandler.postDelayed({ connectToDeviceInternal(device, authKey, nextTransport) }, 450)
                        return
                    }
                    val bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                    if (bonded && status != BluetoothGatt.GATT_SUCCESS) {
                        onConnectionStateChanged?.invoke(
                            "Mi Fitness đang giữ phiên BLE chính (mã $status) — Truy Tung qua thông báo vẫn chạy, hoặc Buộc dừng Mi Fitness để chiếm BLE trực tiếp."
                        )
                    } else {
                        onConnectionStateChanged?.invoke("Đã ngắt kết nối BLE (mã $status)")
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                cancelConnectTimeout()
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    handleDiscoveredServices(gatt, authKey)
                } else {
                    onConnectionStateChanged?.invoke("Không đọc được dịch vụ GATT (mã $status).")
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    @Suppress("DEPRECATION")
                    handleReadValue(characteristic.uuid, characteristic.value)
                }
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    handleReadValue(characteristic.uuid, value)
                }
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    onAuthSent?.invoke("Đã gửi Auth Key thành công — chờ vòng tay xác nhận")
                } else {
                    onAuthSent?.invoke("Ghi Auth BLE trả về mã $status")
                }
            }
        }

        val timeoutRunnable = Runnable {
            if (bluetoothGatt != null) {
                runCatching {
                    if (hasConnectPermission()) {
                        bluetoothGatt?.disconnect()
                        bluetoothGatt?.close()
                    }
                }
                bluetoothGatt = null
            }
            val alreadyInSystem = isDeviceGattConnectedInSystem(runCatching { device.address }.getOrDefault(""))
            onConnectionStateChanged?.invoke(
                if (alreadyInSystem) {
                    "Mi Fitness đang giữ kết nối BLE độc quyền — bấm 'Cài đặt Mi Fitness' để Buộc dừng nếu muốn BLE trực tiếp, hoặc dùng ngay Truy Tung qua thông báo."
                } else {
                    "Hết thời gian chờ BLE (8s) — vòng đang bận với Mi Fitness hoặc ở ngoài tầm."
                }
            )
        }
        connectTimeoutRunnable = timeoutRunnable
        mainHandler.postDelayed(timeoutRunnable, 8000)

        try {
            bluetoothGatt = device.connectGatt(context, false, gattCallback, transport)
        } catch (e: Exception) {
            cancelConnectTimeout()
            Log.e("BleManager", "connectGatt failed: ${e.message}")
            onConnectionStateChanged?.invoke("Lỗi khởi tạo GATT BLE")
        }
    }

    private fun handleReadValue(charUuid: UUID, value: ByteArray?) {
        if (value == null || value.isEmpty()) return
        if (charUuid == UUID_BATTERY_LEVEL) {
            val battery = value[0].toInt() and 0xFF
            if (battery in 0..100) {
                val base = connectedModeSummary.ifBlank { "Đã kết nối Mi Band 9" }
                onConnectionStateChanged?.invoke("$base • Pin $battery%")
            }
        }
    }

    private fun handleDiscoveredServices(gatt: BluetoothGatt, authKey: String) {
        val services = gatt.services.orEmpty()
        if (services.isEmpty()) {
            val bonded = runCatching { gatt.device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
            onConnectionStateChanged?.invoke(
                if (bonded) {
                    "Đã ghép đôi qua Mi Fitness (Mi Band 9 đang chạy kênh MiWear bảo mật)."
                } else {
                    "Không tìm thấy dịch vụ BLE trên thiết bị."
                }
            )
            return
        }

        val serviceDump = services.joinToString(", ") { svc ->
            val chars = svc.characteristics.joinToString("|") { shortUuid(it.uuid) }
            "${shortUuid(svc.uuid)}[$chars]"
        }
        Log.i("BleManager", "Discovered GATT services: $serviceDump")

        val fe95 = gatt.getService(UUID_XIAOMI_FE95)
        val v2Rx = fe95?.getCharacteristic(UUID_MIWEAR_V2_RX)
        val v2Tx = fe95?.getCharacteristic(UUID_MIWEAR_V2_TX)
        val v1Rx = fe95?.getCharacteristic(UUID_MIWEAR_V1_RX)
        val v1Tx = fe95?.getCharacteristic(UUID_MIWEAR_V1_TX)

        val batteryChar = gatt.getService(UUID_BATTERY_SERVICE)?.getCharacteristic(UUID_BATTERY_LEVEL)

        // 1. Mi Band 8 / Mi Band 9 (Xiaomi MiWear BLE V1/V2 Protobuf over FE95)
        if (v2Tx != null || v2Rx != null || v1Tx != null || v1Rx != null) {
            val rxChar = v2Rx ?: v1Rx
            if (rxChar != null && hasConnectPermission()) {
                enableNotifications(gatt, rxChar)
            }
            val protoTag = if (v2Tx != null || v2Rx != null) "MiWear V2" else "MiWear V1"
            val keyBadge = if (authKey.length >= 16) "Auth Key ✓" else "Chưa có Auth Key"
            connectedModeSummary = "Đã kết nối Mi Band 9 ($protoTag • $keyBadge)"
            onConnectionStateChanged?.invoke(connectedModeSummary)
            if (batteryChar != null && hasConnectPermission()) {
                mainHandler.postDelayed({
                    if (hasConnectPermission()) runCatching { gatt.readCharacteristic(batteryChar) }
                }, 250)
            }
            return
        }

        // 2. Các đời Mi Band / Xiaomi cũ dùng đặc tính Auth trực tiếp (0016 / 0010 / FEE1-0009)
        val legacyAuthChar = fe95?.getCharacteristic(UUID_LEGACY_AUTH_16)
            ?: fe95?.getCharacteristic(UUID_LEGACY_AUTH_10)
            ?: gatt.getService(UUID_HUAMI_FEE1)?.getCharacteristic(UUID_HUAMI_AUTH_09)

        if (legacyAuthChar != null) {
            writeLegacyAuthKey(gatt, legacyAuthChar, authKey)
            return
        }

        // 3. Thiết bị đã ghép đôi qua Mi Fitness chỉ mở dịch vụ chuẩn (Battery / GAP / GATT / ANCS)
        val keyBadge = if (authKey.length >= 16) "Auth Key ✓" else "Bluetooth ✓"
        val shortList = services.joinToString(",") { shortUuid(it.uuid) }
        connectedModeSummary = "Đã liên kết Mi Band qua Mi Fitness ($keyBadge • $shortList)"
        onConnectionStateChanged?.invoke(connectedModeSummary)
        if (batteryChar != null && hasConnectPermission()) {
            runCatching { gatt.readCharacteristic(batteryChar) }
        }
    }

    private fun enableNotifications(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        runCatching {
            if (!hasConnectPermission()) return
            gatt.setCharacteristicNotification(characteristic, true)
            val cccd = characteristic.getDescriptor(UUID_CCCD) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            }
        }
    }

    private fun writeLegacyAuthKey(
        gatt: BluetoothGatt,
        targetChar: BluetoothGattCharacteristic,
        authKey: String
    ) {
        if (authKey.isEmpty()) {
            onConnectionStateChanged?.invoke("Thiếu Auth Key — hãy nhập tệp nhật ký Mi Fitness.")
            return
        }
        try {
            val keyBytes = authKey.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            if (keyBytes.size == 16 && hasConnectPermission()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeCharacteristic(targetChar, keyBytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                } else {
                    @Suppress("DEPRECATION")
                    targetChar.value = keyBytes
                    @Suppress("DEPRECATION")
                    gatt.writeCharacteristic(targetChar)
                }
                onAuthSent?.invoke("Đã gửi Auth Key — chờ phản hồi từ vòng")
            } else {
                onConnectionStateChanged?.invoke("Key phải đủ 32 ký tự hex.")
            }
        } catch (_: Exception) {
            onConnectionStateChanged?.invoke("Lỗi định dạng Auth Key.")
        }
    }

    private fun shortUuid(uuid: UUID): String {
        val str = uuid.toString()
        return if (str.endsWith("-0000-1000-8000-00805f9b34fb")) {
            str.substring(4, 8).uppercase()
        } else {
            str.take(8).uppercase()
        }
    }

    fun disconnect() {
        stopScan()
        cancelConnectTimeout()
        if (hasConnectPermission()) {
            runCatching { bluetoothGatt?.disconnect() }
            runCatching { bluetoothGatt?.close() }
        }
        bluetoothGatt = null
    }

    companion object {
        private val UUID_XIAOMI_FE95 = UUID.fromString("0000fe95-0000-1000-8000-00805f9b34fb")
        private val UUID_MIWEAR_V2_RX = UUID.fromString("0000005e-0000-1000-8000-00805f9b34fb")
        private val UUID_MIWEAR_V2_TX = UUID.fromString("0000005f-0000-1000-8000-00805f9b34fb")
        private val UUID_MIWEAR_V1_RX = UUID.fromString("00000051-0000-1000-8000-00805f9b34fb")
        private val UUID_MIWEAR_V1_TX = UUID.fromString("00000052-0000-1000-8000-00805f9b34fb")
        private val UUID_LEGACY_AUTH_16 = UUID.fromString("00000016-0000-1000-8000-00805f9b34fb")
        private val UUID_LEGACY_AUTH_10 = UUID.fromString("00000010-0000-1000-8000-00805f9b34fb")
        private val UUID_HUAMI_FEE1 = UUID.fromString("0000fee1-0000-1000-8000-00805f9b34fb")
        private val UUID_HUAMI_AUTH_09 = UUID.fromString("00000009-0000-3512-2118-0009af100700")
        private val UUID_BATTERY_SERVICE = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        private val UUID_BATTERY_LEVEL = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
        private val UUID_CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
