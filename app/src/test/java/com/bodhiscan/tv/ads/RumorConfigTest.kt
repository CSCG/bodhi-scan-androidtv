package com.bodhiscan.tv.ads
import org.junit.Assert.*
import org.junit.Test

class RumorConfigTest {
 @Test fun disabledAndMalformedConfigsNeverRequestAds() {
  assertNull(RumorConfig().videoTag("random-session"))
  for (origin in listOf("http://rumor.example", "https://user:pass@rumor.example", "https://rumor.example/path", "https://rumor.example?secret=1")) {
   assertNull(RumorConfig(true,origin,"placement").videoTag("random-session"))
  }
 }
 @Test fun buildsBoundedScheduleWithoutContentIdentity() {
  val config=RumorConfig(true,"https://rumor.example","video",podSize=100,midrollSeconds=listOf(600,60,600,-1,999999))
  val tag=config.videoTag("opaque session")!!
  assertTrue(tag.startsWith("https://rumor.example/v1/vmap?"))
  assertTrue(tag.contains("session=opaque+session"))
  assertTrue(tag.contains("pod_size=3"))
  assertTrue(tag.endsWith("midroll=60,600"))
  assertFalse(tag.contains("content"))
 }
 @Test fun noMidrollUsesVast() {
  assertTrue(RumorConfig(true,"https://rumor.example","video").videoTag("opaque")!!.contains("/v1/vast?"))
 }
}
