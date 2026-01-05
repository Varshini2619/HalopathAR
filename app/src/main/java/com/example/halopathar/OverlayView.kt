package com.example.halopathar

import android.content.Context
import android.graphics.*
import android.view.View

class OverlayView(context: Context) : View(context) {

    data class Result(
        val rect: RectF,
        val label: String,
        val confidence: Float,
        var isNearest: Boolean = false
    )

    private val paint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        textSize = 40f
    }

    private var results = emptyList<Result>()

    fun setResults(list: List<Result>) {
        results = list
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (r in results) {
            paint.color = if (r.isNearest) Color.RED else Color.GREEN
            canvas.drawRect(r.rect, paint)
            canvas.drawText(r.label, r.rect.left, r.rect.top - 10, paint)
        }
    }
}
