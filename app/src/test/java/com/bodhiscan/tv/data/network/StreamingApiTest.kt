package com.bodhiscan.tv.data.network

import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class StreamingApiTest {
    private val requests = LinkedBlockingQueue<Request>()
    private val failures = mutableListOf<SentryLogger.Failure>()

    private fun service(json: String, status: Int = 200) = BodhiScanApiService(
        OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests.add(request)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status)
                .message("test").body(json.toResponseBody()).build()
        }.build(), { failures.add(it) }
    )

    private fun next(endpoint: String): com.google.gson.JsonObject {
        val request = checkNotNull(requests.poll(3, TimeUnit.SECONDS))
        assertEquals("https://streaming.bodhiscan.com/api/$endpoint", request.url.toString())
        assertEquals("POST", request.method)
        val buffer = Buffer()
        request.body!!.writeTo(buffer)
        return JsonParser.parseString(buffer.readUtf8()).asJsonObject.also {
            assertEquals("android", it["client"].asString)
        }
    }

    @Test fun authenticationUsesBodyAndNeverReportsCredentials() = runBlocking {
        assertFalse(service("bad-123456").authenticate("123456").success)
        assertEquals("123456", next("auth.php")["code"].asString)
        assertFalse(service("null").authenticate("123456").success)
        assertFalse(service("private", 503).authenticate("123456").success)
        assertEquals(listOf(SentryLogger.Failure.AUTH_FORMAT, SentryLogger.Failure.AUTH_FORMAT,
            SentryLogger.Failure.AUTH_NETWORK), failures)
    }

    @Test fun policyAndEventsUseBackendSchema() = runBlocking {
        val service = service("""{"ads":{"enabled":false}}""")
        assertEquals(false, service.playbackAds("event-token", 4)?.enabled)
        val policy = next("play_ads.php")
        assertEquals("event-token", policy["token"].asString)
        assertEquals(4, policy["video_id"].asInt)
        assertEquals(36, policy["play_id"].asString.length)
        service.sendEvent("event-token", 4, "progress", 42, "ERROR_CODE_IGNORED_ON_PROGRESS")
        val event = next("event.php")
        assertEquals("progress", event["event"].asString)
        assertEquals(42, event["position_s"].asInt)
        assertEquals(setOf("client", "token", "event", "video_id", "position_s"), event.keySet())
        service.sendEvent("event-token", 4, "error", 55, "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED")
        val errEvent = next("event.php")
        assertEquals("error", errEvent["event"].asString)
        assertEquals(55, errEvent["position_s"].asInt)
        assertEquals("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED", errEvent["detail"].asString)
        service.sendEvent("event-token", 4, "error", 56, "https://private.example/video.mp4?token=123456")
        val sanitizedErr = next("event.php")
        assertFalse(sanitizedErr.has("detail"))
        service.sendEvent("event-token", 4, "error", 57, "Raw exception text with PIN 012345")
        assertFalse(next("event.php").has("detail"))
        service.sendEvent("", 4, "play", 0)
        service.sendEvent("event-token", 0, "play", 0)
        assertTrue(requests.isEmpty())
        assertTrue(failures.isEmpty())
    }

    @Test fun unavailablePolicyReportsOnlyACategoryAndAllowsContent() = runBlocking {
        assertNull(service("private", 502).playbackAds("private-token", 4))
        assertEquals(listOf(SentryLogger.Failure.POLICY_UNAVAILABLE), failures)
    }

    @Test fun sparseOrInvalidTapesAndAdsDoNotBreakValidVideos() {
        val result = Gson().collection("""{"success":true,"title":"Example","event_token":"token","expires_in_days":12,
            "ads":{"midroll_seconds":"bad"},"videos":[null,{},{"video_url":"file:///bad"},
            {"video_url":"http://example.org/plain.mp4"},{"video_url":null},
            {"id":"23","title":null,"original_title":"Tape 09 - Raw Capture","video_url":"https://example.org/a%20b.mp4?token=signed",
             "thumbnail_url":"/thumbs/video_23.jpg?v=12",
             "chapters":[null,{"t":65},{"t":0,"title":"Intro"},{"t":-1},{"t":0,"title":"Start"},{"t":99999}]},
            {"id":24,"video_url":"https://example.org/b.mp4","thumbnail_url":"//external.example",
             "chapters":[{"t":1},{"t":null},{"t":"bad"}]}]}""")
        val videos = requireNotNull(result.videos)
        assertEquals(2, videos.size)
        assertNull(result.ads)
        assertEquals("token", result.eventToken)
        assertEquals(12, result.expiresInDays)
        assertEquals("", videos[0].title)
        assertEquals("Tape 09 - Raw Capture", videos[0].originalTitle)
        assertEquals("09", videos[0].getTapeNumber(1))
        assertEquals("https://example.org/a%20b.mp4?token=signed", videos[0].videoUrl)
        assertEquals("https://streaming.bodhiscan.com/thumbs/video_23.jpg?v=12", videos[0].thumbnailUrl)
        assertEquals(listOf(0, 65), videos[0].chapters.map { it.seconds })
        assertEquals(listOf("Start", "Chapter 2"), videos[0].chapters.map { it.title })
        assertNull(videos[1].originalTitle)
        assertTrue(videos[1].chapters.isEmpty())
        assertNull(videos[1].thumbnailUrl)

        val noExpiry = Gson().collection("""{"success":true,"title":"X","expires_in_days":null,"videos":[]}""")
        assertNull(noExpiry.expiresInDays)
        val negativeExpiry = Gson().collection("""{"success":true,"title":"X","expires_in_days":-3,"videos":[]}""")
        assertNull(negativeExpiry.expiresInDays)
        val badExpiry = Gson().collection("""{"success":true,"title":"X","expires_in_days":"soon","videos":[]}""")
        assertNull(badExpiry.expiresInDays)
        val strExpiry = Gson().collection("""{"success":true,"title":"X","expires_in_days":"5","videos":[]}""")
        assertEquals(5, strExpiry.expiresInDays)
    }
}
