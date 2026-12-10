package com.pawny.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusDownloadPolicyTest {
    @Test fun acceptsDirectPublicHttpsMediaFiles() {
        assertTrue(NexusDownloadPolicy.isSupportedPublicMediaUrl("https://cdn.example.com/video.mp4?token=public"))
        assertTrue(NexusDownloadPolicy.isSupportedPublicMediaUrl("https://media.example.org/audio.m4a"))
    }

    @Test fun rejectsProtectedOrNonFileStreams() {
        assertFalse(NexusDownloadPolicy.isSupportedPublicMediaUrl("blob:https://example.com/video"))
        assertFalse(NexusDownloadPolicy.isSupportedPublicMediaUrl("https://cdn.example.com/master.m3u8"))
        assertFalse(NexusDownloadPolicy.isSupportedPublicMediaUrl("https://cdn.example.com/segment.ts"))
    }

    @Test fun rejectsInsecureMalformedAndCredentialUrls() {
        assertFalse(NexusDownloadPolicy.isSupportedPublicMediaUrl("http://cdn.example.com/video.mp4"))
        assertFalse(NexusDownloadPolicy.isSupportedPublicMediaUrl("https://user:pass@cdn.example.com/video.mp4"))
        assertFalse(NexusDownloadPolicy.isSupportedPublicMediaUrl("not a url"))
        assertFalse(NexusDownloadPolicy.isSupportedPublicMediaUrl(null))
    }
}