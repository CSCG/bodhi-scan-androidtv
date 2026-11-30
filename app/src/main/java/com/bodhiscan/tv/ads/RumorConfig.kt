package com.bodhiscan.tv.ads

import com.google.gson.annotations.SerializedName
import java.net.URI
import java.net.URLEncoder

/** All settings are public. Never use customer PINs, tape names or signed media URLs as session IDs. */
data class RumorConfig(
    val enabled: Boolean = false,
    @SerializedName("server_url") val serverUrl: String = "",
    @SerializedName("android_video_placement") val videoPlacement: String = "",
    @SerializedName("android_display_placement") val displayPlacement: String = "",
    @SerializedName("pod_size") val podSize: Int = 1,
    @SerializedName("midroll_seconds") val midrollSeconds: List<Int?>? = emptyList()
) {
    fun valid(): Boolean = try {
        val uri = URI(serverUrl)
        enabled && uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.rawUserInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null && uri.path.orEmpty().isEmpty()
    } catch (_: Exception) { false }

    fun videoTag(session: String): String? {
        if (!valid() || videoPlacement.isNullOrBlank() || !Regex("[a-zA-Z0-9_-]{1,200}").matches(videoPlacement)) return null
        val mids = midrollSeconds.orEmpty().filterNotNull().filter { it in 1..86400 }.distinct().sorted().take(8)
        val endpoint = if (mids.isEmpty()) "vast" else "vmap"
        fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
        return "$serverUrl/v1/$endpoint?placement=${enc(videoPlacement)}&device=tv&session=${enc(session)}" +
            "&pod_size=${podSize.coerceIn(1,3)}" + if (mids.isEmpty()) "" else "&midroll=${mids.joinToString(",") }"
    }
}
