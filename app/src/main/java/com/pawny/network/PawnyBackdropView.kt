package com.pawny.network

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * Low-cost animated ambient layer. It pauses whenever the Activity is not visible
 * and follows the shared motion toggle to avoid unnecessary battery use.
 */
class PawnyBackdropView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var motionEnabled = true
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 9000L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.RESTART
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        contentDescription = "Subtle animated PAWNY violet and cyan network aura background"
        setLayerType(LAYER_TYPE_HARDWARE, null)
        isClickable = false
        isFocusable = false
    }

    fun setMotionEnabled(enabled: Boolean) {
        motionEnabled = enabled
        if (enabled && isAttachedToWindow && windowVisibility == VISIBLE) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (motionEnabled && windowVisibility == VISIBLE && !animator.isStarted) animator.start()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && motionEnabled) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val light = when (context.getSharedPreferences("pawny_appearance", Context.MODE_PRIVATE).getString("theme", "dark")) {
            "light" -> true
            "system" -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES
            else -> false
        }
        canvas.drawColor(if (light) 0xFFF4F7FD.toInt() else 0xFF070914.toInt())

        val drift = phase * w * 0.22f
        val violetX = w * 0.18f + drift
        val cyanX = w * 0.84f - drift * 0.55f
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            violetX, h * 0.22f, w * 0.78f,
            if (light) intArrayOf(0x287B55D6, 0x107B55D6, 0x007B55D6)
            else intArrayOf(0x4C713BCB, 0x263B216F, 0x00100A22),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = RadialGradient(
            cyanX, h * 0.76f, w * 0.70f,
            if (light) intArrayOf(0x1C20A99D, 0x0A20A99D, 0x0020A99D)
            else intArrayOf(0x3A126F82, 0x1A126F82, 0x00080E1B),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val alpha = if (light) 36 else 68
        paint.color = if (light) 0xFF6543A6.toInt() else 0xFF9D70FF.toInt()
        paint.alpha = alpha
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = resources.displayMetrics.density
        val ringX = w * (0.50f + 0.035f * kotlin.math.sin(phase * Math.PI * 2).toFloat())
        val ringY = h * (0.34f + 0.025f * kotlin.math.cos(phase * Math.PI * 2).toFloat())
        canvas.drawCircle(ringX, ringY, w * 0.26f, paint)
        canvas.drawCircle(ringX, ringY, w * 0.34f, paint)
        paint.style = Paint.Style.FILL
        val points = arrayOf(
            0.12f to 0.18f, 0.78f to 0.14f, 0.91f to 0.37f,
            0.20f to 0.68f, 0.72f to 0.82f, 0.42f to 0.91f
        )
        points.forEachIndexed { index, point ->
            val offset = (phase * 0.08f + index * 0.13f) % 0.12f
            val x = w * point.first
            val y = h * point.second - h * offset
            paint.alpha = if (light) 34 else 92
            canvas.drawCircle(x, y, resources.displayMetrics.density * (1.4f + index % 3), paint)
        }
        paint.alpha = 255
    }
}