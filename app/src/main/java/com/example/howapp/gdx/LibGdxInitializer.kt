package com.example.howapp.gdx

import android.util.Log
import java.util.concurrent.atomic.AtomicInteger

object LibGdxInitializer {
    var isLoaded = false
        private set

    /**
     * libGDX giữ ngữ cảnh đồ hoạ ở **biến static toàn cục** (`Gdx.gl`, `Gdx.graphics`,
     * `Gdx.app`). Nghĩa là hai surface libGDX cùng sống sẽ ghi đè lẫn nhau và cảnh sau sẽ
     * chiếm ngữ cảnh của cảnh trước.
     *
     * App này có hai chỗ dùng libGDX — hiệu ứng Linh Căn ở tab Tu Luyện và bản đồ 3D ở tab
     * Bản Đồ — nên cần một cái khoá để chắc chắn chỉ một cái được khởi tạo tại một thời điểm,
     * kể cả trong lúc chuyển tab khi hai composable có thể tồn tại chồng nhau một khung hình.
     */
    private val activeSurfaces = AtomicInteger(0)

    fun load() {
        if (isLoaded) return
        try {
            System.loadLibrary("gdx")
            isLoaded = true
            Log.d("LibGdxInitializer", "LibGDX native library loaded successfully!")
        } catch (e: UnsatisfiedLinkError) {
            Log.e("LibGdxInitializer", "Failed to load LibGDX native library: ${e.message}")
            isLoaded = false
        } catch (e: Exception) {
            Log.e("LibGdxInitializer", "Unexpected error loading LibGDX: ${e.message}")
            isLoaded = false
        }
    }

    /** Trả về true nếu surface này được phép khởi tạo. */
    fun claimSurface(): Boolean {
        val claimed = activeSurfaces.compareAndSet(0, 1)
        if (!claimed) {
            Log.w("LibGdxInitializer", "Đã có một surface libGDX đang hoạt động, bỏ qua surface mới.")
        }
        return claimed
    }

    fun releaseSurface() {
        activeSurfaces.set(0)
    }
}
