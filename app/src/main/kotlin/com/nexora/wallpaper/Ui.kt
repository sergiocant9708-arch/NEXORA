package com.nexora.wallpaper

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Colores y piezas visuales compartidas por las pantallas. */
internal object Ui {
    val background = Color.rgb(7, 7, 20)
    val surface = Color.rgb(21, 21, 44)
    val stroke = Color.rgb(48, 46, 92)
    val violet = Color.rgb(139, 92, 246)
    val pink = Color.rgb(236, 72, 153)
    val cyan = Color.rgb(34, 211, 238)
    val muted = Color.rgb(167, 170, 201)
    val danger = Color.rgb(255, 150, 172)
    val brand = intArrayOf(violet, pink)
    val rainbow = intArrayOf(cyan, violet, pink)

    fun rounded(context: Context, color: Int, radius: Int, strokeColor: Int? = null) = GradientDrawable().apply {
        val density = context.resources.displayMetrics.density
        setColor(color)
        cornerRadius = radius * density
        if (strokeColor != null) setStroke((density + 0.5f).toInt(), strokeColor)
    }

    fun gradient(context: Context, colors: IntArray, radius: Int) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = radius * context.resources.displayMetrics.density
        }

    /** Onda al tocar y un pequeno encogimiento, sin alterar el clic. */
    @SuppressLint("ClickableViewAccessibility")
    fun pressable(view: View, radius: Int) {
        view.foreground = RippleDrawable(
            ColorStateList.valueOf(Color.argb(70, 255, 255, 255)), null,
            rounded(view.context, Color.WHITE, radius)
        )
        view.setOnTouchListener { target, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> target.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    target.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            }
            false
        }
    }

    /** Texto pintado con un degradado a lo ancho de sus letras. */
    fun gradientText(view: TextView, colors: IntArray) {
        view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val width = view.paint.measureText(view.text.toString().lines().maxByOrNull { it.length } ?: "")
            if (width > 0f) {
                view.paint.shader = LinearGradient(0f, 0f, width, 0f, colors, null, Shader.TileMode.CLAMP)
                view.invalidate()
            }
        }
    }
}

/** Fondo de la aplicacion: manchas de luz que se desplazan muy despacio. */
internal class AuroraView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shaders = emptyList<RadialGradient>()
    private var phase = 0f
    private val animator = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
        duration = 24_000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        if (width <= 0) return
        shaders = listOf(Ui.violet, Ui.pink, Ui.cyan).map {
            RadialGradient(
                0f, 0f, width * 0.85f,
                Color.argb(80, Color.red(it), Color.green(it), Color.blue(it)),
                Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Ui.background)
        shaders.forEachIndexed { index, shader ->
            val angle = phase + index * 2.1f
            val x = width * (0.5f + 0.45f * cos(angle))
            val y = height * (0.14f + 0.34f * index + 0.07f * sin(angle * 2))
            paint.shader = shader
            canvas.save()
            canvas.translate(x, y)
            canvas.drawCircle(0f, 0f, width * 0.85f, paint)
            canvas.restore()
        }
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) {
            if (!animator.isStarted) animator.start() else animator.resume()
        } else animator.pause()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
