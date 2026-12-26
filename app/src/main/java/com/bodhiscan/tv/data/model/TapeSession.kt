package com.bodhiscan.tv.data.model

/**
 * One tape selection. The player feeds content time only. Recreating a player,
 * recovering from an ad and retrying a connection share this same session.
 */
class TapeSession(
    val video: VideoItem,
    startMs: Long = 0,
    private val save: (Long) -> Unit = {},
    private val send: (String, Long) -> Unit = { _, _ -> },
    val onSummary: (String) -> Unit = {}
) {
    var positionMs = startMs.coerceAtLeast(0)
        private set
    private var started = false
    private var ended = false
    private var lastSavedAt = 0L
    private var lastReportedAt = 0L

    fun playing(position: Long, duration: Long, now: Long) {
        if (ended || position < 0) return
        positionMs = position
        if (!started) {
            started = true
            lastReportedAt = now
            lastSavedAt = now
            send("play", position / 1000)
        } else if (now - lastReportedAt >= 30_000) {
            lastReportedAt = now
            send("progress", position / 1000)
        }
        if (now - lastSavedAt >= 10_000) {
            lastSavedAt = now
            checkpoint(position, duration)
        }
    }

    fun checkpoint(position: Long, duration: Long) {
        if (!started || ended || position < 0) return
        positionMs = position
        if (duration <= 0) return
        save(when {
            duration >= 30_000 && position >= duration - 15_000 -> WATCHED
            position >= 10_000 && position < duration - 15_000 -> position
            else -> 0L
        })
    }

    fun error() {
        if (!ended) send("error", positionMs / 1000)
    }

    fun complete(position: Long) {
        if (ended || !started) return
        ended = true
        save(WATCHED)
        send("complete", position.coerceAtLeast(0) / 1000)
    }

    companion object {
        const val WATCHED = -1L
    }
}
