package com.bodhiscan.tv.playback

import com.bodhiscan.tv.data.network.PlaybackStats
import com.bodhiscan.tv.data.network.SentryLogger.Failure

/** Measures only continuous foreground content. All inputs use the same monotonic clock. */
internal class PlaybackMeter {
    var active = false
        private set
    private var bufferingSince: Long? = null
    private var decoderSession: Any? = null
    private var lastRendered = 0
    private var lastDropped = 0
    private var lastSkips = 0
    private var lastDropMs: Long? = null

    private var rendered = 0
    private var dropped = 0
    private var skips = 0
    private var worst = 0
    private var samplesWithDrops = 0
    private var recurring = 0
    private var bufferedMs: Long? = null
    private var rebuffers = 0
    private var longestMs = 0L
    private var underruns = 0

    fun state(now: Long, playing: Boolean, buffering: Boolean, discontinuity: Boolean) {
        if (discontinuity) {
            active = false
            bufferingSince = null
        }
        if (playing) {
            bufferingSince?.let { start ->
                val duration = now - start
                if (duration >= 250) {
                    rebuffers++
                    longestMs = maxOf(longestMs, duration)
                }
            }
            bufferingSince = null
        } else if (!buffering) {
            bufferingSince = null
        } else if (active) {
            // Initial loading and time spent waiting after seeks never start this timer.
            bufferingSince = now
        }
        if (!playing || discontinuity) {
            decoderSession = null
            lastDropMs = null
        }
        active = playing
    }

    fun audioUnderrun() {
        if (active) underruns++
    }

    /** Media3 counts from decoder creation. Baseline the first read after any interruption. */
    fun sample(now: Long, session: Any, output: Int, drops: Int, keyframeSkips: Int, buffer: Long) {
        if (!active) return
        if (decoderSession === session && output >= lastRendered && drops >= lastDropped && keyframeSkips >= lastSkips) {
            rendered += output - lastRendered
            skips += keyframeSkips - lastSkips
            val delta = drops - lastDropped
            if (delta > 0) {
                dropped += delta
                worst = maxOf(worst, delta)
                samplesWithDrops++
                if (buffer >= 0) bufferedMs = minOf(bufferedMs ?: buffer, buffer)
                // One-second samples are approximate, including scheduler jitter.
                lastDropMs?.let { if ((now - it + 500) / 1000 in 6L..10L) recurring++ }
                lastDropMs = now
            }
        } else lastDropMs = null
        decoderSession = session
        lastRendered = output
        lastDropped = drops
        lastSkips = keyframeSkips
    }

    fun snapshot(
        width: Int? = null, height: Int? = null, fps: Float? = null, refreshHz: Float? = null,
        decoder: String? = null, errorCode: Int? = null
    ) = PlaybackStats(
        rendered, dropped, skips, worst, samplesWithDrops, recurring, bufferedMs,
        rebuffers, longestMs, underruns, width?.takeIf { it > 0 }, height?.takeIf { it > 0 },
        fps?.takeIf { it.isFinite() && it > 0 }, refreshHz?.takeIf { it.isFinite() && it > 0 },
        decoder?.takeIf { decoderPattern.matches(it) }, errorCode
    )

    fun issues(): List<Failure> = buildList {
        if (worst >= 5 || samplesWithDrops >= 3 || skips > 0) add(Failure.VIDEO_DROPS)
        if (longestMs >= 1000 || rebuffers >= 2) add(Failure.REBUFFER)
        if (underruns > 0) add(Failure.AUDIO_UNDERRUN)
    }

    private companion object {
        val decoderPattern = Regex("""(?:c2|OMX)\.[A-Za-z0-9_.-]{1,96}""", RegexOption.IGNORE_CASE)
    }
}
