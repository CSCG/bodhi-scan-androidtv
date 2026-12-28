package com.bodhiscan.tv.data.network

import com.bodhiscan.tv.ads.RumorConfig
import com.bodhiscan.tv.data.model.AuthResponse
import com.bodhiscan.tv.data.model.VideoChapter
import com.bodhiscan.tv.data.model.VideoItem
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private fun JsonObject.text(field: String) = get(field)
    ?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }

private fun JsonObject.objects(field: String) = get(field)?.takeIf { it.isJsonArray }
    ?.asJsonArray?.asSequence()?.filter { it.isJsonObject }?.map { it.asJsonObject } ?: emptySequence()

/** Keep optional metadata and any one bad tape from breaking an entire library. */
internal fun Gson.collection(body: String): AuthResponse {
    val json = fromJson(body, JsonObject::class.java) ?: throw JsonParseException("Missing response")
    if (json.text("success") != "true") return AuthResponse(message = json.text("message"))
    val tapes = json.objects("videos").mapNotNull { item ->
        val source = item.text("video_url") ?: return@mapNotNull null
        val url = source.toHttpUrlOrNull() ?: return@mapNotNull null
        if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty()) return@mapNotNull null
        val id = item.text("id")?.toIntOrNull() ?: 0
        val thumbnail = item.text("thumbnail_url")?.takeIf {
            id > 0 && it.substringBefore('?') == "/thumbs/video_$id.jpg"
        }?.let { "https://streaming.bodhiscan.com$it" }
        VideoItem(
            id = id, title = item.text("title").orEmpty(),
            originalTitle = item.text("original_title"),
            description = item.text("description"),
            videoUrl = source, thumbnailUrl = thumbnail, chapters = item.chapters()
        )
    }.toList()
    val ads = try {
        fromJson(json.get("ads"), RumorConfig::class.java)
    } catch (_: JsonParseException) { null }
    val expiresInDays = json.text("expires_in_days")?.toIntOrNull()?.takeIf { it >= 0 }
    return AuthResponse(
        success = true, title = json.text("title"), videos = tapes, ads = ads,
        eventToken = json.text("event_token"),
        expiresInDays = expiresInDays,
        message = if (tapes.isEmpty()) "No playable tapes found for this code." else null
    )
}

private fun JsonObject.chapters(): List<VideoChapter> {
    val labels = sortedMapOf<Int, String>()
    for (entry in objects("chapters")) {
        val seconds = entry.text("t")?.toIntOrNull()?.takeIf { it in 0..86400 } ?: continue
        labels[seconds] = entry.text("title")?.take(120).orEmpty()
        if (labels.size == 50) break
    }
    if (labels.size < 2) return emptyList()
    return labels.entries.mapIndexed { index, (seconds, title) ->
        VideoChapter(seconds, title.ifBlank { "Chapter ${index + 1}" })
    }
}
