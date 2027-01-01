package io.github.muserooms.voice

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val INPUTS = WakeModel.STEPS * WakeModel.SIZE

/** A model that is sure once the first number of the newest step is above 1. */
internal fun wakeFile(change: (JSONObject) -> Unit = {}, extra: Int = 0, nan: Boolean = false): ByteArray {
    val hidden = 2
    val blocks = linkedMapOf(
        "mean" to FloatArray(INPUTS), "scale" to FloatArray(INPUTS) { 1f },
        "w1" to FloatArray(INPUTS * hidden).also { it[(INPUTS - WakeModel.SIZE) * hidden] = 10f },
        "b1" to FloatArray(hidden), "w2" to floatArrayOf(1f, 1f), "b2" to floatArrayOf(if (nan) Float.NaN else -10f),
    )
    val header = JSONObject().put("version", 1).put("phrase", "ねえミューズ").put("steps", 16).put("size", 96).put("hidden", hidden)
        .put("in_a_row", 2).put("thresholds", JSONObject().put("low", 0.95).put("default", 0.8).put("high", 0.5))
        .put("blocks", JSONArray(blocks.map { (name, b) -> JSONArray().put(name).put(b.size) })).also(change)
    val text = header.toString().toByteArray()
    return ByteBuffer.allocate(12 + text.size + blocks.values.sumOf { it.size } * 4 + extra).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("MRWAKE1\n".toByteArray()); putInt(text.size); put(text)
        blocks.values.forEach { b -> b.forEach { putFloat(it) } }
    }.array()
}

class WakeModelTest {
    @Test fun readsAndScores() {
        val model = WakeModel.parse(wakeFile())
        assertEquals("ねえミューズ", model.phrase)
        assertEquals(0.8f, model.threshold(WakeModel.Level.DEFAULT))
        val x = FloatArray(INPUTS)
        assertTrue(model.score(x) < 0.01f)
        x[INPUTS - WakeModel.SIZE] = 2f
        assertTrue(model.score(x) > 0.99f)
    }

    @Test fun refusesWhatIsNotAWakeWord() {
        val good = wakeFile()
        val bad = mapOf(
            "empty" to ByteArray(0), "other" to ByteArray(500), "cut" to good.copyOf(good.size - 4), "longer" to wakeFile(extra = 4),
            "version" to wakeFile({ it.put("version", 2) }), "shape" to wakeFile({ it.put("steps", 8) }), "hidden" to wakeFile({ it.put("hidden", 100_000) }),
            "missing" to wakeFile({ it.remove("thresholds") }), "threshold" to wakeFile({ it.getJSONObject("thresholds").put("high", 0.0) }),
            "phrase" to wakeFile({ it.put("phrase", "a\nb") }), "nan" to wakeFile(nan = true), "huge" to ByteArray(3_000_000),
            "width" to wakeFile({ it.put("size", 95) }), "no phrase" to wakeFile({ it.put("phrase", "  ") }), "long phrase" to wakeFile({ it.put("phrase", "a".repeat(31)) }),
            "never in a row" to wakeFile({ it.put("in_a_row", 0) }), "no neurons" to wakeFile({ it.put("hidden", 0) }),
            // One that everything passes would wake at every sound; one above 1 never.
            "low threshold" to wakeFile({ it.getJSONObject("thresholds").put("low", 0.29) }), "high threshold" to wakeFile({ it.getJSONObject("thresholds").put("high", 1.01) }),
            "a block less" to wakeFile({ it.getJSONArray("blocks").remove(5) }), "blocks in another order" to wakeFile({ it.getJSONArray("blocks").getJSONArray(1).put(0, "mean") }),
            "a block of another size" to wakeFile({ it.getJSONArray("blocks").getJSONArray(0).put(1, 1) }),
            "not JSON" to good.copyOf().also { it[12] = 'x'.code.toByte() }, "a header past the end" to good.copyOf().also { it[10] = 100 }, "a header of less than nothing" to good.copyOf().also { it[11] = -1 },
        )
        for ((name, bytes) in bad) assertThrows(name, IllegalArgumentException::class.java) { WakeModel.parse(bytes) }
    }
}

class OwnVoiceDetectorTest {
    private var said = 0f
    private var pictures = 0
    private var closed = false
    private val embedding = object : Embedding {
        override fun of(mels: FloatArray) = FloatArray(WakeModel.SIZE).also { it[0] = said; pictures++ }
        override fun close() { closed = true }
    }
    private val detector = OwnVoiceDetector(WakeModel.parse(wakeFile()), WakeModel.Level.DEFAULT, embedding)

    /** Steps of 80 ms, in frames of 20 ms; how often it woke. */
    private fun hear(steps: Int): Int = (0 until steps * 4).count { detector.feed(ShortArray(480), 480) }

    @Test fun wakesOnceForAWord() {
        assertEquals(0, hear(30))
        said = 2f
        assertEquals(1, hear(6))
        said = 0f
        assertEquals(0, hear(30))
        assertTrue(detector.takePeakScore() > 0.9f)
        assertTrue(detector.takePeakScore() < 0.1f)
    }

    @Test fun oneHighScoreIsNotEnough() {
        hear(30)
        said = 2f; assertEquals(0, hear(1))
        said = 0f; assertEquals(0, hear(5))
    }

    @Test fun saysNothingBeforeEverythingIsRealSound() {
        said = 2f
        assertEquals(0, hear(23))
        detector.reset()
        assertEquals(0, hear(23))
        assertEquals(1, hear(4))
        assertFalse(closed)
        detector.close()
        assertTrue(closed)
    }
}
