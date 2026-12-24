package com.nexora.wallpaper

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Introduccion de cuatro segundos dibujada en Canvas. Un toque la salta. */
class IntroView(context: Context) : View(context) {
    private class Particle(val angle: Float, val offset: Float, val size: Float, val color: Int)

    private val accent = Color.rgb(105, 231, 207)
    private val violet = Color.rgb(160, 92, 255)
    private val random = Random(24)
    private val palette = intArrayOf(Color.WHITE, accent, violet, Color.rgb(90, 170, 255))
    private val stars = List(260) { particle() }
    private val sparks = List(130) { particle() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    }
    private var seconds = 0f
    private var nebula: Shader? = null
    private var titleShader: Shader? = null

    private val animator = ValueAnimator.ofFloat(0f, DURATION).apply {
        duration = (DURATION * 1000).toLong()
        interpolator = LinearInterpolator()
        addUpdateListener {
            seconds = it.animatedValue as Float
            alpha = 1f - progress(EXIT, DURATION)
            invalidate()
        }
        addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = dismiss()
        })
    }

    init {
        isClickable = true
        contentDescription = "Introducción de NEXORA. Toca para saltar."
        setOnClickListener { animator.end() }
    }

    private fun particle() = Particle(
        random.nextFloat() * 2f * PI.toFloat(), random.nextFloat(),
        0.4f + random.nextFloat(), palette[random.nextInt(palette.size)]
    )

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.removeAllListeners()
        animator.cancel()
        super.onDetachedFromWindow()
    }

    private fun dismiss() {
        post { (parent as? ViewGroup)?.removeView(this) }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w <= 0 || h <= 0) return
        nebula = RadialGradient(w / 2f, h * 0.45f, h * 0.6f,
            intArrayOf(Color.rgb(52, 24, 96), Color.rgb(12, 18, 46), Color.rgb(3, 4, 12)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        titleShader = LinearGradient(w * 0.1f, 0f, w * 0.9f, 0f,
            intArrayOf(accent, Color.WHITE, violet), null, Shader.TileMode.CLAMP)
    }

    private fun progress(from: Float, to: Float) = ((seconds - from) / (to - from)).coerceIn(0f, 1f)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h * 0.45f
        paint.style = Paint.Style.FILL
        paint.shader = nebula
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        drawWarp(canvas, cx, cy, h)
        drawBurst(canvas, cx, cy, w)
        drawTitle(canvas, cx, cy, w)

        val flash = if (seconds < IMPACT) 0f else 1f - progress(IMPACT, IMPACT + 0.45f)
        if (flash > 0f) canvas.drawColor(Color.argb((flash * 230).toInt(), 255, 255, 255))
    }

    /** Estrellas que aceleran hacia la pantalla y se calman tras el impacto. */
    private fun drawWarp(canvas: Canvas, cx: Float, cy: Float, h: Float) {
        val speed = progress(0f, IMPACT).pow(2)
        val calm = progress(IMPACT, IMPACT + 0.8f)
        val travel = seconds * 0.25f + speed * 1.6f
        val trail = 0.01f + speed * (1f - calm) * 0.22f
        paint.strokeCap = Paint.Cap.ROUND
        stars.forEach { star ->
            val depth = (star.offset + travel) % 1f
            val head = depth * depth * h * 0.75f
            val tail = (depth - trail).coerceAtLeast(0f).pow(2) * h * 0.75f
            val dx = cos(star.angle)
            val dy = sin(star.angle)
            paint.color = star.color
            paint.alpha = (depth * 255).toInt()
            paint.strokeWidth = star.size * (1f + depth * 3f)
            canvas.drawLine(cx + dx * tail, cy + dy * tail, cx + dx * head, cy + dy * head, paint)
        }
    }

    private fun drawBurst(canvas: Canvas, cx: Float, cy: Float, w: Float) {
        if (seconds < IMPACT) {
            val charge = progress(0.4f, IMPACT)
            paint.color = accent
            for (ring in 1..3) {
                paint.alpha = (charge * 70 / ring).toInt()
                canvas.drawCircle(cx, cy, w * 0.04f * ring * (1f + charge), paint)
            }
            return
        }
        paint.style = Paint.Style.STROKE
        for (ring in 0..2) {
            val p = progress(IMPACT + ring * 0.14f, IMPACT + 1.1f + ring * 0.14f)
            if (p <= 0f || p >= 1f) continue
            paint.color = if (ring == 1) violet else accent
            paint.alpha = ((1f - p) * 230).toInt()
            paint.strokeWidth = w * 0.025f * (1f - p)
            canvas.drawCircle(cx, cy, w * 1.1f * (1f - (1f - p).pow(3)), paint)
        }
        paint.style = Paint.Style.FILL
        val p = progress(IMPACT, IMPACT + 1.8f)
        val spread = 1f - (1f - p).pow(3)
        sparks.forEach { spark ->
            val distance = spread * w * (0.25f + spark.offset * 0.65f)
            paint.color = spark.color
            paint.alpha = ((1f - p) * 255).toInt()
            canvas.drawCircle(cx + cos(spark.angle) * distance,
                cy + sin(spark.angle) * distance + p * p * w * 0.18f, spark.size * 5f * (1f - p * 0.6f), paint)
        }
    }

    private fun drawTitle(canvas: Canvas, cx: Float, cy: Float, w: Float) {
        if (seconds < IMPACT) return
        val word = "NEXORA"
        val size = w * 0.15f
        val step = w * 0.138f
        val zoom = 1f + progress(EXIT, DURATION) * 0.7f
        canvas.save()
        canvas.scale(zoom, zoom, cx, cy)
        textPaint.textSize = size
        textPaint.shader = titleShader
        textPaint.setShadowLayer(size * 0.35f, 0f, 0f, violet)
        word.forEachIndexed { index, letter ->
            val p = progress(IMPACT + index * 0.09f, IMPACT + 0.45f + index * 0.09f)
            if (p <= 0f) return@forEachIndexed
            // Rebote: la letra llega grande, se pasa un poco y se asienta.
            val q = p - 1f
            val scale = 1f + (1f - (1f + 2.7f * q * q * q + 1.7f * q * q)) * 2.2f
            val x = cx + (index - (word.length - 1) / 2f) * step
            textPaint.alpha = (p * 255).toInt()
            canvas.save()
            canvas.scale(scale, scale, x, cy)
            canvas.drawText(letter.toString(), x, cy + size * 0.35f, textPaint)
            canvas.restore()
        }
        textPaint.shader = null
        textPaint.clearShadowLayer()

        val line = progress(IMPACT + 0.7f, IMPACT + 1.3f)
        paint.style = Paint.Style.FILL
        paint.color = accent
        paint.alpha = (line * 255).toInt()
        canvas.drawRect(cx - w * 0.4f * line, cy + size * 0.65f, cx + w * 0.4f * line, cy + size * 0.65f + 4f, paint)

        val subtitle = progress(IMPACT + 0.9f, IMPACT + 1.5f)
        textPaint.textSize = w * 0.043f
        textPaint.color = Color.WHITE
        textPaint.alpha = (subtitle * 255).toInt()
        textPaint.letterSpacing = 0.25f
        canvas.drawText("TU PANTALLA, TU ESTILO", cx, cy + size * 1.25f + (1f - subtitle) * 40f, textPaint)
        textPaint.letterSpacing = 0f
        canvas.restore()
    }

    private companion object {
        const val IMPACT = 1.5f
        const val EXIT = 3.6f
        const val DURATION = 4.2f
    }
}
