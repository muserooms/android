package io.github.muserooms.talk.pictures

import io.github.muserooms.words.EndWords
import io.github.muserooms.words.SpokenWords
import io.github.muserooms.words.language.PictureWordList
import io.github.muserooms.words.language.SpokenLanguage

/**
 * Words that, said on their own, bring a picture of the conversation to the whole screen: 全画面で, 画像を大きくして, full screen. While
 * one is there ([asked] with open), short ones go on from it: 次, 前, 閉じて.
 */
internal object PictureWords {
    /** What still is a request, and not a story with the word in it; without spaces and marks. */
    private const val LONGEST = 48
    private const val SHORT = 24

    enum class Act { OPEN, NEXT, PREVIOUS, CLOSE }

    private val open = words { it.open }
    private val whileOpen = mapOf(Act.NEXT to words { it.next }, Act.PREVIOUS to words { it.previous }, Act.CLOSE to words { it.close })
    private val things = words { it.things }
    private val tails = words { it.tails }

    private val full = words { it.full }
    private val leave = words { it.leave }
    private val others = words { it.others }
    private val shut = words { it.shut }

    fun asked(said: String, open: Boolean): Act? {
        val t = SpokenWords.asked(said)
        if (isOneOf(t, this.open)) return Act.OPEN
        if (open) whileOpen.entries.firstOrNull { isOneOf(t, it.value) }?.let { return it.key }
        return screenNamed(t, open) ?: if (open) loosely(t) else null
    }

    /** One has the screen, so a short word is most likely about it: 次の画像を見せて, 画面を閉じて, もう閉じていいよ. */
    private fun loosely(t: String): Act? = when {
        t.length > SHORT || others.any { it in t } -> null
        shut.any { it in t } -> Act.CLOSE
        things.none { it in t } -> null
        else -> listOf(Act.NEXT, Act.PREVIOUS).firstOrNull { act -> whileOpen.getValue(act).any(t::startsWith) }
    }

    /** With the whole screen named, however the rest is said: この画像を全画面で見たい, can you show it in full screen. */
    private fun screenNamed(t: String, open: Boolean): Act? = when {
        t.length > LONGEST || full.none { it in t } || others.any { it in t } -> null
        leave.any { it in t } -> if (open) Act.CLOSE else null
        else -> Act.OPEN
    }

    /** The word, alone or with a picture named before or after it and a polite ending. */
    private fun isOneOf(t: String, words: Set<String>): Boolean {
        val plain = sequence { yield(t); tails.forEach { if (t.length > it.length && t.endsWith(it)) yield(t.removeSuffix(it)) } }
        return plain.any { p -> p in words || things.any { p.startsWith(it) && p.removePrefix(it) in words || p.endsWith(it) && p.removeSuffix(it) in words } }
    }

    private fun words(group: (PictureWordList) -> List<String>): Set<String> =
        SpokenLanguage.all.flatMap { group(it.pictureWords) }.map(EndWords::normalise).filter { it.isNotEmpty() }.toSortedSet(compareByDescending<String> { it.length }.thenBy { it })
}
