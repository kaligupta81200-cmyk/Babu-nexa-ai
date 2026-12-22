package com.babuai.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.sin

class BabuAvatarView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    @Volatile private var speaking = false
    @Volatile private var listening = false
    private var blinkAt = SystemClock.uptimeMillis() + 2600
    private var blinkUntil = 0L

    fun setSpeaking(value: Boolean) { speaking = value; invalidate() }
    fun setListening(value: Boolean) { listening = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w * .5f
        val cy = h * .48f
        val scale = minOf(w / 230f, h / 175f)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(scale, scale)

        // Soft halo and shoulders
        paint.shader = RadialGradient(0f, -8f, 118f, intArrayOf(0x553B82F6, 0x2222D3EE, 0x0022D3EE), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, -8f, 118f, paint)
        paint.shader = null
        paint.color = 0xFF172554.toInt()
        canvas.drawOval(-72f, 54f, 72f, 122f, paint)
        paint.color = 0xFF8B5CF6.toInt()
        canvas.drawRoundRect(-35f, 62f, 35f, 112f, 22f, 22f, paint)

        // Hair silhouette and neck
        paint.color = 0xFF21172C.toInt()
        canvas.drawOval(-59f, -89f, 59f, 74f, paint)
        paint.shader = RadialGradient(-18f, -28f, 94f, intArrayOf(0xFFFFDCCB.toInt(), 0xFFE7A98F.toInt(), 0xFFB96F68.toInt()), null, Shader.TileMode.CLAMP)
        canvas.drawOval(-43f, -67f, 43f, 57f, paint)
        paint.shader = null
        paint.color = 0xFF21172C.toInt()
        canvas.drawOval(-56f, -82f, 56f, -15f, paint)
        canvas.drawOval(-55f, -35f, -37f, 63f, paint)
        canvas.drawOval(37f, -35f, 55f, 63f, paint)

        // Hair highlights
        paint.color = 0xFF4C3150.toInt()
        paint.strokeWidth = 4f
        paint.style = Paint.Style.STROKE
        canvas.drawArc(-51f, -88f, 52f, 23f, 190f, 155f, false, paint)
        paint.style = Paint.Style.FILL

        val now = SystemClock.uptimeMillis()
        if (now >= blinkAt && blinkUntil == 0L) blinkUntil = now + 130L
        if (blinkUntil > 0L && now >= blinkUntil) { blinkUntil = 0L; blinkAt = now + 2600L + (now % 1900L) }
        val blink = if (blinkUntil > 0L) .12f else 1f
        val mouth = if (speaking) (3f + (sin(now / 85.0) * 5.0).toFloat()).coerceIn(2f, 10f) else 2.5f

        // Eyes and brows
        paint.color = 0xFF54343A.toInt()
        canvas.drawRoundRect(-29f, -22f, -9f, -19f, 2f, 2f, paint)
        canvas.drawRoundRect(9f, -22f, 29f, -19f, 2f, 2f, paint)
        paint.color = 0xFF2B1D25.toInt()
        val eyeTop = -19f
        val eyeBottom = eyeTop + 12f * blink
        canvas.drawOval(-27f, eyeTop, -12f, eyeBottom, paint)
        canvas.drawOval(12f, eyeTop, 27f, eyeBottom, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(-20f, -15f, 2f * blink, paint)
        canvas.drawCircle(19f, -15f, 2f * blink, paint)

        // Nose, cheeks, lips
        paint.color = 0x33D66F75
        canvas.drawCircle(-32f, 13f, 8f, paint)
        canvas.drawCircle(32f, 13f, 8f, paint)
        paint.color = 0xFFB96F68.toInt()
        canvas.drawLine(0f, -8f, -2f, 12f, paint)
        paint.color = 0xFF9B425B.toInt()
        canvas.drawOval(-10f, 25f, 10f, 25f + mouth, paint)

        if (listening) {
            paint.color = 0xAA22D3EE.toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.5f
            canvas.drawCircle(0f, -8f, 76f + (sin(now / 240.0) * 3.0).toFloat(), paint)
            paint.style = Paint.Style.FILL
        }
        canvas.restore()
        if (speaking || listening || blinkUntil > 0L || now + 2000L >= blinkAt) postInvalidateDelayed(70L)
    }
}
