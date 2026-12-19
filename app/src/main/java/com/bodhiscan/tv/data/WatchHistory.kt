package com.bodhiscan.tv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Server video IDs are globally unique. No PIN, title, token or URL goes to disk. */
class WatchHistory(context: Context) {
    private val app = context.applicationContext
    private val prefs by lazy { app.getSharedPreferences("tape_positions_v1", Context.MODE_PRIVATE) }

    suspend fun load(ids: List<Int>): Map<Int, Long> = withContext(Dispatchers.IO) {
        buildMap {
            for (id in ids) {
                if (id <= 0) continue
                val value = prefs.getLong(id.toString(), 0L)
                if (value != 0L) put(id, value)
            }
        }
    }

    fun save(id: Int, value: Long) {
        if (id <= 0) return
        val editor = prefs.edit()
        if (value == 0L) editor.remove(id.toString()) else editor.putLong(id.toString(), value)
        editor.apply()
    }
}
