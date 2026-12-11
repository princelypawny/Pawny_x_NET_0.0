package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UniversalMediaPolicyTest {
    @Test fun acceptsHttpAndHttpsOnly() {
        assertEquals("https://example.com/watch?v=1", UniversalMediaPolicy.normalizePublicUrl(" https://example.com/watch?v=1 "))
        assertEquals("http://example.com/file.mp4", UniversalMediaPolicy.normalizePublicUrl("http://example.com/file.mp4"))
        assertNull(UniversalMediaPolicy.normalizePublicUrl("file:///sdcard/video.mp4"))
        assertNull(UniversalMediaPolicy.normalizePublicUrl("javascript:alert(1)"))
        assertNull(UniversalMediaPolicy.normalizePublicUrl("https:///missing-host"))
    }

    @Test fun acceptsTikTokShortLinksWithoutRewritingThem() {
        assertEquals("https://vt.tiktok.com/ZSGYQfeTQ/", UniversalMediaPolicy.normalizePublicUrl("https://vt.tiktok.com/ZSGYQfeTQ/"))
    }

    @Test fun rejectsCredentialEmbeddedUrls() {
        assertNull(UniversalMediaPolicy.normalizePublicUrl("https://user:pass@example.com/video"))
    }

    @Test fun rejectsMissingAndEmptyDownloadOutputs() {
        assertEquals(false, UniversalMediaPolicy.isUsableOutput("video.mp4", false, 4096L))
        assertEquals(false, UniversalMediaPolicy.isUsableOutput("video.mp4", true, 0L))
        assertEquals(false, UniversalMediaPolicy.isUsableOutput("video.mp4", false, 0L))
        assertEquals(false, UniversalMediaPolicy.isUsableOutput("thumbnail.jpg", true, 4096L))
        assertEquals(false, UniversalMediaPolicy.isUsableOutput("captions.vtt", true, 4096L))
        assertEquals(false, UniversalMediaPolicy.isUsableOutput("unfinished.mp4.part", true, 4096L))
        assertEquals(true, UniversalMediaPolicy.isUsableOutput("video.mp4", true, 1L))
        assertEquals(true, UniversalMediaPolicy.isUsableOutput("audio.mp3", true, 1L))
    }

    @Test fun qualityProfilesAreBoundedAndExplicit() {
        assertEquals("bestvideo[height<=1080]+bestaudio/best[height<=1080]/best", UniversalMediaPolicy.qualityOptions(1).first().second)
        assertEquals("bestvideo[height<=720]+bestaudio/best[height<=720]/best", UniversalMediaPolicy.qualityOptions(2).first().second)
        assertEquals("bestvideo[height<=480]+bestaudio/best[height<=480]/best", UniversalMediaPolicy.qualityOptions(3).first().second)
        assertEquals(listOf("-f", "-x", "--audio-format"), UniversalMediaPolicy.qualityOptions(4).map { it.first })
        assertEquals("bestvideo+bestaudio/best", UniversalMediaPolicy.qualityOptions(99).first().second)
    }
}
