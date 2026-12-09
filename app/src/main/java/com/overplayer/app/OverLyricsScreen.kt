package com.overplayer.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import org.json.JSONArray

@Composable
fun OverLyricsScreen(
    trackId: Long?, title: String, artist: String, album: String?, duration: Long, position: Long,
    repository: LyricsRepository, store: PlayerDataStore, compact: Boolean = false
) {
    val theme = LocalOpTheme.current
    val scope = rememberCoroutineScope()
    var lyrics by remember(trackId) { mutableStateOf<LyricsResult?>(null) }
    var loading by remember(trackId) { mutableStateOf(false) }
    var error by remember(trackId) { mutableStateOf<String?>(null) }
    var karaoke by remember { mutableStateOf(store.getBoolean("lyrics_karaoke", true)) }
    var showTranslation by remember { mutableStateOf(store.getBoolean("lyrics_translate", false)) }
    var targetLang by remember { mutableStateOf(store.getString("lyrics_lang", "fa")) }
    var langMenu by remember { mutableStateOf(false) }
    var translated by remember(trackId, targetLang) { mutableStateOf<List<String>?>(null) }
    var trStatus by remember(trackId, targetLang) { mutableStateOf("") }
    val cacheKey = remember(trackId, title, artist) { "${trackId ?: 0}_${title.trim().lowercase()}_${artist.trim().lowercase()}" }
    val listState = rememberLazyListState()

    LaunchedEffect(trackId, title, artist, duration) {
        lyrics = repository.cached(cacheKey)
        if (trackId != null && title != "Choose a track") {
            loading = true
            error = null
            val fetched = repository.find(title, artist, album, duration, cacheKey)
            if (fetched != null) lyrics = fetched
            else if (lyrics == null) error = "متنی برای این آهنگ پیدا نشد. می‌توانی بعداً دوباره جست‌وجو کنی."
            loading = false
        } else {
            lyrics = null
            loading = false
        }
    }

    val result = lyrics
    val lines: List<LyricLine> = remember(result) {
        if (result == null) emptyList()
        else result.lines.ifEmpty { result.plainLyrics.orEmpty().lines().map { LyricLine(it, null, null) } }
    }
    val timed = karaoke && result?.hasTimedLyrics == true
    val activeLine = if (timed) lines.indexOfLast { it.startMs != null && it.startMs <= position }.coerceAtLeast(0) else -1

    LaunchedEffect(lines, showTranslation, targetLang) {
        if (!showTranslation || lines.isEmpty()) return@LaunchedEffect
        val key = "tr_${cacheKey}_$targetLang"
        val cached = store.getString(key, "")
        if (cached.isNotBlank()) {
            val arr = runCatching { JSONArray(cached) }.getOrNull()
            if (arr != null && arr.length() == lines.size) {
                translated = (0 until arr.length()).map { arr.getString(it) }
                trStatus = ""
                return@LaunchedEffect
            }
        }
        trStatus = "loading"
        Translator.translateLines(lines.map { it.text }, targetLang)
            .onSuccess { res -> translated = res; trStatus = ""; store.putString(key, JSONArray(res).toString()) }
            .onFailure { trStatus = "ترجمه انجام نشد. اینترنت و Google Play Services لازم است (فقط بار اول). ${it.message ?: ""}" }
    }
    LaunchedEffect(activeLine) {
        if (timed && activeLine >= 0 && activeLine < lines.size) {
            runCatching { listState.animateScrollToItem(activeLine, scrollOffset = -(listState.layoutInfo.viewportSize.height / 3)) }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = if (compact) 0.dp else 16.dp)) {
        if (!compact) {
            Spacer(Modifier.height(8.dp))
            Column(Modifier.padding(horizontal = 2.dp)) {
                Text("Lyrics", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (title == "Choose a track") "Play a song to see its lyrics" else "$title • $artist", color = theme.muted, fontSize = 13.sp, maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LyricPill("کارائوکه", karaoke) { karaoke = !karaoke; store.putBoolean("lyrics_karaoke", karaoke) }
            LyricPill(if (showTranslation) "ترجمه روشن" else "ترجمه", showTranslation) { showTranslation = !showTranslation; store.putBoolean("lyrics_translate", showTranslation) }
            if (showTranslation) {
                Box {
                    LyricPill(Translator.languages.firstOrNull { it.first == targetLang }?.second ?: targetLang, false) { langMenu = true }
                    DropdownMenu(expanded = langMenu, onDismissRequest = { langMenu = false }) {
                        Translator.languages.forEach { (tag, name) ->
                            DropdownMenuItem(text = { Text(name) }, onClick = { targetLang = tag; store.putString("lyrics_lang", tag); langMenu = false })
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (loading || trStatus == "loading") CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = theme.accent)
            IconButton(onClick = {
                scope.launch {
                    loading = true; error = null
                    val r = repository.find(title, artist, album, duration, cacheKey, forceRefresh = true)
                    if (r != null) lyrics = r else error = "جست‌وجوی آنلاین نتیجه‌ای نداشت."
                    loading = false
                }
            }) { Icon(Icons.Default.Refresh, "Refresh lyrics", tint = theme.muted) }
        }
        if (trStatus.isNotBlank() && trStatus != "loading") Text(trStatus, color = theme.accent, fontSize = 11.sp, modifier = Modifier.padding(bottom = 4.dp))
        when {
            loading && result == null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = theme.accent) }
            result == null || lines.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.MusicNote, null, tint = theme.accent, modifier = Modifier.size(48.dp))
                    Text("برای نمایش متن، یک آهنگ پخش کن", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(error ?: "متن آهنگ به‌صورت آنلاین جست‌وجو می‌شود.", color = theme.muted, textAlign = TextAlign.Center, fontSize = 12.sp)
                }
            }
            else -> LazyColumn(
                state = listState, modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 60.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                itemsIndexed(lines) { index, line ->
                    val active = timed && index == activeLine
                    val dist = if (timed) abs(index - activeLine) else 0
                    val a by animateFloatAsState(if (!timed) 1f else when (dist) { 0 -> 1f; 1 -> 0.6f; 2 -> 0.4f; else -> 0.28f }, tween(350), label = "la")
                    val s by animateFloatAsState(if (!timed || active) 1f else 0.86f, spring(dampingRatio = 0.75f, stiffness = 220f), label = "ls")
                    val c by animateColorAsState(if (active || !timed) Color.White else theme.muted, tween(300), label = "lc")
                    val tr = translated?.getOrNull(index)?.takeIf { showTranslation && it.isNotBlank() }
                    Column(
                        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .graphicsLayer { alpha = a; scaleX = s; scaleY = s }.padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val text = if (active) buildWordHighlightedLine(line, position, theme.accent) else buildAnnotatedString { append(line.text) }
                        Text(text = text, color = c, fontSize = 24.sp, lineHeight = 33.sp, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold, textAlign = TextAlign.Center)
                        if (tr != null) Text(tr, color = theme.accent2, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val theme = LocalOpTheme.current
    val bgc by animateColorAsState(if (selected) theme.accent else theme.surface, tween(250), label = "pill")
    Box(Modifier.clip(CircleShape).background(bgc).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(label, color = if (selected) Color.White else theme.muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
}

private fun buildWordHighlightedLine(line: LyricLine, positionMs: Long, highlight: Color) = buildAnnotatedString {
    val rawWords = Regex("\\S+\\s*").findAll(line.text).map { it.value }.toList()
    if (rawWords.isEmpty()) { append(line.text); return@buildAnnotatedString }
    val exactWords = line.words
    if (exactWords.isNotEmpty()) {
        var cursor = 0
        exactWords.forEach { word ->
            val end = (cursor + word.text.length).coerceAtMost(line.text.length)
            val shown = if (cursor < line.text.length) line.text.substring(cursor, end) else word.text
            val startIndex = length
            append(shown)
            if (positionMs >= word.startMs && positionMs < word.endMs) addStyle(SpanStyle(color = highlight), startIndex, length)
            cursor = end
        }
        if (cursor < line.text.length) append(line.text.substring(cursor))
    } else {
        val start = line.startMs ?: 0L
        val end = line.endMs?.takeIf { it > start } ?: (start + 3500L)
        val totalWeight = rawWords.sumOf { it.trim().length.coerceAtLeast(1) }.coerceAtLeast(1)
        var elapsedWeight = 0
        rawWords.forEach { word ->
            val weight = word.trim().length.coerceAtLeast(1)
            val wordStart = start + ((end - start) * elapsedWeight / totalWeight)
            elapsedWeight += weight
            val wordEnd = start + ((end - start) * elapsedWeight / totalWeight)
            val startIndex = length
            append(word)
            if (positionMs in wordStart until wordEnd) addStyle(SpanStyle(color = highlight), startIndex, length)
        }
    }
}
