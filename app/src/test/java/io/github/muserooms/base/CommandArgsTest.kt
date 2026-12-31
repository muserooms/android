package io.github.muserooms.base

import io.github.muserooms.muse.protocol.CommandFailure
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CommandArgsTest {
    @Test fun namesAreTrimmedAndLowercase() {
        assertEquals("news", CommandArgs.name(" News "))
        assertEquals("a-b_9", CommandArgs.name("a-b_9"))
        assertEquals("x".repeat(32), CommandArgs.name("x".repeat(32)))
    }

    @Test fun otherNamesAreRefused() {
        for (bad in listOf("", " ", "../x", "a/b", "a.b", "天気", "x".repeat(33), "a b")) {
            try {
                CommandArgs.name(bad)
                fail("accepted '$bad'")
            } catch (e: CommandFailure) {
                assertEquals("invalid_params", e.code)
            }
        }
    }

    @Test fun isNameDoesNotTrim() {
        assertTrue(CommandArgs.isName("memo"))
        assertFalse(CommandArgs.isName(" memo"))
        assertFalse(CommandArgs.isName("Memo"))
    }

    @Test fun timesOfDay() {
        assertEquals(LocalTime.of(7, 30), CommandArgs.time("7:30"))
        assertEquals(LocalTime.of(7, 30), CommandArgs.time(" 07:30 "))
        assertEquals(LocalTime.of(23, 59), CommandArgs.time("23:59"))
        for (bad in listOf("", "  ", "24:00", "7", "7.30", "noon")) assertNull(bad, CommandArgs.time(bad))
    }

    @Test fun picturesAreTheUsualFormats() {
        assertEquals(setOf("png", "jpg", "jpeg", "webp"), CommandArgs.IMAGE_EXT)
    }
}
