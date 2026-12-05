package org.fossify.messages.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

/**
 * The unread count in its circle, centered by the digits themselves: a text view centers its whole line, which keeps
 * room for accents above the digits, so the number sat lower than the middle of the small circle.
 */
class DpadBadgeView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : AppCompatTextView(context, attrs) {
    private val bounds = Rect()

    override fun onDraw(canvas: Canvas) {
        val value = text?.toString().orEmpty()
        if (value.isEmpty()) {
            return
        }

        paint.color = currentTextColor
        paint.getTextBounds(value, 0, value.length, bounds)
        canvas.drawText(value, width / 2f - bounds.exactCenterX(), height / 2f - bounds.exactCenterY(), paint)
    }
}
