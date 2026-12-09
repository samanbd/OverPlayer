package com.overplayer.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

enum class PlayerStyle { VINYL, WAVE, FULLBLEED, GLASS }

data class OpTheme(
    val id: String, val title: String, val subtitle: String,
    val bg: Color, val surface: Color, val surfaceHigh: Color,
    val accent: Color, val accent2: Color, val muted: Color,
    val glow: Color, val style: PlayerStyle
)

object OpThemes {
    val Crimson = OpTheme("crimson", "Crimson", "Black & red, vinyl deck",
        Color(0xFF0A0A0C), Color(0xFF16161A), Color(0xFF222228), Color(0xFFE5172E), Color(0xFFFF5A5F), Color(0xFFB4B4BC), Color(0xFF5E0B16), PlayerStyle.VINYL)
    val Azure = OpTheme("azure", "Azure", "Midnight blue, live waveform",
        Color(0xFF060914), Color(0xFF111729), Color(0xFF1B2440), Color(0xFF2AA9FF), Color(0xFF5B5BFF), Color(0xFFA9B4CC), Color(0xFF0F2A66), PlayerStyle.WAVE)
    val Sunset = OpTheme("sunset", "Sunset", "Full-bleed cover, amber glow",
        Color(0xFF09090B), Color(0xFF18181B), Color(0xFF242428), Color(0xFFFF9A1F), Color(0xFFFF5E3A), Color(0xFFB9B4AC), Color(0xFF5A3208), PlayerStyle.FULLBLEED)
    val Glass = OpTheme("glass", "Aurora Glass", "Purple glass, frosted panels",
        Color(0xFF09061A), Color(0xFF181030), Color(0xFF241A48), Color(0xFFC050FF), Color(0xFF5E6BFF), Color(0xFFB7AEDB), Color(0xFF4A1A7A), PlayerStyle.GLASS)
    val all = listOf(Crimson, Azure, Sunset, Glass)
    fun byId(id: String): OpTheme = all.firstOrNull { it.id == id } ?: Crimson
}

val LocalOpTheme = compositionLocalOf { OpThemes.Crimson }

/** Returns a theme whose colors glide to the target, so switching themes is animated. */
@Composable
fun animatedTheme(target: OpTheme): OpTheme {
    val spec = tween<Color>(550)
    val bg by animateColorAsState(target.bg, spec, label = "t-bg")
    val surface by animateColorAsState(target.surface, spec, label = "t-surface")
    val surfaceHigh by animateColorAsState(target.surfaceHigh, spec, label = "t-surfaceHigh")
    val accent by animateColorAsState(target.accent, spec, label = "t-accent")
    val accent2 by animateColorAsState(target.accent2, spec, label = "t-accent2")
    val muted by animateColorAsState(target.muted, spec, label = "t-muted")
    val glow by animateColorAsState(target.glow, spec, label = "t-glow")
    return target.copy(bg = bg, surface = surface, surfaceHigh = surfaceHigh, accent = accent, accent2 = accent2, muted = muted, glow = glow)
}

/** Deterministic two-color gradient for tracks, so every song gets its own look even without a cover. */
fun coverColors(seed: String): Pair<Color, Color> {
    val h = seed.hashCode().toLong() and 0x7fffffffL
    val hue = (h % 360L).toFloat()
    val shift = ((h / 360L) % 60L).toFloat() + 30f
    return Color.hsv(hue, 0.62f, 0.92f) to Color.hsv((hue + shift) % 360f, 0.78f, 0.42f)
}
