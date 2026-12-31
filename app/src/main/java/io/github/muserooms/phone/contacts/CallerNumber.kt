package io.github.muserooms.phone.contacts

import android.telephony.PhoneNumberUtils
import java.util.Locale

/** The caller's number as the hands-free connection gives it. */
internal object CallerNumber {
    /** For reading, in the owner's country's way; empty when there is none. */
    fun of(raw: String?): String {
        val number = real(raw)
        return if (number.isEmpty()) "" else PhoneNumberUtils.formatNumber(number, Locale.getDefault().country) ?: number
    }

    /** Networks and phones put a word or a code such as -1 where a number is withheld or unavailable. */
    fun real(raw: String?): String = raw.orEmpty().trim().takeIf(NUMBER::matches).orEmpty()

    private val NUMBER = Regex("""\+?[0-9*#(][0-9*#() .-]+""")
}
