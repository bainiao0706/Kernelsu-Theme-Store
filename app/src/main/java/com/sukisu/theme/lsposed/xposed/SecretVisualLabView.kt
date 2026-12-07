package com.sukisu.theme.lsposed.xposed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hidden 10-tap Easter Egg page: ambient & tap-triggered fireworks with the Theme Store icon.
 */
class SecretVisualLabView(
    context: Context,
    private val themeName: String,
    private val onClose: () -> Unit,
) : View(context) {

    private data class Shell(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var targetY: Float,
        val color: Int,
    )

    private data class Spark(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var life: Float,
        val maxLife: Float,
        var size: Float,
        val color: Int,
        var prevX: Float,
        var prevY: Float,
    )

    private val shells = mutableListOf<Shell>()
    private val sparks = mutableListOf<Spark>()
    private val bgPaint = Paint()
    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hudPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val closeRect = RectF()
    private val iconRect = RectF()
    private var startMs = SystemClock.uptimeMillis()
    private var lastFrameMs = startMs
    private var nextShellMs = startMs
    private var fps = 60

    private val palette = intArrayOf(
        0xFFFF4D6D.toInt(),
        0xFFFFBE0B.toInt(),
        0xFF00F5D4.toInt(),
        0xFF3A86FF.toInt(),
        0xFFFF70A6.toInt(),
        0xFF8338EC.toInt(),
        0xFF72EFDD.toInt(),
    )

    private val appIconBitmap: Bitmap? = runCatching {
        val modCtx = context.createPackageContext("com.sukisu.theme.lsposed", Context.CONTEXT_IGNORE_SECURITY)
        val size = (104f * context.resources.displayMetrics.density).toInt().coerceAtLeast(128)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val mipId = modCtx.resources.getIdentifier("ic_launcher", "mipmap", "com.sukisu.theme.lsposed")
        val drawable = if (mipId != 0) modCtx.resources.getDrawable(mipId, modCtx.theme) else null
        if (drawable != null) {
            drawable.setBounds(0, 0, size, size)
            drawable.draw(c)
            bmp
        } else {
            val bgId = modCtx.resources.getIdentifier("ic_launcher_background", "drawable", "com.sukisu.theme.lsposed")
            val fgId = modCtx.resources.getIdentifier("ic_launcher_foreground", "drawable", "com.sukisu.theme.lsposed")
            if (bgId != 0) {
                modCtx.resources.getDrawable(bgId, modCtx.theme)?.apply { setBounds(0, 0, size, size); draw(c) }
            }
            if (fgId != 0) {
                modCtx.resources.getDrawable(fgId, modCtx.theme)?.apply { setBounds(0, 0, size, size); draw(c) }
            }
            if (bgId != 0 || fgId != 0) bmp else null
        }
    }.getOrNull()

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (closeRect.contains(event.x, event.y)) {
                onClose()
                return true
            }
            explodeAt(event.x, event.y, big = true)
            return true
        }
        return true
    }

    private fun explodeAt(cx: Float, cy: Float, big: Boolean) {
        val d = resources.displayMetrics.density
        val count = if (big) 64 else 38
        val baseColor = palette[Random.nextInt(palette.size)]
        val ringColor = palette[Random.nextInt(palette.size)]
        for (i in 0 until count) {
            val angle = (i.toFloat() / count) * 6.28318f + (Random.nextFloat() - 0.5f) * 0.18f
            val speed = ((if (big) 140f else 90f) + Random.nextFloat() * (if (big) 240f else 170f)) * d
            val col = if (i % 3 == 0) ringColor else baseColor
            sparks.add(
                Spark(
                    x = cx,
                    y = cy,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    life = 0f,
                    maxLife = (0.85f + Random.nextFloat() * 0.65f),
                    size = (2.2f + Random.nextFloat() * 2.6f) * d,
                    color = col,
                    prevX = cx,
                    prevY = cy,
                )
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val d = resources.displayMetrics.density

        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameMs).coerceIn(1L, 50L)) / 1000f
        if (dt > 0f) fps = (fps * 0.9f + (1f / dt) * 0.1f).toInt().coerceIn(1, 144)
        lastFrameMs = now
        val t = (now - startMs) / 1000f

        // 1. Night sky gradient
        bgPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(0xFF050711.toInt(), 0xFF0B1024.toInt(), 0xFF140C28.toInt()),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // 2. Spawn ambient firework shells
        if (now >= nextShellMs && shells.size < 6) {
            nextShellMs = now + 450L + Random.nextLong(550L)
            val sx = w * (0.12f + Random.nextFloat() * 0.76f)
            val ty = h * (0.14f + Random.nextFloat() * 0.44f)
            shells.add(
                Shell(
                    x = sx,
                    y = h - 40f * d,
                    vx = (Random.nextFloat() - 0.5f) * 65f * d,
                    vy = -(480f + Random.nextFloat() * 220f) * d,
                    targetY = ty,
                    color = palette[Random.nextInt(palette.size)],
                )
            )
        }

        // 3. Update & draw rising shells
        val shellIt = shells.iterator()
        while (shellIt.hasNext()) {
            val sh = shellIt.next()
            sh.x += sh.vx * dt
            sh.y += sh.vy * dt
            sh.vy += 260f * d * dt
            sparkPaint.style = Paint.Style.FILL
            sparkPaint.color = sh.color
            sparkPaint.alpha = 235
            canvas.drawCircle(sh.x, sh.y, 3.2f * d, sparkPaint)
            if (sh.y <= sh.targetY || sh.vy >= -20f * d) {
                explodeAt(sh.x, sh.y, big = false)
                shellIt.remove()
            }
        }

        // 4. Update & draw firework sparks with glowing trails
        val spIt = sparks.iterator()
        while (spIt.hasNext()) {
            val sp = spIt.next()
            sp.life += dt
            if (sp.life >= sp.maxLife) {
                spIt.remove()
                continue
            }
            sp.prevX = sp.x
            sp.prevY = sp.y
            sp.vx *= (1f - 1.3f * dt).coerceAtLeast(0.85f)
            sp.vy = sp.vy * (1f - 1.3f * dt).coerceAtLeast(0.85f) + 190f * d * dt
            sp.x += sp.vx * dt
            sp.y += sp.vy * dt

            val fade = (1f - (sp.life / sp.maxLife)).coerceIn(0f, 1f)
            val alpha = (fade * 255f).toInt().coerceIn(0, 255)
            sparkPaint.style = Paint.Style.STROKE
            sparkPaint.strokeWidth = sp.size * (0.5f + 0.5f * fade)
            sparkPaint.color = sp.color
            sparkPaint.alpha = alpha
            canvas.drawLine(sp.prevX, sp.prevY, sp.x, sp.y, sparkPaint)

            sparkPaint.style = Paint.Style.FILL
            canvas.drawCircle(sp.x, sp.y, sp.size * 0.55f * fade, sparkPaint)
        }

        // 5. Center Theme Store Icon + "KernelSu Theme Store" title
        val cx = w * 0.5f
        val cy = h * 0.42f
        val iconSize = 96f * d
        val pulse = 1f + 0.04f * sin(t * 2.8f)

        glowPaint.shader = RadialGradient(
            cx, cy, iconSize * 1.15f * pulse,
            intArrayOf(Color.argb(120, 59, 130, 246), Color.argb(55, 236, 72, 153), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, iconSize * 1.15f * pulse, glowPaint)

        iconRect.set(cx - iconSize * 0.5f, cy - iconSize * 0.5f, cx + iconSize * 0.5f, cy + iconSize * 0.5f)
        // Draw exact Theme Store icon (KernelSU geometric mark + bottom-right blue puzzle corner)
        btnPaint.color = 0xFF121B2D.toInt()
        canvas.drawRoundRect(iconRect, 24f * d, 24f * d, btnPaint)
        canvas.save()
        canvas.translate(iconRect.left, iconRect.top)
        val sc = iconSize / 108f
        canvas.scale(sc, sc)
        // KernelSU geometric mark
        canvas.save()
        canvas.translate(-2f, -2f)
        canvas.scale(0.135f, 0.135f)
        sparkPaint.style = Paint.Style.STROKE
        sparkPaint.strokeWidth = 18f
        sparkPaint.color = Color.WHITE
        sparkPaint.alpha = 255
        canvas.drawRect(259f, 259f, 541f, 541f, sparkPaint)
        sparkPaint.style = Paint.Style.FILL
        canvas.drawRect(257f, 257f, 407f, 407f, sparkPaint)
        canvas.drawRect(393f, 393f, 543f, 543f, sparkPaint)
        canvas.restore()
        // Cutout halo + bottom-right puzzle piece
        val puzzlePath = androidx.core.graphics.PathParser.createPathFromPathData(
            "M 59,62 L 64.5,62 C 64.5,59.2 66.5,57.5 68.8,57.5 C 71.1,57.5 73.1,59.2 73.1,62 L 77,62 C 78.6,62 79.8,63.2 79.8,64.8 L 79.8,69 C 82.4,69 84,70.9 84,73.1 C 84,75.3 82.4,77.2 79.8,77.2 L 79.8,79 C 79.8,80.6 78.6,81.8 77,81.8 L 59,81.8 C 57.4,81.8 56.2,80.6 56.2,79 L 56.2,64.8 C 56.2,63.2 57.4,62 59,62 Z"
        )
        sparkPaint.style = Paint.Style.STROKE
        sparkPaint.strokeWidth = 3.2f
        sparkPaint.color = 0xFF121B2D.toInt()
        canvas.drawPath(puzzlePath, sparkPaint)
        sparkPaint.style = Paint.Style.FILL
        sparkPaint.color = 0xFF5B8DEF.toInt()
        canvas.drawPath(puzzlePath, sparkPaint)
        canvas.restore()

        hudPaint.textAlign = Paint.Align.CENTER
        hudPaint.typeface = Typeface.DEFAULT_BOLD
        hudPaint.color = Color.WHITE
        hudPaint.textSize = 22f * d
        canvas.drawText("KernelSu Theme Store", cx, cy + iconSize * 0.5f + 36f * d, hudPaint)

        hudPaint.typeface = Typeface.DEFAULT
        hudPaint.textSize = 12f * d
        hudPaint.color = Color.argb(200, 191, 219, 254)
        canvas.drawText("点击屏幕任意位置绽放烟花", cx, cy + iconSize * 0.5f + 60f * d, hudPaint)

        // 6. Telemetry HUD & Close button
        val pad = 20f * d
        val hudTop = h - 130f * d
        btnPaint.color = Color.argb(145, 14, 20, 38)
        canvas.drawRoundRect(pad, hudTop, w - pad, h - 22f * d, 20f * d, 20f * d, btnPaint)

        hudPaint.textAlign = Paint.Align.LEFT
        hudPaint.typeface = Typeface.MONOSPACE
        hudPaint.textSize = 12f * d
        hudPaint.color = 0xFF7DD3FC.toInt()
        canvas.drawText("THEME: ${themeName.ifBlank { "Custom" }}  |  FPS: $fps", pad + 18f * d, hudTop + 30f * d, hudPaint)
        hudPaint.color = 0xFFE2E8F0.toInt()
        canvas.drawText("SDK ${Build.VERSION.SDK_INT} · ${Build.MODEL}", pad + 18f * d, hudTop + 54f * d, hudPaint)
        hudPaint.color = 0xFFCBD5E1.toInt()
        canvas.drawText("KERNEL: ${System.getProperty("os.version") ?: "Linux"}", pad + 18f * d, hudTop + 78f * d, hudPaint)

        val bw = 96f * d
        val bh = 38f * d
        closeRect.set(w - pad - bw - 14f * d, hudTop + 34f * d, w - pad - 14f * d, hudTop + 34f * d + bh)
        btnPaint.color = Color.argb(210, 239, 68, 68)
        canvas.drawRoundRect(closeRect, 19f * d, 19f * d, btnPaint)
        hudPaint.textAlign = Paint.Align.CENTER
        hudPaint.typeface = Typeface.DEFAULT_BOLD
        hudPaint.color = Color.WHITE
        hudPaint.textSize = 13f * d
        canvas.drawText("退出页面", closeRect.centerX(), closeRect.centerY() + 5f * d, hudPaint)

        postInvalidateOnAnimation()
    }
}
