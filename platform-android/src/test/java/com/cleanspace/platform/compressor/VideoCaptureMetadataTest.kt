package com.cleanspace.platform.compressor

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VideoCaptureMetadataTest {
    @Test
    fun readsAndroidCompactDateAndQuickTimeOffsetsInUtc() {
        val expected = Instant.parse("2026-12-14T17:19:42.125Z").toEpochMilli()
        assertEquals(expected, parseCaptureDate("20261214T171942.125Z"))
        assertEquals(expected, parseCaptureDate("2026-12-14T19:19:42.125+02:00"))
        assertEquals(expected, parseCaptureDate("2026-12-14T19:19:42.125+0200"))
    }

    @Test
    fun ignoresUnknownOrInvalidRecordingDates() {
        assertNull(parseCaptureDate(null))
        assertNull(parseCaptureDate("19700101T000000.000Z"))
        assertNull(parseCaptureDate("20260230T171942Z"))
        assertNull(parseCaptureDate("20261214T171942"))
    }

    @Test
    fun preservesTheLocationTagPrecisionAndAltitudeWhenPresent() {
        val location = parseCaptureLocation("+42.697708-023.321867+0550.0/")
        assertNotNull(location)
        requireNotNull(location)
        assertEquals(42.697708f, location.latitude, 0.000001f)
        assertEquals(-23.321867f, location.longitude, 0.000001f)
        assertEquals("+42.697708-023.321867+0550.0/", location.iso6709)
        assertEquals("-12.50+150.25/", parseCaptureLocation("-12.50+150.25")?.iso6709)
    }

    @Test
    fun acceptsNormalMp4RoundingButRejectsMissingOrChangedLocation() {
        val source = requireNotNull(parseCaptureLocation("+42.697708-023.321867/"))
        assertTrue(source.matchesMp4Location(parseCaptureLocation("+42.6977-023.3219/")))
        assertFalse(source.matchesMp4Location(parseCaptureLocation("+42.6980-023.3219/")))
        assertFalse(source.matchesMp4Location(null))
    }

    @Test
    fun ignoresMalformedAndOutOfRangeLocationTags() {
        assertNull(parseCaptureLocation(null))
        assertNull(parseCaptureLocation("42.6,23.3"))
        assertNull(parseCaptureLocation("+90.01+023.32/"))
        assertNull(parseCaptureLocation("+42.60-181.32/"))
    }
}
