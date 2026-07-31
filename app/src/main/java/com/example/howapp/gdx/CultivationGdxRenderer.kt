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
    private val particles = Array(90) { Particle() }
    private val shockwaves = FloatArray(3) { 0f }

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

        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE)

        viewport.apply()
        
        shapeRenderer.projectionMatrix = viewport.camera.combined
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled)
        
        val centerX = viewport.worldWidth / 2
        val centerY = viewport.worldHeight / 2
        
        // Render subtle central energy aura
        val corePulse = 1f + MathUtils.sin(time * 2f) * 0.08f
        val coreRadius = 50f * corePulse
        shapeRenderer.color = themeColor.cpy().apply { a = 0.12f }
        shapeRenderer.circle(centerX, centerY, coreRadius * 1.4f)
        shapeRenderer.color = themeColor.cpy().apply { a = 0.06f }
        shapeRenderer.circle(centerX, centerY, coreRadius)

        // Render particles with orbiting physics
        particles.forEach { p ->
            p.update(delta, isSyncing)
            val alpha = (p.alpha * (0.6f + MathUtils.sin(time * 4f + p.phase) * 0.4f)).coerceIn(0.05f, 0.95f)
            shapeRenderer.color = themeColor.cpy().apply { a = alpha }
            shapeRenderer.circle(centerX + p.x, centerY + p.y, p.size)

            // Inner trail line
            if (isSyncing) {
                shapeRenderer.color = Color.WHITE.cpy().apply { a = alpha * 0.5f }
                shapeRenderer.circle(centerX + p.x * 0.92f, centerY + p.y * 0.92f, p.size * 0.6f)
            }
        }
        
        // Dynamic expanding shockwaves during sync or active state
        if (isSyncing) {
            for (i in shockwaves.indices) {
                shockwaves[i] = (shockwaves[i] + delta * 180f) % 240f
                val swRadius = shockwaves[i]
                val swAlpha = ((240f - swRadius) / 240f * 0.4f).coerceIn(0f, 0.4f)
                shapeRenderer.color = themeColor.cpy().apply { a = swAlpha }
                shapeRenderer.circle(centerX, centerY, swRadius)
            }
        }
        
        shapeRenderer.end()

        // Render outer Qi ring lines using Line mode
        shapeRenderer.begin(ShapeRenderer.ShapeType.Line)
        Gdx.gl.glLineWidth(2f)
        val ringRotation = time * 25f
        shapeRenderer.color = themeColor.cpy().apply { a = 0.35f }
        shapeRenderer.arc(centerX, centerY, 130f, ringRotation, 240f)
        shapeRenderer.color = themeColor.cpy().apply { a = 0.2f }
        shapeRenderer.arc(centerX, centerY, 150f, -ringRotation * 1.2f, 180f)
        shapeRenderer.end()

        Gdx.gl.glDisable(GL20.GL_BLEND)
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
        var tiltRatio = 1f
        var phase = 0f

        init {
            reset()
        }

        fun reset() {
            angle = MathUtils.random(0f, MathUtils.PI2)
            orbitRadius = MathUtils.random(50f, 210f)
            tiltRatio = MathUtils.random(0.7f, 1.3f)
            x = MathUtils.cos(angle) * orbitRadius
            y = MathUtils.sin(angle) * orbitRadius * tiltRatio
            size = MathUtils.random(1.8f, 5.2f)
            alpha = MathUtils.random(0.2f, 0.85f)
            speed = MathUtils.random(0.5f, 2.2f)
            phase = MathUtils.random(0f, MathUtils.PI2)
        }

        fun update(delta: Float, isSyncing: Boolean) {
            val rotationSpeed = if (isSyncing) speed * 7f else speed
            angle += rotationSpeed * delta
            
            if (isSyncing) {
                orbitRadius -= 50f * delta
                if (orbitRadius < 10f) reset()
            }
            
            x = MathUtils.cos(angle) * orbitRadius
            y = MathUtils.sin(angle) * orbitRadius * tiltRatio
        }
    }
}

