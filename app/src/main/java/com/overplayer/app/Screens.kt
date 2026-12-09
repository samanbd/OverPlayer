@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.overplayer.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PageTitle(title: String, sub: String) {
    val theme = LocalOpTheme.current
    Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
        Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Text(sub, color = theme.muted, fontSize = 13.sp)
    }
}

// ------------------------------------------------------------------ Equalizer

private fun dbToY(v: Float, h: Float, pad: Float): Float = pad + (12f - v) / 24f * (h - 2 * pad)

@Composable
private fun EqBand(value: Float, onChange: (Float) -> Unit, modifier: Modifier, trackWidth: Dp = 6.dp) {
    val theme = LocalOpTheme.current
    val update by rememberUpdatedState(onChange)
    fun toDb(y: Float, h: Int, pad: Float): Float {
        val f = ((y - pad) / (h - 2 * pad)).coerceIn(0f, 1f)
        val raw = 12f - f * 24f
        val snapped = (raw * 2f).roundToInt() / 2f
        return if (abs(snapped) < 0.5f) 0f else snapped
    }
    Box(
        modifier
            .pointerInput(Unit) { detectTapGestures(onPress = { o -> update(toDb(o.y, size.height, 10.dp.toPx())) }) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(onDragStart = { o -> update(toDb(o.y, size.height, 10.dp.toPx())) }) { change, _ ->
                    change.consume()
                    update(toDb(change.position.y, size.height, 10.dp.toPx()))
                }
            }
    ) {
        val animated by animateFloatAsState(value, spring(stiffness = 700f), label = "band")
        Canvas(Modifier.fillMaxSize()) {
            val pad = 10.dp.toPx()
            val cx = size.width / 2
            val tw = trackWidth.toPx()
            drawRoundRect(Color.White.copy(alpha = .10f), Offset(cx - tw / 2, pad), Size(tw, size.height - 2 * pad), CornerRadius(tw / 2))
            val y0 = dbToY(0f, size.height, pad)
            val yv = dbToY(animated, size.height, pad)
            drawRoundRect(
                Brush.verticalGradient(listOf(theme.accent, theme.accent2), startY = minOf(y0, yv), endY = maxOf(y0, yv) + 1f),
                Offset(cx - tw / 2, minOf(y0, yv)), Size(tw, abs(yv - y0).coerceAtLeast(1f)), CornerRadius(tw / 2)
            )
            drawLine(Color.White.copy(alpha = .35f), Offset(cx - tw * 1.4f, y0), Offset(cx + tw * 1.4f, y0), 1.5f)
            drawCircle(theme.accent.copy(alpha = .30f), 15.dp.toPx(), Offset(cx, yv))
            drawCircle(Color.White, 8.dp.toPx(), Offset(cx, yv))
            drawCircle(theme.accent, 8.dp.toPx(), Offset(cx, yv), style = Stroke(2.5f.dp.toPx()))
        }
    }
}

@Composable
private fun EqCurve(values: List<Float>, modifier: Modifier) {
    val theme = LocalOpTheme.current
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val pad = 10.dp.toPx()
        val n = values.size
        val pts = values.mapIndexed { i, v -> Offset(size.width * (i + 0.5f) / n, dbToY(v, size.height, pad)) }
        val path = Path()
        path.moveTo(pts[0].x, pts[0].y)
        for (i in 0 until n - 1) {
            val p0 = pts[(i - 1).coerceAtLeast(0)]
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p3 = pts[(i + 2).coerceAtMost(n - 1)]
            path.cubicTo(
                p1.x + (p2.x - p0.x) / 6f, p1.y + (p2.y - p0.y) / 6f,
                p2.x - (p3.x - p1.x) / 6f, p2.y - (p3.y - p1.y) / 6f,
                p2.x, p2.y
            )
        }
        val fill = Path().apply { addPath(path); lineTo(pts.last().x, size.height); lineTo(pts.first().x, size.height); close() }
        drawPath(fill, Brush.verticalGradient(listOf(theme.accent.copy(alpha = .28f), Color.Transparent)))
        val zero = dbToY(0f, size.height, pad)
        drawLine(Color.White.copy(alpha = .12f), Offset(0f, zero), Offset(size.width, zero), 1.dp.toPx())
        drawPath(path, Brush.horizontalGradient(listOf(theme.accent2, theme.accent)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
fun EqualizerScreen(
    eq31: List<Float>, preset: String, enabled: Boolean, simple: Boolean, bass: Float, playing: Boolean, outputName: String,
    onEnabled: (Boolean) -> Unit, onSimple: (Boolean) -> Unit, onPreset: (String) -> Unit,
    onSimpleBand: (Int, Float) -> Unit, onBand31: (Int, Float) -> Unit, onReset: () -> Unit, onBass: (Float) -> Unit
) {
    val theme = LocalOpTheme.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 190.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Equalizer", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text(outputName, color = theme.muted, fontSize = 13.sp)
            }
            IconButton(onClick = onReset) { Icon(Icons.Default.RestartAlt, "Reset", tint = Color.White) }
            Switch(checked = enabled, onCheckedChange = onEnabled, colors = SwitchDefaults.colors(checkedTrackColor = theme.accent, checkedThumbColor = Color.White))
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf("Custom") + EqMath.presets.keys).forEach { name ->
                val sel = name == preset
                val bgc by animateColorAsState(if (sel) theme.accent else theme.surface, tween(250), label = "preset")
                Box(Modifier.clip(CircleShape).background(bgc).clickable(enabled = name != "Custom") { onPreset(name) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(name, color = if (sel) Color.White else theme.muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(CircleShape).background(theme.surface).padding(4.dp)) {
            listOf(true to "Simple  •  5 bands", false to "Advanced  •  31 bands").forEach { (mode, label) ->
                val sel = simple == mode
                val bgc by animateColorAsState(if (sel) theme.surfaceHigh else Color.Transparent, tween(250), label = "mode")
                Box(Modifier.weight(1f).clip(CircleShape).background(bgc).clickable { onSimple(mode) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (sel) Color.White else theme.muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Column(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(30.dp))
                .background(theme.surface).border(1.dp, Color.White.copy(alpha = .06f), RoundedCornerShape(30.dp)).padding(16.dp).animateContentSize()
        ) {
            AnimatedContent(simple, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(140)) }, label = "eqmode") { isSimple ->
                if (isSimple) SimpleEq(EqMath.sample(eq31), playing, onSimpleBand) else AdvancedEq(eq31, onBand31)
            }
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(theme.surface).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.GraphicEq, null, tint = theme.accent)
                Spacer(Modifier.width(10.dp))
                Text("Bass boost", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${bass.toInt()}%", color = theme.muted)
            }
            Slider(bass, onBass, valueRange = 0f..100f, enabled = enabled, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = theme.accent, inactiveTrackColor = Color.White.copy(alpha = .15f)))
        }
        Text(
            "Both modes edit the same 31-point curve, so you can start simple and fine-tune later. The effect is saved per output device (${outputName}). How many hardware bands are really used depends on your phone.",
            color = theme.muted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp)
        )
    }
}

@Composable
private fun SimpleEq(values: List<Float>, playing: Boolean, onChange: (Int, Float) -> Unit) {
    val theme = LocalOpTheme.current
    Column {
        Row(Modifier.fillMaxWidth()) {
            values.forEach { Text(fmtDb(it) + " dB", Modifier.weight(1f), textAlign = TextAlign.Center, color = theme.muted, fontSize = 11.sp) }
        }
        Box(Modifier.fillMaxWidth().height(240.dp)) {
            MiniEq(Modifier.fillMaxSize().alpha(.16f), theme.accent, theme.accent2, playing, 7, 40)
            EqCurve(values, Modifier.fillMaxSize())
            Row(Modifier.fillMaxSize()) {
                values.forEachIndexed { i, v -> EqBand(v, { onChange(i, it) }, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            EqMath.simpleLabels.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
        }
    }
}

@Composable
private fun AdvancedEq(values: List<Float>, onChange: (Int, Float) -> Unit) {
    val theme = LocalOpTheme.current
    val cell = 30.dp
    Column {
        Text("31 bands, drag any column. Scroll sideways for the full range.", color = theme.muted, fontSize = 11.sp, modifier = Modifier.padding(bottom = 8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Column {
                Box(Modifier.width(cell * 31).height(240.dp)) {
                    EqCurve(values, Modifier.fillMaxSize())
                    Row(Modifier.fillMaxSize()) {
                        values.forEachIndexed { i, v -> EqBand(v, { onChange(i, it) }, Modifier.width(cell).fillMaxHeight(), 5.dp) }
                    }
                }
                Row(Modifier.width(cell * 31).padding(top = 4.dp)) {
                    for (i in 0 until 31) Text(EqMath.bandLabel(i), Modifier.width(cell), textAlign = TextAlign.Center, color = theme.muted, fontSize = 8.sp, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("+12 dB", color = theme.muted, fontSize = 10.sp); Text("0 dB at the line", color = theme.muted, fontSize = 10.sp); Text("-12 dB", color = theme.muted, fontSize = 10.sp)
        }
    }
}

// ------------------------------------------------------------------ Theme picker

@Composable
fun ThemeScreen(selectedId: String, grid: Boolean, timeStyle: Int, onTheme: (String) -> Unit, onGrid: (Boolean) -> Unit, onTimeStyle: (Int) -> Unit) {
    val theme = LocalOpTheme.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 190.dp)) {
        PageTitle("Theme", "Pick a look. Colors, player layout and effects change together.")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OpThemes.all.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { t -> ThemeCard(t, t.id == selectedId, { onTheme(t.id) }, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Text("Song time on Now Playing", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 4.dp))
        Text("You can also tap the time on the player to switch.", color = theme.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 20.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeStyleNames.forEachIndexed { i, name ->
                val sel = i == timeStyle
                val bgc by animateColorAsState(if (sel) theme.accent else theme.surface, tween(250), label = "timechip")
                Box(Modifier.clip(CircleShape).background(bgc).clickable { onTimeStyle(i) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(name, color = if (sel) Color.White else theme.muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        Text("Library layout", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp))
        Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(CircleShape).background(theme.surface).padding(4.dp)) {
            listOf(true to "Pinterest grid", false to "Elegant list").forEach { (g, label) ->
                val sel = grid == g
                val bgc by animateColorAsState(if (sel) theme.accent else Color.Transparent, tween(250), label = "layout")
                Box(Modifier.weight(1f).clip(CircleShape).background(bgc).clickable { onGrid(g) }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (sel) Color.White else theme.muted, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(t: OpTheme, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val borderColor by animateColorAsState(if (selected) t.accent else Color.White.copy(alpha = .08f), tween(300), label = "tb")
    val shape = RoundedCornerShape(26.dp)
    Column(modifier.clip(shape).background(t.surface).border(2.dp, borderColor, shape).pressScale(onClick).padding(10.dp)) {
        Box(Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(t.glow, t.bg)))) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                when (t.style) {
                    PlayerStyle.VINYL -> {
                        drawCircle(Color(0xFF050506), w * 0.30f, Offset(w * 0.5f, h * 0.40f))
                        drawCircle(t.accent, w * 0.11f, Offset(w * 0.5f, h * 0.40f))
                        drawLine(Color(0xFFCFCFD4), Offset(w * 0.86f, h * 0.06f), Offset(w * 0.62f, h * 0.44f), 4.dp.toPx(), StrokeCap.Round)
                    }
                    PlayerStyle.WAVE -> {
                        drawRoundRect(Brush.linearGradient(listOf(t.accent, t.accent2)), Offset(w * 0.22f, h * 0.08f), Size(w * 0.56f, h * 0.50f), CornerRadius(18.dp.toPx()))
                    }
                    PlayerStyle.FULLBLEED -> {
                        drawRect(Brush.verticalGradient(listOf(t.accent, t.accent2, Color.Transparent)), Offset(0f, 0f), Size(w, h * 0.62f))
                    }
                    PlayerStyle.GLASS -> {
                        drawCircle(t.accent.copy(alpha = .45f), w * 0.30f, Offset(w * 0.2f, h * 0.2f))
                        drawRoundRect(Color.White.copy(alpha = .12f), Offset(w * 0.2f, h * 0.08f), Size(w * 0.6f, h * 0.5f), CornerRadius(22.dp.toPx()))
                        drawRoundRect(Color.White.copy(alpha = .35f), Offset(w * 0.2f, h * 0.08f), Size(w * 0.6f, h * 0.5f), CornerRadius(22.dp.toPx()), style = Stroke(1.5f.dp.toPx()))
                    }
                }
                val bars = 14
                for (i in 0 until bars) {
                    val bh = h * (0.05f + 0.12f * (0.5f + 0.5f * kotlin.math.sin(i * 0.9f)))
                    drawRoundRect(t.accent, Offset(w * 0.10f + i * (w * 0.8f / bars), h * 0.70f - bh), Size(w * 0.04f, bh), CornerRadius(3.dp.toPx()))
                }
                drawRoundRect(Color.White.copy(alpha = .2f), Offset(w * 0.1f, h * 0.78f), Size(w * 0.8f, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                drawRoundRect(t.accent, Offset(w * 0.1f, h * 0.78f), Size(w * 0.35f, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                drawCircle(t.accent, 15.dp.toPx(), Offset(w * 0.5f, h * 0.90f))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Text(t.subtitle, color = t.muted, fontSize = 11.sp, maxLines = 2)
            }
            if (selected) Icon(Icons.Default.CheckCircle, "Selected", tint = t.accent)
        }
    }
}

// ------------------------------------------------------------------ Settings

@Composable
fun SettingsScreen(
    carMode: Boolean, bluetoothOutput: Boolean, outputName: String, sleepMinutes: Int, skipSeconds: Int,
    onCarMode: (Boolean) -> Unit, onSleep: (Int) -> Unit, onSkipSeconds: (Int) -> Unit
) {
    val theme = LocalOpTheme.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 190.dp)) {
        PageTitle("Settings", "Output, driving mode and sleep timer")
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.surface).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.BluetoothAudio, null, tint = theme.accent); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (bluetoothOutput) outputName else "Phone speaker", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(if (bluetoothOutput) "Bluetooth audio route detected" else "No Bluetooth audio route", color = theme.muted, fontSize = 12.sp)
                }
                Icon(if (bluetoothOutput) Icons.Default.CheckCircle else Icons.Default.Info, null, tint = if (bluetoothOutput) theme.accent else theme.muted)
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.surface).clickable { onCarMode(!carMode) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DirectionsCar, null, tint = theme.accent); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Car mode", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Larger controls for driving", color = theme.muted, fontSize = 12.sp)
                }
                Switch(checked = carMode, onCheckedChange = onCarMode, colors = SwitchDefaults.colors(checkedTrackColor = theme.accent, checkedThumbColor = Color.White))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.surface).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, null, tint = theme.accent); Spacer(Modifier.width(12.dp))
                    Text("Sleep timer", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 15, 30, 45, 60, 90).forEach { m ->
                        val sel = sleepMinutes == m
                        val bgc by animateColorAsState(if (sel) theme.accent else theme.surfaceHigh, tween(250), label = "sleep")
                        Box(Modifier.clip(CircleShape).background(bgc).clickable { onSleep(m) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                            Text(if (m == 0) "Off" else "${m}m", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.surface).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Replay, null, tint = theme.accent); Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Skip buttons", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("Seconds to jump with the buttons beside the cover", color = theme.muted, fontSize = 12.sp)
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        val sel = skipSeconds == sec
                        val bgc by animateColorAsState(if (sel) theme.accent else theme.surfaceHigh, tween(250), label = "skipchip")
                        Box(Modifier.clip(CircleShape).background(bgc).clickable { onSkipSeconds(sec) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                            Text("${sec}s", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
            Text("Supported formats depend on your phone's codecs. OverPlayer scans the audio on the device and plays it with Media3.", color = theme.muted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}
