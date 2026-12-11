package com.pawny.network

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.graphics.Paint
import android.graphics.Path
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
    private val sceneArt: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.ic_pawny_icon_foreground)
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
        contentDescription = "Full-screen animated PAWNY crowned pawn defeating the king chess artwork with liquid-glass ambience"
        setLayerType(LAYER_TYPE_HARDWARE, null)
        isClickable = false
        isFocusable = false
    }

    fun setMotionEnabled(enabled: Boolean) {
        motionEnabled = enabled
        if (enabled && animationsAllowed() && isAttachedToWindow && windowVisibility == VISIBLE) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (motionEnabled && animationsAllowed() && windowVisibility == VISIBLE && !animator.isStarted) animator.start()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE && motionEnabled && animationsAllowed()) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }


    private fun animationsAllowed(): Boolean =\n        android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()\n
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
        // The pawn artwork is now a low-contrast full-bleed scene behind every screen,
        // rather than a repeated thumbnail/topper inside the Home card.
        sceneArt?.let { art ->
            val scale = maxOf(w / art.width.toFloat(), h / art.height.toFloat())
            val drawW = art.width * scale
            val drawH = art.height * scale
            val dst = RectF((w - drawW) / 2f, (h - drawH) / 2f, (w + drawW) / 2f, (h + drawH) / 2f)
            paint.alpha = if (light) 62 else 150
            canvas.drawBitmap(art, null, dst, paint)
            paint.alpha = 255
        }
        // Scrim keeps text readable while allowing the chess artwork to remain visible.
        paint.shader = null
        paint.color = if (light) 0x88F4F7FD.toInt() else 0x75070914.toInt()
        paint.style = Paint.Style.FILL
        canvas.drawRect(0f, 0f, w, h, paint)

        val drift = phase * w * 0.22f
        val violetX = w * 0.18f + drift
        val lavenderX = w * 0.84f - drift * 0.55f
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            violetX, h * 0.22f, w * 0.78f,
            if (light) intArrayOf(0x3A7B55D6, 0x1A7B55D6, 0x007B55D6)
            else intArrayOf(0x6A8B5AE8, 0x3A4C2B8C, 0x00100A22),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = RadialGradient(
            lavenderX, h * 0.76f, w * 0.70f,
            if (light) intArrayOf(0x298B65C9, 0x138B65C9, 0x008B65C9)
            else intArrayOf(0x528C61D6, 0x2A5B3A9A, 0x00080E1B),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val alpha = if (light) 52 else 96
        paint.color = if (light) 0xFF7650B8.toInt() else 0xFFC6A7FF.toInt()
        paint.alpha = alpha
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = resources.displayMetrics.density
        val ringX = w * (0.50f + 0.035f * kotlin.math.sin(phase * Math.PI * 2).toFloat())
        val ringY = h * (0.34f + 0.025f * kotlin.math.cos(phase * Math.PI * 2).toFloat())
        canvas.drawCircle(ringX, ringY, w * 0.26f, paint)
        canvas.drawCircle(ringX, ringY, w * 0.34f, paint)

        // Broad, low-contrast liquid contours create the soft water-glass movement
        // without expensive blur filters or high-radius shadow effects.
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        val wave = kotlin.math.sin(phase * Math.PI * 2).toFloat()
        for (layer in 0..2) {
            val path = Path().apply {
                moveTo(-w * 0.12f, h * (0.28f + layer * 0.22f))
                cubicTo(
                    w * 0.18f, h * (0.17f + layer * 0.22f + wave * 0.025f),
                    w * 0.67f, h * (0.42f + layer * 0.17f - wave * 0.02f),
                    w * 1.12f, h * (0.27f + layer * 0.22f)
                )
            }
            paint.color = if (light) 0xFF8B6AD2.toInt() else 0xFFC6A7FF.toInt()
            paint.strokeWidth = resources.displayMetrics.density * (13f - layer * 3f)
            paint.alpha = if (light) 15 + layer * 5 else 22 + layer * 7
            canvas.drawPath(path, paint)
            paint.strokeWidth = resources.displayMetrics.density * 1.15f
            paint.alpha = if (light) 40 + layer * 8 else 58 + layer * 12
            canvas.drawPath(path, paint)
        }
        paint.style = Paint.Style.FILL
        val points = arrayOf(
            0.12f to 0.18f, 0.78f to 0.14f, 0.91f to 0.37f,
            0.20f to 0.68f, 0.72f to 0.82f, 0.42f to 0.91f
        )
        points.forEachIndexed { index, point ->
            val offset = (phase * 0.08f + index * 0.13f) % 0.12f
            val x = w * point.first
            val y = h * point.second - h * offset
            paint.alpha = if (light) 48 else 120
            canvas.drawCircle(x, y, resources.displayMetrics.density * (1.4f + index % 3), paint)
        }
        paint.alpha = 255
    }
}