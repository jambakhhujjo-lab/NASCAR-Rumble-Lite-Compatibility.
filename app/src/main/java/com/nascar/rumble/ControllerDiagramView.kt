package com.nascar.rumble

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/** Canvas-drawn controller map; tapping a region selects the libretro action to bind. */
class ControllerDiagramView(context: Context, private val onAction: (String) -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val body = RectF()
    var selectedAction: String = "B"
        set(value) { field = value; invalidate() }

    private fun color(value: Long) = value.toInt()
    private fun cx(x: Float) = width * x
    private fun cy(y: Float) = height * y

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(color(0xFF151C29))
        body.set(cx(.13f), cy(.22f), cx(.87f), cy(.83f))
        paint.color = color(0xFF3C485B); paint.style = Paint.Style.FILL
        canvas.drawRoundRect(body, height * .20f, height * .20f, paint)
        paint.color = color(0xFF77869A); paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(2f)
        canvas.drawRoundRect(body, height * .20f, height * .20f, paint)
        paint.style = Paint.Style.FILL

        // Shoulder / trigger buttons
        drawButton(canvas, .23f, .18f, "L1", "L1")
        drawButton(canvas, .37f, .18f, "L2", "L2")
        drawButton(canvas, .63f, .18f, "R2", "R2")
        drawButton(canvas, .77f, .18f, "R1", "R1")

        // D-pad
        drawButton(canvas, .285f, .43f, "▲", "UP")
        drawButton(canvas, .235f, .52f, "◀", "LEFT")
        drawButton(canvas, .335f, .52f, "▶", "RIGHT")
        drawButton(canvas, .285f, .61f, "▼", "DOWN")

        // Face cluster, matching the physical positions shown on common pads.
        drawButton(canvas, .715f, .42f, "△", "X")
        drawButton(canvas, .80f, .52f, "○", "A")
        drawButton(canvas, .715f, .63f, "×", "B")
        drawButton(canvas, .63f, .52f, "□", "Y")

        drawButton(canvas, .43f, .70f, "LS", "", .045f)
        drawButton(canvas, .57f, .70f, "RS", "", .045f)
        drawButton(canvas, .46f, .49f, "−", "SELECT", .035f)
        drawButton(canvas, .54f, .49f, "+", "START", .035f)
        paint.style = Paint.Style.FILL
    }

    private fun drawButton(canvas: Canvas, x: Float, y: Float, label: String, action: String, radius: Float = .052f) {
        val r = height * radius
        paint.color = if (selectedAction == action) color(0xFFFFC247) else color(0xFF202B3B)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(cx(x), cy(y), r, paint)
        paint.color = color(0xFFCBD5E1)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1.2f)
        canvas.drawCircle(cx(x), cy(y), r, paint)
        paint.style = Paint.Style.FILL
        paint.color = if (selectedAction == action) color(0xFF17202D) else color(0xFFF5F7FA)
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        paint.textSize = dp(if (label.length > 1) 9f else 13f)
        canvas.drawText(label, cx(x), cy(y) + paint.textSize * .35f, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_UP) return true
        val x = event.x / width.coerceAtLeast(1)
        val y = event.y / height.coerceAtLeast(1)
        val action = when {
            y < .34f && x < .5f -> if (x < .30f) "L1" else "L2"
            y < .34f && x >= .5f -> if (x > .70f) "R1" else "R2"
            x in .18f.. .39f && y in .38f.. .68f -> when {
                y < .49f -> "UP"
                y > .57f -> "DOWN"
                x < .285f -> "LEFT"
                else -> "RIGHT"
            }
            x in .59f.. .84f && y in .36f.. .70f -> when {
                y < .47f -> "X"
                y > .58f -> "B"
                x < .68f -> "Y"
                else -> "A"
            }
            x in .39f.. .61f && y in .43f.. .56f -> if (x < .5f) "SELECT" else "START"
            else -> null
        }
        if (action != null) { selectedAction = action; onAction(action) }
        return true
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density
}
