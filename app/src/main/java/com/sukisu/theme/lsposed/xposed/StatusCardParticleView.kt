package com.sukisu.theme.lsposed.xposed

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-screen animated particle overlay (Sakura blossoms / Snowflakes) with no clip mask.
 */
class StatusCardParticleView(context: Context) : View(context) {

    private data class Particle(
        var x: Float,
        var y: Float,
        var speedY: Float,
        var driftAmp: Float,
        var phase: Float,
        var phaseSpeed: Float,
        var size: Float,
        var angle: Float,
        var rotSpeed: Float,
        var alpha: Int,
        var variant: Int,
    )

    private var mode: Int = 0 // 0 = off, 1 = sakura, 2 = snow
    private var densityPercent: Int = 50
    private var speedPercent: Int = 100
    private var sizePercent: Int = 100
    private val particles = mutableListOf<Particle>()
    private val rand = Random(System.currentTimeMillis())
    private var lastTickNs: Long = 0L

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val petalPath = Path()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun configure(mode: Int, densityPercent: Int, speedPercent: Int = 100, sizePercent: Int = 100) {
        val clampedDensity = densityPercent.coerceIn(10, 100)
        val clampedSpeed = speedPercent.coerceIn(25, 250)
        val clampedSize = sizePercent.coerceIn(50, 200)
        val changed = this.mode != mode ||
            this.densityPercent != clampedDensity ||
            this.speedPercent != clampedSpeed ||
            this.sizePercent != clampedSize
        this.mode = mode
        this.densityPercent = clampedDensity
        this.speedPercent = clampedSpeed
        this.sizePercent = clampedSize
        if (mode <= 0) {
            particles.clear()
            visibility = GONE
            return
        }
        visibility = VISIBLE
        if (changed || particles.isEmpty()) {
            rebuildParticles()
        }
        postInvalidateOnAnimation()
    }

    private fun screenSize(): Pair<Float, Float> {
        val dm = resources.displayMetrics
        val vw = width.toFloat().takeIf { it > 10f } ?: dm.widthPixels.toFloat()
        val vh = height.toFloat().takeIf { it > 10f } ?: dm.heightPixels.toFloat()
        return vw to vh
    }

    private fun rebuildParticles() {
        particles.clear()
        val (w, h) = screenSize()
        val count = ((10 + (densityPercent * 80 / 100))).coerceIn(10, 90)
        val d = resources.displayMetrics.density
        repeat(count) {
            particles.add(spawnParticle(w, h, d, randomY = true))
        }
    }

    private fun spawnParticle(w: Float, h: Float, d: Float, randomY: Boolean): Particle {
        val sizeMul = sizePercent / 100f
        val baseSize = if (mode == 1) {
            (5.5f + rand.nextFloat() * 7.0f) * d
        } else {
            (3.5f + rand.nextFloat() * 5.8f) * d
        }
        val size = baseSize * sizeMul
        return Particle(
            x = rand.nextFloat() * w,
            y = if (randomY) rand.nextFloat() * h else -size * 2f,
            speedY = (32f + rand.nextFloat() * 55f) * d,
            driftAmp = (12f + rand.nextFloat() * 24f) * d,
            phase = rand.nextFloat() * 6.28f,
            phaseSpeed = 1.0f + rand.nextFloat() * 1.6f,
            size = size,
            angle = rand.nextFloat() * 360f,
            rotSpeed = (rand.nextFloat() - 0.5f) * 90f,
            alpha = (140 + rand.nextInt(110)).coerceIn(120, 250),
            variant = rand.nextInt(3),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (mode <= 0 || visibility != VISIBLE) return
        val (w, h) = screenSize()
        if (w <= 0f || h <= 0f) return
        if (particles.isEmpty()) rebuildParticles()

        val now = System.nanoTime()
        val dt = if (lastTickNs == 0L) 0.016f else ((now - lastTickNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastTickNs = now
        val d = resources.displayMetrics.density
        val speedMul = speedPercent / 100f

        for (i in particles.indices) {
            val p = particles[i]
            p.y += p.speedY * speedMul * dt
            p.phase += p.phaseSpeed * speedMul * dt
            p.angle = (p.angle + p.rotSpeed * speedMul * dt) % 360f
            val drawX = p.x + sin(p.phase) * p.driftAmp
            if (p.y > h + p.size * 2f) {
                particles[i] = spawnParticle(w, h, d, randomY = false)
                continue
            }
            if (mode == 1) {
                drawSakuraPetal(canvas, drawX, p.y, p)
            } else {
                drawSnowflake(canvas, drawX, p.y, p)
            }
        }
        postInvalidateOnAnimation()
    }

    private fun drawSakuraPetal(canvas: Canvas, cx: Float, cy: Float, p: Particle) {
        val color = when (p.variant) {
            0 -> Color.argb(p.alpha, 255, 183, 197)
            1 -> Color.argb(p.alpha, 255, 158, 181)
            else -> Color.argb(p.alpha, 255, 222, 232)
        }
        paint.style = Paint.Style.FILL
        paint.color = color
        val s = p.size
        val tumble = (0.45f + 0.55f * kotlin.math.abs(cos(p.phase * 0.8f)))
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(p.angle)
        canvas.scale(1f, tumble)
        petalPath.reset()
        petalPath.moveTo(0f, -s * 0.7f)
        petalPath.cubicTo(s * 0.65f, -s * 0.45f, s * 0.6f, s * 0.35f, 0f, s * 0.75f)
        petalPath.cubicTo(-s * 0.6f, s * 0.35f, -s * 0.65f, -s * 0.45f, 0f, -s * 0.7f)
        petalPath.close()
        canvas.drawPath(petalPath, paint)
        canvas.restore()
    }

    private fun drawSnowflake(canvas: Canvas, cx: Float, cy: Float, p: Particle) {
        paint.color = Color.argb(p.alpha, 255, 255, 255)
        if (p.variant == 2) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(cx, cy, p.size * 0.42f, paint)
            return
        }
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = (p.size * 0.16f).coerceAtLeast(1.4f)
        val r = p.size * 0.75f
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(p.angle)
        for (k in 0 until 6) {
            canvas.save()
            canvas.rotate(k * 60f)
            canvas.drawLine(0f, 0f, 0f, -r, paint)
            val b = r * 0.35f
            canvas.drawLine(0f, -r * 0.55f, -b * 0.65f, -r * 0.82f, paint)
            canvas.drawLine(0f, -r * 0.55f, b * 0.65f, -r * 0.82f, paint)
            canvas.restore()
        }
        canvas.restore()
    }
}
