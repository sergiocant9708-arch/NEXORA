package com.nexora.wallpaper.render

import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random

/** Un grupo de particulas; [top] y [bottom] limitan la franja de pantalla donde aparece (0 arriba, 1 abajo). */
data class EffectLayer(val mode: Int, val count: Int, val top: Float = 0f, val bottom: Float = 1f)

/** Movimiento de los fondos incluidos: particulas dibujadas encima, sin modificar la imagen. */
object Effects {
    private const val SNOW = 0
    private const val TWINKLE = 1
    private const val SHOOTING = 2
    private const val RAIN = 3
    private const val PETALS = 4
    private const val FIREFLIES = 5
    private const val BUBBLES = 6
    private const val SPARKS = 7
    private const val FIREWORKS = 8

    private val snow = listOf(EffectLayer(SNOW, 160), EffectLayer(TWINKLE, 30, 0f, 0.8f))
    private val space = listOf(EffectLayer(TWINKLE, 70), EffectLayer(SHOOTING, 3, 0f, 0.45f))
    private val rain = listOf(EffectLayer(RAIN, 220), EffectLayer(TWINKLE, 8, 0.45f, 0.8f))
    private val shine = listOf(EffectLayer(TWINKLE, 18, 0.4f, 0.8f), EffectLayer(SPARKS, 30, 0.5f, 1f))
    private val petals = listOf(EffectLayer(PETALS, 34), EffectLayer(SPARKS, 20))
    private val magic = listOf(EffectLayer(SPARKS, 70), EffectLayer(TWINKLE, 20))
    private val fireflies = listOf(EffectLayer(FIREFLIES, 45, 0.25f, 1f), EffectLayer(PETALS, 12))
    private val bubbles = listOf(EffectLayer(BUBBLES, 22, 0.2f, 1f), EffectLayer(SPARKS, 35))

    /** [number] es el del archivo fondo-NN. */
    fun forDefault(number: Int): List<EffectLayer> = when (number) {
        in 1..9, 14, 35, 41, 43 -> space
        11, 15, 17, 18, 20, 22, 37 -> rain
        13, in 23..29 -> snow
        10, 12, 16, 19, 21 -> shine
        30, 31, 42 -> petals
        32, 33, 45, 46 -> magic
        34 -> listOf(EffectLayer(FIREWORKS, 250, 0.06f, 0.36f), EffectLayer(SPARKS, 25, 0.5f, 1f))
        36, 39, 44 -> fireflies
        38, 40 -> bubbles
        else -> emptyList()
    }

    const val VERTEX = """
attribute vec4 aSeed;
uniform float uTime;
uniform float uMode;
uniform float uTop;
uniform float uBottom;
uniform vec2 uScreen;
varying float vAlpha;
varying float vMode;
varying float vAngle;
varying vec3 vColor;

float hash(float n) { return fract(sin(n) * 43758.5453); }

void main() {
    float t = uTime;
    float unit = uScreen.x / 1220.0;
    vec2 p = aSeed.xy;
    float size = 10.0;
    float span = uBottom - uTop;
    vAlpha = 1.0;
    vAngle = 0.0;
    vColor = vec3(1.0);
    vMode = uMode;
    if (uMode < 0.5) {
        p.y = fract(aSeed.y + t * (0.035 + 0.05 * aSeed.z));
        p.x = fract(aSeed.x + 0.025 * sin(t * (0.6 + aSeed.w) + aSeed.z * 6.28));
        size = 8.0 + 20.0 * aSeed.z * aSeed.z;
        vAlpha = 0.45 + 0.45 * aSeed.w;
    } else if (uMode < 1.5) {
        p.y = uTop + aSeed.y * span;
        float wave = 0.5 + 0.5 * sin(t * (0.9 + 2.2 * aSeed.z) + aSeed.w * 6.28);
        vAlpha = pow(wave, 6.0);
        size = 22.0 + 46.0 * aSeed.z * aSeed.z;
        vColor = mix(vec3(1.0, 0.92, 0.7), vec3(0.75, 0.87, 1.0), aSeed.w);
    } else if (uMode < 2.5) {
        float period = 3.5 + 4.0 * aSeed.z;
        float shifted = t + aSeed.w * period;
        float cycle = floor(shifted / period);
        float age = fract(shifted / period) * period / 1.1;
        p = vec2(0.35 + 0.75 * hash(cycle + aSeed.x * 91.0), uTop + span * hash(cycle * 3.1 + aSeed.y * 57.0));
        p += vec2(-0.55, 0.22) * age;
        size = 260.0;
        vAlpha = age < 1.0 ? sin(age * 3.14159) : 0.0;
        vColor = vec3(0.85, 0.93, 1.0);
    } else if (uMode < 3.5) {
        float speed = 0.85 + 0.5 * aSeed.z;
        p.y = fract(aSeed.y + t * speed);
        p.x = fract(aSeed.x - t * speed * 0.12);
        size = 45.0 + 70.0 * aSeed.z;
        vAlpha = 0.16 + 0.24 * aSeed.w;
        vColor = vec3(0.78, 0.86, 1.0);
    } else if (uMode < 4.5) {
        p.y = fract(aSeed.y + t * (0.03 + 0.035 * aSeed.z));
        p.x = fract(aSeed.x - t * 0.02 + 0.05 * sin(t * (0.5 + aSeed.w) + aSeed.z * 6.28));
        size = 22.0 + 24.0 * aSeed.z;
        vAngle = t * (0.6 + aSeed.w) + aSeed.z * 6.28;
        vAlpha = 0.85;
        vColor = mix(vec3(1.0, 0.66, 0.76), vec3(1.0, 0.86, 0.9), aSeed.w);
    } else if (uMode < 5.5) {
        p.y = uTop + aSeed.y * span;
        p += vec2(sin(t * (0.25 + 0.4 * aSeed.z) + aSeed.w * 6.28), cos(t * (0.3 + 0.35 * aSeed.w) + aSeed.z * 6.28))
            * vec2(0.07, 0.035);
        size = 20.0 + 30.0 * aSeed.z;
        vAlpha = 0.35 + 0.65 * pow(0.5 + 0.5 * sin(t * (1.0 + 2.0 * aSeed.w) + aSeed.z * 6.28), 2.0);
        vColor = vec3(0.95, 1.0, 0.45);
    } else if (uMode < 6.5) {
        float rise = fract(aSeed.y + t * (0.025 + 0.035 * aSeed.z));
        p.y = uBottom - rise * span;
        p.x = aSeed.x + 0.02 * sin(t * (0.7 + aSeed.w) + aSeed.z * 6.28);
        size = 26.0 + 70.0 * aSeed.w * aSeed.w;
        vAlpha = 0.75 * sin(rise * 3.14159);
        vColor = vec3(0.82, 0.93, 1.0);
    } else if (uMode < 7.5) {
        float rise = fract(aSeed.y + t * (0.035 + 0.06 * aSeed.z));
        p.y = uBottom - rise * span;
        p.x = aSeed.x + 0.03 * sin(t * (0.8 + aSeed.w) + aSeed.z * 6.28);
        size = 14.0 + 22.0 * aSeed.w * aSeed.w;
        vAlpha = sin(rise * 3.14159) * (0.6 + 0.4 * sin(t * 6.0 * aSeed.z + aSeed.w * 6.28));
        vColor = vec3(1.0, 0.83, 0.42);
    } else {
        float burst = floor(aSeed.x * 5.0);
        float shifted = t + burst * 0.53;
        float cycle = floor(shifted / 2.65);
        float age = fract(shifted / 2.65) * 1.45;
        float id = cycle * 7.0 + burst * 13.0;
        vec2 centre = vec2(0.15 + 0.7 * hash(id), uTop + span * hash(id + 3.7));
        float angle = aSeed.y * 6.28318;
        float radius = (0.55 + 0.45 * aSeed.z) * 0.2 * (1.0 - pow(1.0 - min(age, 1.0), 3.0));
        p = centre + vec2(cos(angle), sin(angle) * uScreen.x / uScreen.y) * radius;
        p.y += 0.025 * age * age;
        size = 16.0 + 14.0 * aSeed.w;
        vAlpha = age < 1.0 ? 1.0 - age * age : 0.0;
        float tone = hash(id + 9.1);
        vColor = tone < 0.33 ? vec3(1.0, 0.75, 0.3) : (tone < 0.66 ? vec3(0.4, 0.9, 1.0) : vec3(1.0, 0.45, 0.8));
    }
    gl_Position = vec4(p.x * 2.0 - 1.0, 1.0 - p.y * 2.0, 0.0, 1.0);
    gl_PointSize = max(1.0, size * unit);
}
"""

    /** Color premultiplicado: alfa 0 suma luz, alfa mayor cubre. */
    const val FRAGMENT = """
precision mediump float;
varying float vAlpha;
varying float vMode;
varying float vAngle;
varying vec3 vColor;

void main() {
    vec2 c = gl_PointCoord - vec2(0.5);
    float d = length(c) * 2.0;
    float soft = clamp(1.0 - d, 0.0, 1.0);
    float shape = 0.0;
    float cover = 0.0;
    if (vMode < 0.5) {
        shape = smoothstep(1.0, 0.25, d);
        cover = 0.8;
    } else if (vMode < 1.5) {
        float rays = max(0.0, 1.0 - abs(c.x) * 26.0) + max(0.0, 1.0 - abs(c.y) * 26.0);
        shape = soft * soft * soft + rays * soft * 0.8;
    } else if (vMode < 2.5) {
        vec2 dir = normalize(vec2(-0.55, 0.45));
        float along = dot(c, dir);
        float across = abs(c.x * dir.y - c.y * dir.x);
        float tail = smoothstep(-0.48, 0.3, along) * step(along, 0.3);
        shape = tail * smoothstep(0.012, 0.0, across) + smoothstep(0.045, 0.0, length(c - dir * 0.3));
    } else if (vMode < 3.5) {
        float x = c.x + c.y * 0.12;
        shape = smoothstep(0.022, 0.0, abs(x)) * (1.0 - abs(c.y) * 2.0);
        cover = 0.4;
    } else if (vMode < 4.5) {
        float s = sin(vAngle);
        float k = cos(vAngle);
        vec2 r = vec2(k * c.x - s * c.y, s * c.x + k * c.y);
        shape = smoothstep(1.0, 0.75, length(r * vec2(2.2, 3.8)));
        cover = 1.0;
    } else if (vMode < 5.5) {
        shape = soft * soft + smoothstep(0.3, 0.05, d);
    } else if (vMode < 6.5) {
        float ring = smoothstep(0.62, 0.92, d) * smoothstep(1.0, 0.92, d);
        float shineSpot = smoothstep(0.14, 0.0, length(c + vec2(0.16, 0.16)));
        shape = ring * 0.85 + shineSpot + soft * 0.06;
        cover = 0.25;
    } else {
        float rays = max(0.0, 1.0 - abs(c.x) * 14.0) + max(0.0, 1.0 - abs(c.y) * 14.0);
        shape = soft * soft + rays * soft * 0.6;
    }
    float a = clamp(shape * vAlpha, 0.0, 1.0);
    gl_FragColor = vec4(vColor * a, a * cover);
}
"""
}

/** Dibuja las capas sobre el fotograma actual. Debe usarse en el hilo que posee el contexto GL. */
internal class EffectRenderer(layers: List<EffectLayer>) {
    private val program: Int
    private val seedLocation: Int
    private val uniforms: IntArray
    private val prepared = layers.mapIndexed { index, layer ->
        val random = Random(17L * (index + 1) + layer.mode)
        val values = FloatArray(layer.count * 4) { random.nextFloat() }
        layer to ByteBuffer.allocateDirect(values.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(values); position(0) }
    }

    init {
        val vertex = compile(GLES20.GL_VERTEX_SHADER, Effects.VERTEX)
        val fragment = compile(GLES20.GL_FRAGMENT_SHADER, Effects.FRAGMENT)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertex)
        GLES20.glAttachShader(program, fragment)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            Log.w("NEXORA-Effects", "Link failed: ${GLES20.glGetProgramInfoLog(program)}")
            error("Effect program link failed")
        }
        seedLocation = GLES20.glGetAttribLocation(program, "aSeed")
        uniforms = listOf("uTime", "uMode", "uTop", "uBottom", "uScreen")
            .map { GLES20.glGetUniformLocation(program, it) }.toIntArray()
    }

    fun draw(seconds: Float, width: Int, height: Int) {
        GLES20.glUseProgram(program)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUniform1f(uniforms[0], seconds)
        GLES20.glUniform2f(uniforms[4], width.toFloat(), height.toFloat())
        GLES20.glEnableVertexAttribArray(seedLocation)
        prepared.forEach { (layer, seeds) ->
            GLES20.glUniform1f(uniforms[1], layer.mode.toFloat())
            GLES20.glUniform1f(uniforms[2], layer.top)
            GLES20.glUniform1f(uniforms[3], layer.bottom)
            GLES20.glVertexAttribPointer(seedLocation, 4, GLES20.GL_FLOAT, false, 0, seeds)
            GLES20.glDrawArrays(GLES20.GL_POINTS, 0, layer.count)
        }
        GLES20.glDisableVertexAttribArray(seedLocation)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] == GLES20.GL_TRUE) { "Effect shader failed: ${GLES20.glGetShaderInfoLog(shader)}" }
        return shader
    }
}
