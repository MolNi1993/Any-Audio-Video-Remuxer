package de.streamschnitt.app.core

import org.junit.Assert.*
import org.junit.Test

class CompatibilityTest {
    private fun stream(index: Int, type: String, codec: String, profile: String = "") =
        StreamInfo(index, type, codec, profile, 0, 0, 0, "", "", "1/1000", 0, 0, "", "", "hash", "")
    private fun media(vararg streams: StreamInfo) = MediaInfo(Source("content://test/file", "sample.mkv"), "matroska", 90.0, streams.toList(), 0)

    @Test fun hevcAacCanRemuxToMp4() {
        assertTrue(Compatibility.check(media(stream(0, "video", "hevc"), stream(1, "audio", "aac")), "mp4", emptyList()).isEmpty())
    }
    @Test fun opusCannotBeCopiedToMp4() {
        assertTrue(Compatibility.check(media(stream(0, "audio", "opus")), "mp4", emptyList()).any { m -> m.args.any { it.toString().contains("opus") } })
    }
    @Test fun apvIsRestrictedToMov() {
        val input = media(stream(0, "video", "apv"))
        assertTrue(Compatibility.check(input, "mov", emptyList()).isEmpty())
        assertFalse(Compatibility.check(input, "mkv", emptyList()).isEmpty())
    }
    @Test fun joinRejectsDifferentProfiles() {
        assertTrue(Compatibility.joinErrors(listOf(media(stream(0, "video", "hevc", "Main")), media(stream(0, "video", "hevc", "Main 10")))).isNotEmpty())
    }
    @Test fun ffmpegTimeRetainsSubMillisecondPrecision() {
        assertEquals("1.427427000", TimeText.ff(1.427427))
    }
}
