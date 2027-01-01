package io.github.muserooms.base

import java.io.File
import java.io.FileOutputStream

/** Replaces the file with [text] in one step: a power cut in the middle of writing would lose what was there. False when it could not be saved. */
internal fun File.replaceWith(text: String): Boolean {
    val next = File(parentFile, ".$name.tmp")
    return runCatching { next.writeText(text) }.isSuccess && next.becomes(this) || false.also { next.delete() }
}

/**
 * This finished file takes the place and name of [file]. Its content goes to the storage first: the new name alone may get
 * there sooner, and after a power cut an empty file would stand in the place of the old one. False when it did not work.
 */
internal fun File.becomes(file: File): Boolean = runCatching {
    check(isFile) // Opening it would make an empty one.
    store()
    renameTo(file)
}.getOrDefault(false)

/** All files of this folder are on the storage, not only on their way there; the folder may take its place now. */
internal fun File.filesStored(): Boolean = runCatching { walkTopDown().filter { it.isFile }.forEach { it.store() } }.isSuccess

private fun File.store() = FileOutputStream(this, true).use { it.fd.sync() }
