package io.github.muserooms.audio

import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import io.github.muserooms.audio.LoudVoice
import io.github.muserooms.audio.VoiceOutput
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Plays one recorded message at a time. */
internal interface RecordedVoice {
    val playing: Boolean
    suspend fun play(mp3: ByteArray, limitMs: Int, onEnd: () -> Unit): Int
    fun stop()
}

/**
 * Muse's recorded voice (`sound.speak`, the message of `muserooms.call`) on the call's voice
 * stream, as Muse's voice in a conversation, so the phone's music can go down under it.
 */
internal object MuseVoice : RecordedVoice {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var player: MediaPlayer? = null
    /** Moves on at every play and stop, so a stop while a clip prepares keeps it from starting. */
    private val turn = java.util.concurrent.atomic.AtomicInteger()

    override val playing: Boolean get() = player != null

    private class Clip(private val bytes: ByteArray) : MediaDataSource() {
        override fun getSize() = bytes.size.toLong()
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position !in 0 until getSize()) return -1
            val start = position.toInt()
            val length = minOf(size, bytes.size - start)
            bytes.copyInto(buffer, offset, start, start + length)
            return length
        }
        override fun close() = Unit
    }

    /**
     * Starts [mp3], up to [limitMs]; returns its length once it plays, or 0 when [stop] came while
     * it prepared. [onEnd] runs when it ends by itself.
     */
    override suspend fun play(mp3: ByteArray, limitMs: Int, onEnd: () -> Unit): Int = withContext(Dispatchers.Main.immediate) {
        stop()
        val mine = turn.get()
        val p = MediaPlayer()
        try {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(VoiceOutput.usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            p.setDataSource(Clip(mp3))
            suspendCancellableCoroutine<Unit> { cont ->
                p.setOnPreparedListener { if (cont.isActive) cont.resume(Unit) }
                p.setOnErrorListener { _, _, _ -> if (cont.isActive) cont.resumeWithException(IOException("not playable")); true }
                p.prepareAsync()
            }
        } catch (e: Throwable) {
            runCatching { p.release() }
            throw e
        }
        if (turn.get() != mine) {
            runCatching { p.release() }
            return@withContext 0
        }
        LoudVoice.clipVolume().let { p.setVolume(it, it) }
        player = p
        p.setOnCompletionListener { finish(p, onEnd) }
        p.setOnErrorListener { _, _, _ -> finish(p, onEnd); true }
        main.postDelayed({ finish(p, onEnd) }, p, limitMs.toLong())
        p.start()
        p.duration
    }

    private fun finish(p: MediaPlayer, onEnd: () -> Unit) {
        if (player !== p) return
        player = null
        main.removeCallbacksAndMessages(p)
        runCatching { p.release() }
        onEnd()
    }

    /** Stops it at once; [play]'s onEnd does not run. */
    override fun stop() {
        turn.incrementAndGet()
        val p = player ?: return
        player = null
        main.post {
            main.removeCallbacksAndMessages(p)
            runCatching { p.stop() }
            runCatching { p.release() }
        }
    }
}
