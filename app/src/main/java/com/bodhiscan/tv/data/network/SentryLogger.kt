package com.bodhiscan.tv.data.network

import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.bodhiscan.tv.BuildConfig
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Only fixed categories and typed media counters can enter this reporter. */
object SentryLogger {
    enum class Failure(val level: String = "error") {
        CONFIG_FORMAT, AUTH_FORMAT, AUTH_NETWORK, POLICY_UNAVAILABLE("warning"),
        PLAYBACK_ERROR, VIDEO_CODEC_ERROR, VIDEO_DROPS("warning"), REBUFFER("warning"),
        AUDIO_UNDERRUN("warning"), AD_TIMEOUT("warning"), UNCAUGHT("fatal")
    }

    private val scope = CoroutineScope(Dispatchers.IO)
    private val limiter = EventBudget()
    private val client by lazy { SentryTransport(BuildConfig.SENTRY_DSN) }
    @Volatile private var enabled = false

    internal fun install(directory: File) {
        if (BuildConfig.SENTRY_DSN.isEmpty() || enabled) return
        enabled = true
        val pending = PendingCrash(directory)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous != null) Thread.setDefaultUncaughtExceptionHandler(pending.handler(previous))
        scope.launch {
            pending.take()?.let { send(it) }
        }
    }

    fun logError(failure: Failure) = record(failure)

    internal fun record(failure: Failure, playback: PlaybackStats? = null) {
        if (!enabled || !limiter.allow(failure, SystemClock.elapsedRealtime())) return
        Log.w("BodhiScanTV", failure.name)
        scope.launch {
            runCatching { eventJson(failure, playback) }.getOrNull()?.let { send(it) }
        }
    }

    private fun send(json: String) {
        // No recursion or exception text, even if the Sentry host itself is down.
        if (!runCatching { client.post(json) }.getOrDefault(false)) {
            Log.w("BodhiScanTV", "Diagnostic upload unavailable")
        }
    }

    internal fun eventJson(
        failure: Failure,
        playback: PlaybackStats? = null,
        crash: Throwable? = null
    ): String {
        val code = failure.name
        val exception = mutableMapOf<String, Any>("type" to code, "value" to code)
        if (crash != null) {
            // Never include exception messages, causes, arbitrary filenames or local variables.
            exception["type"] = symbol(crash.javaClass.name) ?: code
            val frames = crash.stackTrace.take(24).mapNotNull { frame ->
                val module = symbol(frame.className) ?: return@mapNotNull null
                val function = symbol(frame.methodName) ?: return@mapNotNull null
                mapOf("module" to module, "function" to function, "lineno" to frame.lineNumber.coerceAtLeast(0))
            }.asReversed()
            if (frames.isNotEmpty()) exception["stacktrace"] = mapOf("frames" to frames)
        }
        return Gson().toJson(mapOf(
            "event_id" to UUID.randomUUID().toString().replace("-", ""),
            "timestamp" to System.currentTimeMillis() / 1000.0,
            "platform" to "java", "logger" to "android_tv_app", "level" to failure.level,
            "release" to "bodhiscan-androidtv@${BuildConfig.VERSION_NAME}",
            "dist" to BuildConfig.VERSION_CODE.toString(),
            "environment" to if (BuildConfig.DEBUG) "development" else "production",
            "tags" to mapOf("surface" to "android-tv", "issue" to code, "android_api" to Build.VERSION.SDK_INT.toString()),
            "contexts" to mapOf("device" to mapOf("model" to Build.MODEL, "manufacturer" to Build.MANUFACTURER)),
            "exception" to mapOf("values" to listOf(exception)),
            "extra" to playback
        ))
    }

    private fun symbol(value: String) = value.takeIf { it.matches(Regex("""[a-zA-Z_$<>][a-zA-Z0-9_.$<>-]{0,159}""")) }
}

/** Match BIGIA Capture's one-minute dedupe and 25 reports per process. */
internal class EventBudget {
    private val last = mutableMapOf<SentryLogger.Failure, Long>()
    private var sent = 0

    @Synchronized fun allow(failure: SentryLogger.Failure, now: Long): Boolean {
        if (sent >= 25 || last[failure]?.let { now - it < 60_000 } == true) return false
        last[failure] = now
        sent++
        return true
    }
}

internal class SentryTransport(dsn: String, client: OkHttpClient = OkHttpClient()) {
    private val http = client.newBuilder()
        .connectTimeout(2, TimeUnit.SECONDS).callTimeout(3, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
    private val address = dsn.toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.username.isNotEmpty() && it.password.isEmpty() &&
            it.query == null && it.fragment == null && it.encodedPath.trim('/').isNotEmpty()
    }

    fun post(json: String): Boolean {
        val dsn = address ?: return false
        val path = dsn.encodedPath.trimEnd('/')
        val project = path.substringAfterLast('/')
        val endpoint = dsn.newBuilder().username("")
            .encodedPath(path.substringBeforeLast('/') + "/api/$project/store/").build()
        val request = Request.Builder().url(endpoint)
            .header("X-Sentry-Auth", "Sentry sentry_version=7, sentry_client=bodhiscan-androidtv/${BuildConfig.VERSION_NAME}, sentry_key=${dsn.username}")
            .post(json.toRequestBody("application/json".toMediaType())).build()
        return http.newCall(request).execute().use { it.isSuccessful }
    }
}
