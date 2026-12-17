package com.example.howapp.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Nhận gói tin đồng bộ WATCH_REPORT từ cầu nối Mi Band 9 (Notify for Xiaomi / Tasker / Interconnect).
 * Mọi broadcast từ bên ngoài phải kèm đúng bridge_token sinh cục bộ trong HowAPP.
 */
class WatchSyncReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != WatchSyncProtocol.ACTION_WATCH_REPORT) return
        val prefs = context.getSharedPreferences("CultivationPrefs", Context.MODE_PRIVATE)
        val expectedToken = prefs.getString(WatchSyncProtocol.PREF_BRIDGE_TOKEN, null)
        val providedToken = intent.getStringExtra(WatchSyncProtocol.EXTRA_BRIDGE_TOKEN)
        if (!WatchSyncProtocol.verifyBridgeToken(expectedToken, providedToken)) {
            Log.w(TAG, "Bỏ qua WATCH_REPORT: bridge_token không hợp lệ hoặc bị thiếu.")
            return
        }

        val payload = intent.getStringExtra(WatchSyncProtocol.EXTRA_PAYLOAD)?.trim().orEmpty()
        if (payload.isEmpty()) return

        prefs.edit().putString(WatchSyncProtocol.PREF_PENDING_REPORT_JSON, payload).apply()
        _incomingReports.tryEmit(payload)
    }

    companion object {
        private const val TAG = "WatchSyncReceiver"
        private val _incomingReports = MutableSharedFlow<String>(extraBufferCapacity = 4)
        val incomingReports = _incomingReports.asSharedFlow()
    }
}
