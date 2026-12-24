package com.nexora.wallpaper.render

import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Movimiento dentro de una imagen: regiones en pixeles de la imagen (ver assets/motion.txt). */
class MotionSpec(
    val rate: Float,
    val regionA: FloatArray,
    val regionB: FloatArray,
    val count: Int,
    val spinArea: FloatArray,
    val spinSpeed: FloatArray,
    val ray: FloatArray,
    val raySpeed: Float
)

object Motion {
    const val MAX_REGIONS = 14
    const val GRID_X = 100
    const val GRID_Y = 178

    private val types = mapOf("F" to 1f, "T" to 2f, "Z" to 3f, "P" to 4f, "B" to 5f, "W" to 6f, "G" to 7f)

    /** Cada linea: numero|ritmo|region;region;... */
    fun parse(line: String): Pair<Int, MotionSpec>? {
        if (line.isBlank() || line.startsWith("#")) return null
        val (number, rate, regions) = line.split('|')
        val a = FloatArray(MAX_REGIONS * 4)
        val b = FloatArray(MAX_REGIONS * 4)
        val spinArea = FloatArray(8)
        val spinSpeed = FloatArray(2)
        val ray = FloatArray(4)
        var raySpeed = 0f
        var count = 0
        var spins = 0
        for (region in regions.split(';')) {
            val parts = region.trim().split(' ')
            val v = FloatArray(parts.size - 1) { parts[it + 1].toFloat() }
            when (parts[0]) {
                "S" -> if (spins < 2) {
                    v.copyInto(spinArea, spins * 4, 0, 4)
                    spinSpeed[spins++] = v[4]
                }
                "R" -> {
                    v.copyInto(ray, 0, 0, 4)
                    raySpeed = v[4]
                }
                else -> if (count < MAX_REGIONS) {
                    v.copyInto(a, count * 4, 0, 4)
                    b[count * 4] = types.getValue(parts[0])
                    v.copyInto(b, count * 4 + 1, 4, v.size)
                    count++
                }
            }
        }
        return number.toInt() to MotionSpec(rate.toFloat(), a, b, count, spinArea, spinSpeed, ray, raySpeed)
    }

    // La malla se deforma en el vertex shader: es mucho mas liviano que calcular cada pixel.
    const val VERTEX = """
attribute vec2 aGrid;
uniform vec2 uCrop;
uniform vec2 uOffset;
uniform vec2 uImage;
uniform float uTime;
uniform vec4 uA[14];
uniform vec4 uB[14];
uniform int uCount;
varying vec2 vPos;
varying vec2 vFlow;
varying float vLight;
void main() {
    gl_Position = vec4(aGrid.x * 2.0 - 1.0, 1.0 - aGrid.y * 2.0, 0.0, 1.0);
    vec2 p = ((aGrid - 0.5) * uCrop + 0.5 + uOffset) * uImage;
    vec2 q = p;
    vec2 flow = vec2(0.0);
    float light = 0.0;
    for (int i = 0; i < 14; i++) {
        if (i >= uCount) break;
        vec4 a = uA[i];
        vec4 b = uB[i];
        vec2 n = (p - a.xy) / a.zw;
        float r = length(n);
        if (r >= 1.0) continue;
        if (b.x < 1.5) {
            flow += b.yz * (1.0 - smoothstep(0.35, 1.0, r));
        } else if (b.x < 2.5) {
            flow += vec2(-n.y * a.z, n.x * a.w) * b.y * (1.0 - smoothstep(0.55, 1.0, r));
        } else if (b.x < 3.5) {
            vec2 d = p - a.xy;
            flow += d / max(length(d), 1.0) * b.y * smoothstep(0.04, 0.3, r) * (1.0 - smoothstep(0.55, 1.0, r));
        } else if (b.x < 4.5) {
            vec2 d = p - b.yz;
            float k = clamp(length(d) / 320.0, 0.0, 1.0);
            float ang = b.w * sin(uTime * 2.6 - k * 1.6) * (1.0 - smoothstep(0.5, 1.0, r)) * k;
            float s = sin(ang);
            float c = cos(ang);
            q += vec2(c * d.x - s * d.y, s * d.x + c * d.y) - d;
        } else if (b.x < 5.5) {
            float m = 1.0 - smoothstep(0.55, 1.0, r);
            q += vec2(0.35 * b.y * sin(uTime * b.z * 0.5 + b.w), b.y * sin(uTime * b.z + b.w)) * m;
        } else if (b.x < 6.5) {
            float m = 1.0 - smoothstep(0.4, 1.0, r);
            q += vec2(sin(p.y / b.w + uTime * b.z), cos(p.x / b.w + uTime * b.z * 0.8)) * b.y * m;
        } else {
            light += (1.0 - smoothstep(0.0, 1.0, r)) * b.y * (0.5 + 0.5 * sin(uTime * b.z + b.w));
        }
    }
    // Junto a los bordes casi no se deforma, para que no se estiren los pixeles de la orilla.
    vec2 border = min(p, uImage - p);
    float edge = smoothstep(-20.0, 130.0, min(border.x, border.y));
    vPos = mix(p, q, edge);
    vFlow = flow * edge;
    vLight = light;
}
"""

    const val FRAGMENT = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTexture;
uniform vec2 uImage;
uniform float uTime;
uniform float uRate;
uniform vec4 uSpin0;
uniform vec4 uSpin1;
uniform vec2 uSpinSpeed;
uniform vec4 uRay;
uniform float uRaySpeed;
varying vec2 vPos;
varying vec2 vFlow;
varying float vLight;

vec3 pick(vec2 q) {
    return texture2D(uTexture, q / uImage).rgb;
}

vec3 spin(vec3 color, vec2 q, vec4 area, float speed) {
    if (area.z <= 0.0) return color;
    vec2 n = (q - area.xy) / area.zw;
    float r = length(n);
    if (r >= 1.0) return color;
    float angle = -mod(uTime * speed, 6.2831853);
    float s = sin(angle);
    float c = cos(angle);
    vec2 turned = area.xy + vec2(c * n.x - s * n.y, s * n.x + c * n.y) * area.zw;
    return mix(color, pick(turned), 1.0 - smoothstep(0.82, 1.0, r));
}

void main() {
    vec3 color;
    float moving = dot(vFlow, vFlow);
    if (moving > 0.25) {
        // Tres copias desfasadas cuyos pesos siempre suman uno: el flujo nunca salta.
        color = vec3(0.0);
        float base = uTime * uRate;
        for (int k = 0; k < 3; k++) {
            float phase = fract(base + float(k) / 3.0);
            float weight = (0.5 - 0.5 * cos(phase * 6.2831853)) / 1.5;
            color += pick(vPos - vFlow * (phase - 0.5)) * weight;
        }
    } else {
        color = pick(vPos);
    }
    color = spin(color, vPos, uSpin0, uSpinSpeed.x);
    color = spin(color, vPos, uSpin1, uSpinSpeed.y);

    float luma = dot(color, vec3(0.299, 0.587, 0.114));
    color += color * vLight * (0.35 + luma);
    if (uRay.z > 0.0) {
        vec2 d = vPos - uRay.xy;
        float far = length(d) / uRay.z;
        if (far < 1.0) {
            float angle = atan(d.y, d.x + 0.001);
            float beam = max(0.0, 0.55 * sin(angle * 9.0 + uTime * uRaySpeed) + 0.45 * sin(angle * 17.0 - uTime * uRaySpeed * 1.7));
            float fade = (1.0 - far) * smoothstep(0.02, 0.2, far);
            color += (vec3(1.0, 0.93, 0.8) - color * 0.5) * beam * beam * fade * uRay.w;
        }
    }
    // Destello diagonal que cruza la imagen cada 7 segundos.
    float sweep = mod(uTime, 7.0) * 0.6 - 0.8;
    float line = (vPos.x + vPos.y * 0.6) / (uImage.x + uImage.y * 0.6) - sweep;
    color += color * luma * exp(-line * line * 180.0) * 0.55;
    gl_FragColor = vec4(color, 1.0);
}
"""
}

/** Dibuja la textura sobre una malla deformada. Usar solo en el hilo GL. */
internal class MotionRenderer(private val spec: MotionSpec) {
    private val program: Int
    private val buffers = IntArray(2)
    private val indexCount = Motion.GRID_X * Motion.GRID_Y * 6
    private val grid: Int

    init {
        val vertex = compile(GLES20.GL_VERTEX_SHADER, Motion.VERTEX)
        val fragment = compile(GLES20.GL_FRAGMENT_SHADER, Motion.FRAGMENT)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertex)
        GLES20.glAttachShader(program, fragment)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            Log.w(TAG, "Link failed: ${GLES20.glGetProgramInfoLog(program)}")
            GLES20.glDeleteProgram(program)
            error("Motion program link failed")
        }
        grid = GLES20.glGetAttribLocation(program, "aGrid")

        val columns = Motion.GRID_X + 1
        val points = ByteBuffer.allocateDirect(columns * (Motion.GRID_Y + 1) * 2 * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (y in 0..Motion.GRID_Y) for (x in 0..Motion.GRID_X) {
            points.put(x.toFloat() / Motion.GRID_X).put(y.toFloat() / Motion.GRID_Y)
        }
        points.position(0)
        val indices = ByteBuffer.allocateDirect(indexCount * Short.SIZE_BYTES)
            .order(ByteOrder.nativeOrder()).asShortBuffer()
        for (y in 0 until Motion.GRID_Y) for (x in 0 until Motion.GRID_X) {
            val i = y * columns + x
            intArrayOf(i, i + 1, i + columns, i + columns, i + 1, i + columns + 1)
                .forEach { indices.put(it.toShort()) }
        }
        indices.position(0)
        GLES20.glGenBuffers(2, buffers, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, points.capacity() * Float.SIZE_BYTES, points, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, buffers[1])
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, indexCount * Short.SIZE_BYTES, indices, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    fun draw(
        texture: Int,
        cropX: Float, cropY: Float, offsetX: Float, seconds: Float
    ) {
        GLES20.glUseProgram(program)
        fun at(name: String) = GLES20.glGetUniformLocation(program, name)
        // Las regiones estan medidas sobre 756x1344; se escalan si la textura es distinta.
        GLES20.glUniform2f(at("uImage"), BASE_WIDTH, BASE_HEIGHT)
        GLES20.glUniform2f(at("uCrop"), cropX, cropY)
        GLES20.glUniform2f(at("uOffset"), offsetX, 0f)
        GLES20.glUniform1f(at("uTime"), seconds)
        GLES20.glUniform1f(at("uRate"), spec.rate)
        GLES20.glUniform4fv(at("uA"), Motion.MAX_REGIONS, spec.regionA, 0)
        GLES20.glUniform4fv(at("uB"), Motion.MAX_REGIONS, spec.regionB, 0)
        GLES20.glUniform1i(at("uCount"), spec.count)
        GLES20.glUniform4fv(at("uSpin0"), 1, spec.spinArea, 0)
        GLES20.glUniform4fv(at("uSpin1"), 1, spec.spinArea, 4)
        GLES20.glUniform2f(at("uSpinSpeed"), spec.spinSpeed[0], spec.spinSpeed[1])
        GLES20.glUniform4fv(at("uRay"), 1, spec.ray, 0)
        GLES20.glUniform1f(at("uRaySpeed"), spec.raySpeed)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glUniform1i(at("uTexture"), 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffers[0])
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, buffers[1])
        GLES20.glEnableVertexAttribArray(grid)
        GLES20.glVertexAttribPointer(grid, 2, GLES20.GL_FLOAT, false, 0, 0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        GLES20.glDisableVertexAttribArray(grid)
        // El resto del renderer usa arreglos en memoria: hay que soltar los buffers.
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            error("Motion shader failed: $log")
        }
        return shader
    }

    private companion object {
        const val TAG = "NEXORA-Motion"
        const val BASE_WIDTH = 756f
        const val BASE_HEIGHT = 1344f
    }
}
