package io.github.muserooms.notice


/**
 * Tells the notifications that are about a phone call, so that Muse gets them only with the call history. Some
 * apps say so by the category, others only in words ("〇〇から電話がありました"). A message that merely mentions a
 * call may be held back too: better that than a call let through. Pure.
 */
internal object CallNotice {
    fun isOne(app: String, kind: NoticeKind, vararg texts: String): Boolean =
        byKind(app, kind) || inWords(*texts)

    fun byKind(app: String, kind: NoticeKind) =
        kind.isCall || app == NoticeApp.IPHONE_PHONE

    /** Told only by the words: its title need not be the caller. */
    fun inWords(vararg texts: String): Boolean = texts.any { t -> WORDS.any { it.containsMatchIn(t) } }

    private val WORDS = listOf(
        Regex("不在着信|留守番電話|着信(中|履歴|が|し|あり|です)|に着信|からの?(お)?(電話|着信|通話)|(電話|通話)が(あり|来|き)"),
        Regex("""^\s*(着信|発信中|通話中)\s*$"""),
        Regex("""\b(missed|incoming)\b.{0,20}\bcalls?\b|\bvoicemail\b|\b(called you|is calling)\b""", RegexOption.IGNORE_CASE),
    )
}
