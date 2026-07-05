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
    // Explicitly load native library before creating view on Java 17
    LibGdxInitializer.load()

    AndroidView(
        modifier = modifier,
        factory = { _ ->
            val bridge = object : AndroidFragmentApplication() {
                fun createView(): View {
                    return initializeForView(listener, config)
                }
            }
            bridge.createView()
        },
        update = { _ -> }
    )
    
    DisposableEffect(Unit) {
        onDispose {
            listener.dispose()
        }
    }
}
