package io.github.muserooms.link

import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.NoiseFraming
import io.github.muserooms.muse.protocol.NoiseProto
import io.github.muserooms.muse.protocol.NoiseXX
import io.github.muserooms.service.MuseRoomsRuntime
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * A Muse on this computer: it speaks the real protocol (WebSocket, Noise XX, the service frames), so the SDK and the
 * app behave as with the real one. [answer] says what it replies to each request.
 */
internal class FakeMuse(vm: String = "vm", private val answer: (Asked) -> Reply) : Closeable {
    class Asked(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray) {
        val text get() = body.decodeToString()
    }

    /** [body] comes in [pieces], as a long file does. */
    class Reply(val status: Int, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap(), val pieces: Int = 1) {
        constructor(status: Int, text: String) : this(status, text.toByteArray())
    }

    val asked = CopyOnWriteArrayList<Asked>()
    /** What went wrong here and not in the app. */
    @Volatile var failure: Throwable? = null
    @Volatile private var owned = true
    private val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
    @Volatile private var socket: Socket? = null
    private val stop = CompletableDeferred<Unit>()
    val session = LinkSession("localhost", vm, "token", MuseRoomsRuntime.buildDeviceDescription("test"), registerDevice = false,
        ownerGuard = { owned }, noiseUrlOverride = "ws://127.0.0.1:${server.localPort}/v1/noise")

    init {
        thread(isDaemon = true, name = "fake-muse") {
            try { server.accept().also { socket = it }.use(::serve) } catch (e: Exception) { if (!server.isClosed && !stop.isCompleted) failure = e }
        }
        CoroutineScope(Dispatchers.IO).launch { session.run(stop) }
        runBlocking { session.waitTransportReady(10_000) }
    }

    /** The pairing is someone else's from now on. */
    fun disown() { owned = false }

    override fun close() {
        stop.complete(Unit)
        socket?.close()
        server.close()
        failure?.let { throw AssertionError("the fake Muse failed", it) }
    }

    private fun serve(socket: Socket) {
        val input = DataInputStream(socket.getInputStream().buffered())
        val out = socket.getOutputStream()
        val lines = generateSequence { input.readHttpLine().ifEmpty { null } }.toList()
        val key = lines.first { it.startsWith("Sec-WebSocket-Key:", true) }.substringAfter(':').trim()
        val accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
        out.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray())
        val noise = NoiseXX.Responder().apply { initialize() }
        out.message(noise.readMessage1AndWriteMessage2(input.message() ?: return))
        noise.readMessage3(input.message() ?: return)
        val (send, receive) = noise.split()
        val frames = NoiseFraming.Decoder()
        val open = HashMap<Long, Asked>()
        while (true) {
            val whole = frames.decode(receive.decryptWithAd(ByteArray(0), input.message() ?: return)) ?: continue
            val frame = fields(fields(whole).bytes(2))
            val stream = frame.number(1)
            val request = frame[2]?.let { fields(it.last() as ByteArray) }
            val more = frame[4]?.let { fields(it.last() as ByteArray) }
            val now = when {
                request != null -> Asked(request.text(1), request.text(2), request[3].orEmpty().associate { h -> fields(h as ByteArray).let { it.text(1).lowercase() to it.text(2) } }, request.bytes(4))
                more != null -> open.remove(stream)?.let { Asked(it.method, it.path, it.headers, it.body + more.bytes(1)) } ?: continue
                else -> { open -= stream; continue }
            }
            if ((request ?: more)!!.number(if (request != null) 5 else 2) == 0L) { open[stream] = now; continue }
            asked += now
            for (plain in reply(stream, answer(now))) NoiseFraming.encodeNoiseFrames(plain).forEach { out.message(send.encryptWithAd(ByteArray(0), it)) }
        }
    }

    private fun reply(stream: Long, r: Reply): List<ByteArray> {
        val size = (r.body.size + r.pieces - 1) / r.pieces
        val parts = if (r.pieces == 1) listOf(r.body) else r.body.toList().chunked(maxOf(size, 1)).map { it.toByteArray() }
        return parts.mapIndexed { i, part ->
            val end = NoiseProto.boolField(if (i == 0) 4 else 2, i == parts.lastIndex)
            val value = if (i > 0) NoiseProto.delimitedField(4, NoiseProto.bytesField(1, part) + end)
            else NoiseProto.delimitedField(3, NoiseProto.int32Field(1, r.status) + r.headers.map { (k, v) ->
                NoiseProto.delimitedField(2, NoiseProto.stringField(1, k) + NoiseProto.stringField(2, v)) }.fold(ByteArray(0), ByteArray::plus) +
                NoiseProto.bytesField(3, part) + end)
            NoiseProto.bytesField(1, NoiseProto.int64Field(1, stream) + value)
        }
    }

    /** The fields of a protobuf message: numbers and bytes, by their number. */
    private fun fields(data: ByteArray): Map<Int, List<Any>> {
        val found = HashMap<Int, MutableList<Any>>()
        var at = 0
        while (at < data.size) {
            val (number, kind, next) = NoiseProto.readKey(data, at)
            val (value, end) = if (kind == NoiseProto.WIRE_VARINT) NoiseProto.readVarint(data, next) else NoiseProto.readDelimited(data, next)
            found.getOrPut(number, ::mutableListOf) += value
            at = end
        }
        return found
    }
    private fun Map<Int, List<Any>>.number(field: Int) = this[field]?.last() as Long? ?: 0L
    private fun Map<Int, List<Any>>.bytes(field: Int) = this[field]?.last() as ByteArray? ?: ByteArray(0)
    private fun Map<Int, List<Any>>.text(field: Int) = bytes(field).decodeToString()

    private fun DataInputStream.readHttpLine(): String {
        val line = ByteArrayOutputStream()
        while (true) { val b = read(); if (b < 0 || b == '\n'.code) return line.toString().trimEnd('\r'); line.write(b) }
    }

    /** One WebSocket message from the app; null once it closes. */
    private fun DataInputStream.message(): ByteArray? {
        val whole = ByteArrayOutputStream()
        while (true) {
            val first = read()
            if (first < 0) return null
            val size = when (val s = read() and 0x7F) { 126 -> readUnsignedShort(); 127 -> readLong().toInt(); else -> s }
            val mask = ByteArray(4).also(::readFully)
            val part = ByteArray(size).also(::readFully)
            for (i in part.indices) part[i] = (part[i].toInt() xor mask[i % 4].toInt()).toByte()
            if (first and 0x0F == 8) return null
            if (first and 0x0F > 2) continue
            whole.write(part)
            if (first and 0x80 != 0) return whole.toByteArray()
        }
    }

    private fun OutputStream.message(data: ByteArray) {
        val head = ByteArrayOutputStream().apply {
            write(0x82)
            if (data.size < 126) write(data.size) else if (data.size < 65_536) { write(126); write(data.size shr 8); write(data.size) }
            else { write(127); for (i in 7 downTo 0) write((data.size.toLong() shr (8 * i)).toInt()) }
        }
        write(head.toByteArray() + data); flush()
    }
}
