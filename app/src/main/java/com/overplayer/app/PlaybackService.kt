package com.overplayer.app

import android.media.audiofx.BassBoost
import android.os.CountDownTimer
import android.media.audiofx.Equalizer
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import android.media.audiofx.Visualizer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.LibraryResult
import com.google.common.collect.ImmutableList
import androidx.media3.session.MediaSession
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

@UnstableApi
class PlaybackService : MediaLibraryService() {
    companion object {
        @Volatile private var activeService: PlaybackService? = null
        fun applySoundPreset(name: String, bass: Int) { activeService?.applyPreset(name, bass) }
        fun applyAdvancedEqualizer(values: List<Float>) { activeService?.applyAdvancedEq(values) }
        fun applyBassLevel(bass: Int) { activeService?.setBassLevel(bass) }
        fun startSleepTimer(minutes: Int) { activeService?.startTimer(minutes) }
        fun cancelSleepTimer() { activeService?.sleepTimer?.cancel(); activeService?.sleepTimer = null }
        fun enableVisualizer() { activeService?.startVisualizer() }
        @Volatile private var visualizerData: FloatArray = FloatArray(24) { 0.12f }
        fun visualizerLevels(): FloatArray = visualizerData.copyOf()
        @Volatile private var vizLiveAt: Long = 0L
        fun isVisualizerLive(): Boolean = System.currentTimeMillis() - vizLiveAt < 700L
        fun setEqualizerEnabled(on: Boolean) { activeService?.setEqEnabled(on) }
    }
    private var mediaSession: MediaLibrarySession? = null
    private var equalizer: Equalizer? = null
    private var eqEnabled = true
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var advancedEqValues: List<Float> = List(31) { 0f }
    private var bassBoost: BassBoost? = null
    private var sleepTimer: CountDownTimer? = null
    private var visualizer: Visualizer? = null
    private var audioSessionId: Int = 0

    override fun onCreate() {
        super.onCreate()
        activeService = this
        val player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true
            )
            setHandleAudioBecomingNoisy(true)
            addAnalyticsListener(object : AnalyticsListener {
                override fun onAudioSessionIdChanged(eventTime: AnalyticsListener.EventTime, audioSessionId: Int) {
                    attachEffects(audioSessionId)
                }
            })
        }
        val callback = object : MediaLibrarySession.Callback {
            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: List<MediaItem>
            ): ListenableFuture<List<MediaItem>> {
                val library = AudioLibrary.load(this@PlaybackService)
                val resolved = mediaItems.mapNotNull { requested ->
                    if (requested.localConfiguration != null) requested
                    else library.firstOrNull { it.id.toString() == requested.mediaId }?.let { track ->
                        MediaItem.Builder().setMediaId(track.id.toString()).setUri(track.uri)
                            .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist)
                                .setAlbumTitle(track.album).setIsBrowsable(false).setIsPlayable(true)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()).build()
                    }
                }
                return Futures.immediateFuture(resolved)
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: MediaLibraryService.LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val root = MediaItem.Builder().setMediaId("overplayer_root")
                    .setMediaMetadata(MediaMetadata.Builder().setTitle("OverPlayer Library")
                        .setIsBrowsable(true).setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build()).build()
                return Futures.immediateFuture(LibraryResult.ofItem(root, params))
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String
            ): ListenableFuture<LibraryResult<MediaItem>> {
                if (mediaId == "overplayer_root") {
                    val root = MediaItem.Builder().setMediaId("overplayer_root")
                        .setMediaMetadata(MediaMetadata.Builder().setTitle("OverPlayer Library")
                            .setIsBrowsable(true).setIsPlayable(false)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build()).build()
                    return Futures.immediateFuture(LibraryResult.ofItem(root, null))
                }
                val track = AudioLibrary.load(this@PlaybackService).firstOrNull { it.id.toString() == mediaId }
                    ?: return Futures.immediateFuture(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE, null))
                val item = MediaItem.Builder().setMediaId(track.id.toString()).setUri(track.uri)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist)
                        .setAlbumTitle(track.album).setIsBrowsable(false).setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()).build()
                return Futures.immediateFuture(LibraryResult.ofItem(item, null))
            }

            override fun onSearch(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                params: MediaLibraryService.LibraryParams?
            ): ListenableFuture<LibraryResult<Void>> = Futures.immediateFuture(LibraryResult.ofVoid(params))

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: MediaLibraryService.LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val results = AudioLibrary.load(this@PlaybackService).filter {
                    it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
                }.map { track -> MediaItem.Builder().setMediaId(track.id.toString()).setUri(track.uri)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist)
                        .setAlbumTitle(track.album).setIsBrowsable(false).setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()).build() }
                val from = (page * pageSize).coerceAtMost(results.size)
                val to = (from + pageSize).coerceAtMost(results.size)
                return Futures.immediateFuture(LibraryResult.ofItemList(results.subList(from, to), params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: MediaLibraryService.LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                if (parentId != "overplayer_root") return Futures.immediateFuture(LibraryResult.ofItemList(mutableListOf(), params))
                val all = AudioLibrary.load(this@PlaybackService)
                val items = all.map { track ->
                    MediaItem.Builder().setMediaId(track.id.toString()).setUri(track.uri)
                        .setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist)
                            .setAlbumTitle(track.album).setIsBrowsable(false).setIsPlayable(true)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC).build()).build()
                }
                val from = (page * pageSize).coerceAtMost(items.size)
                val to = (from + pageSize).coerceAtMost(items.size)
                return Futures.immediateFuture(LibraryResult.ofItemList(items.subList(from, to), params))
            }
        }
        mediaSession = MediaLibrarySession.Builder(this, player, callback).build()
    }

    private fun attachEffects(sessionId: Int) {
        audioSessionId = sessionId
        releaseEffects()
        runCatching {
            if (Build.VERSION.SDK_INT >= 28) {
                val configBuilder = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, true, 31, false, 0, false, 0, false
                )
                configBuilder.setAllChannelsTo(DynamicsProcessing.Channel(0f, true, 31, false, 0, false, 0, false))
                dynamicsProcessing = DynamicsProcessing(0, sessionId, configBuilder.build()).apply { enabled = true }
                applyAdvancedEq(advancedEqValues)
            } else {
                equalizer = Equalizer(0, sessionId).apply { enabled = true }
            }
        }
        if (dynamicsProcessing == null && equalizer == null) runCatching { equalizer = Equalizer(0, sessionId).apply { enabled = true } }
        runCatching { bassBoost = BassBoost(0, sessionId).apply { enabled = true } }
        if (advancedEqValues.any { it != 0f }) applyAdvancedEq(advancedEqValues)
        setEqEnabled(eqEnabled)
        startVisualizer()
    }

    private fun setEqEnabled(on: Boolean) {
        eqEnabled = on
        runCatching { dynamicsProcessing?.enabled = on }
        runCatching { equalizer?.enabled = on }
        runCatching { bassBoost?.enabled = on }
    }

    private fun startVisualizer() {
        if (audioSessionId <= 0 || checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        runCatching {
            visualizer?.release()
            visualizer = Visualizer(audioSessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1]
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(effect: Visualizer, waveform: ByteArray, samplingRate: Int) = Unit
                    override fun onFftDataCapture(effect: Visualizer, fft: ByteArray, samplingRate: Int) {
                        val n = fft.size / 2
                        if (n < 8) return
                        val old = visualizerData
                        val bars = FloatArray(24)
                        for (b in bars.indices) {
                            val lo = Math.pow(n.toDouble(), b / 24.0).toInt().coerceIn(1, n - 1)
                            val hi = Math.pow(n.toDouble(), (b + 1) / 24.0).toInt().coerceIn(lo + 1, n)
                            var peak = 0f
                            for (k in lo until hi) {
                                val re = fft[2 * k].toInt()
                                val im = fft[2 * k + 1].toInt()
                                peak = kotlin.math.max(peak, kotlin.math.sqrt((re * re + im * im).toFloat()))
                            }
                            val target = kotlin.math.sqrt((peak / 90f).coerceIn(0f, 1f)).coerceIn(0.06f, 1f)
                            val prev = if (b < old.size) old[b] else 0.1f
                            bars[b] = if (target > prev) prev * 0.3f + target * 0.7f else prev * 0.85f + target * 0.15f
                        }
                        visualizerData = bars
                        vizLiveAt = System.currentTimeMillis()
                    }
                }, Visualizer.getMaxCaptureRate() / 2, false, true)
                enabled = true
            }
        }
    }

    private fun startTimer(minutes: Int) {
        sleepTimer?.cancel()
        if (minutes <= 0) return
        sleepTimer = object : CountDownTimer(minutes * 60_000L, 1_000L) {
            override fun onTick(millisUntilFinished: Long) = Unit
            override fun onFinish() { mediaSession?.player?.pause(); sleepTimer = null }
        }.start()
    }

    private fun applyPreset(name: String, bass: Int) {
        val curve = List(31) { i ->
            val base = when (name) {
                "Bass Boost" -> when { i < 7 -> 5f; i < 12 -> 2.5f; i > 24 -> -1f; else -> 0f }
                "Vocal" -> when { i < 7 -> -2f; i in 12..22 -> 3.5f; i > 25 -> 1f; else -> 0f }
                "Classical" -> when { i < 5 -> 2.5f; i in 10..17 -> -1f; i > 23 -> 2.5f; else -> 0f }
                "Electronic" -> when { i < 7 -> 4f; i in 12..17 -> -1.5f; i > 24 -> 3f; else -> 0f }
                else -> 0f
            }
            (base + if (i < 6) (bass - 50) / 12f else 0f).coerceIn(-12f, 12f)
        }
        advancedEqValues = curve
        applyAdvancedEq(curve)
        setBassLevel(bass)
    }

    private fun setBassLevel(bass: Int) {
        runCatching { bassBoost?.setStrength((bass * 10).coerceIn(0, 1000).toShort()) }
    }

    private fun applyAdvancedEq(values: List<Float>) {
        if (values.size != 31) return
        advancedEqValues = values.toList()
        runCatching {
            val dp = dynamicsProcessing
            if (dp != null) {
                for (band in 0 until 31) {
                    val cutoff = (20.0 * Math.pow(1000.0, (band + 1) / 31.0)).toFloat()
                    dp.setPreEqBandAllChannelsTo(band, DynamicsProcessing.EqBand(true, cutoff, values[band].coerceIn(-12f, 12f)))
                }
                return
            }
            val eq = equalizer ?: return
            val range = eq.bandLevelRange
            val nativeBands = eq.numberOfBands.toInt()
            if (nativeBands <= 0) return
            for (band in 0 until nativeBands) {
                val centerHz = eq.getCenterFreq(band.toShort()).toDouble().coerceAtLeast(20.0)
                val normalized = (kotlin.math.ln(centerHz / 20.0) / kotlin.math.ln(20_000.0 / 20.0)).coerceIn(0.0, 1.0)
                val position = normalized * (values.size - 1)
                val low = kotlin.math.floor(position).toInt().coerceIn(values.indices)
                val high = (low + 1).coerceIn(values.indices)
                val fraction = (position - low).toFloat()
                val db = values[low] * (1f - fraction) + values[high] * fraction
                val milliDb = (db * 100f).toInt()
                eq.setBandLevel(band.toShort(), milliDb.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
            }
        }
    }

    private fun releaseEffects() {
        runCatching { equalizer?.release() }; equalizer = null
        runCatching { dynamicsProcessing?.release() }; dynamicsProcessing = null
        runCatching { bassBoost?.release() }; bassBoost = null
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onDestroy() {
        mediaSession?.run { player.release(); release() }
        mediaSession = null
        activeService = null
        sleepTimer?.cancel(); sleepTimer = null
        releaseEffects()
        runCatching { visualizer?.release() }; visualizer = null
        super.onDestroy()
    }
}
