package io.github.muserooms.notice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallNoticeTest {
    private fun news(text: String) = CallNotice.isOne("a.b", NoticeKind.SOCIAL, "Title", "", text)

    @Test fun aCallByItsWords() {
        listOf("「0300000000」に着信しています", "0300000000から電話がありました", "不在着信", "着信", "花子さんからの着信", "LINE通話の不在着信があります",
            "電話が来ました", "留守番電話が1件あります", "Missed call from Taro", "Incoming video call", "Taro is calling", "New voicemail")
            .forEach { assertTrue(it, news(it)) }
    }

    @Test fun aCallByItsCategoryOrApp() {
        assertTrue(CallNotice.isOne("a.b", NoticeKind.ACTIVE_CALL, ""))
        assertTrue(CallNotice.isOne("a.b", NoticeKind.MISSED_CALL, ""))
        assertTrue(CallNotice.isOne(NoticeApp.IPHONE_PHONE, NoticeKind.OTHER, ""))
    }

    @Test fun ordinaryNews() {
        listOf("明日の会議は10時からです", "電話番号の確認をお願いします", "通話料金のお知らせ", "荷物を発送しました", "情報を発信しました",
            "Your call for papers", "Recall notice", "So-called experts").filter { news(it) }.let { assertTrue("$it", it.isEmpty()) }
        assertFalse(news(""))
    }
}
