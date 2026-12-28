package com.bodhiscan.tv.data.model

import com.bodhiscan.tv.ui.screens.tapeTime
import org.junit.Assert.*
import org.junit.Test

class TapeSessionTest {
    private val saved = mutableListOf<Long>()
    private val events = mutableListOf<Triple<String, Long, String?>>()
    private val session = TapeSession(
        VideoItem(id = 1), 13_000, { saved.add(it) }, { e, pos, detail -> events.add(Triple(e, pos, detail)) }
    )

    @Test fun datesInsideTitlesAreNotTapeNumbersAndOriginalTitleWins() {
        assertEquals("4", VideoItem(title = "Family Vacation 1994").getTapeNumber(4))
        assertEquals("02", VideoItem(title = "02 - Family Vacation 1994").getTapeNumber(4))
        assertEquals("17", VideoItem(title = "Christmas · Tape #17").getTapeNumber(4))
        assertEquals("12", VideoItem(title = "Summer at the Lake", originalTitle = "Tape 12 - VHS").getTapeNumber(4))
        assertEquals("05", VideoItem(title = "Tape 99 Renamed", originalTitle = "05 - Original").getTapeNumber(4))
        assertEquals("3", VideoItem(title = "Tape 3", originalTitle = "   ").getTapeNumber(9))
    }

    @Test fun activeChapterIndexTracksPlaybackPosition() {
        assertEquals(-1, activeChapterIndex(emptyList(), 5_000L))
        val chapters = listOf(VideoChapter(0, "Start"), VideoChapter(60, "Part 2"), VideoChapter(180, "End"))
        assertEquals(0, activeChapterIndex(chapters, 0L))
        assertEquals(0, activeChapterIndex(chapters, 59_999L))
        assertEquals(1, activeChapterIndex(chapters, 60_000L))
        assertEquals(1, activeChapterIndex(chapters, 179_999L))
        assertEquals(2, activeChapterIndex(chapters, 500_000L))
        val delayedFirst = listOf(VideoChapter(10, "Intro"), VideoChapter(30, "Main"))
        assertEquals(-1, activeChapterIndex(delayedFirst, 9_999L))
        assertEquals(0, activeChapterIndex(delayedFirst, 10_000L))
        val unsorted = listOf(VideoChapter(120, "Late"), VideoChapter(0, "Early"), VideoChapter(60, "Mid"))
        assertEquals(2, activeChapterIndex(unsorted, 75_000L))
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
        session.error("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED")
        session.playing(23_000, 90_000, 11_100)
        session.playing(44_000, 90_000, 31_000)
        session.complete(90_000)
        session.complete(90_000)
        session.checkpoint(0, 90_000)
        assertEquals(listOf(23_000L, 44_000L, TapeSession.WATCHED), saved)
        assertEquals(
            listOf(
                Triple("play", 13L, null),
                Triple("error", 23L, "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"),
                Triple("progress", 44L, null),
                Triple("complete", 90L, null)
            ),
            events
        )
    }

    @Test fun webResumeAndEndThresholds() {
        session.playing(0, 60_000, 0)
        for (position in listOf(9_999L, 10_000L, 44_999L, 45_000L)) {
            session.checkpoint(position, 60_000)
        }
        session.checkpoint(46_000, -1)
        assertEquals(listOf(0L, 10_000L, 44_999L, TapeSession.WATCHED), saved)
        assertEquals("0:00", tapeTime(0))
        assertEquals("1:05", tapeTime(65_900))
        assertEquals("12:03", tapeTime(723_000))
        assertEquals("1:03:04", tapeTime(3_784_000))
    }
}
