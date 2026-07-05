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
    
    var onDeviceDiscovered: ((BluetoothDevice) -> Unit)? = null
    var onConnectionStateChanged: ((String) -> Unit)? = null
    var onAuthSent: ((String) -> Unit)? = null

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            onDeviceDiscovered?.invoke(result.device)
        }
    }

    fun startScan(isScanning: (Boolean) -> Unit) {
        if (bluetoothAdapter?.isEnabled == true) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED) {
                isScanning(true)
                bluetoothAdapter.bluetoothLeScanner?.startScan(scanCallback)
                Handler(Looper.getMainLooper()).postDelayed({
                    stopScan()
                    isScanning(false)
                }, 10000)
            }
        }
    }

    fun stopScan() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED) {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        }
    }

    fun connectToDevice(device: BluetoothDevice, authKey: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        
        onConnectionStateChanged?.invoke("Đang kết nối...")
        bluetoothGatt?.disconnect()
        
        bluetoothGatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    onConnectionStateChanged?.invoke("Đã kết nối - Đang tìm dịch vụ")
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                        gatt.discoverServices()
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    onConnectionStateChanged?.invoke("Đã ngắt kết nối")
                    bluetoothGatt = null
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
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeCharacteristic(targetChar, keyBytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                        } else {
                            @Suppress("DEPRECATION")
                            targetChar.value = keyBytes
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
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
        }
        bluetoothGatt = null
    }
}
