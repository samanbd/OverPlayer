@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.overplayer.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class LibCtx(
    val favorites: Set<Long>,
    val currentId: Long?,
    val playing: Boolean,
    val grid: Boolean,
    val onPlay: (List<AudioTrack>, Int) -> Unit,
    val onFavorite: (Long) -> Unit,
    val onAddToPlaylist: (AudioTrack) -> Unit
)

val LibrarySections = listOf("All Songs", "Recently Added", "Favorites", "Playlists", "Folders", "History")

@Composable
fun HomeScreen(
    tracks: List<AudioTrack>, ctx: LibCtx, section: Int, onSection: (Int) -> Unit,
    query: String, onQuery: (String) -> Unit, onToggleGrid: () -> Unit, onRefresh: () -> Unit,
    permissionGranted: Boolean, onRequestPermission: () -> Unit,
    playlists: Map<String, List<Long>>, activePlaylist: String?, onOpenPlaylist: (String?) -> Unit,
    onCreatePlaylist: () -> Unit, onDeletePlaylist: (String) -> Unit,
    onMoveInPlaylist: (String, Int, Int) -> Unit, onRemoveFromPlaylist: (String, Long) -> Unit,
    activeFolder: String?, onOpenFolder: (String?) -> Unit,
    history: List<Long>, playCounts: Map<Long, Int>
) {
    val theme = LocalOpTheme.current
    val byId = remember(tracks) { tracks.associateBy { it.id } }
    val filtered = remember(tracks, query) {
        if (query.isBlank()) tracks else tracks.filter { it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true) }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(painterResource(R.drawable.logo), "OverPlayer", Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("OverPlayer", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text("${tracks.size} songs", fontSize = 12.sp, color = theme.muted)
            }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Rescan", tint = Color.White) }
            IconButton(onClick = onToggleGrid) {
                AnimatedContent(ctx.grid, transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.6f)) togetherWith fadeOut(tween(120)) }, label = "viewicon") { g ->
                    Icon(if (g) Icons.Default.ViewList else Icons.Default.GridView, if (g) "List view" else "Grid view", tint = Color.White)
                }
            }
        }
        OutlinedTextField(
            value = query, onValueChange = onQuery, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = CircleShape,
            placeholder = { Text("Search songs, artists", color = theme.muted) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = theme.muted) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, "Clear", tint = theme.muted) } },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = theme.surface, unfocusedContainerColor = theme.surface,
                focusedBorderColor = theme.accent, unfocusedBorderColor = Color.Transparent,
                cursorColor = theme.accent, focusedTextColor = Color.White, unfocusedTextColor = Color.White
            )
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LibrarySections.forEachIndexed { i, label ->
                val sel = i == section
                val bgc by animateColorAsState(if (sel) theme.accent else theme.surface, tween(260), label = "chipbg")
                Box(Modifier.clip(CircleShape).background(bgc).clickable { onSection(i); onOpenPlaylist(null); onOpenFolder(null) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else theme.muted)
                }
            }
        }
        if (!permissionGranted) {
            EmptyHint("Allow music access", "OverPlayer needs permission to find the songs on your phone.", "Allow", onRequestPermission)
            return@Column
        }
        AnimatedContent(
            targetState = section, modifier = Modifier.weight(1f),
            transitionSpec = { (fadeIn(tween(280)) + scaleIn(initialScale = 0.97f, animationSpec = tween(280))) togetherWith fadeOut(tween(120)) },
            label = "section"
        ) { sec ->
            when (sec) {
                0 -> TrackCollection(filtered.sortedBy { it.title.lowercase() }, ctx, "No songs found", "Try another search or rescan your library.")
                1 -> DatedCollection(filtered, ctx)
                2 -> TrackCollection(filtered.filter { ctx.favorites.contains(it.id) }, ctx, "No favorites yet", "Tap the heart on any song to keep it here.")
                3 -> PlaylistsSection(playlists, byId, ctx, activePlaylist, onOpenPlaylist, onCreatePlaylist, onDeletePlaylist, onMoveInPlaylist, onRemoveFromPlaylist, ctx.favorites.size)
                4 -> FoldersSection(filtered, ctx, activeFolder, onOpenFolder)
                else -> HistorySection(history.mapNotNull { byId[it] }, playCounts.entries.sortedByDescending { it.value }.mapNotNull { byId[it.key] }.take(20), ctx)
            }
        }
    }
}

@Composable
fun EmptyHint(title: String, sub: String, action: String? = null, onAction: () -> Unit = {}) {
    val theme = LocalOpTheme.current
    Column(Modifier.fillMaxWidth().padding(24.dp).clip(RoundedCornerShape(26.dp)).background(theme.surface).padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.LibraryMusic, null, tint = theme.accent, modifier = Modifier.size(42.dp))
        Spacer(Modifier.height(10.dp))
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(sub, color = theme.muted, fontSize = 13.sp)
        if (action != null) {
            Spacer(Modifier.height(14.dp))
            Button(onClick = onAction, colors = ButtonDefaults.buttonColors(containerColor = theme.accent)) { Text(action) }
        }
    }
}

@Composable
fun TrackCollection(list: List<AudioTrack>, ctx: LibCtx, emptyTitle: String, emptySub: String, modifier: Modifier = Modifier) {
    if (list.isEmpty()) { EmptyHint(emptyTitle, emptySub); return }
    AnimatedContent(
        targetState = ctx.grid, modifier = modifier,
        transitionSpec = { (fadeIn(tween(300)) + scaleIn(initialScale = 0.95f, animationSpec = tween(300))) togetherWith fadeOut(tween(150)) },
        label = "viewmode"
    ) { grid ->
        if (grid) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2), modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 190.dp),
                verticalItemSpacing = 14.dp, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(span = StaggeredGridItemSpan.FullLine) { ActionRow(list, ctx) }
                itemsIndexed(list, key = { _, t -> t.id }) { index, track ->
                    TrackCard(Modifier.animateItem(), index, track, ctx) { ctx.onPlay(list, index) }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 190.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ActionRow(list, ctx) }
                itemsIndexed(list, key = { _, t -> t.id }) { index, track ->
                    TrackRow(Modifier.animateItem(), index, track, ctx) { ctx.onPlay(list, index) }
                }
            }
        }
    }
}

@Composable
private fun ActionRow(list: List<AudioTrack>, ctx: LibCtx) {
    val theme = LocalOpTheme.current
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.clip(CircleShape).background(Color.White).pressScale { ctx.onPlay(list, 0) }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
            Text("Play", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Row(Modifier.clip(CircleShape).background(theme.surfaceHigh).pressScale { ctx.onPlay(list.shuffled(), 0) }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Shuffle, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
            Text("Shuffle", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Spacer(Modifier.weight(1f))
        Text("${list.size} songs", color = theme.muted, fontSize = 12.sp)
    }
}

@Composable
private fun TrackCard(modifier: Modifier, index: Int, track: AudioTrack, ctx: LibCtx, onPlay: () -> Unit) {
    val theme = LocalOpTheme.current
    val current = ctx.currentId == track.id
    val ratio = remember(track.id) { listOf(1f, 1.28f, 0.86f, 1.12f)[(track.id and 3L).toInt()] }
    Column(modifier.staggerIn(index).pressScale(onPlay)) {
        Box {
            CoverArt(track, track.title, Modifier.fillMaxWidth().aspectRatio(ratio), 22.dp, active = current && ctx.playing)
            if (current) {
                Box(Modifier.align(Alignment.TopStart).padding(10.dp).clip(CircleShape).background(Color.Black.copy(alpha = .55f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                    MiniEq(Modifier.size(18.dp, 14.dp), theme.accent, theme.accent2, ctx.playing, track.id.toInt(), 4)
                }
            }
            FavButton(ctx.favorites.contains(track.id), { ctx.onFavorite(track.id) }, Modifier.align(Alignment.BottomEnd).padding(4.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(track.title, color = if (current) theme.accent else Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
        Text(track.artist, color = theme.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun TrackRow(modifier: Modifier, index: Int, track: AudioTrack, ctx: LibCtx, onPlay: () -> Unit) {
    val theme = LocalOpTheme.current
    val current = ctx.currentId == track.id
    val bgc by animateColorAsState(if (current) theme.accent.copy(alpha = .16f) else theme.surface.copy(alpha = .7f), tween(300), label = "rowbg")
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier.staggerIn(index).fillMaxWidth().clip(shape).background(bgc)
            .border(1.dp, if (current) theme.accent.copy(alpha = .45f) else Color.White.copy(alpha = .05f), shape)
            .pressScale(onPlay).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverArt(track, track.title, Modifier.size(56.dp), 16.dp, active = current && ctx.playing, showEq = false)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = if (current) theme.accent else Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${track.artist} • ${formatTime(track.duration)}", color = theme.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (current) MiniEq(Modifier.size(22.dp, 18.dp), theme.accent, theme.accent2, ctx.playing, track.id.toInt(), 4)
        IconButton(onClick = { ctx.onAddToPlaylist(track) }, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.PlaylistAdd, "Add to playlist", tint = theme.muted) }
        FavButton(ctx.favorites.contains(track.id), { ctx.onFavorite(track.id) }, tint = theme.muted)
    }
}

@Composable
private fun Collage(list: List<AudioTrack>, size: Dp) {
    val theme = LocalOpTheme.current
    val half = size / 2
    @Composable fun tile(i: Int) {
        val t = list.getOrNull(i)
        if (t != null) CoverArt(t, t.title, Modifier.size(half), 0.dp, showEq = false)
        else Box(Modifier.size(half).background(theme.surfaceHigh))
    }
    Column(Modifier.size(size).clip(RoundedCornerShape(18.dp))) {
        Row { tile(0); tile(1) }
        Row { tile(2); tile(3) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp))
}

@Composable
private fun PlaylistsSection(
    playlists: Map<String, List<Long>>, byId: Map<Long, AudioTrack>, ctx: LibCtx, active: String?, onOpen: (String?) -> Unit,
    onCreate: () -> Unit, onDelete: (String) -> Unit, onMove: (String, Int, Int) -> Unit, onRemove: (String, Long) -> Unit, favCount: Int
) {
    val theme = LocalOpTheme.current
    val favTracks = remember(byId, ctx.favorites) { byId.values.filter { ctx.favorites.contains(it.id) } }
    if (active != null && playlists.containsKey(active)) {
        val ids = playlists[active].orEmpty()
        val list = ids.mapNotNull { byId[it] }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onOpen(null) }) { Icon(Icons.Default.ArrowBack, "Back", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(active, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${list.size} tracks", color = theme.muted, fontSize = 12.sp)
                }
                IconButton(onClick = { ctx.onPlay(list, 0) }) { Icon(Icons.Default.PlayCircleFilled, "Play", tint = theme.accent, modifier = Modifier.size(34.dp)) }
            }
            if (list.isEmpty()) EmptyHint("Empty playlist", "Use the playlist button on a song to add it here.")
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 190.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(list, key = { _, t -> t.id }) { index, track ->
                    Row(Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(theme.surface).pressScale { ctx.onPlay(list, index) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CoverArt(track, track.title, Modifier.size(50.dp), 14.dp, showEq = false)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = theme.muted, fontSize = 12.sp, maxLines = 1)
                        }
                        IconButton(onClick = { onMove(active, index, index - 1) }, enabled = index > 0, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.KeyboardArrowUp, "Move up", tint = theme.muted) }
                        IconButton(onClick = { onMove(active, index, index + 1) }, enabled = index < list.size - 1, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.KeyboardArrowDown, "Move down", tint = theme.muted) }
                        IconButton(onClick = { onRemove(active, track.id) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.RemoveCircleOutline, "Remove", tint = theme.muted) }
                    }
                }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 190.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Box(
                Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(theme.accent, theme.accent2.copy(alpha = .55f), theme.glow)))
                    .pressScale { if (favTracks.isNotEmpty()) ctx.onPlay(favTracks, 0) }.padding(20.dp)
            ) {
                Column(Modifier.align(Alignment.BottomStart)) {
                    Text("My Favorites", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                    Text("$favCount tracks", color = Color.White.copy(alpha = .8f), fontSize = 13.sp)
                }
                Icon(Icons.Default.Favorite, null, tint = Color.White.copy(alpha = .35f), modifier = Modifier.align(Alignment.TopEnd).size(44.dp))
                Box(Modifier.align(Alignment.BottomEnd).size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = .4f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, null, tint = Color.White)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(theme.surfaceHigh).pressScale(onCreate).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(Icons.Default.Add, null, tint = theme.accent); Spacer(Modifier.width(8.dp))
                Text("Create playlist", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        if (playlists.isNotEmpty()) item { SectionTitle("My Playlists") }
        itemsIndexed(playlists.keys.toList(), key = { _, n -> n }) { index, name ->
            val list = playlists[name].orEmpty().mapNotNull { byId[it] }
            Row(Modifier.animateItem().staggerIn(index).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(theme.surface).pressScale { onOpen(name) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Collage(list, 68.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${list.size} tracks", color = theme.muted, fontSize = 12.sp)
                }
                IconButton(onClick = { ctx.onPlay(list, 0) }, enabled = list.isNotEmpty()) { Icon(Icons.Default.PlayCircleFilled, "Play", tint = theme.accent, modifier = Modifier.size(32.dp)) }
                IconButton(onClick = { onDelete(name) }) { Icon(Icons.Default.DeleteOutline, "Delete", tint = theme.muted) }
            }
        }
    }
}

@Composable
private fun FoldersSection(tracks: List<AudioTrack>, ctx: LibCtx, active: String?, onOpen: (String?) -> Unit) {
    val theme = LocalOpTheme.current
    val groups = remember(tracks) { tracks.groupBy { it.folder }.entries.sortedBy { it.key.lowercase() } }
    if (active != null) {
        val list = groups.firstOrNull { it.key == active }?.value.orEmpty().sortedBy { it.title.lowercase() }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onOpen(null) }) { Icon(Icons.Default.ArrowBack, "Back", tint = Color.White) }
                Column {
                    Text(active.substringAfterLast('/').ifBlank { "Internal storage" }, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text(active.ifBlank { "/" }, color = theme.muted, fontSize = 11.sp)
                }
            }
            TrackCollection(list, ctx, "Empty folder", "No songs in this folder.", Modifier.weight(1f))
        }
        return
    }
    if (groups.isEmpty()) { EmptyHint("No folders", "Folders appear when songs are found."); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 190.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(groups, key = { _, g -> g.key }) { index, g ->
            Row(Modifier.animateItem().staggerIn(index).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(theme.surface).pressScale { onOpen(g.key) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(theme.accent, theme.accent2))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Folder, null, tint = Color.White)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(g.key.substringAfterLast('/').ifBlank { "Internal storage" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(g.key.ifBlank { "/" }, color = theme.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("${g.value.size}", color = theme.accent, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun HistorySection(recent: List<AudioTrack>, top: List<AudioTrack>, ctx: LibCtx) {
    if (recent.isEmpty() && top.isEmpty()) { EmptyHint("No history yet", "Songs you play will be listed here."); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 190.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (top.isNotEmpty()) {
            item { SectionTitle("Most played") }
            itemsIndexed(top, key = { _, t -> "t${t.id}" }) { i, t -> TrackRow(Modifier.animateItem(), i, t, ctx) { ctx.onPlay(top, i) } }
        }
        if (recent.isNotEmpty()) {
            item { SectionTitle("Recently played") }
            itemsIndexed(recent, key = { _, t -> "r${t.id}" }) { i, t -> TrackRow(Modifier.animateItem(), i, t, ctx) { ctx.onPlay(recent, i) } }
        }
    }
}

private fun dateLabel(epochSec: Long): String {
    if (epochSec <= 0L) return "Unknown date"
    val zone = java.time.ZoneId.systemDefault()
    val date = java.time.Instant.ofEpochSecond(epochSec).atZone(zone).toLocalDate()
    val days = java.time.temporal.ChronoUnit.DAYS.between(date, java.time.LocalDate.now(zone))
    return when {
        days <= 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 7L -> date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
        else -> date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH))
    }
}

@Composable
private fun DateHeader(label: String, count: Int) {
    val theme = LocalOpTheme.current
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(theme.accent))
        Spacer(Modifier.width(10.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Spacer(Modifier.width(8.dp))
        Text("$count", color = theme.muted, fontSize = 13.sp)
    }
}

/** Songs ordered by the day they were added to the phone, with Today / Yesterday / date headers. */
@Composable
private fun DatedCollection(list: List<AudioTrack>, ctx: LibCtx) {
    if (list.isEmpty()) { EmptyHint("Nothing here yet", "Songs appear here by the day they were added to your phone."); return }
    val sorted = remember(list) { list.sortedByDescending { it.dateAdded } }
    val groups = remember(sorted) { sorted.groupBy { dateLabel(it.dateAdded) }.entries.toList() }
    val indexOf = remember(sorted) { sorted.withIndex().associate { it.value.id to it.index } }
    AnimatedContent(
        targetState = ctx.grid,
        transitionSpec = { (fadeIn(tween(300)) + scaleIn(initialScale = 0.95f, animationSpec = tween(300))) togetherWith fadeOut(tween(150)) },
        label = "datedmode"
    ) { grid ->
        if (grid) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2), modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 190.dp),
                verticalItemSpacing = 14.dp, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(span = StaggeredGridItemSpan.FullLine) { ActionRow(sorted, ctx) }
                groups.forEach { (label, items) ->
                    item(key = "h_$label", span = StaggeredGridItemSpan.FullLine) { DateHeader(label, items.size) }
                    itemsIndexed(items, key = { _, t -> t.id }) { i, t ->
                        TrackCard(Modifier.animateItem(), i, t, ctx) { ctx.onPlay(sorted, indexOf[t.id] ?: 0) }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 190.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { ActionRow(sorted, ctx) }
                groups.forEach { (label, items) ->
                    item(key = "h_$label") { DateHeader(label, items.size) }
                    itemsIndexed(items, key = { _, t -> t.id }) { i, t ->
                        TrackRow(Modifier.animateItem(), i, t, ctx) { ctx.onPlay(sorted, indexOf[t.id] ?: 0) }
                    }
                }
            }
        }
    }
}
