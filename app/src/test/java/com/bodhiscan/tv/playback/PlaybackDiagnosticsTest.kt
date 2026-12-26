package com.bodhiscan.tv.playback

import android.os.Looper
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.bodhiscan.tv.data.network.PlaybackStats
import com.bodhiscan.tv.data.network.SentryLogger.Failure
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.lang.reflect.Proxy
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@LooperMode(LooperMode.Mode.PAUSED)
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackDiagnosticsTest {
    private val counters = DecoderCounters()
    private var ad = false
    private var detached = false
    private val events = mutableListOf<Pair<Failure, PlaybackStats>>()
    private val summaries = mutableListOf<String>()

    private fun create(remote: Boolean): PlaybackDiagnostics {
        val type = ExoPlayer::class.java
        val player = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
            when (method.name) {
                "getApplicationLooper" -> Looper.getMainLooper()
                "isPlayingAd" -> ad
                "getPlayWhenReady", "isPlaying" -> true
                "getPlaybackState" -> Player.STATE_READY
                "getPlaybackSuppressionReason" -> Player.PLAYBACK_SUPPRESSION_REASON_NONE
                "getVideoDecoderCounters" -> {
                    check(!detached)
                    counters
                }
                "getTotalBufferedDuration" -> 16000L
                "getVideoFormat" -> Format.Builder().setFrameRate(59.94f).setWidth(960).setHeight(720).build()
                "addAnalyticsListener" -> Unit
                "removeAnalyticsListener" -> { detached = true }
                else -> error("Unexpected player call ${method.name}")
            }
        } as ExoPlayer
        val view = PlayerView(RuntimeEnvironment.getApplication())
        return PlaybackDiagnostics(player, view, remote, { summaries.add(it) }) { failure, stats ->
            events.add(failure to stats)
        }
    }

    private fun tick(drops: Int) {
        counters.droppedBufferCount += drops
        counters.renderedOutputBufferCount += 60 - drops
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
    }

    @Test fun countsOnlyContentFlushesOnceAndDetachesOnClose() {
        val diagnostics = create(true)
        diagnostics.update(true)
        tick(2)
        ad = true
        diagnostics.update(true, discontinuity = true)
        tick(40)
        ad = false
        diagnostics.update(true, discontinuity = true)
        tick(6)
        diagnostics.flush()
        diagnostics.close()
        diagnostics.close()
        tick(20)
        assertTrue(detached)
        assertEquals(Failure.VIDEO_DROPS, events.single().first)
        assertEquals(8, events.single().second.framesDropped)
        assertEquals(112, events.single().second.framesRendered)
        assertTrue(summaries.single().contains("8 frames dropped"))
    }

    @Test fun offlineChecksStayLocalEvenWithManyDropsOrErrors() {
        val diagnostics = create(false)
        diagnostics.update(true)
        tick(30)
        diagnostics.issue(Failure.PLAYBACK_ERROR, 123)
        diagnostics.close()
        assertTrue(events.isEmpty())
        assertTrue(summaries.single().contains("59.94 fps"))
        assertTrue(summaries.single().contains("30 frames dropped"))
    }
}
