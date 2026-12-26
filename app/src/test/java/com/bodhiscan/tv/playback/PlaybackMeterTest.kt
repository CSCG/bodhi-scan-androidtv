package com.bodhiscan.tv.playback

import com.bodhiscan.tv.data.network.SentryLogger
import com.bodhiscan.tv.data.network.SentryLogger.Failure
import org.junit.Assert.*
import org.junit.Test

class PlaybackMeterTest {
    private val meter = PlaybackMeter()
    private val decoder = Any()

    @Test fun smallDropsEveryEightSecondsWithHealthyBufferAreDetectedBeforeFifty() {
        meter.state(0, true, false, false)
        for (second in 0..32) {
            val dropped = second / 8 * 2
            meter.sample(second * 1000L, decoder, second * 60 - dropped, dropped, 0, 12_000L)
        }
        val report = meter.snapshot(960, 720, 59.94f, 60f, "c2.android.avc.decoder")
        assertEquals(8, report.framesDropped)
        assertEquals(1912, report.framesRendered)
        assertEquals(4, report.dropSamples)
        assertEquals(3, report.gaps6To10Seconds)
        assertEquals(12_000L, report.bufferedMsAtDrop)
        assertEquals(0, report.rebuffers)
        assertEquals(0, report.audioUnderruns)
        assertEquals(listOf(Failure.VIDEO_DROPS), meter.issues())
        val event = SentryLogger.eventJson(Failure.VIDEO_DROPS, report)
        assertTrue(event.contains("c2.android.avc.decoder"))
        assertTrue(event.contains("59.94"))
        assertFalse(event.contains("position"))
    }

    @Test fun startupSeeksAdsAndPausesDoNotCountAsRebuffersOrCreateDropBursts() {
        meter.state(0, false, true, false)
        meter.state(5000, true, false, false)
        meter.sample(5000, decoder, 100, 99, 2, 10_000)
        meter.state(6000, false, true, true)
        meter.state(9000, true, false, false)
        meter.sample(9000, decoder, 600, 199, 10, 10_000)
        meter.state(10000, false, true, false)
        meter.state(10100, false, false, false)
        meter.audioUnderrun()
        meter.sample(12000, decoder, 1600, 399, 100, 10_000)
        meter.state(30000, true, false, false)
        meter.sample(30000, decoder, 2000, 399, 100, 10_000)
        meter.sample(31000, Any(), 30, 0, 0, 10_000)
        assertEquals(0, meter.snapshot().framesDropped)
        assertEquals(0, meter.snapshot().rebuffers)
        assertTrue(meter.issues().isEmpty())
    }

    @Test fun buffersOnlyAfterPlaybackHasStartedAndDoesNotResetStartOnFurtherCallbacks() {
        meter.state(0, true, false, false)
        meter.state(1000, false, true, false)
        meter.state(1900, false, true, false)
        meter.state(2200, true, false, false)
        meter.state(2700, false, true, false)
        meter.state(2750, true, false, false)
        assertEquals(1, meter.snapshot().rebuffers)
        assertEquals(1200L, meter.snapshot().longestRebufferMs)
        assertEquals(listOf(Failure.REBUFFER), meter.issues())
        meter.audioUnderrun()
        assertTrue(Failure.AUDIO_UNDERRUN in meter.issues())
    }

    @Test fun isolatedDropIsVisibleLocallyAndUntrustedFieldsAreExcluded() {
        meter.state(0, true, false, false)
        meter.sample(0, decoder, 0, 0, 0, 0)
        meter.sample(1000, decoder, 59, 1, 0, 11000)
        assertTrue(meter.issues().isEmpty())
        val report = meter.snapshot(-1, -1, Float.NaN, Float.POSITIVE_INFINITY, "https://private?token=12345")
        assertEquals(1, report.framesDropped)
        assertNull(report.decoder)
        assertNull(report.fps)
        assertNull(report.refreshHz)
        assertNull(report.width)
        assertFalse(SentryLogger.eventJson(Failure.PLAYBACK_ERROR, report).contains("private"))
    }
}
