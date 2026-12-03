package com.matthewcodergamer.footagebench

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourcePreviewTest {

    private fun preview(
        video: List<SourceTrack> = emptyList(),
        combined: List<SourceTrack> = emptyList(),
        audioBytes: Long = 5_000_000L,
        duration: Double = 100.0,
    ) = SourcePreview(
        url = "https://www.youtube.com/watch?v=test",
        pageUrl = "https://www.youtube.com/watch?v=test",
        videoId = "test",
        isYouTube = true,
        title = "Test",
        channel = "Channel",
        durationSec = duration,
        thumbnail = "",
        maxHeight = (video + combined).maxOfOrNull { it.height } ?: 0,
        videoTracks = video,
        combinedTracks = combined,
        audioBytes = audioBytes,
    )

    @Test
    fun estimatesQualityCapAndSection() {
        val source = preview(
            video = listOf(
                SourceTrack(height = 1080, tbrKbps = 4_000.0, bytes = 100_000_000L),
                SourceTrack(height = 720, tbrKbps = 2_000.0, bytes = 50_000_000L),
            ),
        )

        assertEquals(105_000_000L, source.estimateBytes(Quality.SMOOTH))
        assertEquals(105_000_000L, source.estimateBytes(Quality.UHD))
        assertEquals(55_000_000L, source.estimateBytes(Quality.HD))
        assertEquals(52_500_000L, source.estimateBytes(Quality.SMOOTH, 0.0, 50.0))
    }

    @Test
    fun fallsBackToCombinedTrack() {
        val source = preview(
            combined = listOf(SourceTrack(height = 720, tbrKbps = 2_500.0, bytes = 80_000_000L)),
        )
        assertEquals(80_000_000L, source.estimateBytes(Quality.HD))
        assertEquals(80_000_000L, source.estimateBytes(Quality.UHD))
    }

    @Test
    fun unknownSizesReturnNull() {
        assertNull(preview().estimateBytes(Quality.SMOOTH))
        assertNull(preview(audioBytes = 0L).estimateBytes(Quality.SMOOTH, mode = DownloadMode.AUDIO_ONLY))
    }

    @Test
    fun estimatesFollowDownloadMode() {
        val source = preview(
            video = listOf(SourceTrack(height = 1080, tbrKbps = 4_000.0, bytes = 100_000_000L)),
        )
        assertEquals(
            100_000_000L,
            source.estimateBytes(Quality.SMOOTH, mode = DownloadMode.VIDEO_ONLY),
        )
        assertEquals(
            5_000_000L,
            source.estimateBytes(Quality.SMOOTH, mode = DownloadMode.AUDIO_ONLY),
        )
        assertEquals(
            2_500_000L,
            source.estimateBytes(Quality.SMOOTH, 0.0, 50.0, DownloadMode.AUDIO_ONLY),
        )
    }
}
