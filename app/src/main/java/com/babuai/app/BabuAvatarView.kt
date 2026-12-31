package com.babuai.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated 2.5D Babu companion avatar.
 * Uses layered gradients, parallax, breathing, gaze, blinking and phoneme-like
 * mouth motion. This is a Canvas illustration, not a rigged 3D model.
 */
class BabuAvatarView(context: Context) : View(context) {
    @Volatile private var profile: Int = 0
    private val accents = intArrayOf(0xFF22D3EE.toInt(), 0xFFF59E0B.toInt(), 0xFF34D399.toInt(), 0xFFA78BFA.toInt(), 0xFFF472B6.toInt(), 0xFF60A5FA.toInt())
    private val jackets = intArrayOf(0xFF202C62.toInt(), 0xFF713B19.toInt(), 0xFF14532D.toInt(), 0xFF43206B.toInt(), 0xFF70264F.toInt(), 0xFF173B69.toInt())
    private val hairs = intArrayOf(0xFF21172C.toInt(), 0xFF3A2118.toInt(), 0xFF182B25.toInt(), 0xFF21183B.toInt(), 0xFF482039.toInt(), 0xFF172A45.toInt())
    private val skins = intArrayOf(0xFFD8957F.toInt(), 0xFFB97856.toInt(), 0xFFE0A47F.toInt(), 0xFF9E6658.toInt(), 0xFFE8B18F.toInt(), 0xFFC98970.toInt())
    fun setProfile(value: Int) { profile = value.coerceIn(0, 5); invalidate() }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    @Volatile private var speaking = false
    @Volatile private var listening = false
    private var blinkAt = SystemClock.uptimeMillis() + 1800L
    private var blinkUntil = 0L
    private var lastBlink = 0L

    fun setSpeaking(value: Boolean) { speaking = value; invalidate() }
    fun setListening(value: Boolean) { listening = value; invalidate() }

    private fun fill(color: Int) { p.shader = null; p.style = Paint.Style.FILL; p.color = color }
    private fun gradient(x: Float, y: Float, r: Float, colors: IntArray) {
        p.shader = RadialGradient(x, y, r, colors, null, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val t = now / 1000f
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val scale = minOf(w / 250f, h / 190f)
        val breath = sin(t * 1.55f) * 1.8f
        val sway = sin(t * .72f) * 1.7f
        val accent = accents[profile]
        val jacket = jackets[profile]
        val hair = hairs[profile]
        val skin = skins[profile]
        val gaze = if (listening) sin(t * 1.9f) * 2.2f else sin(t * .65f) * 1.2f

        canvas.save()
        canvas.translate(w * .5f + sway, h * .49f + breath)
        canvas.scale(scale, scale)

        // Ambient glow and animated listening aura.
        gradient(0f, -8f, 132f, intArrayOf(0x665B8CFF, 0x3322D3EE, 0x0022D3EE))
        canvas.drawCircle(0f, -8f, 132f, p)
        p.shader = null
        if (listening) {
            val pulse = 88f + (sin(t * 4.2f) + 1f) * 5f
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f
            p.color = accent
            canvas.drawCircle(0f, -7f, pulse, p)
            p.strokeWidth = 1.2f
            p.color = accent
            canvas.drawCircle(0f, -7f, pulse + 9f, p)
            p.style = Paint.Style.FILL
        }

        // Shoulders, jacket and collar.
        gradient(0f, 76f, 110f, intArrayOf(accent, jacket, 0xFF10172F.toInt()))
        canvas.drawOval(-82f, 55f, 82f, 135f, p)
        p.shader = null
        fill(jacket)
        canvas.drawRoundRect(-42f, 68f, 42f, 128f, 22f, 22f, p)
        fill(accent)
        val path = android.graphics.Path().apply {
            moveTo(-26f, 66f); lineTo(0f, 93f); lineTo(26f, 66f)
            lineTo(17f, 115f); lineTo(-17f, 115f); close()
        }
        canvas.drawPath(path, p)
        fill(accent)
        canvas.drawCircle(0f, 105f, 3.2f, p)

        // Neck and ears.
        fill(skin)
        canvas.drawRoundRect(-17f, 38f, 17f, 77f, 9f, 9f, p)
        canvas.drawOval(-51f, -24f, -35f, 8f, p)
        canvas.drawOval(35f, -24f, 51f, 8f, p)

        // Hair back silhouette and softly shaded face.
        fill(hair)
        canvas.drawOval(-62f, -91f, 62f, 73f, p)
        gradient(-18f, -28f, 105f, intArrayOf(0xFFFFE2D3.toInt(), skin, 0xFF8F514D.toInt()))
        canvas.drawOval(-44f, -70f, 44f, 58f, p)
        p.shader = null

        // Face side contour and cheek lighting.
        gradient(-34f, 1f, 44f, intArrayOf(0x44FFFFFF, 0x00FFFFFF))
        canvas.drawOval(-43f, -65f, 43f, 55f, p)
        p.shader = null
        gradient(-30f, 13f, 19f, intArrayOf(0x44F06D83, 0x00F06D83))
        canvas.drawCircle(-31f, 14f, 18f, p)
        gradient(30f, 13f, 19f, intArrayOf(0x44F06D83, 0x00F06D83))
        canvas.drawCircle(31f, 14f, 18f, p)
        p.shader = null

        // Hairline, side locks and highlights.
        fill(0xFF21172C.toInt())
        canvas.drawOval(-57f, -85f, 57f, -17f, p)
        canvas.drawOval(-56f, -42f, -39f, 61f, p)
        canvas.drawOval(39f, -42f, 56f, 61f, p)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 3.2f
        p.color = accent
        canvas.drawArc(-50f, -88f, 52f, 22f, 190f, 150f, false, p)
        p.strokeWidth = 1.5f
        p.color = accent
        canvas.drawArc(-42f, -80f, 43f, 10f, 205f, 105f, false, p)
        p.style = Paint.Style.FILL

        // Blink timing with natural variation.
        if (now >= blinkAt && blinkUntil == 0L) {
            blinkUntil = now + 125L
            lastBlink = now
        }
        if (blinkUntil > 0L && now >= blinkUntil) {
            blinkUntil = 0L
            blinkAt = now + 2400L + (now % 2100L)
        }
        val blink = if (blinkUntil > 0L) .10f else 1f

        // Eyebrows respond subtly while speaking.
        val browLift = if (speaking) sin(t * 5f) * 1.5f else 0f
        fill(0xFF54343A.toInt())
        canvas.drawRoundRect(-30f, -27f - browLift, -9f, -23f - browLift, 3f, 3f, p)
        canvas.drawRoundRect(9f, -27f - browLift, 30f, -23f - browLift, 3f, 3f, p)

        // Eyes, pupils and catchlights.
        fill(0xFFFFF8F1.toInt())
        canvas.drawOval(-30f, -20f, -9f, -5f * blink - 5f, p)
        canvas.drawOval(9f, -20f, 30f, -5f * blink - 5f, p)
        fill(0xFF38212B.toInt())
        canvas.drawOval(-25f + gaze, -19f, -12f + gaze, -7f * blink - 6f, p)
        canvas.drawOval(12f + gaze, -19f, 25f + gaze, -7f * blink - 6f, p)
        fill(Color.WHITE)
        canvas.drawCircle(-20f + gaze, -16f, 2.5f * blink, p)
        canvas.drawCircle(17f + gaze, -16f, 2.5f * blink, p)

        // Nose and mouth with speech-driven opening and tongue highlight.
        fill(0xFFB96F68.toInt())
        p.strokeWidth = 1.8f
        p.strokeCap = Paint.Cap.ROUND
        p.style = Paint.Style.STROKE
        canvas.drawLine(0f, -8f, -2f, 12f, p)
        p.style = Paint.Style.FILL
        val mouthOpen = if (speaking) (4f + (sin(t * 15f) * 4f) + (cos(t * 8f) * 2f)).coerceIn(2f, 10f) else 1.8f
        fill(0xFF713044.toInt())
        canvas.drawRoundRect(-10f, 24f, 10f, 25f + mouthOpen, 5f, 5f, p)
        if (speaking && mouthOpen > 5f) {
            fill(0xFFFFE9E2.toInt())
            canvas.drawRoundRect(-6f, 25f, 6f, 27f, 1.5f, 1.5f, p)
            fill(0xFFE87888.toInt())
            canvas.drawOval(-4f, 28f + mouthOpen * .45f, 4f, 29f + mouthOpen, p)
        }
        fill(0xFF9B425B.toInt())
        canvas.drawOval(-10f, 23f, 10f, 27f, p)

        // Specular rim gives the illustrated face a little depth.
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.2f
        p.color = 0x66FFFFFF
        canvas.drawArc(-43f, -68f, 43f, 58f, 205f, 105f, false, p)
        p.style = Paint.Style.FILL

        canvas.restore()
        // Keep subtle idle breathing and eye movement alive, not just during speech.
        postInvalidateDelayed(if (speaking || listening) 42L else 85L)
    }
}
