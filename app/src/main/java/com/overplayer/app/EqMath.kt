package com.overplayer.app

import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Shared maths for the simple 5-band and the advanced 31-band equalizer. Both edit one 31-point curve. */
object EqMath {
    val simpleLabels = listOf("60", "230", "910", "3.6k", "14k")
    private val simpleFreqs = listOf(60.0, 230.0, 910.0, 3600.0, 14000.0)
    /** Position of each simple band on the 31-band scale (same formula the audio service uses). */
    private val positions: List<Float> = simpleFreqs.map { (31.0 * ln(it / 20.0) / ln(1000.0) - 1.0).toFloat() }

    fun cutoffHz(band: Int): Double = 20.0 * 1000.0.pow((band + 1) / 31.0)

    fun bandLabel(band: Int): String {
        val hz = cutoffHz(band)
        return when {
            hz >= 10000 -> "${(hz / 1000).roundToInt()}k"
            hz >= 1000 -> String.format(java.util.Locale.US, "%.1fk", hz / 1000)
            else -> hz.roundToInt().toString()
        }
    }

    fun expand(five: List<Float>): List<Float> = List(31) { i ->
        val x = i.toFloat()
        when {
            x <= positions.first() -> five.first()
            x >= positions.last() -> five.last()
            else -> {
                var k = 0
                while (k < 3 && x >= positions[k + 1]) k++
                val t = (x - positions[k]) / (positions[k + 1] - positions[k])
                val s = t * t * (3f - 2f * t)
                five[k] + (five[k + 1] - five[k]) * s
            }
        }.coerceIn(-12f, 12f)
    }

    fun sample(curve: List<Float>): List<Float> = positions.map { p ->
        val lo = floor(p).toInt().coerceIn(0, 30)
        val hi = (lo + 1).coerceIn(0, 30)
        val f = p - lo
        ((curve[lo] * (1f - f) + curve[hi] * f) * 2f).roundToInt() / 2f
    }

    val presets: LinkedHashMap<String, List<Float>> = linkedMapOf(
        "Flat" to listOf(0f, 0f, 0f, 0f, 0f),
        "Rock" to listOf(4f, 2f, -1.5f, 3f, 4.5f),
        "Pop" to listOf(-1f, 2.5f, 4f, 2f, -1f),
        "Jazz" to listOf(3f, 2f, -2f, 2f, 4f),
        "Classical" to listOf(4f, 2f, -1f, 2.5f, 3.5f),
        "Bass Boost" to listOf(7f, 4.5f, 0f, 0f, 0f),
        "Vocal" to listOf(-2f, 1f, 4.5f, 3f, -1f),
        "Electronic" to listOf(5f, 3f, 0f, 2.5f, 4.5f),
        "Hip-Hop" to listOf(5.5f, 3.5f, 0f, 1.5f, 3f),
        "Treble" to listOf(-2f, 0f, 1f, 5f, 7f)
    )
}

fun fmtDb(v: Float): String {
    val r = (v * 2f).roundToInt() / 2f
    return if (r == 0f) "0" else String.format(java.util.Locale.US, "%+.1f", r)
}
