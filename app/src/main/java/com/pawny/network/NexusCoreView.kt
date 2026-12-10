package com.pawny.network

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator

/** Original animated chess artwork: crowned pawn standing while the gold king falls. */
class NexusCoreView(context: Context) : View(context) {
    private val violet = 0xFFAD82FF.toInt()
    private val cyan = 0xFF65E8E0.toInt()
    private val pale = 0xFFF7F3FF.toInt()
    private val gold = 0xFFFFC66E.toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private var motionEnabled = true

    init {
        contentDescription = "A crowned purple pawn stands on a glass chessboard as a golden king falls"
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3200L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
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
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w * .47f
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, h * .38f, w * .53f,
                intArrayOf(0xAA713BCB.toInt(), 0x553B216F, 0x00100A22),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF090817.toInt() })
        canvas.drawCircle(cx, h * .38f, w * .53f, glow)

        drawBoard(canvas, w, h)
        drawPawn(canvas, w * .34f, h * .68f, w)
        drawFallenKing(canvas, w * .73f, h * .57f, w)

        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = cyan
        paint.alpha = (90 + phase * 90).toInt().coerceIn(80, 180)
        val sparks = arrayOf(
            w * .56f to h * .34f, w * .87f to h * .43f,
            w * .60f to h * .61f, w * .52f to h * .52f,
            w * .91f to h * .62f, w * .16f to h * .54f
        )
        sparks.forEachIndexed { i, p ->
            val radius = if (i % 2 == 0) w * .012f else w * .008f
            canvas.drawCircle(p.first, p.second, radius * (1f + phase * .4f), paint)
        }

        paint.color = pale
        paint.alpha = 170
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = w * .045f
        paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        canvas.drawText("THE PAWN TAKES THE CROWN", w * .5f, h * .97f, paint)
    }

    private fun drawBoard(canvas: Canvas, w: Float, h: Float) {
        val top = h * .68f
        val bottom = h * .86f
        val board = Path().apply {
            moveTo(w * .06f, top)
            lineTo(w * .94f, top)
            lineTo(w * .99f, bottom)
            lineTo(w * .01f, bottom)
            close()
        }
        paint.style = Paint.Style.FILL
        paint.color = 0x663D2A67
        canvas.drawPath(board, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w * .009f
        paint.color = violet
        paint.alpha = 210
        canvas.drawPath(board, paint)
        paint.strokeWidth = w * .004f
        paint.color = cyan
        paint.alpha = 90
        for (i in 1..7) {
            val x = w * (.06f + .88f * i / 8f)
            canvas.drawLine(x, top, w * (.01f + .98f * i / 8f), bottom, paint)
        }
        for (i in 1..2) {
            val y = top + (bottom - top) * i / 3f
            canvas.drawLine(w * .04f, y, w * .96f, y, paint)
        }
    }

    private fun drawPawn(canvas: Canvas, x: Float, base: Float, w: Float) {
        val headY = base - w * .39f
        paint.style = Paint.Style.FILL
        paint.color = violet
        paint.alpha = 75
        paint.setShadowLayer(w * .09f, 0f, 0f, violet)
        canvas.drawCircle(x, headY, w * .105f, paint)
        paint.clearShadowLayer()

        paint.shader = android.graphics.LinearGradient(
            x - w * .12f, headY, x + w * .12f, base,
            intArrayOf(0xFFE8D8FF.toInt(), violet, 0xFF59349E.toInt()),
            null, Shader.TileMode.CLAMP
        )
        paint.color = pale
        paint.alpha = 255
        canvas.drawCircle(x, headY, w * .075f, paint)

        val body = Path().apply {
            moveTo(x - w * .045f, headY + w * .075f)
            lineTo(x + w * .045f, headY + w * .075f)
            lineTo(x + w * .075f, base - w * .12f)
            quadTo(x + w * .17f, base - w * .055f, x + w * .16f, base - w * .025f)
            quadTo(x, base + w * .015f, x - w * .16f, base - w * .025f)
            quadTo(x - w * .17f, base - w * .055f, x - w * .075f, base - w * .12f)
            close()
        }
        paint.shader = android.graphics.LinearGradient(
            x - w * .14f, headY, x + w * .14f, base,
            intArrayOf(0xFFCAB0FF.toInt(), 0xFF8E5BEA.toInt(), 0xFF432477.toInt()),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawPath(body, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w * .012f
        paint.color = pale
        paint.alpha = 220
        canvas.drawPath(body, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF29164F.toInt()
        canvas.drawOval(x - w * .17f, base - w * .045f, x + w * .17f, base + w * .02f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w * .012f
        paint.color = cyan
        canvas.drawOval(x - w * .17f, base - w * .045f, x + w * .17f, base + w * .02f, paint)

        val crown = Path().apply {
            moveTo(x - w * .09f, headY - w * .055f)
            lineTo(x - w * .075f, headY - w * .13f)
            lineTo(x - w * .025f, headY - w * .085f)
            lineTo(x, headY - w * .15f)
            lineTo(x + w * .025f, headY - w * .085f)
            lineTo(x + w * .075f, headY - w * .13f)
            lineTo(x + w * .09f, headY - w * .055f)
            close()
        }
        paint.style = Paint.Style.FILL
        paint.color = gold
        canvas.drawPath(crown, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w * .009f
        paint.color = pale
        canvas.drawPath(crown, paint)
        paint.style = Paint.Style.FILL
        paint.color = gold
        canvas.drawCircle(x, headY - w * .15f, w * .012f, paint)
    }

    private fun drawFallenKing(canvas: Canvas, x: Float, y: Float, w: Float) {
        canvas.save()
        canvas.rotate(58f + phase * 5f, x, y)
        paint.style = Paint.Style.FILL
        paint.color = 0xFF9A5A22.toInt()
        paint.setShadowLayer(w * .035f, 0f, 0f, gold)
        val body = Path().apply {
            moveTo(x - w * .065f, y - w * .17f)
            lineTo(x + w * .065f, y - w * .17f)
            lineTo(x + w * .095f, y + w * .10f)
            quadTo(x + w * .16f, y + w * .16f, x + w * .15f, y + w * .19f)
            lineTo(x - w * .15f, y + w * .19f)
            quadTo(x - w * .16f, y + w * .16f, x - w * .095f, y + w * .10f)
            close()
        }
        canvas.drawPath(body, paint)
        paint.clearShadowLayer()
        paint.shader = android.graphics.LinearGradient(
            x - w * .1f, y, x + w * .1f, y + w * .18f,
            intArrayOf(0xFFFFE4A8.toInt(), gold, 0xFF9B571E.toInt()),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawPath(body, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w * .009f
        paint.color = 0xFFFFE6B6.toInt()
        canvas.drawPath(body, paint)
        paint.style = Paint.Style.FILL
        canvas.drawOval(x - w * .16f, y + w * .16f, x + w * .16f, y + w * .22f, paint)

        val crown = Path().apply {
            moveTo(x - w * .075f, y - w * .17f)
            lineTo(x - w * .07f, y - w * .25f)
            lineTo(x - w * .025f, y - w * .21f)
            lineTo(x, y - w * .29f)
            lineTo(x + w * .025f, y - w * .21f)
            lineTo(x + w * .07f, y - w * .25f)
            lineTo(x + w * .075f, y - w * .17f)
            close()
        }
        paint.color = gold
        canvas.drawPath(crown, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w * .008f
        paint.color = pale
        canvas.drawPath(crown, paint)
        paint.style = Paint.Style.FILL
        canvas.drawRect(x - w * .012f, y - w * .34f, x + w * .012f, y - w * .26f, paint)
        canvas.drawRect(x - w * .045f, y - w * .32f, x + w * .045f, y - w * .30f, paint)
        canvas.restore()
        paint.shader = null
        paint.clearShadowLayer()
    }
}
