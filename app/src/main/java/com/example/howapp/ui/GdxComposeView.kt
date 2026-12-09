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
    private var hasInitializedSurface = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val l = gdxListener
        if (l == null) {
            hasInitializedSurface = false
            return View(inflater.context)
        }
        val c = gdxConfig ?: AndroidApplicationConfiguration()
        return try {
            val view = initializeForView(l, c)
            hasInitializedSurface = view != null
            view ?: View(inflater.context)
        } catch (t: Throwable) {
            Log.e("GdxHostFragment", "Failed to initialize LibGDX view", t)
            hasInitializedSurface = false
            View(inflater.context)
        }
    }

    override fun createFiles(): com.badlogic.gdx.backends.android.AndroidFiles {
        val baseCtx = context ?: activity
        val ctx = (baseCtx as? ContextWrapper) ?: ContextWrapper(baseCtx)
        return com.badlogic.gdx.backends.android.DefaultAndroidFiles(ctx.assets, ctx, true)
    }

    private fun unblockGraphicsPause() {
        val g = try { graphics } catch (_: Throwable) { null } ?: return
        try {
            var clazz: Class<*>? = g.javaClass
            var pauseField: java.lang.reflect.Field? = null
            var destroyField: java.lang.reflect.Field? = null
            var resumeField: java.lang.reflect.Field? = null
            var synchField: java.lang.reflect.Field? = null

            while (clazz != null && clazz != Any::class.java) {
                if (pauseField == null) {
                    try { pauseField = clazz.getDeclaredField("pause").apply { isAccessible = true } } catch (_: Throwable) {}
                }
                if (destroyField == null) {
                    try { destroyField = clazz.getDeclaredField("destroy").apply { isAccessible = true } } catch (_: Throwable) {}
                }
                if (resumeField == null) {
                    try { resumeField = clazz.getDeclaredField("resume").apply { isAccessible = true } } catch (_: Throwable) {}
                }
                if (synchField == null) {
                    try { synchField = clazz.getDeclaredField("synch").apply { isAccessible = true } } catch (_: Throwable) {}
                }
                clazz = clazz.superclass
            }

            if (synchField != null) {
                val synchObj = synchField.get(g)
                if (synchObj != null) {
                    synchronized(synchObj) {
                        pauseField?.setBoolean(g, false)
                        destroyField?.setBoolean(g, false)
                        resumeField?.setBoolean(g, false)
                        @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
                        (synchObj as java.lang.Object).notifyAll()
                    }
                }
            }
        } catch (_: Throwable) {
            // Ignore reflection issues during teardown
        }
    }

    private fun runWithPauseUnblocker(block: () -> Unit) {
        if (!hasInitializedSurface) {
            try {
                block()
            } catch (t: Throwable) {
                Log.w("GdxHostFragment", "Error executing uninitialized lifecycle block", t)
            }
            return
        }

        val active = java.util.concurrent.atomic.AtomicBoolean(true)
        val unblocker = Thread {
            var attempts = 0
            while (active.get() && attempts < 200) {
                try {
                    Thread.sleep(20)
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

    override fun onResume() {
        if (!hasInitializedSurface) {
            try {
                super.onResume()
            } catch (t: Throwable) {
                Log.w("GdxHostFragment", "Skipping onResume on uninitialized GdxHostFragment", t)
            }
            return
        }
        try {
            super.onResume()
        } catch (t: Throwable) {
            Log.w("GdxHostFragment", "Error in onResume", t)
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
        hasInitializedSurface = false
    }

    override fun onDestroy() {
        runWithPauseUnblocker { super.onDestroy() }
        hasInitializedSurface = false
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
    val surfaceToken = remember { LibGdxInitializer.claimSurfaceToken() }
    if (surfaceToken == 0L) {
        DisposableEffect(Unit) { onDispose {} }
        return
    }

    val hostContext = LocalContext.current
    val fragmentActivity = remember(hostContext) { hostContext.findFragmentActivity() }

    if (fragmentActivity == null) {
        Log.e("GdxComposeView", "Host context is not a FragmentActivity, cannot initialize GDX view.")
        DisposableEffect(Unit) {
            onDispose { LibGdxInitializer.releaseSurface(surfaceToken) }
        }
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
        val container = containerView ?: return@DisposableEffect onDispose {
            LibGdxInitializer.releaseSurface(surfaceToken)
        }
        val fragmentManager = fragmentActivity.supportFragmentManager
        val fragment = GdxHostFragment().apply {
            this.gdxListener = listener
            this.gdxConfig = config
        }
        var disposed = false

        val attachRunnable = Runnable {
            if (disposed || !container.isAttachedToWindow || fragmentManager.isDestroyed || fragmentManager.isStateSaved) {
                return@Runnable
            }
            try {
                fragmentManager.beginTransaction()
                    .replace(viewId, fragment, "GdxFragment_$viewId")
                    .commitNowAllowingStateLoss()
            } catch (e: Throwable) {
                Log.e("GdxComposeView", "Failed to add GdxHostFragment", e)
            }
        }

        // Trì hoãn gắn Fragment chứa GLSurfaceView sang frame tiếp theo sau khi window sync
        // ban đầu hoàn tất, tránh lỗi SurfaceSyncGroup timeout 1000ms khi khởi động Activity.
        container.post(attachRunnable)

        onDispose {
            disposed = true
            container.removeCallbacks(attachRunnable)
            if (fragment.isAdded && !fragmentManager.isDestroyed) {
                try {
                    val tx = fragmentManager.beginTransaction().remove(fragment)
                    if (!fragmentManager.isStateSaved) {
                        tx.commitNowAllowingStateLoss()
                    } else {
                        tx.commitAllowingStateLoss()
                    }
                } catch (t: Throwable) {
                    Log.w("GdxHostFragment", "Error removing GdxHostFragment", t)
                }
            }
            LibGdxInitializer.releaseSurface(surfaceToken)
        }
    }
}






