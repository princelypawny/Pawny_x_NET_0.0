package com.pawny.network

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.cos
import kotlin.math.sin

/**
 * Original PAWNY Nexus core artwork: a geometric cyber-pawn inside animated energy rings.
 * This is app-owned vector artwork, not a copied anime character or third-party franchise asset.
 */
class NexusCoreView(context: Context) : View(context) {
    private val violet = 0xFF9D70FF.toInt()
    private val cyan = 0xFF4BE0CF.toInt()
    private val pale = 0xFFF5F6FF.toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    init { contentDescription = "Animated PAWNY cyber-pawn Nexus core" }

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2600L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val unit = (width.coerceAtMost(height) * 0.42f)
        val pulse = 0.94f + phase * 0.06f

        // Outer energy rings and orbital ticks.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f
        paint.color = violet
        paint.alpha = 110
        canvas.drawCircle(cx, cy, unit * 1.02f, paint)
        paint.color = cyan
        paint.alpha = 175
        canvas.drawCircle(cx, cy, unit * pulse * 0.84f, paint)
        paint.strokeWidth = 1f
        paint.alpha = 75
        canvas.drawCircle(cx, cy, unit * 0.68f, paint)

        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45.0) + phase * 18.0)
            val r1 = unit * 0.91f
            val r2 = unit * (if (i % 2 == 0) 1.02f else 0.97f)
            val x1 = cx + cos(angle).toFloat() * r1
            val y1 = cy + sin(angle).toFloat() * r1
            val x2 = cx + cos(angle).toFloat() * r2
            val y2 = cy + sin(angle).toFloat() * r2
            paint.color = if (i % 2 == 0) cyan else violet
            paint.alpha = 210
            canvas.drawLine(x1, y1, x2, y2, paint)
        }

        // Central original pawn crest.
        paint.style = Paint.Style.FILL
        paint.color = violet
        paint.alpha = 45
        canvas.drawCircle(cx, cy, unit * 0.53f, paint)

        paint.color = pale
        paint.alpha = 245
        canvas.drawCircle(cx, cy - unit * 0.25f, unit * 0.16f, paint)

        val crest = Path().apply {
            moveTo(cx - unit * 0.12f, cy - unit * 0.04f)
            lineTo(cx + unit * 0.12f, cy - unit * 0.04f)
            lineTo(cx + unit * 0.19f, cy + unit * 0.18f)
            lineTo(cx + unit * 0.37f, cy + unit * 0.36f)
            quadTo(cx, cy + unit * 0.48f, cx - unit * 0.37f, cy + unit * 0.36f)
            lineTo(cx - unit * 0.19f, cy + unit * 0.18f)
            close()
        }
        paint.color = cyan
        paint.alpha = 235
        canvas.drawPath(crest, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.2f
        paint.color = pale
        paint.alpha = 210
        canvas.drawPath(crest, paint)

        // Small side sparks.
        paint.style = Paint.Style.FILL
        for (i in 0 until 4) {
            val side = if (i % 2 == 0) -1f else 1f
            val y = cy + (i / 2 - 0.5f) * unit * 0.58f
            paint.color = if (i % 2 == 0) violet else cyan
            paint.alpha = 210
            canvas.drawCircle(cx + side * unit * 0.72f, y, unit * 0.025f, paint)
        }
    }
}
