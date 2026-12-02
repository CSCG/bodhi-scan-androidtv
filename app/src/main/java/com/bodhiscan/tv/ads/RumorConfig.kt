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
    @SerializedName("midroll_seconds") val midrollSeconds: List<Int?>? = emptyList(),
    val preroll: Boolean = true
) {
    fun valid(): Boolean = try {
        val uri = URI(serverUrl)
        enabled && uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.rawUserInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null && uri.path.orEmpty().isEmpty()
    } catch (_: Exception) { false }

    fun videoTag(session: String): String? {
        if (!valid() || videoPlacement.isNullOrBlank() || !Regex("[a-zA-Z0-9_-]{1,200}").matches(videoPlacement)) return null
        val mids = midrollSeconds.orEmpty().filterNotNull().filter { it in 1..86400 }.distinct().sorted().take(8)
        fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
        val query = "placement=${enc(videoPlacement)}&device=tv&session=${enc(session)}&pod_size=${podSize.coerceIn(1,3)}"
        val vast = "$serverUrl/v1/vast?$query"
        if (mids.isEmpty()) return if (preroll) vast else null
        if (preroll) return "$serverUrl/v1/vmap?$query&midroll=${mids.joinToString(",")}"

        // Media3 passes an inline VMAP to IMA via setAdsResponse. This works with
        // deployed Rumor versions whose VMAP endpoint always includes a start break.
        val xml = buildString {
            append("""<vmap:VMAP xmlns:vmap="http://www.iab.net/videosuite/vmap" version="1.0">""")
            for (seconds in mids) {
                val offset = String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                append("""<vmap:AdBreak timeOffset="$offset" breakType="linear" breakId="mid-$seconds">""")
                append("""<vmap:AdSource id="ad-$seconds" allowMultipleAds="true" followRedirects="false">""")
                append("""<vmap:AdTagURI templateType="vast3"><![CDATA[$vast]]></vmap:AdTagURI></vmap:AdSource></vmap:AdBreak>""")
            }
            append("</vmap:VMAP>")
        }
        return "data:application/xml," + enc(xml).replace("+", "%20")
    }
}
