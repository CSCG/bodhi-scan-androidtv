package com.bodhiscan.tv.playback

import android.os.Handler
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime
import androidx.media3.ui.PlayerView
import com.bodhiscan.tv.BuildConfig
import com.bodhiscan.tv.data.network.PlaybackStats
import com.bodhiscan.tv.data.network.SentryLogger
import com.bodhiscan.tv.data.network.SentryLogger.Failure
import java.util.Locale

/** Observes player counters without decoding frames, touching the video surface or changing playback. */
@UnstableApi
internal class PlaybackDiagnostics(
    private val player: ExoPlayer,
    private val view: PlayerView,
    private val remote: Boolean,
    private val onSummary: (String) -> Unit
) : AnalyticsListener {
    private val handler = Handler(player.applicationLooper)
    private val meter = PlaybackMeter()
    private val reported = mutableSetOf<Failure>()
    private var decoder: String? = null
    private var closed = false
    private var hadContent = false

    init { player.addAnalyticsListener(this) }

    override fun onVideoDecoderInitialized(
        eventTime: EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long
    ) {
        if (!closed && eventTime.mediaPeriodId?.isAd != true) decoder = decoderName
    }

    override fun onVideoCodecError(eventTime: EventTime, videoCodecError: Exception) {
        if (eventTime.mediaPeriodId?.isAd != true) issue(Failure.VIDEO_CODEC_ERROR)
    }

    override fun onAudioUnderrun(eventTime: EventTime, bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
        if (!closed && eventTime.mediaPeriodId?.isAd != true) meter.audioUnderrun()
    }

    fun update(foreground: Boolean, discontinuity: Boolean = false) {
        if (closed) return
        val content = foreground && !player.isPlayingAd && player.playWhenReady &&
            player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
        val playing = content && player.isPlaying
        val wasPlaying = meter.active
        if (wasPlaying && !playing && !discontinuity && !player.isPlayingAd) sample()
        meter.state(SystemClock.elapsedRealtime(), playing,
            content && player.playbackState == Player.STATE_BUFFERING, discontinuity)
        if (!playing || discontinuity) handler.removeCallbacks(tick)
        if (playing && (!wasPlaying || discontinuity)) {
            hadContent = true
            sample()
            handler.postDelayed(tick, 1000)
        }
    }

    // The renderer can batch up to 50 drops before notifying listeners. Read its
    // already accumulated counters once a second to catch smaller periodic bursts.
    private val tick = object : Runnable {
        override fun run() {
            if (closed || !meter.active || !player.isPlaying || player.isPlayingAd) return
            sample()
            handler.postDelayed(this, 1000)
        }
    }

    private fun sample() {
        val counters = player.videoDecoderCounters ?: return
        counters.ensureUpdated()
        meter.sample(SystemClock.elapsedRealtime(), counters, counters.renderedOutputBufferCount,
            counters.droppedBufferCount, counters.droppedToKeyframeCount, player.totalBufferedDuration)
    }

    private fun snapshot(errorCode: Int? = null): PlaybackStats {
        val format = player.videoFormat.takeUnless { player.isPlayingAd }
        return meter.snapshot(format?.width, format?.height, format?.frameRate,
            view.display?.refreshRate, decoder, errorCode)
    }

    fun issue(type: Failure, errorCode: Int? = null) {
        if (remote && !closed && reported.add(type)) SentryLogger.record(type, snapshot(errorCode))
    }

    fun flush() {
        if (closed) return
        if (meter.active && !player.isPlayingAd) sample()
        if (remote) meter.issues().forEach { issue(it) }
    }

    fun close() {
        if (closed) return
        flush()
        closed = true
        handler.removeCallbacks(tick)
        player.removeAnalyticsListener(this)
        if (hadContent && (BuildConfig.DEBUG || !remote)) {
            val stats = snapshot()
            if (BuildConfig.DEBUG) Log.i("BodhiScanTV", stats.toString())
            val rate = stats.fps?.let { String.format(Locale.ROOT, "%.2f fps · ", it) }.orEmpty()
            val drops = if (stats.framesRendered + stats.framesDropped == 0) "Frame counts unavailable"
                else "${stats.framesDropped} frames dropped"
            onSummary("Last play · $rate$drops · ${stats.rebuffers} buffering pauses")
        }
    }
}
