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

    fun connectToDevice(device: BluetoothDevice, authKey: String) {
        if (!hasConnectPermission()) return

        onConnectionStateChanged?.invoke("Đang kết nối...")
        try {
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
        } catch (_: Exception) {}
        bluetoothGatt = null

        try {
            bluetoothGatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        onConnectionStateChanged?.invoke("Đã kết nối - Đang tìm dịch vụ")
                        if (hasConnectPermission()) {
                            runCatching { gatt.discoverServices() }
                        }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        onConnectionStateChanged?.invoke("Đã ngắt kết nối")
                        runCatching { gatt.close() }
                        if (bluetoothGatt === gatt) {
                            bluetoothGatt = null
                        }
                    }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        handleAuth(gatt, authKey)
                    }
                }

                override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        onAuthSent?.invoke("Đã gửi thành công - Đang đợi vòng tay chấp nhận")
                    } else {
                        onAuthSent?.invoke("Lỗi ghi lệnh: $status")
                    }
                }
            })
        } catch (e: Exception) {
            Log.e("BleManager", "connectGatt failed: ${e.message}")
            onConnectionStateChanged?.invoke("Lỗi kết nối BLE")
        }
    }

    private fun handleAuth(gatt: BluetoothGatt, authKey: String) {
        if (authKey.isEmpty()) {
            onConnectionStateChanged?.invoke("Lỗi: Thiếu Auth Key")
            return
        }

        val serviceUuid2 = UUID.fromString("0000fe95-0000-1000-8000-00805f9b34fb")
        val authCharUuid2 = UUID.fromString("00000016-0000-1000-8000-00805f9b34fb")

        val targetChar = gatt.getService(serviceUuid2)?.getCharacteristic(authCharUuid2)

        if (targetChar != null) {
            try {
                val keyBytes = authKey.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                if (keyBytes.size == 16) {
                    if (hasConnectPermission()) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeCharacteristic(targetChar, keyBytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                        } else {
                            @Suppress("DEPRECATION")
                            targetChar.value = keyBytes
                            @Suppress("DEPRECATION")
                            gatt.writeCharacteristic(targetChar)
                        }
                        onAuthSent?.invoke("Đã gửi Auth Key - Chờ phản hồi")
                    }
                } else {
                    onConnectionStateChanged?.invoke("Lỗi: Key phải đủ 32 ký tự hex")
                }
            } catch (e: Exception) {
                onConnectionStateChanged?.invoke("Lỗi định dạng Key")
            }
        } else {
            onConnectionStateChanged?.invoke("Lỗi: Không tìm thấy Cổng lệnh")
        }
    }

    fun disconnect() {
        stopScan()
        if (hasConnectPermission()) {
            runCatching { bluetoothGatt?.disconnect() }
            runCatching { bluetoothGatt?.close() }
        }
        bluetoothGatt = null
    }
}
