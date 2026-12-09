@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.overplayer.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OverPlayerApp(
    tracks: List<AudioTrack>, controller: MediaController?, selectedTab: Int, onTab: (Int) -> Unit,
    onRefresh: () -> Unit, permissionGranted: Boolean, onRequestPermission: () -> Unit,
    outputName: String, bluetoothOutput: Boolean, onRequestVisualizerPermission: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { PlayerDataStore(context) }
    val lyricsRepository = remember { LyricsRepository(context) }
    val byId = remember(tracks) { tracks.associateBy { it.id } }

    var themeId by remember { mutableStateOf(store.getString("theme_id", "crimson")) }
    val theme = animatedTheme(OpThemes.byId(themeId))
    var viewGrid by remember { mutableStateOf(store.getString("view_mode", "grid") == "grid") }
    var favorites by remember { mutableStateOf(store.favorites()) }
    var history by remember { mutableStateOf(store.history()) }
    var playlists by remember { mutableStateOf(store.playlists()) }
    var section by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var activePlaylist by remember { mutableStateOf<String?>(null) }
    var activeFolder by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var addTarget by remember { mutableStateOf<AudioTrack?>(null) }
    var carMode by remember { mutableStateOf(store.getBoolean("car_mode", false) || bluetoothOutput) }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var timeStyle by remember { mutableIntStateOf(store.getString("time_style", "0").toIntOrNull() ?: 0) }
    var skipSeconds by remember { mutableIntStateOf(store.getString("skip_seconds", "10").toIntOrNull() ?: 10) }

    var eq31 by remember { mutableStateOf(List(31) { 0f }) }
    var eqPreset by remember { mutableStateOf("Flat") }
    var eqEnabled by remember { mutableStateOf(store.getBoolean("eq_enabled", true)) }
    var eqSimple by remember { mutableStateOf(store.getBoolean("eq_simple_mode", true)) }
    var bass by remember { mutableFloatStateOf(0f) }

    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var shuffle by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    val currentId = controller?.currentMediaItem?.mediaId?.toLongOrNull()
    val currentTrack = currentId?.let { byId[it] }
    val hasItem = controller?.currentMediaItem != null
    val title = controller?.mediaMetadata?.title?.toString() ?: "Choose a track"
    val artist = controller?.mediaMetadata?.artist?.toString() ?: "Your music, your space"

    val expand = remember { Animatable(0f) }
    val playerVisible by remember { derivedStateOf { expand.value > 0.001f } }
    val playerOpen by remember { derivedStateOf { expand.value > 0.05f } }
    val sheetSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 220f)

    LaunchedEffect(bluetoothOutput) {
        if (bluetoothOutput) { carMode = true; store.putBoolean("car_mode", true) }
        else if (!store.getBoolean("car_mode", false)) carMode = false
    }
    LaunchedEffect(outputName) {
        val parsed = store.getString("eq31_$outputName", store.getString("eq31_default", "")).split(",").mapNotNull { it.toFloatOrNull() }
        eq31 = if (parsed.size == 31) parsed else List(31) { 0f }
        eqPreset = store.getString("eq_preset_$outputName", "Flat")
        bass = store.getString("eq_bass_$outputName", "0").toFloatOrNull() ?: 0f
    }
    LaunchedEffect(controller, eq31, eqEnabled, bass) {
        if (controller != null) {
            PlaybackService.applyAdvancedEqualizer(eq31)
            PlaybackService.applyBassLevel(bass.toInt())
            PlaybackService.setEqualizerEnabled(eqEnabled)
        }
    }
    LaunchedEffect(currentId) { currentId?.let { store.addHistory(it); history = store.history() } }
    LaunchedEffect(controller) {
        while (true) {
            controller?.let {
                position = it.currentPosition.coerceAtLeast(0)
                duration = it.duration.takeIf { d -> d > 0 } ?: 0L
                isPlaying = it.isPlaying
                shuffle = it.shuffleModeEnabled
                repeatMode = it.repeatMode
            }
            delay(250)
        }
    }

    fun playList(items: List<AudioTrack>, start: Int = 0) {
        if (items.isEmpty()) return
        val c = controller ?: return
        val media = items.map { track ->
            MediaItem.Builder().setMediaId(track.id.toString()).setUri(track.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).setAlbumTitle(track.album)
                        .setArtworkUri(android.net.Uri.parse("content://media/external/audio/albumart/${track.albumId}")).build()
                ).build()
        }
        c.setMediaItems(media, start, 0L); c.prepare(); c.play()
        if (!store.getBoolean("viz_asked", false)) { store.putBoolean("viz_asked", true); onRequestVisualizerPermission() }
        scope.launch { expand.animateTo(1f, sheetSpring) }
    }
    fun toggleFavorite(id: Long) { store.setFavorite(id, !favorites.contains(id)); favorites = store.favorites() }
    fun saveEq(curve: List<Float>, preset: String) {
        eq31 = curve; eqPreset = preset
        store.putString("eq31_$outputName", curve.joinToString(","))
        store.putString("eq31_default", curve.joinToString(","))
        store.putString("eq_preset_$outputName", preset)
    }

    BackHandler(enabled = !playerOpen && (activePlaylist != null || activeFolder != null)) { activePlaylist = null; activeFolder = null }
    BackHandler(enabled = playerOpen) { scope.launch { expand.animateTo(0f, sheetSpring) } }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = theme.accent, secondary = theme.accent2, background = theme.bg, surface = theme.surface,
            onBackground = Color.White, onSurface = Color.White, surfaceVariant = theme.surfaceHigh
        )
    ) {
        CompositionLocalProvider(LocalOpTheme provides theme) {
            BoxWithConstraints(Modifier.fillMaxSize().background(theme.bg)) {
                val heightPx = constraints.maxHeight.toFloat()
                val dragState = rememberDraggableState { delta ->
                    scope.launch { expand.snapTo((expand.value - delta / heightPx).coerceIn(0f, 1f)) }
                }
                val onStop: suspend CoroutineScope.(Float) -> Unit = { v ->
                    val target = when { v > 900f -> 0f; v < -900f -> 1f; expand.value > 0.5f -> 1f; else -> 0f }
                    expand.animateTo(target, sheetSpring)
                }

                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(theme.glow.copy(alpha = .55f), Color.Transparent), endY = heightPx * 0.45f)))

                val ctx = LibCtx(
                    favorites = favorites, currentId = currentId, playing = isPlaying, grid = viewGrid,
                    onPlay = { items, start -> playList(items, start) },
                    onFavorite = { id -> toggleFavorite(id) },
                    onAddToPlaylist = { t -> addTarget = t }
                )
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    AnimatedContent(
                        targetState = selectedTab, modifier = Modifier.weight(1f),
                        transitionSpec = {
                            if (targetState > initialState) (slideInHorizontally(tween(320)) { it / 10 } + fadeIn(tween(320))) togetherWith (slideOutHorizontally(tween(200)) { -it / 10 } + fadeOut(tween(160)))
                            else (slideInHorizontally(tween(320)) { -it / 10 } + fadeIn(tween(320))) togetherWith (slideOutHorizontally(tween(200)) { it / 10 } + fadeOut(tween(160)))
                        },
                        label = "tabs"
                    ) { tab ->
                        when (tab) {
                            0 -> HomeScreen(
                                tracks, ctx, section, { section = it }, query, { query = it },
                                onToggleGrid = { viewGrid = !viewGrid; store.putString("view_mode", if (viewGrid) "grid" else "list") },
                                onRefresh = onRefresh, permissionGranted = permissionGranted, onRequestPermission = onRequestPermission,
                                playlists = playlists, activePlaylist = activePlaylist, onOpenPlaylist = { activePlaylist = it },
                                onCreatePlaylist = { showCreatePlaylist = true },
                                onDeletePlaylist = { n -> store.deletePlaylist(n); playlists = store.playlists() },
                                onMoveInPlaylist = { n, from, to -> store.reorderPlaylist(n, from, to); playlists = store.playlists() },
                                onRemoveFromPlaylist = { n, id -> store.removeTrackFromPlaylist(n, id); playlists = store.playlists() },
                                activeFolder = activeFolder, onOpenFolder = { activeFolder = it },
                                history = history, playCounts = store.playCounts()
                            )
                            1 -> OverLyricsScreen(currentId, title, artist, currentTrack?.album, duration, position, lyricsRepository, store)
                            2 -> EqualizerScreen(
                                eq31 = eq31, preset = eqPreset, enabled = eqEnabled, simple = eqSimple, bass = bass, playing = isPlaying, outputName = outputName,
                                onEnabled = { eqEnabled = it; store.putBoolean("eq_enabled", it) },
                                onSimple = { eqSimple = it; store.putBoolean("eq_simple_mode", it) },
                                onPreset = { name -> EqMath.presets[name]?.let { saveEq(EqMath.expand(it), name) } },
                                onSimpleBand = { i, v ->
                                    val five = EqMath.sample(eq31).toMutableList(); five[i] = v
                                    saveEq(EqMath.expand(five), "Custom")
                                },
                                onBand31 = { i, v -> saveEq(eq31.toMutableList().also { it[i] = v }, "Custom") },
                                onReset = { saveEq(List(31) { 0f }, "Flat"); bass = 0f; store.putString("eq_bass_$outputName", "0") },
                                onBass = { bass = it; store.putString("eq_bass_$outputName", it.toInt().toString()) }
                            )
                            3 -> ThemeScreen(
                                themeId, viewGrid, timeStyle,
                                { themeId = it; store.putString("theme_id", it) },
                                { g -> viewGrid = g; store.putString("view_mode", if (g) "grid" else "list") },
                                { st -> timeStyle = st; store.putString("time_style", st.toString()) }
                            )
                            else -> SettingsScreen(
                                carMode, bluetoothOutput, outputName, sleepMinutes, skipSeconds,
                                onCarMode = { carMode = it; store.putBoolean("car_mode", it) },
                                onSleep = { m -> sleepMinutes = m; if (m == 0) PlaybackService.cancelSleepTimer() else PlaybackService.startSleepTimer(m) },
                                onSkipSeconds = { sec -> skipSeconds = sec; store.putString("skip_seconds", sec.toString()) }
                            )
                        }
                    }
                }

                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)
                        .graphicsLayer { translationY = expand.value * 170.dp.toPx(); alpha = 1f - expand.value }
                ) {
                    if (hasItem) {
                        MiniPlayer(
                            Modifier.padding(horizontal = 14.dp).padding(bottom = 8.dp).draggable(dragState, Orientation.Vertical, onDragStopped = onStop),
                            title, artist, currentTrack, isPlaying, if (duration > 0) position.toFloat() / duration else 0f, carMode,
                            onOpen = { scope.launch { expand.animateTo(1f, sheetSpring) } },
                            onPlay = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                            onNext = { controller?.seekToNextMediaItem() }
                        )
                    }
                    FloatingNav(selectedTab, onTab)
                }

                run {
                    val queue: () -> List<QueueEntry> = {
                        val count = controller?.mediaItemCount ?: 0
                        (0 until count).mapNotNull { i ->
                            controller?.getMediaItemAt(i)?.let { item ->
                                QueueEntry(item.mediaMetadata.title?.toString() ?: "Unknown track", item.mediaMetadata.artist?.toString() ?: "Unknown artist", item.mediaId.toLongOrNull()?.let { byId[it] })
                            }
                        }
                    }
                    FullPlayer(
                        modifier = Modifier.fillMaxSize().graphicsLayer { translationY = (1f - expand.value) * heightPx }
                            .draggable(dragState, Orientation.Vertical, onDragStopped = onStop),
                        title = title, artist = artist, track = currentTrack, playing = isPlaying,
                        favorite = currentId != null && favorites.contains(currentId),
                        position = if (playerVisible) position else 0L, duration = if (playerVisible) duration else 0L, shuffle = shuffle, repeatMode = repeatMode, sleepMinutes = sleepMinutes,
                        queue = queue, queueIndex = controller?.currentMediaItemIndex ?: 0, visible = playerVisible,
                        lyrics = { OverLyricsScreen(currentId, title, artist, currentTrack?.album, duration, position, lyricsRepository, store, compact = true) },
                        onCollapse = { scope.launch { expand.animateTo(0f, sheetSpring) } },
                        onPlay = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                        onNext = { controller?.seekToNextMediaItem() },
                        onPrev = { controller?.seekToPreviousMediaItem() },
                        onSeek = { controller?.seekTo(it) },
                        onFavorite = { currentId?.let { toggleFavorite(it) } },
                        onShuffle = { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } },
                        onRepeat = {
                            controller?.let {
                                it.repeatMode = when (it.repeatMode) {
                                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                    else -> Player.REPEAT_MODE_OFF
                                }
                            }
                        },
                        onSleep = { m -> sleepMinutes = m; if (m == 0) PlaybackService.cancelSleepTimer() else PlaybackService.startSleepTimer(m) },
                        onQueueSelect = { i -> controller?.seekToDefaultPosition(i); controller?.play() },
                        onOpenEq = { onTab(2); scope.launch { expand.animateTo(0f, sheetSpring) } },
                        onOpenTheme = { onTab(3); scope.launch { expand.animateTo(0f, sheetSpring) } },
                        timeStyle = timeStyle,
                        onTimeStyle = { st -> timeStyle = st; store.putString("time_style", st.toString()) },
                        skipSeconds = skipSeconds,
                        onSkip = { delta ->
                            controller?.let { c ->
                                val dur = c.duration
                                val target = (c.currentPosition + delta).coerceAtLeast(0L)
                                c.seekTo(if (dur > 0) target.coerceAtMost(dur - 1) else target)
                            }
                        }
                    )
                }
            }

            if (showCreatePlaylist) {
                AlertDialog(
                    onDismissRequest = { showCreatePlaylist = false }, containerColor = theme.surface,
                    title = { Text("Create playlist", color = Color.White) },
                    text = { OutlinedTextField(value = newPlaylistName, onValueChange = { newPlaylistName = it }, singleLine = true, label = { Text("Name") }) },
                    confirmButton = {
                        TextButton(onClick = {
                            val name = newPlaylistName.trim()
                            if (name.isNotEmpty()) { store.savePlaylist(name, emptyList()); playlists = store.playlists(); activePlaylist = name; newPlaylistName = ""; showCreatePlaylist = false }
                        }) { Text("Create", color = theme.accent) }
                    },
                    dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Cancel", color = theme.muted) } }
                )
            }
            addTarget?.let { track ->
                AlertDialog(
                    onDismissRequest = { addTarget = null }, containerColor = theme.surface,
                    title = { Text("Add to playlist", color = Color.White) },
                    text = {
                        Column {
                            if (playlists.isEmpty()) Text("Create a playlist first from the Playlists section.", color = theme.muted)
                            playlists.keys.forEach { name ->
                                val included = playlists[name].orEmpty().contains(track.id)
                                Row(Modifier.fillMaxWidth().clickable {
                                    if (included) store.removeTrackFromPlaylist(name, track.id) else store.addTrackToPlaylist(name, track.id)
                                    playlists = store.playlists()
                                }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = included, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = theme.accent))
                                    Spacer(Modifier.width(10.dp))
                                    Text(name, color = Color.White)
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { addTarget = null }) { Text("Done", color = theme.accent) } }
                )
            }
        }
    }
}

@Composable
private fun FloatingNav(selected: Int, onSelect: (Int) -> Unit) {
    val theme = LocalOpTheme.current
    val items: List<Pair<String, ImageVector>> = listOf(
        "Home" to Icons.Default.Home, "Lyrics" to Icons.Default.MusicNote, "Sound" to Icons.Default.Equalizer,
        "Theme" to Icons.Default.Palette, "More" to Icons.Default.Settings
    )
    val shape = RoundedCornerShape(32.dp)
    Row(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(64.dp).clip(shape).background(theme.surfaceHigh.copy(alpha = .97f))
            .border(1.dp, Color.White.copy(alpha = .07f), shape).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, (label, icon) ->
            val sel = i == selected
            val w by animateFloatAsState(if (sel) 2.2f else 1f, spring(dampingRatio = 0.8f, stiffness = 300f), label = "navw")
            val bgc by animateColorAsState(if (sel) theme.accent else Color.Transparent, tween(280), label = "navbg")
            val tint by animateColorAsState(if (sel) Color.White else theme.muted, tween(280), label = "navtint")
            Row(
                Modifier.weight(w).fillMaxHeight().clip(CircleShape).background(bgc).clickable { onSelect(i) },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, label, tint = tint, modifier = Modifier.size(24.dp))
                AnimatedVisibility(sel, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                    Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
