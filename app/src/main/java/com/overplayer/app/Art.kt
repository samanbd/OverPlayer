package com.overplayer.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.sin

data class CoverData(val image: ImageBitmap?, val avg: Color)

/** Loads cover art for a track: thumbnail API, embedded picture, then the old album-art URI. Cached in memory. */
object ArtLoader {
    private val cache = LruCache<Long, CoverData>(48)

    fun peek(id: Long): CoverData? = cache.get(id)

    suspend fun load(context: Context, track: AudioTrack): CoverData {
        cache.get(track.id)?.let { return it }
        val data = withContext(Dispatchers.IO) { decode(context, track) }
        cache.put(track.id, data)
        return data
    }

    private fun decode(context: Context, track: AudioTrack): CoverData {
        var bmp: Bitmap? = null
        if (Build.VERSION.SDK_INT >= 29) {
            bmp = runCatching { context.contentResolver.loadThumbnail(track.uri, android.util.Size(640, 640), null) }.getOrNull()
        }
        if (bmp == null) {
            val r = MediaMetadataRetriever()
            bmp = try {
                r.setDataSource(context, track.uri)
                r.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            } catch (e: Exception) {
                null
            } finally {
                runCatching { r.release() }
            }
        }
        if (bmp == null && track.albumId > 0) {
            bmp = runCatching {
                context.contentResolver.openInputStream(Uri.parse("content://media/external/audio/albumart/${track.albumId}"))?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
        val b = bmp ?: return CoverData(null, Color.Unspecified)
        val scaled = if (b.width > 900) Bitmap.createScaledBitmap(b, 900, (900f * b.height / b.width).toInt().coerceAtLeast(1), true) else b
        val px = Bitmap.createScaledBitmap(scaled, 1, 1, true).getPixel(0, 0)
        return CoverData(scaled.asImageBitmap(), Color(px))
    }
}

/** null = still loading, CoverData(image = null) = the track has no art. */
@Composable
fun rememberCover(track: AudioTrack?): State<CoverData?> {
    val context = LocalContext.current
    return produceState<CoverData?>(track?.let { ArtLoader.peek(it.id) }, track?.id) {
        value = if (track == null) null else ArtLoader.peek(track.id) ?: ArtLoader.load(context.applicationContext, track)
    }
}

/** Levels for an equalizer-style animation. Uses real audio data when the visualizer is live, else a lively simulation. */
@Composable
fun rememberEqLevels(active: Boolean, seed: Int, bars: Int): State<FloatArray> {
    val state = remember { mutableStateOf(FloatArray(bars) { 0.12f }) }
    LaunchedEffect(active, seed, bars) {
        if (!active) {
            state.value = FloatArray(bars) { i -> 0.12f + 0.28f * (0.5f + 0.5f * sin((seed % 97) * 0.13f + i * 0.9f)) }
            return@LaunchedEffect
        }
        val smooth = FloatArray(bars) { 0.12f }
        val phase = FloatArray(bars) { i -> ((seed.toLong() and 0xffff) * 31 + i * 57).toInt() % 628 / 100f }
        val speed = FloatArray(bars) { i -> 1.4f + ((seed.toLong() and 0xffff).toInt() + i * 13) % 17 / 6f }
        while (true) {
            val t = withFrameNanos { it } / 1_000_000_000f
            val src: FloatArray? = if (PlaybackService.isVisualizerLive()) PlaybackService.visualizerLevels() else null
            for (i in 0 until bars) {
                val target = if (src != null && src.isNotEmpty()) {
                    src[(i * src.size / bars).coerceIn(0, src.size - 1)].coerceIn(0.08f, 1f)
                } else {
                    0.2f + 0.6f * (0.5f + 0.5f * sin(t * speed[i] + phase[i])) * (0.65f + 0.35f * sin(t * 0.9f + i * 0.4f))
                }
                smooth[i] += (target - smooth[i]) * 0.3f
            }
            state.value = smooth.copyOf()
        }
    }
    return state
}

@Composable
fun MiniEq(modifier: Modifier, color: Color, color2: Color, active: Boolean, seed: Int, bars: Int) {
    val levels = rememberEqLevels(active, seed, bars)
    Canvas(modifier) {
        val l = levels.value
        val n = l.size
        if (n == 0) return@Canvas
        val gap = size.width / n * 0.35f
        val bw = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
        for (i in 0 until n) {
            val h = (size.height * l[i]).coerceAtLeast(bw)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(color2, color), startY = size.height - h, endY = size.height),
                topLeft = Offset(i * (bw + gap), size.height - h),
                size = Size(bw, h),
                cornerRadius = CornerRadius(bw / 2, bw / 2)
            )
        }
    }
}

/** Cover art. Without a cover it draws a unique gradient, the title's first letter and an equalizer. */
@Composable
fun CoverArt(
    track: AudioTrack?, title: String, modifier: Modifier = Modifier, corner: Dp = 20.dp,
    active: Boolean = false, showEq: Boolean = true, bars: Int = 9
) {
    val cover by rememberCover(track)
    val seed = if (track != null) track.title + track.artist else title
    val colors = remember(seed) { coverColors(seed) }
    val data = cover
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(Brush.linearGradient(listOf(colors.first, colors.second))),
        contentAlignment = Alignment.Center
    ) {
        if (data != null && data.image == null) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val letterSize = (maxWidth.value * 0.42f).coerceIn(12f, 140f)
                Text(
                    seed.firstOrNull()?.uppercase() ?: "♪",
                    color = Color.White.copy(alpha = .22f), fontSize = letterSize.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.TopStart).padding(start = maxWidth * 0.1f, top = maxWidth * 0.02f)
                )
                if (showEq) {
                    MiniEq(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.78f).fillMaxHeight(0.42f).padding(bottom = maxWidth * 0.1f),
                        color = Color.White.copy(alpha = .92f), color2 = Color.White.copy(alpha = .5f),
                        active = active, seed = seed.hashCode(), bars = bars
                    )
                }
            }
        }
        AnimatedVisibility(visible = data?.image != null, enter = fadeIn(tween(380)), modifier = Modifier.fillMaxSize()) {
            data?.image?.let {
                Image(bitmap = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
fun FavButton(on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Color.White) {
    val theme = LocalOpTheme.current
    val s by animateFloatAsState(if (on) 1f else 0.85f, spring(dampingRatio = 0.35f, stiffness = 420f), label = "fav")
    Box(modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(
            if (on) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite",
            tint = if (on) theme.accent else tint,
            modifier = Modifier.size(22.dp).graphicsLayer { scaleX = s; scaleY = s }
        )
    }
}

/** Springy press feedback + click. */
fun Modifier.pressScale(onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "press")
    this.graphicsLayer { scaleX = s; scaleY = s }.clickable(interactionSource = src, indication = null, onClick = onClick)
}

/** Items fade and slide in one after another. */
fun Modifier.staggerIn(index: Int): Modifier = composed {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(if (index < 12) index * 35L else 0L)
        shown = true
    }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(420), label = "in-a")
    val y by animateFloatAsState(if (shown) 0f else 44f, spring(stiffness = Spring.StiffnessLow), label = "in-y")
    this.graphicsLayer { alpha = a; translationY = y }
}

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return String.format(java.util.Locale.US, "%d:%02d", total / 60, total % 60)
}
