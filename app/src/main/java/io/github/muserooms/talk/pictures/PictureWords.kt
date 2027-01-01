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
    enum class Act { OPEN, NEXT, PREVIOUS, CLOSE }

    private val open = words { it.open }
    private val whileOpen = mapOf(Act.NEXT to words { it.next }, Act.PREVIOUS to words { it.previous }, Act.CLOSE to words { it.close })
    private val things = words { it.things }
    private val tails = words { it.tails }

    fun asked(said: String, open: Boolean): Act? {
        val t = SpokenWords.asked(said)
        if (isOneOf(t, this.open)) return Act.OPEN
        return if (open) whileOpen.entries.firstOrNull { isOneOf(t, it.value) }?.key else null
    }

    /** The word, alone or with a picture named before or after it and a polite ending. */
    private fun isOneOf(t: String, words: Set<String>): Boolean {
        val plain = sequence { yield(t); tails.forEach { if (t.length > it.length && t.endsWith(it)) yield(t.removeSuffix(it)) } }
        return plain.any { p -> p in words || things.any { p.startsWith(it) && p.removePrefix(it) in words || p.endsWith(it) && p.removeSuffix(it) in words } }
    }

    private fun words(group: (PictureWordList) -> List<String>): Set<String> =
        SpokenLanguage.all.flatMap { group(it.pictureWords) }.map(EndWords::normalise).filter { it.isNotEmpty() }.toSortedSet(compareByDescending<String> { it.length }.thenBy { it })
}
