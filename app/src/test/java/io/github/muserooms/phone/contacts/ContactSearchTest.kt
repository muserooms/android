package io.github.muserooms.phone.contacts

import org.junit.Assert.assertEquals
import org.junit.Test

class ContactSearchTest {
    private val all = listOf(
        ContactNumber(1, "山田 花子", "ヤマダ ハナコ", "090-0000-1111", "mobile"),
        ContactNumber(1, "山田 花子", "ヤマダ ハナコ", "+81 90-0000-1111", "mobile"),
        ContactNumber(1, "山田 花子", "ヤマダ ハナコ", "03-0000-2222", "home"),
        ContactNumber(2, "Taro Sample", "", "+81 80-0000-3333", "mobile"),
        ContactNumber(3, "ヤマグチ工務店", "", "06-0000-4444", "work"),
    )

    private fun names(query: String) = ContactSearch.find(all, query).map { it.name }

    @Test fun byNameHoweverItIsWritten() {
        listOf("山田花子", "山田さん", "やまだ", "ヤマダ　ハナコ", "ﾊﾅｺ", "はなこちゃん").forEach { assertEquals(it, listOf("山田 花子"), names(it)) }
        assertEquals(listOf("Taro Sample"), names("taro"))
        assertEquals(listOf("ヤマグチ工務店", "山田 花子"), names("やま"))
    }

    @Test fun byNumberWithAndWithoutTheCountryCode() {
        assertEquals(listOf("山田 花子"), names("+819000001111"))
        assertEquals(listOf("Taro Sample"), names("080-0000-3333"))
        assertEquals(listOf("Taro Sample"), names("3333"))
    }

    @Test fun aContactComesOnceWithEachNumberOnce() {
        assertEquals(listOf("090-0000-1111" to "mobile", "03-0000-2222" to "home"), ContactSearch.find(all, "花子").single().numbers)
    }

    @Test fun nothingListsEveryone() {
        listOf("", " ", "-", "0", "00", "000").forEach { assertEquals(it, emptyList<String>(), names(it)) }
    }
}
