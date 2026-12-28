package org.serenityos.ladybird

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

class PullArrow(context: Context, attributes: AttributeSet) : View(context, attributes) {
    private val density = resources.displayMetrics.density
    private val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.background) }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = context.getColor(R.color.muted)
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val head = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tip = Path()
    private var pulled = 0f

    fun pull(progress: Float) {
        pulled = progress
        visibility = if (progress > 0f) VISIBLE else GONE
        val shown = progress.coerceAtMost(1f)
        alpha = shown
        translationY = (shown - 1f) * height + shown * 24f * density
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val center = width / 2f
        canvas.drawCircle(center, center, center - density, background)
        canvas.drawCircle(center, center, center - density, border)
        line.color = context.getColor(if (pulled >= 1f) R.color.text else R.color.muted)
        head.color = line.color
        val radius = 9f * density
        val size = 4.5f * density
        canvas.rotate(pulled * 300f, center, center)
        canvas.drawArc(center - radius, center - radius, center + radius, center + radius, 0f, 280f, false, line)
        canvas.rotate(280f, center, center)
        tip.reset()
        tip.moveTo(center + radius - size, center)
        tip.lineTo(center + radius + size, center)
        tip.lineTo(center + radius, center + size * 1.3f)
        tip.close()
        canvas.drawPath(tip, head)
    }
}
