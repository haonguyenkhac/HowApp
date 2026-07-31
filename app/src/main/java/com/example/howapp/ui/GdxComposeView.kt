package com.example.howapp.ui

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.backends.android.AndroidFragmentApplication
import com.example.howapp.gdx.LibGdxInitializer
import android.util.Log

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

    AndroidView(
        modifier = modifier,
        factory = { context ->
            try {
                val bridge = object : AndroidFragmentApplication() {
                    fun createView(): View {
                        return initializeForView(listener, config)
                    }
                }
                bridge.createView()
            } catch (e: Throwable) {
                Log.e("GdxComposeView", "Failed to create GDX view", e)
                View(context)
            }
        },
        update = { _ -> }
    )

    DisposableEffect(Unit) {
        onDispose {
            try {
                listener.dispose()
            } catch (e: Throwable) {
                Log.e("GdxComposeView", "Error disposing GDX listener", e)
            }
        }
    }
}
