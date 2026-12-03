package com.jorgepineda.blind_assistant.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.jorgepineda.blind_assistant.feedback.FilteredObstacle
import com.jorgepineda.blind_assistant.feedback.ProximityLevel
import kotlin.math.max

/**
 * Transparent visual lay to draw boxes
 */
class OverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var obstacles: List<FilteredObstacle> = emptyList()
    private var sourceImageWidth: Int = 1
    private var sourceImageHeight: Int = 1

    private val boxPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        isAntiAlias = true
    }

    private val textBgPaint = Paint().apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#B3000000")
        isAntiAlias = true
    }

    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 38f
        isAntiAlias = true
        isFakeBoldText = true
    }

    private val boxRect = RectF()
    private val labelRect = RectF()

    fun setResults(
        results: List<FilteredObstacle>,
        imageWidth: Int,
        imageHeight: Int
    ) {
        obstacles = results
        sourceImageWidth = imageWidth.coerceAtLeast(1)
        sourceImageHeight = imageHeight.coerceAtLeast(1)
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (obstacles.isEmpty()) return

        //Scale adjustment to PreviewView for boxes aligning
        val scale = max(
            width.toFloat() / sourceImageWidth,
            height.toFloat() / sourceImageHeight
        )
        val scaledWidth = sourceImageWidth * scale
        val scaledHeight = sourceImageHeight * scale
        val offsetX = (width - scaledWidth) / 2f
        val offsetY = (height - scaledHeight) / 2f

        for (obs in obstacles) {
            val det = obs.detection
            val left = (det.left * scaledWidth + offsetX).coerceIn(0f, width.toFloat())
            val top = (det.top * scaledHeight + offsetY).coerceIn(0f, height.toFloat())
            val right = (det.right * scaledWidth + offsetX).coerceIn(0f, width.toFloat())
            val bottom = (det.bottom * scaledHeight + offsetY).coerceIn(0f, height.toFloat())

            //Color by urgency level
            boxPaint.color = when (obs.proximity) {
                ProximityLevel.VERY_CLOSE -> Color.parseColor("#FF1744") // Rojo
                ProximityLevel.NEAR -> Color.parseColor("#FFAB00")       // Amarillo/Naranja
                ProximityLevel.FAR -> Color.parseColor("#00E676")        // Verde
            }

            boxRect.set(left, top, right, bottom)
            canvas.drawRoundRect(boxRect, 12f, 12f, boxPaint)

            val label = "${obs.spanishName} ~${"%.1f".format(obs.distanceMeters)}m"
            val textWidth = textPaint.measureText(label)
            val textHeight = textPaint.textSize
            val pad = 10f

            //Draw label inside if box is very close to up edge
            val labelTop = if (top - textHeight - pad * 2 > 0f) {
                top - textHeight - pad * 2
            } else {
                top
            }
            val labelBottom = labelTop + textHeight + pad * 2
            val labelRight = (left + textWidth + pad * 2).coerceAtMost(width.toFloat())

            labelRect.set(left, labelTop, labelRight, labelBottom)
            canvas.drawRoundRect(labelRect, 8f, 8f, textBgPaint)
            canvas.drawText(label, left + pad, labelBottom - pad - 4f, textPaint)
        }
    }
}