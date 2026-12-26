package com.bodhiscan.tv.data.network

import com.bodhiscan.tv.BuildConfig
import com.bodhiscan.tv.data.network.SentryLogger.Failure
import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SentryTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun eventsUseBuildAndSurfaceTags() {
        val report = JsonParser.parseString(SentryLogger.eventJson(Failure.AUTH_NETWORK)).asJsonObject
        assertEquals("bodhiscan-androidtv@" + BuildConfig.VERSION_NAME, report["release"].asString)
        assertEquals("development", report["environment"].asString)
        assertEquals("android-tv", report["tags"].asJsonObject["surface"].asString)
        assertEquals("AUTH_NETWORK", report["tags"].asJsonObject["issue"].asString)
        assertTrue(report["event_id"].asString.matches(Regex("[0-9a-f]{32}")))
        assertFalse(report.has("user"))
        assertFalse(report.has("request"))
    }

    @Test fun throttlesDuplicateWarningsWithoutHidingOtherFailures() {
        val budget = EventBudget()
        assertTrue(budget.allow(Failure.VIDEO_DROPS, 0))
        assertFalse(budget.allow(Failure.VIDEO_DROPS, 59_999))
        assertTrue(budget.allow(Failure.PLAYBACK_ERROR, 59_999))
        assertTrue(budget.allow(Failure.VIDEO_DROPS, 60_000))
        repeat(22) { assertTrue(budget.allow(Failure.VIDEO_DROPS, (it + 2) * 60_000L)) }
        assertFalse(budget.allow(Failure.AUTH_NETWORK, 90_000_000))
    }

    @Test fun crashesDelegateAndOnlyKeepSafeStackDataUntilNextLaunch() {
        val cache = PendingCrash(folder.root)
        val error = IllegalStateException("https://private/video.mp4?token=hidden PIN 012345",
            IllegalArgumentException("Client tape name"))
        error.stackTrace = arrayOf(
            StackTraceElement("com.bodhiscan.tv.Player", "load", "/secret/path", 12),
            StackTraceElement("not a class", "https://private", "File", 1)
        )
        var delegated = false
        cache.handler { _, caught -> delegated = caught === error }.uncaughtException(Thread.currentThread(), error)
        assertTrue(delegated)
        val json = requireNotNull(PendingCrash(folder.root).take())
        assertTrue(json.contains("com.bodhiscan.tv.Player"))
        assertTrue(json.contains("fatal"))
        for (privateText in listOf("012345", "private", "hidden", "Client tape", "secret", "token=")) {
            assertFalse(json.contains(privateText))
        }
        assertNull(cache.take())
        File(folder.root, "last-tv-crash.json").apply { writeText("{}"); setLastModified(1000) }
        assertNull(cache.take())
        val unavailable = PendingCrash(folder.newFile())
        delegated = false
        unavailable.handler { _, _ -> delegated = true }.uncaughtException(Thread.currentThread(), error)
        assertTrue(delegated)
    }

    @Test fun httpsOnlyWithNoCredentialsInUrlOrRedirects() {
        var attempts = 0
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            attempts++
            val request = chain.request()
            assertEquals("https://example.invalid/prefix/api/12/store/", request.url.toString())
            assertTrue(request.header("X-Sentry-Auth")!!.contains("sentry_key=testkey"))
            assertEquals(3000, chain.call().timeout().timeoutNanos() / 1_000_000)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .header("Location", "https://other.invalid/")
                .code(307).message("redirect").body("".toResponseBody()).build()
        }.build()
        for (dsn in listOf("", "off", "http://testkey@example.invalid/12", "https://user:secret@example.invalid/12")) {
            assertFalse(SentryTransport(dsn, http).post("{}"))
        }
        assertEquals(0, attempts)
        assertFalse(SentryTransport("https://testkey@example.invalid/prefix/12", http).post("{}"))
        assertEquals(1, attempts)
    }
}
