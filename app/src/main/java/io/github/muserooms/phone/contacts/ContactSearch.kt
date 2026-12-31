package io.github.muserooms.phone.contacts

import java.text.Normalizer

/** One number of one of the phone's contacts. */
internal data class ContactNumber(val contact: Long, val name: String, val reading: String, val number: String, val kind: String)

/** A contact with all its numbers. */
internal data class Contact(val name: String, val reading: String, val numbers: List<Pair<String, String>>)

/** Finds contacts by a part of the name, its reading or the number, however these are written. Pure. */
internal object ContactSearch {
    /** The fewest digits that name a number, so "0" does not list everyone. */
    private const val DIGITS = 4

    fun find(all: List<ContactNumber>, query: String): List<Contact> =
        all.groupBy { it.contact }.values.filter { rows ->
            matches(query, listOf(rows.first().name, rows.first().reading), rows.map { it.number })
        }.map { rows ->
            Contact(rows.first().name, rows.first().reading, rows.distinctBy { digits(it.number) }.map { it.number to it.kind })
        }.sortedBy { plain(it.reading.ifEmpty { it.name }) }

    /** Whether [query] is a part of one of [names], or at least [DIGITS] digits of one of [numbers]. */
    fun matches(query: String, names: List<String>, numbers: List<String>): Boolean {
        val word = plain(query)
        val digits = digits(query)
        return when {
            word.isEmpty() -> false
            digits.length >= DIGITS && query.none(Char::isLetter) -> numbers.any { digits in digits(it) }
            else -> names.any { word in plain(it) }
        }
    }

    /** Whether two names are written alike, but for spaces, honorifics and kana. */
    fun same(a: String, b: String): Boolean = plain(a).let { it.isNotEmpty() && it == plain(b) }

    /** Names by their numbers' [digits]. */
    fun names(all: List<ContactNumber>): Map<String, String> = all.associate { digits(it.number) to it.name }

    /** Without spaces, marks and an honorific, in small letters, katakana as hiragana. */
    private fun plain(text: String): String = buildString {
        for (c in Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase()) {
            if (c.isLetterOrDigit() || c == 'ー') append(if (c in '\u30A1'..'\u30F6') c - 0x60 else c)
        }
    }.let { s -> HONORIFICS.firstOrNull { s.length > it.length && s.endsWith(it) }?.let(s::removeSuffix) ?: s }

    /** Japan's numbers alike with and without the country code. */
    fun digits(number: String): String {
        val d = Normalizer.normalize(number, Normalizer.Form.NFKC)
        val only = d.filter(Char::isDigit)
        return if (d.trim().startsWith("+81")) "0" + only.removePrefix("81") else only
    }

    private val HONORIFICS = listOf("さん", "ちゃん", "くん", "さま", "様")
}
