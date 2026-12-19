package com.bodhiscan.tv.data.model

import com.bodhiscan.tv.ui.screens.tapeTime
import org.junit.Assert.*
import org.junit.Test

class TapeSessionTest {
    private val saved = mutableListOf<Long>()
    private val events = mutableListOf<Pair<String, Long>>()
    private val session = TapeSession(VideoItem(id = 1), 13_000, { saved.add(it) }, { e, pos -> events.add(e to pos) })

    @Test fun datesInsideTitlesAreNotTapeNumbers() {
        assertEquals("4", VideoItem(title = "Family Vacation 1994").getTapeNumber(4))
        assertEquals("02", VideoItem(title = "02 - Family Vacation 1994").getTapeNumber(4))
        assertEquals("17", VideoItem(title = "Christmas · Tape #17").getTapeNumber(4))
    }

    @Test fun pendingPlaybackAndPausedRetriesDoNotCountPlaysOrClearProgress() {
        session.checkpoint(0, 90_000)
        assertEquals(13_000L, session.positionMs)
        assertTrue(saved.isEmpty())
        assertTrue(events.isEmpty())
        session.playing(13_000, 90_000, 100)
        session.playing(22_000, 90_000, 9_100)
        assertTrue(saved.isEmpty())
        session.playing(23_000, 90_000, 10_100)
        session.error()
        session.playing(23_000, 90_000, 11_100)
        session.playing(44_000, 90_000, 31_000)
        session.complete(90_000)
        session.complete(90_000)
        session.checkpoint(0, 90_000)
        assertEquals(listOf(23_000L, 44_000L, TapeSession.WATCHED), saved)
        assertEquals(listOf("play" to 13L, "error" to 23L, "progress" to 44L, "complete" to 90L), events)
    }

    @Test fun webResumeAndEndThresholds() {
        session.playing(0, 60_000, 0)
        for (position in listOf(9_999L, 10_000L, 44_999L, 45_000L)) {
            session.checkpoint(position, 60_000)
        }
        session.checkpoint(46_000, -1)
        assertEquals(listOf(0L, 10_000L, 44_999L, TapeSession.WATCHED), saved)
        assertEquals("1:05", tapeTime(65_900))
        assertEquals("1:03:04", tapeTime(3_784_000))
    }
}
