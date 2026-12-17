package com.example.wyra

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import kotlin.math.min

class WyraOrbView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class OrbState { IDLE, LISTENING, THINKING, SPEAKING }

    private var currentState: OrbState = OrbState.IDLE
    private var pulseScale: Float = 1.0f

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }

    private val animator = ValueAnimator.ofFloat(0.92f, 1.12f).apply {
        duration = 1300L
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener {
            pulseScale = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        animator.start()
    }

    fun setState(state: OrbState) {
        currentState = state
        animator.duration = when (state) {
            OrbState.IDLE -> 1500L
            OrbState.LISTENING -> 650L
            OrbState.THINKING -> 450L
            OrbState.SPEAKING -> 550L
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val baseRadius = min(cx, cy) * 0.62f * pulseScale

        val (centerColor, edgeColor, ringColor) = when (currentState) {
            OrbState.IDLE -> Triple(Color.parseColor("#38BDF8"), Color.parseColor("#1D4ED8"), Color.parseColor("#7DD3FC"))
            OrbState.LISTENING -> Triple(Color.parseColor("#34D399"), Color.parseColor("#059669"), Color.parseColor("#A7F3D0"))
            OrbState.THINKING -> Triple(Color.parseColor("#C084FC"), Color.parseColor("#7E22CE"), Color.parseColor("#E9D5FF"))
            OrbState.SPEAKING -> Triple(Color.parseColor("#FBBF24"), Color.parseColor("#EA580C"), Color.parseColor("#FDE68A"))
        }

        corePaint.shader = RadialGradient(
            cx, cy, baseRadius.coerceAtLeast(10f),
            centerColor, edgeColor, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, baseRadius, corePaint)

        ringPaint.color = ringColor
        canvas.drawCircle(cx, cy, baseRadius * 1.16f, ringPaint)
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
