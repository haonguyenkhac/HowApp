package com.example.howapp.ui

import android.content.Context
import android.util.Log
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.backends.android.AndroidFragmentApplication
import com.badlogic.gdx.backends.android.AndroidInput
import com.example.howapp.gdx.LibGdxInitializer

@Composable
fun GdxComposeView(
    listener: ApplicationListener,
    modifier: Modifier = Modifier,
    config: AndroidApplicationConfiguration = AndroidApplicationConfiguration().apply {
        useAccelerometer = false
        useCompass = false
        a = 8
        r = 8
        g = 8
        b = 8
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

    var activeBridge: AndroidFragmentApplication? = remember { null }

    AndroidView(
        modifier = modifier,
        factory = { hostContext ->
            try {
                val bridge = object : AndroidFragmentApplication() {
                    override fun getContext(): Context {
                        return hostContext
                    }

                    override fun createInput(
                        activity: com.badlogic.gdx.Application?,
                        context: Context?,
                        view: Any?,
                        config: AndroidApplicationConfiguration?
                    ): AndroidInput {
                        val safeContext = context ?: hostContext
                        return super.createInput(activity, safeContext, view, config)
                    }

                    fun createView(): View {
                        return initializeForView(listener, config)
                    }
                }
                val view = bridge.createView()
                activeBridge = bridge
                view
            } catch (e: Throwable) {
                Log.e("GdxComposeView", "Failed to create GDX view", e)
                View(hostContext)
            }
        },
        update = { _ -> }
    )

    DisposableEffect(Unit) {
        onDispose {
            try {
                activeBridge?.let { bridge ->
                    try {
                        bridge.onPause()
                    } catch (t: Throwable) {
                        Log.w("GdxComposeView", "Error in bridge.onPause()", t)
                    }
                    try {
                        bridge.onDestroy()
                    } catch (t: Throwable) {
                        Log.w("GdxComposeView", "Error in bridge.onDestroy()", t)
                    }
                }
            } catch (e: Throwable) {
                Log.e("GdxComposeView", "Error disposing GDX bridge", e)
            }
        }
    }
}


