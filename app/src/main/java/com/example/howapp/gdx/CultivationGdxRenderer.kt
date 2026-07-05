package com.example.howapp.gdx

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.badlogic.gdx.utils.viewport.Viewport

class CultivationGdxRenderer(
    var level: Int = 1,
    var isSyncing: Boolean = false,
    var themeColor: Color = Color.GOLD
) : ApplicationListener {

    private lateinit var shapeRenderer: ShapeRenderer
    private lateinit var viewport: Viewport
    
    private var time = 0f
    private val particles = Array(60) { Particle() }

    override fun create() {
        shapeRenderer = ShapeRenderer()
        viewport = ScreenViewport()
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
    }

    override fun render() {
        val delta = Gdx.graphics.deltaTime
        time += delta

        // Transparent background
        Gdx.gl.glClearColor(0f, 0f, 0f, 0f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        viewport.apply()
        
        shapeRenderer.projectionMatrix = viewport.camera.combined
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled)
        
        val centerX = viewport.worldWidth / 2
        val centerY = viewport.worldHeight / 2
        
        // Render particles
        particles.forEach { p ->
            p.update(delta, isSyncing)
            shapeRenderer.color = themeColor.cpy().apply { a = p.alpha }
            shapeRenderer.circle(centerX + p.x, centerY + p.y, p.size)
        }
        
        // Pulse effect during sync
        if (isSyncing) {
            shapeRenderer.color = themeColor.cpy().apply { a = 0.2f + MathUtils.sin(time * 12f) * 0.15f }
            shapeRenderer.circle(centerX, centerY, 130f * 1.3f)
        }
        
        shapeRenderer.end()
    }

    override fun pause() {}
    override fun resume() {}
    override fun dispose() {
        if (::shapeRenderer.isInitialized) shapeRenderer.dispose()
    }

    private class Particle {
        var x = 0f
        var y = 0f
        var size = 0f
        var alpha = 0f
        var angle = 0f
        var speed = 0f
        var orbitRadius = 0f

        init {
            reset()
        }

        fun reset() {
            angle = MathUtils.random(0f, MathUtils.PI2)
            orbitRadius = MathUtils.random(60f, 220f)
            x = MathUtils.cos(angle) * orbitRadius
            y = MathUtils.sin(angle) * orbitRadius
            size = MathUtils.random(1.5f, 4.5f)
            alpha = MathUtils.random(0.1f, 0.7f)
            speed = MathUtils.random(0.4f, 1.8f)
        }

        fun update(delta: Float, isSyncing: Boolean) {
            val rotationSpeed = if (isSyncing) speed * 6f else speed
            angle += rotationSpeed * delta
            
            if (isSyncing) {
                orbitRadius -= 40f * delta
                if (orbitRadius < 15f) reset()
            }
            
            x = MathUtils.cos(angle) * orbitRadius
            y = MathUtils.sin(angle) * orbitRadius
        }
    }
}
