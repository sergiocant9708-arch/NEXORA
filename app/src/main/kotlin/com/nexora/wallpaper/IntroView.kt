package com.nexora.wallpaper

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.media.MediaPlayer
import android.media.AudioManager
import android.graphics.RectF
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Introduccion a pantalla completa dibujada en Canvas. Un toque la salta. */
class IntroView(context: Context, private val onFinished: () -> Unit) : View(context) {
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
    private var sound: MediaPlayer? = null

    // Puntos que forman el nombre: destino (x, y) y origen (x, y) por particula.
    private var targets = FloatArray(0)
    private var origins = FloatArray(0)
    private var moving = FloatArray(0)
    private var titleSize = 0f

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
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            sound = MediaPlayer.create(context, R.raw.intro)?.apply { start() }
        }
    }

    override fun onDetachedFromWindow() {
        animator.removeAllListeners()
        animator.cancel()
        sound?.release()
        sound = null
        super.onDetachedFromWindow()
    }

    private var finished = false

    private fun dismiss() {
        if (finished) return
        finished = true
        post(onFinished)
    }

    private fun buildTitlePoints(w: Int, h: Int) {
        textPaint.textSize = 100f
        textPaint.letterSpacing = 0f
        titleSize = 100f * w * 0.84f / textPaint.measureText(WORD)
        textPaint.textSize = titleSize
        val boxHeight = (titleSize * 1.4f).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, boxHeight, Bitmap.Config.ALPHA_8)
        Canvas(bitmap).drawText(WORD, w / 2f, titleSize * 1.05f, textPaint)
        val step = (w / 120).coerceAtLeast(4)
        val points = ArrayList<Float>()
        val top = h * 0.45f + titleSize * 0.35f - titleSize * 1.05f
        for (y in 0 until boxHeight step step) {
            for (x in 0 until w step step) {
                if (Color.alpha(bitmap.getPixel(x, y)) > 128) {
                    points.add(x.toFloat())
                    points.add(top + y)
                }
            }
        }
        bitmap.recycle()
        targets = points.toFloatArray()
        val far = maxOf(w, h) * 0.75f
        origins = FloatArray(targets.size)
        for (i in origins.indices step 2) {
            val angle = random.nextFloat() * 2f * PI.toFloat()
            val distance = far * (0.5f + random.nextFloat() * 0.5f)
            origins[i] = w / 2f + cos(angle) * distance
            origins[i + 1] = h * 0.45f + sin(angle) * distance
        }
        moving = FloatArray(targets.size)
    }

    /** Miles de puntos entran en remolino y arman el nombre antes del impacto. */
    private fun drawAssembly(canvas: Canvas, cx: Float, cy: Float, w: Float) {
        if (seconds >= IMPACT + 0.3f) return
        val p = progress(0.5f, IMPACT - 0.1f)
        if (p <= 0f) return
        val eased = 1f - (1f - p).pow(3)
        val twist = (1f - eased) * 2.5f
        val c = cos(twist)
        val s = sin(twist)
        for (i in targets.indices step 2) {
            val x = origins[i] + (targets[i] - origins[i]) * eased - cx
            val y = origins[i + 1] + (targets[i + 1] - origins[i + 1]) * eased - cy
            moving[i] = cx + x * c - y * s
            moving[i + 1] = cy + x * s + y * c
        }
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = w / 130f
        paint.color = accent
        paint.alpha = (255 * (1f - progress(IMPACT, IMPACT + 0.3f))).toInt()
        canvas.drawPoints(moving, paint)
    }

    /** Rayos de luz girando y anillos en orbita detras del nombre. */
    private fun drawAura(canvas: Canvas, cx: Float, cy: Float, w: Float) {
        val p = progress(IMPACT, IMPACT + 0.8f)
        if (p <= 0f) return
        paint.style = Paint.Style.FILL
        paint.color = violet
        paint.alpha = (38 * p).toInt()
        val radius = height.toFloat()
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        for (ray in 0 until 12) {
            canvas.drawArc(oval, ray * 30f + seconds * 18f, 9f, true, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w / 220f
        for (ring in 0..2) {
            canvas.save()
            canvas.rotate(ring * 60f + seconds * (20f + ring * 12f), cx, cy)
            val rx = w * (0.52f + ring * 0.04f) * p
            val ry = w * 0.17f * p
            paint.color = if (ring == 1) violet else accent
            paint.alpha = (110 * p).toInt()
            canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, paint)
            paint.style = Paint.Style.FILL
            paint.alpha = (255 * p).toInt()
            val orbit = seconds * (2.4f + ring)
            canvas.drawCircle(cx + cos(orbit) * rx, cy + sin(orbit) * ry, w / 90f, paint)
            paint.style = Paint.Style.STROKE
            canvas.restore()
        }
        paint.style = Paint.Style.FILL
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w <= 0 || h <= 0) return
        nebula = RadialGradient(w / 2f, h * 0.45f, h * 0.6f,
            intArrayOf(Color.rgb(52, 24, 96), Color.rgb(12, 18, 46), Color.rgb(3, 4, 12)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        buildTitlePoints(w, h)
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
        // Sacudida de camara en el momento del impacto.
        val shake = if (seconds < IMPACT) 0f else (1f - progress(IMPACT, IMPACT + 0.5f)) * w * 0.025f
        canvas.save()
        canvas.translate(sin(seconds * 90f) * shake, cos(seconds * 77f) * shake)
        drawWarp(canvas, cx, cy, h)
        drawAura(canvas, cx, cy, w)
        drawBurst(canvas, cx, cy, w)
        drawAssembly(canvas, cx, cy, w)
        drawTitle(canvas, cx, cy, w)
        canvas.restore()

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
        val size = titleSize
        val zoom = 1f + progress(EXIT, DURATION).pow(2) * 3f
        canvas.save()
        canvas.scale(zoom, zoom, cx, cy)

        // El nombre golpea desde grande hasta su tamano final.
        val hit = 1f - (1f - progress(IMPACT, IMPACT + 0.4f)).pow(3)
        canvas.save()
        canvas.scale(1.6f - 0.6f * hit, 1.6f - 0.6f * hit, cx, cy)
        textPaint.textSize = size
        textPaint.letterSpacing = 0f
        textPaint.shader = titleShader
        textPaint.alpha = 255
        textPaint.setShadowLayer(size * 0.4f, 0f, 0f, violet)
        canvas.drawText(WORD, cx, cy + size * 0.35f, textPaint)
        textPaint.clearShadowLayer()

        // Destello que recorre las letras.
        val sweep = progress(IMPACT + 1.0f, IMPACT + 1.8f)
        if (sweep > 0f && sweep < 1f) {
            val x = -w * 0.3f + w * 1.6f * sweep
            textPaint.shader = LinearGradient(x - w * 0.12f, 0f, x + w * 0.12f, size * 0.3f,
                intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            canvas.drawText(WORD, cx, cy + size * 0.35f, textPaint)
        }
        textPaint.shader = null
        canvas.restore()

        val line = progress(IMPACT + 0.6f, IMPACT + 1.2f)
        paint.style = Paint.Style.FILL
        paint.color = accent
        paint.alpha = (line * 255).toInt()
        canvas.drawRect(cx - w * 0.42f * line, cy + size * 0.65f, cx + w * 0.42f * line, cy + size * 0.65f + 5f, paint)

        val subtitle = progress(IMPACT + 0.8f, IMPACT + 1.5f)
        textPaint.textSize = w * 0.043f
        textPaint.color = Color.WHITE
        textPaint.alpha = (subtitle * 255).toInt()
        textPaint.letterSpacing = 0.6f - 0.35f * subtitle
        canvas.drawText("TU PANTALLA, TU ESTILO", cx, cy + size * 1.25f + (1f - subtitle) * 40f, textPaint)
        textPaint.letterSpacing = 0f
        canvas.restore()
    }

    private companion object {
        const val WORD = "NEXORA"
        const val IMPACT = 2.4f
        const val EXIT = 4.8f
        const val DURATION = 5.4f
    }
}
