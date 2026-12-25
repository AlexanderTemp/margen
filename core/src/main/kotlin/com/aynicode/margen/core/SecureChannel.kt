package com.aynicode.margen.core

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** The other end has another code, or is not Margen. */
class WrongCode(cause: Throwable? = null) : IOException("The codes do not match", cause)

/** No I, L, O or U: they are easily misread. */
private const val LETTERS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
private const val CODE_LENGTH = 12

/** 60 random bits, as "ABCD-EFGH-JKMN": far too many to guess from a recorded conversation. */
fun newCode(): String {
    val random = SecureRandom()
    return List(CODE_LENGTH) { LETTERS[random.nextInt(LETTERS.length)] }.pretty()
}

/** The code as [newCode] writes it, or null when [typed] cannot be one. */
fun readCode(typed: String): String? {
    val letters =
        typed
            .uppercase()
            .filter { it != '-' && !it.isWhitespace() }
            .map {
                when (it) {
                    'O' -> '0'
                    'I',
                    'L' -> '1'
                    else -> it
                }
            }
    return letters.takeIf { it.size == CODE_LENGTH && it.all(LETTERS::contains) }?.pretty()
}

private fun List<Char>.pretty() = chunked(4).joinToString("-") { it.joinToString("") }

/** Slow on purpose: it multiplies the cost of guessing a code. */
fun keyOf(code: String): ByteArray {
    val spec = PBEKeySpec(code.toCharArray(), "margen-sync-1".toByteArray(), 210_000, 256)
    return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
}

/**
 * Both ends prove they know the key by encrypting with it (AES-256-GCM). Each connection and each
 * direction has its own key, made from the random numbers of both ends, so a recording cannot be
 * replayed. shortcut: whoever records a conversation and later steals the code can read it; an
 * ephemeral key exchange would prevent that.
 */
internal class SecureChannel(socket: Socket, key: ByteArray, client: Boolean) {
    val input: DataInputStream
    val output: DataOutputStream

    init {
        val mine = ByteArray(NONCE).also(SecureRandom()::nextBytes)
        socket.getOutputStream().apply {
            write(mine)
            flush()
        }
        val theirs = ByteArray(NONCE)
        DataInputStream(socket.getInputStream()).readFully(theirs)
        val session = if (client) mine + theirs else theirs + mine
        val keys = listOf("client", "server").map { derive(key, it.toByteArray() + session) }
        val (write, read) = if (client) keys else keys.reversed()
        output =
            DataOutputStream(BufferedOutputStream(Sealed(socket.getOutputStream(), write), FRAME))
        input = DataInputStream(BufferedInputStream(Opened(socket.getInputStream(), read), FRAME))
    }

    private fun derive(key: ByteArray, label: ByteArray) =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            SecretKeySpec(doFinal(label), "AES")
        }

    private companion object {
        const val NONCE = 32
    }
}

private const val FRAME = 64 * 1024
private const val TAG = 16

/** The number of the frame is its nonce: a lost, repeated or moved frame does not open. */
private fun cipher(mode: Int, key: SecretKeySpec, frame: Long): Cipher {
    val nonce = ByteBuffer.allocate(12).putInt(0).putLong(frame).array()
    return Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, key, GCMParameterSpec(TAG * 8, nonce))
    }
}

private class Sealed(target: OutputStream, private val key: SecretKeySpec) : OutputStream() {
    private val target = DataOutputStream(target)
    private var frame = 0L

    override fun write(byte: Int) = write(byteArrayOf(byte.toByte()))

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        for (start in offset until offset + length step FRAME) {
            val size = minOf(FRAME, offset + length - start)
            val sealed = cipher(Cipher.ENCRYPT_MODE, key, frame++).doFinal(bytes, start, size)
            target.writeInt(sealed.size)
            target.write(sealed)
        }
    }

    override fun flush() = target.flush()
}

private class Opened(source: InputStream, private val key: SecretKeySpec) : InputStream() {
    private val source = DataInputStream(source)
    private var frame = 0L
    private var ready = ByteBuffer.allocate(0)

    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
    }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!ready.hasRemaining()) {
            val size = source.readInt()
            if (size !in TAG + 1..FRAME + TAG) throw WrongCode()
            val sealed = ByteArray(size).also(source::readFully)
            try {
                ready = ByteBuffer.wrap(cipher(Cipher.DECRYPT_MODE, key, frame++).doFinal(sealed))
            } catch (e: GeneralSecurityException) {
                throw WrongCode(e)
            }
        }
        val count = minOf(length, ready.remaining())
        ready.get(bytes, offset, count)
        return count
    }

    /** Without it, BufferedInputStream would wait for a frame that may never come. */
    override fun available() = ready.remaining()
}
