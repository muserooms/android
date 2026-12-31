package io.github.muserooms.ui.call

import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {
    @Test
    fun `a person has the first letters of the name, nobody known has none`() {
        val names = listOf("山田 花子", "Hanako Yamada", "hanako", "Dr. Hanako M. Yamada", "山田 Hanako", "090-0000-0001", "+81 90 0000 0001", "非通知設定", "")
        assertEquals(listOf("山", "HY", "H", "DY", "山", "", "", "", ""), names.map(Initials::of))
    }
}
