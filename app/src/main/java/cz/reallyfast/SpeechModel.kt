package cz.reallyfast

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Model reci pro offline diktovani. Uzivatel ho stahne sam (prohlizecem) a tady se jen nacte ze souboru do pameti
 * aplikace; aplikace nema pristup k internetu.
 */
object SpeechModel {
    /** Adresy, ktere se oteviraji v prohlizeci. */
    const val URL_BASE = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin"
    const val URL_SMALL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin"

    private const val MAGIC = 0x67676d6c
    private const val MAX_BYTES = 1200L * 1024 * 1024
    private const val RESERVE = 50L * 1024 * 1024

    /** Otisky (SHA-256 -> delka v bajtech) prave tech dvou souboru, na ktere vedou adresy nahore. */
    private val KNOWN = mapOf(
        "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898" to 59_707_625L,
        "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb" to 190_085_487L,
    )

    enum class Result { OK, NOT_A_MODEL, UNKNOWN_FILE, NO_SPACE, FAILED }

    internal fun known(sha256: String, length: Long): Boolean = KNOWN[sha256] == length

    internal fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }

    fun file(c: Context) = File(File(c.filesDir, "whisper"), "model.bin")

    fun installed(c: Context) = file(c).isFile

    /** Nazev velikosti modelu podle hlavicky souboru, napr. "small". */
    fun name(c: Context): String = try {
        file(c).inputStream().use { kind(header(it)) } ?: "?"
    } catch (_: Throwable) {
        "?"
    }

    fun delete(c: Context) {
        file(c).delete()
    }

    /**
     * Zkopiruje vybrany soubor, overi otisk a az potom ho preda knihovne (cizi soubor se do nativniho kodu nedostane).
     * Vola se mimo hlavni vlakno.
     */
    fun import(c: Context, uri: Uri): Result {
        val target = file(c)
        val temp = File(target.path + ".tmp")
        return try {
            target.parentFile?.mkdirs()
            temp.delete()
            val digest = MessageDigest.getInstance("SHA-256")
            c.contentResolver.openInputStream(uri)?.use { input ->
                val head = header(input)
                if (kind(head) == null) return Result.NOT_A_MODEL
                temp.outputStream().use { out ->
                    out.write(head)
                    digest.update(head)
                    val buffer = ByteArray(256 * 1024)
                    var total = head.size.toLong()
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return Result.NOT_A_MODEL
                        if (temp.parentFile!!.usableSpace < RESERVE) return Result.NO_SPACE
                        out.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                    }
                }
            } ?: return Result.FAILED
            if (!known(hex(digest.digest()), temp.length())) return Result.UNKNOWN_FILE
            if (!loads(temp)) return Result.NOT_A_MODEL
            if (temp.renameTo(target)) Result.OK else Result.FAILED
        } catch (_: Throwable) {
            Result.FAILED
        } finally {
            temp.delete()
        }
    }

    private fun header(input: InputStream): ByteArray {
        val head = ByteArray(16)
        var filled = 0
        while (filled < head.size) {
            val n = input.read(head, filled, head.size - filled)
            if (n < 0) break
            filled += n
        }
        return head.copyOf(filled)
    }

    /** Velikost vicejazycneho modelu ve formatu ggml; null = neni to pouzitelny model (nebo jen anglicky). */
    internal fun kind(head: ByteArray): String? {
        if (head.size < 16) return null
        val b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        if (b.getInt(0) != MAGIC || b.getInt(4) < 51865) return null
        return when (b.getInt(12)) {
            384 -> "tiny"
            512 -> "base"
            768 -> "small"
            1024 -> "medium"
            1280 -> "large"
            else -> null
        }
    }

    /** Uriznute nebo poskozene stazeni knihovna odmitne uz pri nacteni. */
    private fun loads(f: File): Boolean {
        if (!WhisperNative.available) return false
        val handle = WhisperNative.nativeLoad(f.absolutePath)
        WhisperNative.nativeFree(handle)
        return handle != 0L
    }
}
