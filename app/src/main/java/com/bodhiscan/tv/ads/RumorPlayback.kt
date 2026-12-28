package com.bodhiscan.tv.ads

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ima.ImaAdsLoader
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.bodhiscan.tv.data.model.TapeSession
import com.bodhiscan.tv.data.network.SentryLogger.Failure
import com.bodhiscan.tv.playback.PlaybackDiagnostics
import java.util.UUID

/** IMA owns VAST measurement. The streaming service sees only content events. */
@UnstableApi
class RumorPlayback(
    context: Context,
    private val view: PlayerView,
    private val contentUrl: String,
    config: RumorConfig?,
    session: String,
    private val onFinished: () -> Unit,
    private val onContentError: () -> Unit,
    private val tape: TapeSession? = null,
    initiallyStarted: Boolean = true
) {
    private val handler = Handler(Looper.getMainLooper())
    private var released = false
    private var fallback = false
    private var failed = false
    private var foreground = initiallyStarted
    private var resumeOnStart = true
    private var contentPosition = 0L
    private var sawContent = false
    private var lastProgress = SystemClock.elapsedRealtime()
    private var lastPosition = -1L
    private var lastWasAd = false
    private val tag = config?.videoTag(session)
    private val loader = if (tag != null) ImaAdsLoader.Builder(context)
        .setAdErrorListener { handler.post { resumeWithoutAds() } }.build() else null
    private val factory = DefaultMediaSourceFactory(context).also {
        if (loader != null) it.setLocalAdInsertionComponents({ loader }, view)
    }
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(factory)
        .setAudioAttributes(AudioAttributes.DEFAULT, true)
        .setHandleAudioBecomingNoisy(true)
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .build()
    private val diagnostics = PlaybackDiagnostics(player, view,
        remote = contentUrl.startsWith("https://", ignoreCase = true), onSummary = tape?.onSummary ?: {})

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (released) return
            view.keepScreenOn = player.isPlaying
            diagnostics.update(foreground, events.contains(Player.EVENT_POSITION_DISCONTINUITY))
            if (player.playbackState == Player.STATE_ENDED && !player.isPlayingAd) {
                tape?.complete(player.contentPosition)
                onFinished()
                return
            }
            if (events.contains(Player.EVENT_IS_PLAYING_CHANGED) ||
                events.contains(Player.EVENT_POSITION_DISCONTINUITY) ||
                events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)) {
                handler.removeCallbacks(monitor)
                // A long pause or Home is not a stalled ad.
                if (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)) lastProgress = SystemClock.elapsedRealtime()
                if (player.playWhenReady && !failed && foreground) monitor.run() else checkpoint()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (released || failed) return
            if (!fallback && tag != null && (!sawContent || player.isPlayingAd)) {
                resumeWithoutAds()
            } else {
                failed = true
                diagnostics.issue(Failure.PLAYBACK_ERROR, error.errorCode)
                handler.removeCallbacks(monitor)
                checkpoint()
                tape?.error(error.errorCodeName)
                onContentError()
            }
        }
    }

    private fun checkpoint() {
        if (sawContent && !player.isPlayingAd) {
            tape?.checkpoint(player.contentPosition, player.contentDuration)
        }
    }

    private val monitor = object : Runnable {
        override fun run() {
            if (released || failed || !foreground || !player.playWhenReady) return
            val now = SystemClock.elapsedRealtime()
            val ad = player.isPlayingAd
            val position = player.currentPosition
            if (position != lastPosition || ad != lastWasAd) lastProgress = now
            if (!ad && player.isPlaying) {
                // Start ads at zero. Seek only after the first actual content starts,
                // so a saved position or chapter cannot skip a scheduled pre-roll.
                if (!sawContent) {
                    sawContent = true
                    val start = tape?.positionMs ?: 0L
                    if (start > 0 && (player.contentDuration <= 0 || start < player.contentDuration)) {
                        player.seekTo(start)
                    }
                }
                contentPosition = player.contentPosition
                tape?.playing(contentPosition, player.contentDuration, now)
            }
            val watchAds = !fallback && tag != null
            if (watchAds && ((ad && now - lastProgress > 8000) || (!sawContent && now - lastProgress > 12000))) {
                diagnostics.issue(Failure.AD_TIMEOUT)
                resumeWithoutAds()
            }
            lastPosition = position
            lastWasAd = ad
            // Poll quickly only while waiting for ads. Player events wake the
            // watchdog immediately on the next break or pause.
            handler.postDelayed(this, if (watchAds && (ad || !sawContent)) 500L else 5000L)
        }
    }

    init {
        view.player = player
        loader?.setPlayer(player)
        player.addListener(listener)
        val builder = MediaItem.Builder().setUri(contentUrl)
        if (tag != null) builder.setAdsConfiguration(MediaItem.AdsConfiguration.Builder(Uri.parse(tag))
            .setAdsId(UUID.randomUUID().toString()).build())
        player.setMediaItem(builder.build())
        player.prepare()
        player.playWhenReady = foreground
    }

    fun stop() {
        if (released || !foreground) return
        foreground = false
        diagnostics.flush()
        diagnostics.update(foreground)
        resumeOnStart = player.playWhenReady && !failed
        handler.removeCallbacks(monitor)
        checkpoint()
        player.pause()
    }

    fun start() {
        if (released || foreground) return
        foreground = true
        if (resumeOnStart && !failed) player.play()
    }

    fun retry() {
        if (released || !failed || !foreground) return
        failed = false
        lastProgress = SystemClock.elapsedRealtime()
        player.prepare()
        player.play()
    }

    private fun resumeWithoutAds() {
        if (released || fallback || failed) return
        val shouldPlay = foreground && player.playWhenReady
        val resumeAt = player.contentPosition.takeIf { it >= 0 } ?: contentPosition
        fallback = true
        player.setMediaItem(MediaItem.fromUri(contentUrl), resumeAt)
        player.prepare()
        player.playWhenReady = shouldPlay
    }

    fun currentContentPositionMs(): Long =
        if (released) 0L else player.contentPosition.coerceAtLeast(0L)

    fun seekToContentMs(positionMs: Long) {
        if (released || failed || player.isPlayingAd) return
        val target = positionMs.coerceAtLeast(0L).let { pos ->
            val duration = player.contentDuration
            if (duration > 0) pos.coerceAtMost(duration) else pos
        }
        contentPosition = target
        lastProgress = SystemClock.elapsedRealtime()
        player.seekTo(target)
    }

    fun release() {
        if (released) return
        checkpoint()
        released = true
        diagnostics.close()
        handler.removeCallbacksAndMessages(null)
        view.keepScreenOn = false
        view.player = null
        loader?.setPlayer(null)
        player.removeListener(listener)
        player.release()
        loader?.release()
    }
}
