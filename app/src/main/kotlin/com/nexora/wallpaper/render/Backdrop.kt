package com.nexora.wallpaper.render

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Copia pequena, borrosa y oscurecida de una imagen. Se amplia detras de la imagen completa para
 * rellenar la pantalla sin recortarla.
 */
fun blurredBackdrop(source: Bitmap): Bitmap {
    val width = 96
    val height = (width.toLong() * source.height / source.width).toInt().coerceIn(16, 384)
    val small = Bitmap.createScaledBitmap(source, width, height, true)
    var pixels = IntArray(width * height)
    small.getPixels(pixels, 0, width, 0, 0, width, height)
    if (small !== source) small.recycle()
    // Tres pasadas de promedio horizontal y vertical dan un difuminado suave.
    repeat(3) {
        pixels = average(pixels, width, height, 1, 0)
        pixels = average(pixels, width, height, 0, 1)
    }
    for (i in pixels.indices) {
        val c = pixels[i]
        pixels[i] = Color.rgb(Color.red(c) / 2, Color.green(c) / 2, Color.blue(c) / 2)
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

private fun average(input: IntArray, width: Int, height: Int, stepX: Int, stepY: Int): IntArray {
    val radius = 3
    val output = IntArray(input.size)
    for (y in 0 until height) {
        for (x in 0 until width) {
            var red = 0
            var green = 0
            var blue = 0
            for (k in -radius..radius) {
                val sx = (x + k * stepX).coerceIn(0, width - 1)
                val sy = (y + k * stepY).coerceIn(0, height - 1)
                val c = input[sy * width + sx]
                red += Color.red(c)
                green += Color.green(c)
                blue += Color.blue(c)
            }
            val count = radius * 2 + 1
            output[y * width + x] = Color.rgb(red / count, green / count, blue / count)
        }
    }
    return output
}
