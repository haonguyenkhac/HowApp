package com.example.howapp.gdx

import android.util.Log

object LibGdxInitializer {
    var isLoaded = false
        private set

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
}
