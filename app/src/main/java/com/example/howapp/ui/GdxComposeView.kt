package com.example.howapp.ui

import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.backends.android.AndroidFragmentApplication
import com.example.howapp.gdx.LibGdxInitializer

class GdxHostFragment : AndroidFragmentApplication() {
    var gdxListener: ApplicationListener? = null
    var gdxConfig: AndroidApplicationConfiguration? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val l = gdxListener ?: return null
        val c = gdxConfig ?: AndroidApplicationConfiguration()
        return initializeForView(l, c)
    }

    override fun createFiles(): com.badlogic.gdx.backends.android.AndroidFiles {
        val ctx = (context as? ContextWrapper) ?: ContextWrapper(requireContext())
        return com.badlogic.gdx.backends.android.DefaultAndroidFiles(ctx.assets, ctx, true)
    }

    private fun unblockGraphicsPause() {
        val g = try { graphics } catch (_: Throwable) { null } ?: return
        try {
            var clazz: Class<*>? = g.javaClass
            var pauseField: java.lang.reflect.Field? = null
            var synchField: java.lang.reflect.Field? = null

            while (clazz != null && clazz != Any::class.java) {
                if (pauseField == null) {
                    try {
                        pauseField = clazz.getDeclaredField("pause").apply { isAccessible = true }
                    } catch (_: Throwable) {}
                }
                if (synchField == null) {
                    try {
                        synchField = clazz.getDeclaredField("synch").apply { isAccessible = true }
                    } catch (_: Throwable) {}
                }
                clazz = clazz.superclass
            }

            if (synchField != null && pauseField != null) {
                val synchObj = synchField.get(g)
                if (synchObj != null) {
                    synchronized(synchObj) {
                        pauseField.setBoolean(g, false)
                        (synchObj as java.lang.Object).notifyAll()
                    }
                }
            }
        } catch (t: Throwable) {
            // Ignore reflection issues during pause
        }
    }

    private fun runWithPauseUnblocker(block: () -> Unit) {
        val active = java.util.concurrent.atomic.AtomicBoolean(true)
        val unblocker = Thread {
            var attempts = 0
            while (active.get() && attempts < 50) {
                try {
                    Thread.sleep(15)
                    unblockGraphicsPause()
                } catch (_: Throwable) {}
                attempts++
            }
        }
        unblocker.isDaemon = true
        unblocker.start()

        try {
            try {
                graphics?.requestRendering()
            } catch (_: Throwable) {}
            block()
        } catch (t: Throwable) {
            Log.w("GdxHostFragment", "Error executing lifecycle block", t)
        } finally {
            active.set(false)
            unblockGraphicsPause()
        }
    }

    override fun onPause() {
        runWithPauseUnblocker { super.onPause() }
    }

    override fun onStop() {
        runWithPauseUnblocker { super.onStop() }
    }

    override fun onDestroyView() {
        runWithPauseUnblocker { super.onDestroyView() }
    }

    override fun onDestroy() {
        runWithPauseUnblocker { super.onDestroy() }
    }
}

private fun Context.findFragmentActivity(): FragmentActivity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is FragmentActivity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun GdxComposeView(
    listener: ApplicationListener,
    modifier: Modifier = Modifier,
    config: AndroidApplicationConfiguration = remember {
        AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            a = 8
            r = 8
            g = 8
            b = 8
        }
    }
) {
    LibGdxInitializer.load()

    if (!LibGdxInitializer.isLoaded) {
        Log.w("GdxComposeView", "LibGDX not loaded, skipping GDX view.")
        return
    }

    // Chỉ một surface libGDX được sống tại một thời điểm (xem LibGdxInitializer).
    val claimed = remember { LibGdxInitializer.claimSurface() }
    DisposableEffect(Unit) {
        onDispose { if (claimed) LibGdxInitializer.releaseSurface() }
    }
    if (!claimed) return

    val hostContext = LocalContext.current
    val fragmentActivity = remember(hostContext) { hostContext.findFragmentActivity() }

    if (fragmentActivity == null) {
        Log.e("GdxComposeView", "Host context is not a FragmentActivity, cannot initialize GDX view.")
        return
    }

    val viewId = remember { View.generateViewId() }
    var containerView by remember { mutableStateOf<FrameLayout?>(null) }

    AndroidView<FrameLayout>(
        modifier = modifier,
        factory = { ctx ->
            FrameLayout(ctx).apply {
                id = viewId
                containerView = this
            }
        },
        update = { view ->
            if (containerView !== view) {
                containerView = view
            }
        }
    )

    DisposableEffect(fragmentActivity, listener, containerView) {
        val container = containerView ?: return@DisposableEffect onDispose {}
        val fragmentManager = fragmentActivity.supportFragmentManager
        val fragment = GdxHostFragment().apply {
            this.gdxListener = listener
            this.gdxConfig = config
        }
        var disposed = false

        // Trì hoãn gắn Fragment chứa GLSurfaceView sang frame tiếp theo sau khi window sync
        // ban đầu hoàn tất, tránh lỗi SurfaceSyncGroup timeout 1000ms khi khởi động Activity.
        container.post {
            if (disposed || !container.isAttachedToWindow || fragmentManager.isDestroyed || fragmentManager.isStateSaved) {
                return@post
            }
            try {
                fragmentManager.beginTransaction()
                    .replace(viewId, fragment, "GdxFragment_$viewId")
                    .commitNowAllowingStateLoss()
            } catch (e: Throwable) {
                Log.e("GdxComposeView", "Failed to add GdxHostFragment", e)
            }
        }

        onDispose {
            disposed = true
            if (fragment.isAdded && !fragmentManager.isDestroyed) {
                try {
                    fragmentManager.beginTransaction()
                        .remove(fragment)
                        .commitAllowingStateLoss()
                } catch (t: Throwable) {
                    Log.w("GdxComposeView", "Error removing GdxHostFragment", t)
                }
            }
        }
    }
}






