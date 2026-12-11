package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Test

class NexusDownloadStoragePolicyTest {
    @Test fun routesVideoToMovies() {
        assertEquals("Movies", NexusDownloadStoragePolicy.directoryFor("https://cdn.example/v.mp4", "v.mp4", null))
        assertEquals("Movies", NexusDownloadStoragePolicy.directoryFor("https://cdn.example/file", "clip.bin", "video/mp4"))
    }
    @Test fun routesImagesToPictures() {
        assertEquals("Pictures", NexusDownloadStoragePolicy.directoryFor("https://cdn.example/photo.jpg", "photo.jpg", null))
        assertEquals("Pictures", NexusDownloadStoragePolicy.directoryFor("https://cdn.example/file", "asset.bin", "image/webp"))
    }
    @Test fun routesAudioToMusic() {
        assertEquals("Music", NexusDownloadStoragePolicy.directoryFor("https://cdn.example/song.mp3", "song.mp3", null))
        assertEquals("Music", NexusDownloadStoragePolicy.directoryFor("https://cdn.example/file", "track.bin", "audio/mpeg"))
    }
    @Test fun resolvesExtensionlessAndBinNamesFromMimeType() {
        assertEquals("video.mp4", NexusDownloadStoragePolicy.filenameFor("https://cdn.example/media?id=7", null, "video/mp4"))
        assertEquals("image.webp", NexusDownloadStoragePolicy.filenameFor("https://cdn.example/media?id=8", null, "image/webp"))
        assertEquals("audio.mp3", NexusDownloadStoragePolicy.filenameFor("https://cdn.example/media?id=9", null, "audio/mpeg"))
        assertEquals("file.webp", NexusDownloadStoragePolicy.filenameFor("https://cdn.example/file.bin", null, "image/webp"))
        assertEquals("final-name.mp4", NexusDownloadStoragePolicy.filenameFor("https://cdn.example/file", "attachment; filename=final-name", "video/mp4"))
    }
    @Test fun keepsDocumentsAndUnknownFilesInDownloads() {
        assertEquals("Download", NexusDownloadStoragePolicy.directoryFor("https://cdn.example/report.pdf", "report.pdf", "application/pdf"))
        assertEquals("Download", NexusDownloadStoragePolicy.directoryFor("https://cdn.example/file", "payload.bin", null))
    }
}
