package io.github.muserooms.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test fun newerVersions() {
        assertTrue(Releases.isNewer("0.1.3", "0.1.2"))
        assertTrue(Releases.isNewer("0.2.0", "0.1.9"))
        assertTrue(Releases.isNewer("1.0.0", "0.10.10"))
        assertTrue(Releases.isNewer("0.1.10", "0.1.9"))
        assertFalse(Releases.isNewer("0.1.2", "0.1.2"))
        assertFalse(Releases.isNewer("0.1.1", "0.1.2"))
        assertFalse(Releases.isNewer("0.1.3-rc1", "0.1.2"))
        assertFalse(Releases.isNewer("0.1", "0.1.2"))
        assertFalse(Releases.isNewer("0.01.3", "0.1.2"))
    }

    @Test fun autoHourOncePerDay() {
        val three = java.time.LocalTime.of(3, 20)
        assertTrue(AppUpdater.autoDue(3, three, null, "2026-12-28"))
        assertTrue(AppUpdater.autoDue(3, three, "2026-12-27", "2026-12-28"))
        assertFalse(AppUpdater.autoDue(3, three, "2026-12-28", "2026-12-28"))
        assertFalse(AppUpdater.autoDue(3, java.time.LocalTime.of(4, 0), null, "2026-12-28"))
        assertFalse(AppUpdater.autoDue(AppUpdater.OFF, three, null, "2026-12-28"))
    }

    @Test fun checksumLines() {
        val a = "a".repeat(64)
        val b = "b".repeat(64)
        val sums = "$a  muse-rooms-v0.1.3.apk\n$b *other.apk\n"
        assertEquals(a, Releases.checksumFor(sums, "muse-rooms-v0.1.3.apk"))
        assertEquals(b, Releases.checksumFor(sums, "other.apk"))
        assertNull(Releases.checksumFor(sums, "missing.apk"))
        assertNull(Releases.checksumFor("short  x.apk", "x.apk"))
    }


    private val sumsUrl = "https://github.com/x/y/releases/download/v0.1.3/SHA256SUMS"

    @Test fun releaseFromItsPageAndChecksums() {
        assertEquals("0.1.3", Releases.versionOf("https://github.com/x/y/releases/tag/v0.1.3"))
        val published = java.time.Instant.parse("2026-12-27T15:37:08Z").toEpochMilli()
        val sums = "a".repeat(64) + "  muse-rooms-v0.1.3.apk\n"
        val r = Releases.releaseFrom("0.1.3", sumsUrl, sums, published, java.time.ZoneId.of("Asia/Tokyo"))!!
        assertEquals("2026-12-28", r.date)
        assertEquals("2026-12-27", Releases.releaseFrom("0.1.3", sumsUrl, sums, published, java.time.ZoneOffset.UTC)!!.date)
        assertEquals("", Releases.releaseFrom("0.1.3", sumsUrl, sums, 0)!!.date)
        assertEquals("muse-rooms-v0.1.3.apk", r.apkName)
        assertEquals("https://github.com/x/y/releases/download/v0.1.3/muse-rooms-v0.1.3.apk", r.apkUrl)
        assertEquals(sumsUrl, r.sumsUrl)
    }

    @Test fun releasesItCannotUse() {
        for (page in listOf("https://github.com/x/y/releases", "https://github.com/x/y/releases/tag/latest", "https://github.com/x/y/releases/tag/v1.0.0-beta",
            "https://evil.example/x/y/releases/tag/v1.0.0", "https://github.com.evil.example/x/y/releases/tag/v1.0.0", "http://github.com/x/y/releases/tag/v1.0.0"))
            assertNull(page, Releases.versionOf(page))
        // No APK in the list, or a name that would lead to another address.
        assertNull(Releases.releaseFrom("0.1.3", sumsUrl, "", 0))
        assertNull(Releases.releaseFrom("0.1.3", sumsUrl, "a".repeat(64) + "  notes.txt\n", 0))
        assertNull(Releases.releaseFrom("0.1.3", sumsUrl, "a".repeat(64) + "  ../../v9/x.apk\n", 0))
    }

    @Test fun asksOnceAMinute() {
        assertEquals(60_000L, AppUpdater.waitMs(askedAt = 5_000L, now = 5_000L))
        assertEquals(1L, AppUpdater.waitMs(askedAt = 5_000L, now = 64_999L))
        assertEquals(0L, AppUpdater.waitMs(askedAt = 5_000L, now = 65_000L))
        assertEquals(0L, AppUpdater.waitMs(askedAt = 5_000L, now = 900_000L))
    }
}
