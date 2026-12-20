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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque
import java.util.UUID

/**
 * Quản lý kết nối BLE tới Mi Band 9 với:
 * - Hàng đợi lệnh GATT tuần tự (tránh rơi gói khi ghi descriptor / read / write đồng thời).
 * - Đàm phán MTU 247 byte và hạ mức ưu tiên kết nối xuống LOW_POWER khi nhàn rỗi để tiết kiệm pin.
 * - Xác thực Auth Key (hỗ trợ cả hex 32 ký tự và Base64) kèm HMAC-SHA256 challenge-response.
 * - Tự kết nối lại theo hàm mũ (2s → 4s → 8s → 16s → 30s) và tránh spam GATT 133 khi Mi Fitness đang giữ vòng.
 *
 * Lưu ý minh bạch: khung gói MiWear V1/V2 đã có CRC16 + đàm phán MTU/notify thật, nhưng lệnh
 * protobuf mã hóa nội bộ của firmware Mi Band 9 vẫn cần kiểm chứng trên thiết bị thật.
 */
class BleManager(
    private val context: Context,
    private val bluetoothAdapter: BluetoothAdapter?
) {
    private sealed class GattOp(val label: String) {
        data class RequestMtu(val mtu: Int) : GattOp("requestMtu($mtu)")
        data class EnableNotify(val char: BluetoothGattCharacteristic) : GattOp("enableNotify")
        data class ReadChar(val char: BluetoothGattCharacteristic) : GattOp("readChar")
        data class WriteChar(val char: BluetoothGattCharacteristic, val data: ByteArray, val writeType: Int) : GattOp("writeChar")
    }

    private var bluetoothGatt: BluetoothGatt? = null
    private var activeTxChar: BluetoothGattCharacteristic? = null
    private var activeLegacyAuthChar: BluetoothGattCharacteristic? = null
    private var lastTargetDevice: BluetoothDevice? = null
    private var lastAuthKey: String = ""
    private var parsedAuthKeyBytes: ByteArray? = null
    private var currentAppNonce: ByteArray? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val opQueue: ArrayDeque<GattOp> = ArrayDeque()
    private var opInFlight = false
    private var opWatchdogRunnable: Runnable? = null
    private var stopScanRunnable: Runnable? = null
    private var connectTimeoutRunnable: Runnable? = null
    private var reconnectRunnable: Runnable? = null

    private var explicitDisconnect = false
    private var reconnectAttempt = 0
    private var negotiatedMtu = BleAuthHandshake.DEFAULT_MTU
    private var connectedModeSummary: String = ""

    private val _linkState = MutableStateFlow<BleAuthHandshake.LinkState>(BleAuthHandshake.LinkState.Idle)
    val linkState: StateFlow<BleAuthHandshake.LinkState> = _linkState.asStateFlow()

    var onDeviceDiscovered: ((BluetoothDevice) -> Unit)? = null
    var onConnectionStateChanged: ((String) -> Unit)? = null
    var onAuthSent: ((String) -> Unit)? = null
    var onBandPacketReceived: ((ByteArray) -> Unit)? = null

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

    fun isDeviceGattConnectedInSystem(macAddress: String): Boolean {
        if (!hasConnectPermission() || !BluetoothAdapter.checkBluetoothAddress(macAddress)) return false
        return runCatching {
            val adapter = bluetoothAdapter ?: return false
            val device = adapter.getRemoteDevice(macAddress)
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            btManager?.getConnectionState(device, BluetoothProfile.GATT) == BluetoothProfile.STATE_CONNECTED
        }.getOrDefault(false)
    }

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
            Log.w(TAG, "BLE scan failed: $errorCode")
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
            mainHandler.postDelayed(stopRunnable, SCAN_DURATION_MS)
        } catch (e: Exception) {
            Log.e(TAG, "startScan failed: ${e.message}")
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
            Log.w(TAG, "stopScan failed: ${e.message}")
        }
    }

    fun connectByAddress(macAddress: String, authKey: String): Boolean {
        val adapter = bluetoothAdapter ?: return false
        if (!hasConnectPermission() || !BluetoothAdapter.checkBluetoothAddress(macAddress)) {
            val msg = "Chưa sẵn sàng kết nối BLE (kiểm tra quyền Bluetooth hoặc địa chỉ MAC)."
            _linkState.value = BleAuthHandshake.LinkState.Failed(msg)
            onConnectionStateChanged?.invoke(msg)
            return false
        }
        return runCatching {
            val device = adapter.getRemoteDevice(macAddress)
            connectToDevice(device, authKey)
            true
        }.getOrElse {
            val msg = "Không thể khởi tạo kết nối BLE tới $macAddress."
            _linkState.value = BleAuthHandshake.LinkState.Failed(msg)
            onConnectionStateChanged?.invoke(msg)
            false
        }
    }

    fun connectToDevice(device: BluetoothDevice, authKey: String) {
        explicitDisconnect = false
        reconnectAttempt = 0
        cancelReconnect()
        lastTargetDevice = device
        lastAuthKey = authKey.trim()
        parsedAuthKeyBytes = BleAuthHandshake.parseAuthKey(lastAuthKey)
        negotiatedMtu = BleAuthHandshake.DEFAULT_MTU
        connectToDeviceInternal(device, transport = BluetoothDevice.TRANSPORT_AUTO)
    }

    /**
     * Gửi gói dữ liệu đã đóng khung (A5 A5 + length + opcode + payload + CRC16)
     * và tự chia mảnh an toàn theo ATT MTU đã đàm phán.
     */
    fun sendFramedPayload(opcode: Byte, payload: ByteArray): Boolean {
        val gatt = bluetoothGatt ?: return false
        val txChar = activeTxChar ?: return false
        if (!hasConnectPermission()) return false
        return runCatching {
            setConnectionPriority(gatt, BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
            val framed = BleAuthHandshake.buildFramedMiWearPacket(opcode, payload)
            val writeType = if ((txChar.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }
            BleAuthHandshake.chunkPayloadForMtu(framed, negotiatedMtu).forEach { chunk ->
                enqueueOp(GattOp.WriteChar(txChar, chunk, writeType))
            }
            true
        }.getOrDefault(false)
    }

    private fun cancelConnectTimeout() {
        connectTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        connectTimeoutRunnable = null
    }

    private fun cancelReconnect() {
        reconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        reconnectRunnable = null
    }

    private fun clearOpQueue() {
        opWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        opWatchdogRunnable = null
        opQueue.clear()
        opInFlight = false
    }

    private fun enqueueOp(op: GattOp) {
        mainHandler.post {
            opQueue.addLast(op)
            drainNextOp()
        }
    }

    private fun finishCurrentOp() {
        mainHandler.post {
            opWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
            opWatchdogRunnable = null
            opInFlight = false
            drainNextOp()
        }
    }

    private fun drainNextOp() {
        if (opInFlight) return
        val gatt = bluetoothGatt ?: run {
            clearOpQueue()
            return
        }
        if (!hasConnectPermission()) {
            clearOpQueue()
            return
        }
        val next = opQueue.pollFirst() ?: return
        opInFlight = true
        val watchdog = Runnable {
            Log.w(TAG, "GATT op timed out: ${next.label}")
            opInFlight = false
            drainNextOp()
        }
        opWatchdogRunnable = watchdog
        mainHandler.postDelayed(watchdog, OP_TIMEOUT_MS)

        val dispatched = runCatching {
            when (next) {
                is GattOp.RequestMtu -> gatt.requestMtu(next.mtu)
                is GattOp.ReadChar -> gatt.readCharacteristic(next.char)
                is GattOp.EnableNotify -> {
                    gatt.setCharacteristicNotification(next.char, true)
                    val cccd = next.char.getDescriptor(UUID_CCCD)
                    if (cccd == null) {
                        false
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(cccd)
                    }
                }
                is GattOp.WriteChar -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeCharacteristic(next.char, next.data, next.writeType) == BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        next.char.value = next.data
                        next.char.writeType = next.writeType
                        @Suppress("DEPRECATION")
                        gatt.writeCharacteristic(next.char)
                    }
                }
            }
        }.getOrDefault(false)

        if (!dispatched) {
            finishCurrentOp()
        }
    }

    private fun setConnectionPriority(gatt: BluetoothGatt, priority: Int) {
        if (!hasConnectPermission()) return
        runCatching { gatt.requestConnectionPriority(priority) }
    }

    private fun scheduleReconnect(device: BluetoothDevice, status: Int, lastTransport: Int) {
        if (explicitDisconnect || !isBluetoothEnabled()) return
        val address = runCatching { device.address }.getOrDefault("")
        val ownedBySystem = isDeviceGattConnectedInSystem(address)
        val maxAllowed = if (ownedBySystem && (status == 133 || status == 8 || status == 257)) 2 else BleAuthHandshake.MAX_RECONNECT_ATTEMPTS
        val nextAttempt = reconnectAttempt + 1
        if (nextAttempt > maxAllowed) {
            val bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
            val msg = if (ownedBySystem || (bonded && status != BluetoothGatt.GATT_SUCCESS)) {
                "Mi Fitness đang giữ phiên BLE chính (mã $status) — thông báo/dẫn đường qua Mi Fitness vẫn hoạt động."
            } else {
                "Đã dừng tự kết nối lại sau $reconnectAttempt lần thử (mã $status)."
            }
            _linkState.value = BleAuthHandshake.LinkState.Failed(msg)
            onConnectionStateChanged?.invoke(msg)
            return
        }

        val delayMs = BleAuthHandshake.computeReconnectDelayMs(nextAttempt) ?: return
        reconnectAttempt = nextAttempt
        val nextTransport = if (status == 133 || status == 8 || status == 19 || status == 257) {
            if (lastTransport == BluetoothDevice.TRANSPORT_AUTO) BluetoothDevice.TRANSPORT_LE else BluetoothDevice.TRANSPORT_AUTO
        } else {
            lastTransport
        }
        val reason = if (ownedBySystem) "Mi Fitness bận" else "mã $status"
        _linkState.value = BleAuthHandshake.LinkState.Reconnecting(nextAttempt, delayMs, reason)
        onConnectionStateChanged?.invoke("Tự kết nối lại lần $nextAttempt sau ${delayMs / 1000}s ($reason)...")

        cancelReconnect()
        val task = Runnable {
            reconnectRunnable = null
            if (!explicitDisconnect && isBluetoothEnabled()) {
                connectToDeviceInternal(device, nextTransport)
            }
        }
        reconnectRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun connectToDeviceInternal(device: BluetoothDevice, transport: Int) {
        if (!hasConnectPermission()) {
            val msg = "Thiếu quyền Thiết bị lân cận (Bluetooth)."
            _linkState.value = BleAuthHandshake.LinkState.Failed(msg)
            onConnectionStateChanged?.invoke(msg)
            return
        }

        cancelConnectTimeout()
        clearOpQueue()
        activeTxChar = null
        activeLegacyAuthChar = null
        _linkState.value = BleAuthHandshake.LinkState.Connecting
        onConnectionStateChanged?.invoke(
            if (reconnectAttempt > 0) "Đang thử kết nối lại BLE (lần $reconnectAttempt)..."
            else "Đang kết nối BLE với vòng..."
        )
        runCatching {
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
        }
        bluetoothGatt = null

        val gattCallback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                cancelConnectTimeout()
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    reconnectAttempt = 0
                    cancelReconnect()
                    _linkState.value = BleAuthHandshake.LinkState.DiscoveringServices
                    setConnectionPriority(gatt, BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
                    onConnectionStateChanged?.invoke("Đã kết nối GATT — đang kiểm tra dịch vụ Mi Band...")
                    if (hasConnectPermission()) {
                        runCatching { gatt.discoverServices() }
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    clearOpQueue()
                    activeTxChar = null
                    activeLegacyAuthChar = null
                    runCatching { gatt.close() }
                    if (bluetoothGatt === gatt) {
                        bluetoothGatt = null
                    }
                    if (explicitDisconnect) {
                        _linkState.value = BleAuthHandshake.LinkState.Idle
                        onConnectionStateChanged?.invoke("Đã ngắt kết nối BLE.")
                    } else {
                        scheduleReconnect(device, status, transport)
                    }
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS && mtu >= BleAuthHandshake.DEFAULT_MTU) {
                    negotiatedMtu = mtu
                }
                Log.i(TAG, "MTU negotiated: $negotiatedMtu (status=$status)")
                finishCurrentOp()
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                cancelConnectTimeout()
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    handleDiscoveredServices(gatt)
                } else {
                    val msg = "Không đọc được dịch vụ GATT (mã $status)."
                    _linkState.value = BleAuthHandshake.LinkState.Failed(msg)
                    onConnectionStateChanged?.invoke(msg)
                }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {
                finishCurrentOp()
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
                finishCurrentOp()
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
                finishCurrentOp()
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    if (characteristic.uuid == activeLegacyAuthChar?.uuid || characteristic.uuid == activeTxChar?.uuid) {
                        onAuthSent?.invoke("Đã gửi gói xác thực BLE thành công")
                    }
                } else {
                    onAuthSent?.invoke("Ghi BLE trả về mã $status")
                }
                finishCurrentOp()
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                @Suppress("DEPRECATION")
                handleIncomingNotification(gatt, characteristic.uuid, characteristic.value)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleIncomingNotification(gatt, characteristic.uuid, value)
            }
        }

        val timeoutRunnable = Runnable {
            clearOpQueue()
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
            if (alreadyInSystem) {
                val msg = "Mi Fitness đang giữ kết nối BLE độc quyền — giữ Mi Fitness chạy để nhận thông báo/chỉ đường."
                _linkState.value = BleAuthHandshake.LinkState.Failed(msg)
                onConnectionStateChanged?.invoke(msg)
            } else {
                scheduleReconnect(device, status = 133, lastTransport = transport)
            }
        }
        connectTimeoutRunnable = timeoutRunnable
        mainHandler.postDelayed(timeoutRunnable, CONNECT_TIMEOUT_MS)

        try {
            bluetoothGatt = device.connectGatt(context, false, gattCallback, transport)
        } catch (e: Exception) {
            cancelConnectTimeout()
            Log.e(TAG, "connectGatt failed: ${e.message}")
            scheduleReconnect(device, status = 257, lastTransport = transport)
        }
    }

    private fun handleIncomingNotification(gatt: BluetoothGatt, charUuid: UUID, raw: ByteArray?) {
        if (raw == null || raw.isEmpty()) return
        onBandPacketReceived?.invoke(raw)

        // Xử lý phản hồi challenge-response HMAC-SHA256 cho đặc tính Auth cũ nếu vòng trả về nonce 16 byte
        val keyBytes = parsedAuthKeyBytes
        val legacyChar = activeLegacyAuthChar
        if (legacyChar != null && charUuid == legacyChar.uuid && keyBytes != null) {
            if (raw.size >= 19 && raw[0] == 0x10.toByte() && raw[1] == 0x02.toByte() && raw[2] == 0x01.toByte()) {
                val bandNonce = raw.copyOfRange(3, 19)
                val appNonce = currentAppNonce ?: BleAuthHandshake.generateClientNonce(16).also { currentAppNonce = it }
                val proof = BleAuthHandshake.deriveSessionProof(keyBytes, appNonce, bandNonce)
                val reply = byteArrayOf(0x03, 0x00) + proof.copyOfRange(0, 16)
                enqueueOp(GattOp.WriteChar(legacyChar, reply, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT))
                onAuthSent?.invoke("Đã gửi chữ ký HMAC-SHA256 xác thực vòng")
            } else if (raw.size >= 3 && raw[0] == 0x10.toByte() && raw[1] == 0x03.toByte() && raw[2] == 0x01.toByte()) {
                _linkState.value = BleAuthHandshake.LinkState.Authenticated("Legacy Auth", true, negotiatedMtu)
                setConnectionPriority(gatt, BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER)
                onConnectionStateChanged?.invoke("Đã xác thực Auth Key thành công • Chế độ tiết kiệm pin")
            }
            return
        }

        // Kiểm tra gói khung MiWear (A5 A5 ... CRC16)
        val unframed = BleAuthHandshake.verifyAndUnframeMiWearPacket(raw)
        if (unframed != null) {
            Log.d(TAG, "Received valid MiWear frame opcode=0x${"%02X".format(unframed.first)} bytes=${unframed.second.size}")
        }
    }

    private fun handleReadValue(charUuid: UUID, value: ByteArray?) {
        if (value == null || value.isEmpty()) return
        if (charUuid == UUID_BATTERY_LEVEL) {
            val battery = value[0].toInt() and 0xFF
            if (battery in 0..100) {
                val base = connectedModeSummary.ifBlank { "Đã kết nối Mi Band 9" }
                onConnectionStateChanged?.invoke("$base • Pin $battery% • MTU $negotiatedMtu")
                bluetoothGatt?.let { setConnectionPriority(it, BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER) }
            }
        }
    }

    private fun handleDiscoveredServices(gatt: BluetoothGatt) {
        val services = gatt.services.orEmpty()
        if (services.isEmpty()) {
            val bonded = runCatching { gatt.device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
            val msg = if (bonded) {
                "Đã ghép đôi qua Mi Fitness (Mi Band 9 đang chạy kênh MiWear bảo mật)."
            } else {
                "Không tìm thấy dịch vụ BLE trên thiết bị."
            }
            _linkState.value = BleAuthHandshake.LinkState.Failed(msg)
            onConnectionStateChanged?.invoke(msg)
            return
        }

        val fe95 = gatt.getService(UUID_XIAOMI_FE95)
        val v2Rx = fe95?.getCharacteristic(UUID_MIWEAR_V2_RX)
        val v2Tx = fe95?.getCharacteristic(UUID_MIWEAR_V2_TX)
        val v1Rx = fe95?.getCharacteristic(UUID_MIWEAR_V1_RX)
        val v1Tx = fe95?.getCharacteristic(UUID_MIWEAR_V1_TX)
        val batteryChar = gatt.getService(UUID_BATTERY_SERVICE)?.getCharacteristic(UUID_BATTERY_LEVEL)

        // Luôn xếp hàng đàm phán MTU 247 trước để tránh phân mảnh gói tin
        _linkState.value = BleAuthHandshake.LinkState.NegotiatingMtu
        enqueueOp(GattOp.RequestMtu(BleAuthHandshake.TARGET_MTU))

        val keyValid = parsedAuthKeyBytes != null

        // 1. Mi Band 8 / Mi Band 9 (Xiaomi MiWear V1/V2 over FE95)
        if (v2Tx != null || v2Rx != null || v1Tx != null || v1Rx != null) {
            val rxChar = v2Rx ?: v1Rx
            activeTxChar = v2Tx ?: v1Tx
            val protoTag = if (v2Tx != null || v2Rx != null) "MiWear V2" else "MiWear V1"
            if (rxChar != null) {
                enqueueOp(GattOp.EnableNotify(rxChar))
            }
            if (keyValid) {
                _linkState.value = BleAuthHandshake.LinkState.Authenticating
                currentAppNonce = BleAuthHandshake.generateClientNonce(16)
                onAuthSent?.invoke("Đã chuẩn bị nonce & Auth Key ($protoTag • chờ phiên mã hóa vòng)")
            }
            if (batteryChar != null) {
                enqueueOp(GattOp.ReadChar(batteryChar))
            }
            val keyBadge = if (keyValid) "Auth Key ✓" else "Chưa có Auth Key"
            connectedModeSummary = "Đã kết nối Mi Band 9 ($protoTag • $keyBadge)"
            _linkState.value = BleAuthHandshake.LinkState.Authenticated(protoTag, keyValid, negotiatedMtu)
            onConnectionStateChanged?.invoke(connectedModeSummary)
            return
        }

        // 2. Các đời Mi Band / Xiaomi cũ dùng đặc tính Auth trực tiếp
        val legacyAuthChar = fe95?.getCharacteristic(UUID_LEGACY_AUTH_16)
            ?: fe95?.getCharacteristic(UUID_LEGACY_AUTH_10)
            ?: gatt.getService(UUID_HUAMI_FEE1)?.getCharacteristic(UUID_HUAMI_AUTH_09)

        if (legacyAuthChar != null) {
            activeLegacyAuthChar = legacyAuthChar
            enqueueOp(GattOp.EnableNotify(legacyAuthChar))
            val keyBytes = parsedAuthKeyBytes
            if (keyBytes != null) {
                _linkState.value = BleAuthHandshake.LinkState.Authenticating
                currentAppNonce = BleAuthHandshake.generateClientNonce(16)
                enqueueOp(
                    GattOp.WriteChar(
                        legacyAuthChar,
                        keyBytes,
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    )
                )
                onAuthSent?.invoke("Đã xếp hàng gửi Auth Key (16 byte)...")
            } else {
                onConnectionStateChanged?.invoke("Thiếu hoặc sai định dạng Auth Key (cần 32 hex hoặc Base64 16 byte).")
            }
            if (batteryChar != null) {
                enqueueOp(GattOp.ReadChar(batteryChar))
            }
            return
        }

        // 3. Thiết bị ghép đôi qua Mi Fitness chỉ mở dịch vụ chuẩn (Battery / GAP / GATT)
        val keyBadge = if (keyValid) "Auth Key ✓" else "Bluetooth ✓"
        connectedModeSummary = "Đã liên kết Mi Band qua Mi Fitness ($keyBadge)"
        _linkState.value = BleAuthHandshake.LinkState.Authenticated("System Link", keyValid, negotiatedMtu)
        onConnectionStateChanged?.invoke(connectedModeSummary)
        if (batteryChar != null) {
            enqueueOp(GattOp.ReadChar(batteryChar))
        } else {
            setConnectionPriority(gatt, BluetoothGatt.CONNECTION_PRIORITY_LOW_POWER)
        }
    }

    fun disconnect() {
        explicitDisconnect = true
        stopScan()
        cancelConnectTimeout()
        cancelReconnect()
        clearOpQueue()
        activeTxChar = null
        activeLegacyAuthChar = null
        if (hasConnectPermission()) {
            runCatching { bluetoothGatt?.disconnect() }
            runCatching { bluetoothGatt?.close() }
        }
        bluetoothGatt = null
        _linkState.value = BleAuthHandshake.LinkState.Idle
    }

    companion object {
        private const val TAG = "BleManager"
        private const val SCAN_DURATION_MS = 10_000L
        private const val CONNECT_TIMEOUT_MS = 8_000L
        private const val OP_TIMEOUT_MS = 3_500L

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
