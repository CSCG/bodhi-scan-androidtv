package com.bodhiscan.tv.data.network

import com.bodhiscan.tv.ads.RumorConfig
import com.bodhiscan.tv.data.model.AuthResponse
import com.bodhiscan.tv.data.model.ConfigResponse
import com.bodhiscan.tv.data.network.SentryLogger.Failure
import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

interface StreamingApi {
    suspend fun fetchConfig(): ConfigResponse
    suspend fun authenticate(code: String): AuthResponse
    suspend fun playbackAds(token: String, videoId: Int): RumorConfig?
    fun sendEvent(token: String, videoId: Int, event: String, positionSeconds: Long, detail: String? = null)
}

internal fun safeErrorDetail(raw: String?): String? = raw?.trim()?.takeIf {
    it.matches(Regex("""ERROR_CODE_[A-Z0-9_]{1,120}"""))
}

class BodhiScanApiService(
    client: OkHttpClient? = null,
    private val report: (Failure) -> Unit = { SentryLogger.logError(it) }
) : StreamingApi {
    private val gson by lazy { Gson() }
    private val base = "https://streaming.bodhiscan.com/api/"
    // First use is on the IO dispatcher. Avoid loading the TLS provider while
    // the activity is building the first frame of the keypad.
    private val api by lazy {
        (client?.newBuilder() ?: OkHttpClient.Builder()).callTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).build()
    }
    private val policy by lazy { api.newBuilder().callTimeout(1500, TimeUnit.MILLISECONDS).build() }
    private val events by lazy {
        api.newBuilder().callTimeout(3, TimeUnit.SECONDS).retryOnConnectionFailure(false).build()
    }

    private fun post(endpoint: String, body: Map<String, Any>) = Request.Builder().url(base + endpoint)
        .post(gson.toJson(body + ("client" to "android")).toRequestBody("application/json".toMediaType()))
        .build()

    private data class PlaybackDecision(val ads: RumorConfig?)

    override suspend fun playbackAds(token: String, videoId: Int): RumorConfig? = withContext(Dispatchers.IO) {
        val request = post("play_ads.php", mapOf(
            "token" to token, "video_id" to videoId, "play_id" to UUID.randomUUID().toString()
        ))
        val body = policy.newCall(request).readBody()
        val decision = try {
            gson.fromJson(body, PlaybackDecision::class.java)?.ads
        } catch (_: JsonParseException) { null }
        if (decision == null) report(Failure.POLICY_UNAVAILABLE)
        decision
    }

    override suspend fun fetchConfig(): ConfigResponse = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(base + "config.php").build()
        val body = api.newCall(request).readBody() ?: return@withContext ConfigResponse()
        try {
            gson.fromJson(body, ConfigResponse::class.java) ?: ConfigResponse()
        } catch (_: JsonParseException) {
            report(Failure.CONFIG_FORMAT)
            ConfigResponse()
        }
    }

    override suspend fun authenticate(code: String): AuthResponse = withContext(Dispatchers.IO) {
        val body = api.newCall(post("auth.php", mapOf("code" to code))).readBody()
        if (body.isNullOrBlank()) {
            report(Failure.AUTH_NETWORK)
            return@withContext AuthResponse(message = "Unable to connect. Check your network and try again.")
        }
        try {
            gson.collection(body)
        } catch (_: JsonParseException) {
            report(Failure.AUTH_FORMAT)
            AuthResponse(message = "Invalid server response. Please try again.")
        }
    }

    // Events go only to the streaming API and never block or retry a tape start.
    // On error events, only a fixed Media3 error code name (ERROR_CODE_*) is attached.
    override fun sendEvent(token: String, videoId: Int, event: String, positionSeconds: Long, detail: String?) {
        if (token.isBlank() || videoId <= 0) return
        val payload = mutableMapOf<String, Any>(
            "token" to token, "video_id" to videoId, "event" to event,
            "position_s" to positionSeconds.coerceIn(0L, 86400L)
        )
        if (event == "error") {
            safeErrorDetail(detail)?.let { payload["detail"] = it }
        }
        val request = post("event.php", payload)
        events.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }
}

/** Back, switching to Demo and clearing the view model also stop the HTTP call. */
private suspend fun Call.readBody(): String? = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = continuation.resume(null)
        override fun onResponse(call: Call, response: Response) {
            val result = try {
                response.use { if (it.isSuccessful) it.body?.string() else null }
            } catch (_: IOException) { null }
            continuation.resume(result)
        }
    })
}
