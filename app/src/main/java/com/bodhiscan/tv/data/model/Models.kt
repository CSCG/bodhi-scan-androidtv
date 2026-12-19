package com.bodhiscan.tv.data.model

import com.google.gson.annotations.SerializedName

data class ConfigResponse(
    @SerializedName("headline")
    val headline: String? = null,
    @SerializedName("message")
    val message: String? = null,
    @SerializedName("announcement")
    val announcement: String? = null
)

data class AuthResponse(
    @SerializedName("ads") val ads: com.bodhiscan.tv.ads.RumorConfig? = null,
    @SerializedName("event_token") val eventToken: String? = null,
    @SerializedName("success")
    val success: Boolean = false,
    @SerializedName("title")
    val title: String? = null,
    @SerializedName("message")
    val message: String? = null,
    @SerializedName("videos")
    val videos: List<VideoItem>? = null
)

data class VideoChapter(val seconds: Int, val title: String)

data class VideoItem(
    @SerializedName("id") val id: Int = 0,
    @SerializedName("title")
    val title: String = "",
    @SerializedName("description")
    val description: String? = null,
    @SerializedName("video_url")
    val videoUrl: String = "",
    val chapters: List<VideoChapter> = emptyList(),
    val thumbnailUrl: String? = null
) {
    // A year in "Family Vacation 1994" isn't the tape number.
    fun getTapeNumber(fallbackIndex: Int): String =
        tapeLabel.find(title)?.groupValues?.get(1)
            ?: leadingDigits.find(title)?.groupValues?.get(1)
            ?: fallbackIndex.toString()

    private companion object {
        val tapeLabel = Regex("""\btape[\s#:_-]*(\d+)""", RegexOption.IGNORE_CASE)
        val leadingDigits = Regex("""^\s*(\d+)""")
    }
}
