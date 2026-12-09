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
    private val nextToken = java.util.concurrent.atomic.AtomicLong(1L)
    private val activeToken = java.util.concurrent.atomic.AtomicLong(0L)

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

    /** Trả về token (> 0L) nếu surface này được phép khởi tạo; trả về 0L nếu đang có surface khác. */
    fun claimSurfaceToken(): Long {
        if (!activeSurfaces.compareAndSet(0, 1)) {
            Log.w("LibGdxInitializer", "Đã có một surface libGDX đang hoạt động, bỏ qua surface mới.")
            return 0L
        }
        val token = nextToken.getAndIncrement()
        activeToken.set(token)
        return token
    }

    /** Trả về true nếu surface này được phép khởi tạo. */
    fun claimSurface(): Boolean = claimSurfaceToken() != 0L

    fun releaseSurface(token: Long) {
        if (token != 0L && activeToken.compareAndSet(token, 0L)) {
            activeSurfaces.set(0)
        }
    }

    fun releaseSurface() {
        activeToken.set(0L)
        activeSurfaces.set(0)
    }
}
