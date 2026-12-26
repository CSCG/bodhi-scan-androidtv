package com.bodhiscan.tv.data.network

import java.io.File

/** Keep at most the last sanitized JVM crash, then try delivery once on the next launch. */
internal class PendingCrash(directory: File) {
    private val pending = File(directory, "last-tv-crash.json")

    fun handler(previous: Thread.UncaughtExceptionHandler) = Thread.UncaughtExceptionHandler { thread, error ->
        try {
            // The network is never contacted on a crashing thread.
            runCatching { store(SentryLogger.eventJson(SentryLogger.Failure.UNCAUGHT, crash = error)) }
        } finally {
            previous.uncaughtException(thread, error)
        }
    }

    @Synchronized private fun store(json: String) {
        val temp = File(pending.parentFile, pending.name + ".tmp")
        temp.writeText(json)
        if (!temp.renameTo(pending)) temp.delete()
    }

    @Synchronized fun take(): String? = runCatching {
        try {
            if (pending.length() in 1L..32768L &&
                System.currentTimeMillis() - pending.lastModified() in 0L..14L * 86400000) {
                pending.readText()
            } else null
        } finally {
            pending.delete()
        }
    }.getOrNull()
}
