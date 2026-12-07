package com.sukisu.theme.lsposed.xposed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.View
import kotlin.math.abs

class GratingWallpaperView(context: Context) : View(context), SensorEventListener {
    private var altBitmap: Bitmap? = null
    private var altShader: BitmapShader? = null
    private var multiBitmaps: List<Bitmap> = emptyList()
    private var multiShaders: List<BitmapShader> = emptyList()

    private val shaderMatrix = Matrix()
    private val altPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    private var stripeWidthDp: Float = 4f
    private var gratingAlphaPercent: Int = 35
    private var angleDeg: Float = 0f
    private var tiltParallax: Boolean = true
    private var drawGratingOverlay: Boolean = false

    private var sensorManager: SensorManager? = null
    private var rotSensor: Sensor? = null
    private var isRotationVectorSensor = false
    private var sensorRegistered = false

    private var hasBaseline = false
    private var baseYaw = 0f
    private var basePitch = 0f
    private var baseRoll = 0f
    private var prevYaw = 0f
    private var accumulatedYawDeg = 0f
    private var effectiveTiltDeg = 0f
    private var smoothTiltX = 0f
    private var smoothTiltY = 0f
    private var lastPeriodPx = -1f
    private var lastAlpha = -1
    private var lastBeamWidth = -1f

    private var onTiltChanged: ((Float, Float) -> Unit)? = null

    fun setOnTiltChangedListener(listener: ((Float, Float) -> Unit)?) {
        onTiltChanged = listener
    }

    fun configure(
        drawGrating: Boolean,
        stripeWidthDp: Float,
        alphaPercent: Int,
        angleDeg: Float,
        tiltParallax: Boolean,
    ) {
        this.drawGratingOverlay = drawGrating
        this.stripeWidthDp = stripeWidthDp.coerceIn(2f, 20f)
        this.gratingAlphaPercent = alphaPercent.coerceIn(0, 90)
        this.angleDeg = angleDeg.coerceIn(-45f, 90f)
        this.tiltParallax = tiltParallax
        updateSensorRegistration()
        invalidate()
    }

    fun setAltBitmap(bitmap: Bitmap?) {
        altBitmap = bitmap
        altShader = bitmap?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        altPaint.shader = altShader
        updateAllShaderMatrices()
        invalidate()
    }

    fun setGratingBitmaps(bitmaps: List<Bitmap>) {
        multiBitmaps = bitmaps
        multiShaders = bitmaps.map { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        updateAllShaderMatrices()
        invalidate()
    }

    private fun applyCenterCropMatrix(bmp: Bitmap, shader: BitmapShader) {
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0f || vh <= 0f || bmp.width <= 0 || bmp.height <= 0) return
        val scale = maxOf(vw / bmp.width.toFloat(), vh / bmp.height.toFloat())
        val density = resources.displayMetrics.density
        val dx = (vw - bmp.width * scale) * 0.5f + (if (tiltParallax) smoothTiltX * 20f * density else 0f)
        val dy = (vh - bmp.height * scale) * 0.5f + (if (tiltParallax) smoothTiltY * 20f * density else 0f)
        shaderMatrix.reset()
        shaderMatrix.setScale(scale, scale)
        shaderMatrix.postTranslate(dx, dy)
        shader.setLocalMatrix(shaderMatrix)
    }

    private fun updateAllShaderMatrices() {
        val altBmp = altBitmap
        val altSh = altShader
        if (altBmp != null && altSh != null) {
            applyCenterCropMatrix(altBmp, altSh)
        }
        for (i in multiBitmaps.indices) {
            val bmp = multiBitmaps.getOrNull(i) ?: continue
            val sh = multiShaders.getOrNull(i) ?: continue
            applyCenterCropMatrix(bmp, sh)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateAllShaderMatrices()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        hasBaseline = false
        updateSensorRegistration()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        unregisterSensor()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateSensorRegistration()
    }

    private fun updateSensorRegistration() {
        val shouldListen = isAttachedToWindow && visibility == VISIBLE && tiltParallax
        if (shouldListen && !sensorRegistered) {
            val sm = sensorManager ?: (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.also {
                sensorManager = it
            } ?: return
            val s = rotSensor ?: run {
                val gameRot = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                val rot = gameRot ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                if (rot != null) {
                    isRotationVectorSensor = true
                    rot
                } else {
                    isRotationVectorSensor = false
                    sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                }
            }?.also { rotSensor = it } ?: return
            hasBaseline = false
            sensorRegistered = sm.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME)
        } else if (!shouldListen && sensorRegistered) {
            unregisterSensor()
        }
    }

    private fun unregisterSensor() {
        if (sensorRegistered) {
            runCatching { sensorManager?.unregisterListener(this) }
            sensorRegistered = false
        }
    }

    private fun wrapAngleDiff(a: Float, b: Float): Float {
        var d = a - b
        while (d > Math.PI.toFloat()) d -= (2.0 * Math.PI).toFloat()
        while (d < -Math.PI.toFloat()) d += (2.0 * Math.PI).toFloat()
        return d
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rawX: Float
        val rawY: Float
        if (isRotationVectorSensor) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientation)
            val yaw = orientation[0]
            val pitch = orientation[1]
            val roll = orientation[2]
            if (!hasBaseline) {
                baseYaw = yaw
                basePitch = pitch
                baseRoll = roll
                prevYaw = yaw
                accumulatedYawDeg = 0f
                hasBaseline = true
            }
            val stepYaw = wrapAngleDiff(yaw, prevYaw)
            prevYaw = yaw
            accumulatedYawDeg += Math.toDegrees(stepYaw.toDouble()).toFloat()

            val dYaw = wrapAngleDiff(yaw, baseYaw)
            val dPitch = wrapAngleDiff(pitch, basePitch)
            val dRoll = wrapAngleDiff(roll, baseRoll)
            baseYaw += dYaw * 0.010f
            basePitch += dPitch * 0.010f
            baseRoll += dRoll * 0.008f

            // iQOO/vivo OriginOS feel: combine left-right wrist roll + yaw rotation
            val rollDeg = Math.toDegrees(dRoll.toDouble()).toFloat() * 1.65f
            effectiveTiltDeg = effectiveTiltDeg * 0.78f + (rollDeg + accumulatedYawDeg * 0.65f) * 0.22f
            rawX = ((dRoll * 0.85f + dYaw * 0.45f) / 0.36f).coerceIn(-1f, 1f)
            rawY = (dPitch / 0.36f).coerceIn(-1f, 1f)
        } else {
            val gx = (event.values.getOrNull(0) ?: 0f) / 9.81f
            val gy = (event.values.getOrNull(1) ?: 0f) / 9.81f
            if (!hasBaseline) {
                baseYaw = gx
                basePitch = gy
                hasBaseline = true
            }
            val dx = gx - baseYaw
            val dy = gy - basePitch
            accumulatedYawDeg = dx * 95f
            effectiveTiltDeg = effectiveTiltDeg * 0.78f + accumulatedYawDeg * 0.22f
            baseYaw += dx * 0.010f
            basePitch += dy * 0.010f
            rawX = (dx / 0.34f).coerceIn(-1f, 1f)
            rawY = (dy / 0.34f).coerceIn(-1f, 1f)
        }

        val nextX = smoothTiltX * 0.78f + rawX * 0.22f
        val nextY = smoothTiltY * 0.78f + rawY * 0.22f
        if (abs(nextX - smoothTiltX) > 0.0015f || abs(nextY - smoothTiltY) > 0.0015f || drawGratingOverlay) {
            smoothTiltX = nextX
            smoothTiltY = nextY
            onTiltChanged?.invoke(smoothTiltX, smoothTiltY)
            if (drawGratingOverlay) {
                if (altBitmap != null || multiBitmaps.isNotEmpty()) updateAllShaderMatrices()
                invalidate()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!drawGratingOverlay) return
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 0f || vh <= 0f) return

        val density = resources.displayMetrics.density
        val stripePx = (stripeWidthDp * density).coerceAtLeast(3f)
        val periodPx = stripePx * 2f
        val phaseShift = if (tiltParallax) smoothTiltX * periodPx * 1.15f else 0f

        val diag = kotlin.math.hypot(vw, vh)
        val startX = -diag * 0.5f
        val endX = diag * 1.5f
        val topY = -diag * 0.5f
        val bottomY = diag * 1.5f

        val save = canvas.save()
        if (angleDeg != 0f) {
            canvas.rotate(angleDeg, vw * 0.5f, vh * 0.5f)
        }

        val count = multiShaders.size
        if (count >= 2) {
            // iQOO/vivo OriginOS lenticular: 130-degree total span, smoothstep crossfade + micro-parallax + optical prism sweep
            val stepDeg = 130f / count.toFloat()
            val wrappedDeg = ((effectiveTiltDeg % 130f) + 130f) % 130f
            val pos = wrappedDeg / stepDeg
            val idxA = pos.toInt() % count
            val idxB = (idxA + 1) % count
            val rawBlend = (pos - pos.toInt()).coerceIn(0f, 1f)
            val smoothBlend = rawBlend * rawBlend * (3f - 2f * rawBlend)
            val parallaxShift = 10f * density

            basePaint.shader = multiShaders[idxA]
            basePaint.alpha = 255
            canvas.save()
            canvas.translate(-parallaxShift * smoothBlend, 0f)
            canvas.drawRect(startX, topY, endX, bottomY, basePaint)
            canvas.restore()

            if (smoothBlend > 0.01f) {
                altPaint.shader = multiShaders[idxB]
                altPaint.alpha = (smoothBlend * 255f).toInt().coerceIn(0, 255)
                canvas.save()
                canvas.translate(parallaxShift * (1f - smoothBlend), 0f)
                canvas.drawRect(startX, topY, endX, bottomY, altPaint)
                canvas.restore()
            }
        } else if (count == 1) {
            basePaint.shader = multiShaders[0]
            basePaint.alpha = 255
            canvas.drawRect(startX, topY, endX, bottomY, basePaint)
        } else {
            val shader = altShader
            if (shader != null) {
                val tiltMix = if (tiltParallax) ((smoothTiltX + 1f) * 0.5f).coerceIn(0f, 1f) else 0.5f
                val smoothMix = tiltMix * tiltMix * (3f - 2f * tiltMix)
                altPaint.shader = shader
                altPaint.alpha = (smoothMix * 245f).toInt().coerceIn(0, 255)
                canvas.save()
                canvas.translate((1f - smoothMix) * 8f * density, 0f)
                canvas.drawRect(startX, topY, endX, bottomY, altPaint)
                canvas.restore()
            }
        }

        val lineAlpha = (gratingAlphaPercent.coerceIn(0, 90) * 255 / 100)
        if (lineAlpha > 0) {
            // Subtle iQOO/vivo micro-prism lenticular lines
            val finePeriodPx = (stripePx * 0.75f).coerceAtLeast(3f)
            val alphaChanged = lastAlpha != lineAlpha
            if (lastPeriodPx != finePeriodPx || alphaChanged) {
                lastPeriodPx = finePeriodPx
                lastAlpha = lineAlpha
                val highlight = Color.argb((lineAlpha * 0.28f).toInt(), 255, 255, 255)
                val shadow = Color.argb((lineAlpha * 0.22f).toInt(), 0, 0, 0)
                sheenPaint.shader = LinearGradient(
                    0f, 0f, finePeriodPx, 0f,
                    intArrayOf(shadow, Color.TRANSPARENT, highlight, Color.TRANSPARENT, shadow),
                    floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f),
                    Shader.TileMode.REPEAT,
                )
            }
            canvas.save()
            canvas.translate(phaseShift, 0f)
            canvas.drawRect(startX, topY, endX, bottomY, sheenPaint)
            canvas.restore()

            // Wide OriginOS optical specular light sweep gliding with tilt
            val beamW = (vw * 0.42f).coerceAtLeast(120f)
            if (lastBeamWidth != beamW || alphaChanged) {
                lastBeamWidth = beamW
                val beamAlpha = (lineAlpha * 0.38f).toInt().coerceIn(0, 96)
                beamPaint.shader = LinearGradient(
                    0f, 0f, beamW, 0f,
                    intArrayOf(Color.TRANSPARENT, Color.argb(beamAlpha, 255, 255, 255), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            val beamCenter = vw * 0.5f + smoothTiltX * vw * 0.55f
            canvas.save()
            canvas.translate(beamCenter - beamW * 0.5f, 0f)
            canvas.drawRect(0f, topY, beamW, bottomY, beamPaint)
            canvas.restore()
        }
        canvas.restoreToCount(save)
    }
}
