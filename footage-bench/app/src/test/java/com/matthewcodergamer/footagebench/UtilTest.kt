package com.matthewcodergamer.footagebench

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UtilTest {

    @Test
    fun parsesClockTimes() {
        assertEquals(3723.5, Util.parseTime("1:02:03.5")!!, 0.001)
        assertEquals(754.0, Util.parseTime("12:34")!!, 0.001)
        assertEquals(90.0, Util.parseTime("90")!!, 0.001)
        assertEquals(3723.0, Util.parseTime("1h2m3s")!!, 0.001)
        assertNull(Util.parseTime("not a time"))
        assertNull(Util.parseTime("1:2:3:4"))
    }

    @Test
    fun formatsNumericTimestampInputWithoutSeparators() {
        assertEquals("00:00:07", Util.formatTimestampDigits("7"))
        assertEquals("00:12:34", Util.formatTimestampDigits("1234"))
        assertEquals("12:34:56", Util.formatTimestampDigits("123456"))
        assertEquals("", Util.formatTimestampDigits(""))
        assertEquals("00:00:08", Util.formatTimestampDigits("00:00:08"))
    }

    @Test
    fun formatsClocks() {
        assertEquals("01:02:03", Util.clock(3723.9))
        assertEquals("01:02:03.500", Util.longClock(3723.5))
        assertEquals("010203", Util.stamp(3723.0))
    }

    @Test
    fun readsFfmpegProgress() {
        assertEquals(
            62.5,
            Util.parseFfmpegTime("frame= 1500 fps=30 q=28.0 size= 12kB time=00:01:02.50 bitrate=...")!!,
            0.001,
        )
        assertNull(Util.parseFfmpegTime("Press [q] to stop"))
    }

    @Test
    fun portraitCropIsCentred() {
        val rect = Util.cropRect(CropPreset.PORTRAIT, 1920, 1080)!!
        assertEquals(606, rect.w)
        assertEquals(1080, rect.h)
        assertEquals(657, rect.x)
        assertEquals(0, rect.y)
    }

    @Test
    fun squareCropIsCentred() {
        val rect = Util.cropRect(CropPreset.SQUARE, 1920, 1080)!!
        assertEquals(1080, rect.w)
        assertEquals(1080, rect.h)
        assertEquals(420, rect.x)
        assertEquals(0, rect.y)
    }

    @Test
    fun customCropIsClampedAndEven() {
        val rect = Util.cropRect(CropPreset.CUSTOM, 1920, 1080, 1001, 501, 5000, 5000)!!
        assertEquals(1000, rect.w)
        assertEquals(500, rect.h)
        assertEquals(920, rect.x)
        assertEquals(580, rect.y)
    }

    @Test
    fun offCropReturnsNull() {
        assertNull(Util.cropRect(CropPreset.OFF, 1920, 1080))
    }

    @Test
    fun slugKeepsExtension() {
        assertEquals("Prison_Clip_01.mp4", Util.slug("Prison Clip 01.mp4"))
        assertEquals("clip", Util.slug("***"))
    }
}
