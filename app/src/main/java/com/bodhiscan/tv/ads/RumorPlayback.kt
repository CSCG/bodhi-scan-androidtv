package com.bodhiscan.tv.ads

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ima.ImaAdsLoader
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import java.util.UUID

/** IMA owns VAST measurement. The watchdog resumes content on loading/playback failure. */
@UnstableApi
class RumorPlayback(
    context: Context,
    view: PlayerView,
    private val contentUrl: String,
    config: RumorConfig?,
    session: String,
    private val onFinished: () -> Unit,
    private val onContentError: () -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var released = false
    private var fallback = false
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
    val player: ExoPlayer = ExoPlayer.Builder(context).setMediaSourceFactory(factory).build()
    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (!released && state == Player.STATE_ENDED && !player.isPlayingAd) onFinished()
        }
        override fun onPlayerError(error: PlaybackException) {
            if (!fallback && tag != null && (!sawContent || player.isPlayingAd)) resumeWithoutAds()
            else onContentError()
        }
    }
    private val watchdog = object : Runnable {
        override fun run() {
            if (released) return
            val now = SystemClock.elapsedRealtime()
            val ad = player.isPlayingAd
            val position = player.currentPosition
            if (position != lastPosition || ad != lastWasAd || !player.playWhenReady) lastProgress = now
            if (!ad && player.isPlaying) { contentPosition = player.contentPosition; sawContent = true }
            if (!fallback && tag != null && player.playWhenReady &&
                ((ad && now-lastProgress > 8000) || (!sawContent && now-lastProgress > 12000))) resumeWithoutAds()
            lastPosition = position; lastWasAd = ad
            handler.postDelayed(this, 500)
        }
    }
    init {
        view.player = player
        loader?.setPlayer(player)
        player.addListener(listener)
        val builder = MediaItem.Builder().setUri(contentUrl)
        if (tag != null) builder.setAdsConfiguration(MediaItem.AdsConfiguration.Builder(Uri.parse(tag))
            .setAdsId(UUID.randomUUID().toString()).build())
        player.setMediaItem(builder.build()); player.prepare(); player.playWhenReady = true
        handler.post(watchdog)
    }
    private fun resumeWithoutAds() {
        if (released || fallback) return
        // IMA can report an error after ON_STOP or a user pause. Preserve that intent,
        // and prefer the current content position over the watchdog's last sample.
        val shouldPlay = player.playWhenReady
        val resumeAt = player.contentPosition.takeIf { it >= 0 } ?: contentPosition
        fallback = true
        player.setMediaItem(MediaItem.fromUri(contentUrl), resumeAt)
        player.prepare(); player.playWhenReady = shouldPlay
    }
    fun release(view: PlayerView?) {
        if (released) return
        released = true; handler.removeCallbacksAndMessages(null)
        view?.player = null; loader?.setPlayer(null)
        player.removeListener(listener); player.release(); loader?.release()
    }
}
