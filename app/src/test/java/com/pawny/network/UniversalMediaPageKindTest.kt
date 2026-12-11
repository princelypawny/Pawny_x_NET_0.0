package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UniversalMediaPageKindTest {
    @Test fun posterAndImageResourcesAreNeverDownloadableMedia() {
        assertNull(UniversalMediaPolicy.pageMediaKind("IMAGE", "image/jpeg", "https://cdn.example/poster.jpg"))
        assertNull(UniversalMediaPolicy.pageMediaKind("POSTER", null, "https://cdn.example/poster"))
        assertNull(UniversalMediaPolicy.pageMediaKind("THUMBNAIL", null, "https://cdn.example/thumb"))
    }

    @Test fun htmlVideoSourcesAreClassifiedByMimeType() {
        assertEquals("VIDEO", UniversalMediaPolicy.pageMediaKind("MEDIA", "video/mp4; codecs=avc1", "https://cdn.example/stream"))
        assertEquals("VIDEO", UniversalMediaPolicy.pageMediaKind("VIDEO", null, "https://cdn.example/clip"))
        assertEquals("VIDEO", UniversalMediaPolicy.pageMediaKind(null, null, "https://cdn.example/clip.webm"))
    }

    @Test fun audioSourcesAreClassifiedByMimeTypeAndExtension() {
        assertEquals("AUDIO", UniversalMediaPolicy.pageMediaKind("MEDIA", "audio/mpeg", "https://cdn.example/stream"))
        assertEquals("AUDIO", UniversalMediaPolicy.pageMediaKind(null, null, "https://cdn.example/song.m4a"))
    }

    @Test fun documentsRemainDownloadableButUnknownResourcesAreIgnored() {
        assertEquals("FILE", UniversalMediaPolicy.pageMediaKind("FILE", null, "https://cdn.example/report.pdf"))
        assertNull(UniversalMediaPolicy.pageMediaKind("TRACKER", "application/octet-stream", "https://cdn.example/pixel"))
    }
}
