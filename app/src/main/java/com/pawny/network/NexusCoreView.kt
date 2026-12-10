package com.pawny.network

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator

/** Pawn above glass; higher chess pieces below represent its possible futures. */
class NexusCoreView(context: Context) : View(context) {
    private val violet = 0xFFAD82FF.toInt()
    private val cyan = 0xFF65E8E0.toInt()
    private val pale = 0xFFF7F3FF.toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f

    init { contentDescription = "A pawn on a glass chessboard reflected as queen, rook, bishop and knight" }

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3200L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!animator.isStarted) animator.start() }
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val boardY = h * 0.57f

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = violet
        paint.alpha = 165
        canvas.drawRoundRect(w * .06f, boardY - 6f, w * .94f, boardY + 6f, 8f, 8f, paint)
        paint.color = cyan
        paint.alpha = 65
        for (i in 1..7) {
            val x = w * (.06f + .88f * i / 8f)
            canvas.drawLine(x, boardY - 5f, x, boardY + 5f, paint)
        }

        paint.style = Paint.Style.FILL
        paint.color = violet
        paint.alpha = 48
        canvas.drawCircle(cx, h * .19f, w * .13f, paint)
        paint.color = pale
        paint.alpha = 250
        canvas.drawCircle(cx, h * .19f, w * .052f, paint)
        val pawn = Path().apply {
            moveTo(cx - w * .045f, h * .26f)
            lineTo(cx + w * .045f, h * .26f)
            lineTo(cx + w * .075f, h * .39f)
            lineTo(cx + w * .15f, h * .48f)
            quadTo(cx, h * .53f, cx - w * .15f, h * .48f)
            lineTo(cx - w * .075f, h * .39f)
            close()
        }
        paint.color = violet
        paint.alpha = 245
        canvas.drawPath(pawn, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = pale
        paint.alpha = 230
        canvas.drawPath(pawn, paint)

        val pieces = listOf("♛", "♜", "♝", "♞")
        val xs = listOf(w * .20f, w * .40f, w * .60f, w * .80f)
        paint.style = Paint.Style.FILL
        paint.typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = w * .20f
        pieces.forEachIndexed { index, glyph ->
            paint.color = if (index % 2 == 0) violet else cyan
            paint.alpha = (90 + phase * 40).toInt().coerceIn(80, 140)
            canvas.drawText(glyph, xs[index], h * .86f, paint)
        }
        paint.textSize = w * .052f
        paint.color = pale
        paint.alpha = 130
        canvas.drawText("POTENTIAL HAS NO CEILING", cx, h * .98f, paint)
    }
}
