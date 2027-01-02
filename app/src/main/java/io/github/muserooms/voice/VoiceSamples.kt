package io.github.muserooms.voice

import io.github.muserooms.muse.protocol.SecretSealer
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Recordings of people saying the wake word, on this device only and encrypted, as its storage is not:
 * a folder for each person, a file for each time: owner/07.sealed, a WAV inside.
 */
internal class VoiceSamples(private val dir: File, private val sealer: SecretSealer) {
    @Synchronized
    fun add(person: String, pcm: ByteArray) {
        val folder = File(dir, checked(person)).apply { mkdirs() }
        val next = (files(person).maxOfOrNull { it.nameWithoutExtension.toInt() } ?: 0) + 1
        File(folder, "%02d.sealed".format(java.util.Locale.ROOT, next)).writeBytes(sealer.seal(wav(pcm)))
    }

    @Synchronized
    fun count(person: String): Int = files(person).size

    @Synchronized
    fun people(): List<String> = dir.listFiles().orEmpty().filter { it.isDirectory }.map { it.name }.sorted()

    /** The WAVs of one person, in the order they were spoken. */
    @Synchronized
    fun read(person: String): List<ByteArray> = files(person).map { sealer.open(it.readBytes()) }

    @Synchronized
    fun delete(person: String) { File(dir, checked(person)).deleteRecursively() }

    @Synchronized
    fun deleteAll() {
        dir.deleteRecursively()
        if (dir.exists()) throw IOException("recordings are still there")
    }

    private fun files(person: String) =
        File(dir, checked(person)).listFiles().orEmpty().filter { NAME.matches(it.name) }.sortedBy { it.nameWithoutExtension.toInt() }

    private fun checked(person: String) = person.also { require(PERSON.matches(it)) { "a name of a to z and 0 to 9" } }

    companion object {
        const val OWNER = "owner"
        const val RATE = 24_000
        private val PERSON = Regex("[a-z0-9]{1,20}")
        private val NAME = Regex("""\d{1,4}\.sealed""")

        /** [wav]'s bytes before the samples. */
        const val HEADER = 44

        fun wav(pcm: ByteArray, rate: Int = RATE): ByteArray = ByteBuffer.allocate(HEADER + pcm.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + pcm.size); put("WAVEfmt ".toByteArray()); putInt(16)
            putShort(1); putShort(1); putInt(rate); putInt(rate * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(pcm.size); put(pcm)
        }.array()
    }
}
