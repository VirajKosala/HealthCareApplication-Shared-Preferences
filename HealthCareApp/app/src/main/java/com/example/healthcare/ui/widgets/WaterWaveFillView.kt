package com.example.healthcare.ui.widgets

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import com.example.healthcare.R
import kotlin.math.max

/**
 * Rectangular water fill with animated waves. Designed to replace the circular gauge.
 *
 * Public API mirrors WaterGaugeView so calling code can reuse:
 * - setPercentAnimated(target: Int, durationMs: Long)
 * - setPercentImmediate(value: Int)
 */
class WaterWaveFillView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // No explicit background or border; we draw only waves clipped to rounded rect

    private val waveFrontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.water_blue)
        style = Paint.Style.FILL
        alpha = (0.85f * 255).toInt()
    }

    private val waveBackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.water_blue)
        style = Paint.Style.FILL
        alpha = (0.45f * 255).toInt()
    }

    private val clipPath = Path()
    private val wavePathFront = Path()
    private val wavePathBack = Path()

    private var corner = dp(16f)

    private var percent: Float = 0f // 0..100
    private var phase: Float = 0f   // 0..1 for horizontal movement

    private var percentAnimator: ValueAnimator? = null
    private var phaseAnimator: ValueAnimator? = null

    init {
        startWaveAnimation()
    }

    fun setPercentAnimated(target: Int, durationMs: Long = 3000L) {
        val clamped = target.coerceIn(0, 100).toFloat()
        percentAnimator?.cancel()
        percentAnimator = ValueAnimator.ofFloat(percent, clamped).apply {
            duration = durationMs
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            addUpdateListener { a ->
                percent = a.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun setPercentImmediate(value: Int) {
        percentAnimator?.cancel()
        percent = value.coerceIn(0, 100).toFloat()
        invalidate()
    }

    private fun startWaveAnimation() {
        if (phaseAnimator?.isRunning == true) return
        phaseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 4000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { a ->
                phase = a.animatedFraction
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        phaseAnimator?.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        // Rounded rect clip area
        val rect = RectF(0f, 0f, w, h)

        // Compute fill baseline based on percent (0% bottom, 100% top)
        val p = (percent / 100f).coerceIn(0f, 1f)
        val baseY = h - (h * p)
        val amp = dp(12f) * (1f - 0.3f * p) // taller waves, slightly shrink as it fills
        val wavelength = max(w / 2f, dp(140f)) // more peaks across the tank

        // Clip to rounded rect before drawing waves
        clipPath.reset()
        clipPath.addRoundRect(rect, corner, corner, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clipPath)

        // Back wave (phase offset, lower baseline)
        buildWavePath(wavePathBack, w, baseY + dp(6f), amp * 0.7f, wavelength, phaseOffset = 0.25f)
        canvas.drawPath(wavePathBack, waveBackPaint)

        // Front wave
        buildWavePath(wavePathFront, w, baseY, amp, wavelength, phaseOffset = 0f)
        canvas.drawPath(wavePathFront, waveFrontPaint)

        canvas.restore()
    }

    private fun buildWavePath(
        path: Path,
        width: Float,
        baseY: Float,
        amplitude: Float,
        wavelength: Float,
        phaseOffset: Float
    ) {
        val startX = -wavelength + wavelength * (phase + phaseOffset).mod(1f)
        val endX = width + wavelength
        path.reset()
        path.moveTo(startX, baseY)
        var x = startX
        val step = wavelength / 2f
        var up = true
        while (x < endX) {
            val cx1 = x + step / 2f
            val cy1 = if (up) baseY - amplitude else baseY + amplitude
            val x2 = x + step
            path.quadTo(cx1, cy1, x2, baseY)
            x = x2
            up = !up
        }
        // Close to bottom to fill shape
        path.lineTo(width, height.toFloat())
        path.lineTo(0f, height.toFloat())
        path.close()
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
