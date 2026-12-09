@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.overplayer.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.launch

data class QueueEntry(val title: String, val artist: String, val track: AudioTrack?)

@Composable
fun MiniPlayer(
    modifier: Modifier, title: String, artist: String, track: AudioTrack?, playing: Boolean, progress: Float, carMode: Boolean,
    onOpen: () -> Unit, onPlay: () -> Unit, onNext: () -> Unit
) {
    val theme = LocalOpTheme.current
    val shape = RoundedCornerShape(34.dp)
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(260, easing = LinearEasing), label = "mini-progress")
    Box(
        modifier.fillMaxWidth().height(if (carMode) 78.dp else 66.dp).clip(shape).background(theme.surfaceHigh.copy(alpha = .97f))
            .border(1.dp, Color.White.copy(alpha = .07f), shape).clickable(onClick = onOpen)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverArt(track, title, Modifier.size(if (carMode) 56.dp else 46.dp), 999.dp, active = playing, showEq = false)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, color = theme.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MiniEq(Modifier.size(22.dp, 18.dp), theme.accent, theme.accent2, playing, title.hashCode(), 4)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(44.dp).clip(CircleShape).background(theme.accent).pressScale(onPlay), contentAlignment = Alignment.Center) {
                AnimatedContent(playing, transitionSpec = { scaleIn(initialScale = .5f) + fadeIn() togetherWith scaleOut(targetScale = .5f) + fadeOut() }, label = "mini-play") { pl ->
                    Icon(if (pl) Icons.Default.Pause else Icons.Default.PlayArrow, if (pl) "Pause" else "Play", tint = Color.White)
                }
            }
            IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, "Next", tint = Color.White) }
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(p).height(2.5.dp).background(theme.accent))
    }
}

@Composable
fun FullPlayer(
    modifier: Modifier, title: String, artist: String, track: AudioTrack?, playing: Boolean, favorite: Boolean,
    position: Long, duration: Long, shuffle: Boolean, repeatMode: Int, sleepMinutes: Int,
    queue: () -> List<QueueEntry>, queueIndex: Int, visible: Boolean, lyrics: @Composable () -> Unit,
    onCollapse: () -> Unit, onPlay: () -> Unit, onNext: () -> Unit, onPrev: () -> Unit, onSeek: (Long) -> Unit,
    onFavorite: () -> Unit, onShuffle: () -> Unit, onRepeat: () -> Unit, onSleep: (Int) -> Unit,
    onQueueSelect: (Int) -> Unit, onOpenEq: () -> Unit, onOpenTheme: () -> Unit,
    timeStyle: Int, onTimeStyle: (Int) -> Unit, skipSeconds: Int, onSkip: (Long) -> Unit
) {
    val theme = LocalOpTheme.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { 3 })
    val cover by rememberCover(track)
    val seed = (track?.title ?: title) + (track?.artist ?: artist)
    val fallbackAvg = remember(seed) { coverColors(seed).first }
    val rawAvg = cover?.avg?.takeIf { it != Color.Unspecified } ?: fallbackAvg
    val avg by animateColorAsState(rawAvg, tween(700), label = "avg")
    var sleepDialog by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val live = playing && visible

    Box(modifier.background(theme.bg)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to avg.copy(alpha = .60f), .55f to theme.glow.copy(alpha = .35f), 1f to theme.bg)))
        if (theme.style == PlayerStyle.FULLBLEED) {
            CoverArt(track, title, Modifier.fillMaxWidth().fillMaxHeight(.62f).align(Alignment.TopCenter), 0.dp, active = playing, showEq = false)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .30f), .35f to Color.Transparent, .62f to theme.bg.copy(alpha = .85f), .78f to theme.bg, 1f to theme.bg)))
        }
        if (theme.style == PlayerStyle.GLASS && visible) {
            val tr = rememberInfiniteTransition(label = "blobs")
            val dx by tr.animateFloat(-60f, 60f, infiniteRepeatable(tween(7000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "dx")
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Brush.radialGradient(listOf(theme.accent.copy(alpha = .38f), Color.Transparent), center = Offset(size.width * .15f + dx, size.height * .30f), radius = size.width * .8f), size.width * .8f, Offset(size.width * .15f + dx, size.height * .30f))
                drawCircle(Brush.radialGradient(listOf(theme.accent2.copy(alpha = .34f), Color.Transparent), center = Offset(size.width * .9f - dx, size.height * .62f), radius = size.width * .8f), size.width * .8f, Offset(size.width * .9f - dx, size.height * .62f))
            }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCollapse) { Icon(Icons.Default.KeyboardArrowDown, "Minimize", tint = Color.White, modifier = Modifier.size(30.dp)) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                    listOf("Now Playing", "Lyrics", "Queue").forEachIndexed { i, label ->
                        val sel = pager.currentPage == i
                        val c by animateColorAsState(if (sel) Color.White else theme.muted, tween(250), label = "tab")
                        val w by animateDpAsState(if (sel) 24.dp else 0.dp, tween(280), label = "tabw")
                        Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { scope.launch { pager.animateScrollToPage(i) } }.padding(horizontal = 11.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, color = c, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium)
                            Box(Modifier.padding(top = 4.dp).height(2.dp).width(w).clip(CircleShape).background(theme.accent))
                        }
                    }
                }
                IconButton(onClick = onOpenTheme) { Icon(Icons.Default.Palette, "Theme", tint = Color.White) }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                when (page) {
                    0 -> Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        SkipButton(false, skipSeconds) { onSkip(-skipSeconds * 1000L) }
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            when (theme.style) {
                                PlayerStyle.VINYL -> VinylDeck(track, title, live)
                                PlayerStyle.WAVE -> WaveCover(track, title, live, seed.hashCode())
                                PlayerStyle.GLASS -> GlassCover(track, title, live, seed.hashCode())
                                PlayerStyle.FULLBLEED -> Box(Modifier.fillMaxSize()) {
                                    MiniEq(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp), theme.accent, theme.accent2, live, seed.hashCode(), 40)
                                }
                            }
                        }
                        SkipButton(true, skipSeconds) { onSkip(skipSeconds * 1000L) }
                    }
                    1 -> lyrics()
                    else -> {
                        val items = remember(queueIndex) { queue() }
                        QueuePage(items, queueIndex, live, onQueueSelect)
                    }
                }
            }
            val centered = theme.style == PlayerStyle.FULLBLEED
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = if (centered) TextAlign.Center else TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    Text(artist, color = theme.muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = if (centered) TextAlign.Center else TextAlign.Start, modifier = Modifier.fillMaxWidth())
                }
                FavButton(favorite, onFavorite, Modifier.size(46.dp))
            }
            val total = duration.coerceAtLeast(1L).toFloat()
            Slider(
                value = (dragging ?: position.toFloat()).coerceIn(0f, total), onValueChange = { dragging = it },
                onValueChangeFinished = { dragging?.let { onSeek(it.toLong()) }; dragging = null },
                valueRange = 0f..total,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = theme.accent, inactiveTrackColor = Color.White.copy(alpha = .2f))
            )
            TimeDisplay(timeStyle, (dragging ?: position.toFloat()).toLong(), duration) { onTimeStyle((timeStyle + 1) % TimeStyleNames.size) }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onShuffle) { Icon(Icons.Default.Shuffle, "Shuffle", tint = if (shuffle) theme.accent else theme.muted) }
                IconButton(onClick = onPrev) { Icon(Icons.Default.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(36.dp)) }
                PlayButton(playing, onPlay)
                IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(36.dp)) }
                IconButton(onClick = onRepeat) {
                    Icon(if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, "Repeat", tint = if (repeatMode != Player.REPEAT_MODE_OFF) theme.accent else theme.muted)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = { sleepDialog = true }) { Icon(Icons.Default.Timer, "Sleep timer", tint = if (sleepMinutes > 0) theme.accent else theme.muted) }
                IconButton(onClick = onOpenEq) { Icon(Icons.Default.Equalizer, "Equalizer", tint = theme.muted) }
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(1) } }) { Icon(Icons.Default.MusicNote, "Lyrics", tint = if (pager.currentPage == 1) theme.accent else theme.muted) }
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(2) } }) { Icon(Icons.Default.QueueMusic, "Queue", tint = if (pager.currentPage == 2) theme.accent else theme.muted) }
            }
        }
    }
    if (sleepDialog) {
        AlertDialog(
            onDismissRequest = { sleepDialog = false }, containerColor = theme.surface,
            title = { Text("Sleep timer", color = Color.White) },
            text = { Column { listOf(0, 15, 30, 45, 60, 90).forEach { m -> TextButton(onClick = { onSleep(m); sleepDialog = false }) { Text(if (m == 0) "Off" else "$m minutes", color = if (m == sleepMinutes) theme.accent else Color.White) } } } },
            confirmButton = { TextButton(onClick = { sleepDialog = false }) { Text("Close", color = theme.accent) } }
        )
    }
}

@Composable
private fun PlayButton(playing: Boolean, onPlay: () -> Unit) {
    val theme = LocalOpTheme.current
    Box(
        Modifier.size(76.dp).shadow(22.dp, CircleShape, ambientColor = theme.accent, spotColor = theme.accent)
            .clip(CircleShape).background(Brush.radialGradient(listOf(theme.accent.copy(alpha = .35f), theme.accent.copy(alpha = .10f))))
            .border(2.dp, theme.accent, CircleShape).pressScale(onPlay),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(playing, transitionSpec = { scaleIn(initialScale = .4f) + fadeIn() togetherWith scaleOut(targetScale = .4f) + fadeOut() }, label = "playbtn") { pl ->
            Icon(if (pl) Icons.Default.Pause else Icons.Default.PlayArrow, if (pl) "Pause" else "Play", tint = Color.White, modifier = Modifier.size(38.dp))
        }
    }
}

@Composable
private fun VinylDeck(track: AudioTrack?, title: String, playing: Boolean) {
    val theme = LocalOpTheme.current
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (playing) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                angle = (angle + (now - last) / 1_000_000_000f * 50f) % 360f
                last = now
            }
        }
    }
    val arm by animateFloatAsState(if (playing) 20f else -6f, spring(dampingRatio = 0.7f, stiffness = 60f), label = "arm")
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val d = minOf(maxWidth * 0.92f, maxHeight * 0.94f)
        Box(Modifier.size(d)) {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = angle }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2
                    drawCircle(Color(0xFF050506), r)
                    var rr = r * 0.97f
                    while (rr > r * 0.42f) { drawCircle(Color.White.copy(alpha = .05f), rr, style = Stroke(1f)); rr -= r * 0.035f }
                    drawCircle(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = .16f), Color.Transparent, Color.Transparent, Color.White.copy(alpha = .16f), Color.Transparent)), r)
                    drawCircle(theme.accent.copy(alpha = .9f), r * 0.36f)
                }
                CoverArt(track, title, Modifier.fillMaxSize(0.30f), 999.dp, active = playing, showEq = false)
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color.Black))
            }
            Canvas(Modifier.fillMaxSize()) {
                val pivot = Offset(size.width * 0.93f, size.height * 0.07f)
                rotate(degrees = arm, pivot = pivot) {
                    val tip = Offset(pivot.x - size.width * 0.20f, pivot.y + size.height * 0.62f)
                    drawLine(Color(0xFFCFCFD4), pivot, tip, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
                    drawRoundRect(Color(0xFF2A2A2E), Offset(tip.x - 12.dp.toPx(), tip.y - 8.dp.toPx()), Size(24.dp.toPx(), 34.dp.toPx()), CornerRadius(5.dp.toPx()))
                }
                drawCircle(Color(0xFF9A9AA2), 16.dp.toPx(), pivot)
                drawCircle(Color(0xFF2A2A2E), 8.dp.toPx(), pivot)
            }
        }
    }
}

@Composable
private fun WaveCover(track: AudioTrack?, title: String, playing: Boolean, seed: Int) {
    val theme = LocalOpTheme.current
    val s by animateFloatAsState(if (playing) 1f else 0.9f, spring(dampingRatio = 0.6f, stiffness = 120f), label = "cover-scale")
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight) * 0.96f
            CoverArt(
                track, title,
                Modifier.size(side).graphicsLayer { scaleX = s; scaleY = s }.shadow(36.dp, RoundedCornerShape(30.dp), ambientColor = theme.accent, spotColor = theme.accent),
                30.dp, active = playing
            )
        }
        MiniEq(Modifier.fillMaxWidth().height(46.dp), theme.accent, theme.accent2, playing, seed, 36)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun GlassCover(track: AudioTrack?, title: String, playing: Boolean, seed: Int) {
    val theme = LocalOpTheme.current
    val s by animateFloatAsState(if (playing) 1f else 0.92f, spring(dampingRatio = 0.6f, stiffness = 120f), label = "glass-scale")
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight) * 0.96f
            val frame = RoundedCornerShape(40.dp)
            Box(
                Modifier.size(side).graphicsLayer { scaleX = s; scaleY = s }.clip(frame).background(Color.White.copy(alpha = .08f))
                    .border(1.2.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = .5f), theme.accent.copy(alpha = .4f), Color.Transparent)), frame).padding(12.dp)
            ) { CoverArt(track, title, Modifier.fillMaxSize(), 30.dp, active = playing) }
        }
        MiniEq(Modifier.fillMaxWidth().height(46.dp), theme.accent, theme.accent2, playing, seed, 40)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun QueuePage(queue: List<QueueEntry>, index: Int, playing: Boolean, onSelect: (Int) -> Unit) {
    val theme = LocalOpTheme.current
    val state = rememberLazyListState()
    LaunchedEffect(index) { if (index in queue.indices) state.animateScrollToItem((index - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize()) {
        Text("Up Next", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, modifier = Modifier.padding(top = 6.dp))
        Text("${queue.size} tracks", color = theme.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
        LazyColumn(Modifier.fillMaxSize(), state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(queue) { i, q ->
                val current = i == index
                val bgc by animateColorAsState(if (current) theme.accent.copy(alpha = .18f) else Color.White.copy(alpha = .05f), tween(250), label = "q-bg")
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(bgc).clickable { onSelect(i) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CoverArt(q.track, q.title, Modifier.size(48.dp), 13.dp, active = current && playing, showEq = false)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(q.title, color = if (current) theme.accent else Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(q.artist, color = theme.muted, fontSize = 12.sp, maxLines = 1)
                    }
                    if (current) MiniEq(Modifier.size(22.dp, 18.dp), theme.accent, theme.accent2, playing, i, 4)
                }
            }
        }
    }
}

val TimeStyleNames = listOf("Classic", "Remaining", "Big clock", "Percent", "Glow")

/** Tap to cycle through different ways of showing the song time. */
@Composable
private fun TimeDisplay(style: Int, position: Long, duration: Long, onClick: () -> Unit) {
    val theme = LocalOpTheme.current
    Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = style,
            transitionSpec = { (fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 3 }) togetherWith (fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 3 }) },
            label = "timestyle"
        ) { st ->
            val left = (duration - position).coerceAtLeast(0L)
            val percent = if (duration > 0) (position * 100 / duration).toInt().coerceIn(0, 100) else 0
            when (st) {
                0 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatTime(position), color = theme.muted, fontSize = 13.sp)
                    Text(formatTime(duration), color = theme.muted, fontSize = 13.sp)
                }
                1 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatTime(position), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("-" + formatTime(left), color = theme.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                2 -> Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatTime(position), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                    Text("  /  " + formatTime(duration), color = theme.muted, fontSize = 16.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
                3 -> Row(verticalAlignment = Alignment.Bottom) {
                    Text("$percent%", color = theme.accent, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    Text("  of " + formatTime(duration), color = theme.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        formatTime(position), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black,
                        style = androidx.compose.ui.text.TextStyle(shadow = Shadow(theme.accent, blurRadius = 26f))
                    )
                    Text("-" + formatTime(left) + " left", color = theme.muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SkipButton(forward: Boolean, seconds: Int, onClick: () -> Unit) {
    var spins by remember { mutableIntStateOf(0) }
    val rot by animateFloatAsState(spins * (if (forward) 360f else -360f), spring(dampingRatio = 0.6f, stiffness = 180f), label = "skiprot")
    Box(
        Modifier.padding(horizontal = 2.dp).size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = .10f))
            .border(1.dp, Color.White.copy(alpha = .12f), CircleShape).pressScale { spins++; onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (forward) Icons.Default.Refresh else Icons.Default.Replay,
            if (forward) "Forward $seconds seconds" else "Back $seconds seconds", tint = Color.White,
            modifier = Modifier.size(38.dp).graphicsLayer { rotationZ = rot }
        )
        Text("$seconds", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
