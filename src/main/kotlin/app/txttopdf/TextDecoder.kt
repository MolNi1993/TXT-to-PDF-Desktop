package app.txttopdf

import java.io.File
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Reads text files. UTF-8 is the normal case; UTF-16 is recognised by its byte order mark.
 * Files that are clearly not UTF-8 (older Windows programs) are read with [fallback].
 */
object TextDecoder {
    fun read(
        file: File,
        fallback: Charset,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
    ): Pair<String, Charset> {
        val size = file.length().coerceAtLeast(1L)
        val charset = detect(file, fallback, isCancelled) { onProgress(it * 0.3f) }

        val sb = StringBuilder(size.coerceAtMost(256L * 1024 * 1024).toInt())
        val buf = CharArray(64 * 1024)
        var chars = 0L
        InputStreamReader(file.inputStream().buffered(64 * 1024), charset).use { reader ->
            while (true) {
                if (isCancelled()) throw CancelledException()
                val n = reader.read(buf)
                if (n < 0) break
                sb.append(buf, 0, n)
                chars += n
                onProgress(0.3f + 0.7f * (chars.toFloat() / size).coerceIn(0f, 1f))
            }
        }
        if (sb.isNotEmpty() && sb[0] == '\uFEFF') sb.deleteCharAt(0) // byte order mark
        onProgress(1f)
        return sb.toString() to charset
    }

    private fun detect(
        file: File,
        fallback: Charset,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): Charset {
        val size = file.length().coerceAtLeast(1L)
        val check = Utf8Check()
        file.inputStream().use { input ->
            val buf = ByteArray(256 * 1024)
            var total = 0L
            while (true) {
                if (isCancelled()) throw CancelledException()
                val n = input.read(buf)
                if (n < 0) break
                if (total == 0L && n >= 2) {
                    val b0 = buf[0].toInt() and 0xFF
                    val b1 = buf[1].toInt() and 0xFF
                    if (b0 == 0xFF && b1 == 0xFE) return StandardCharsets.UTF_16LE
                    if (b0 == 0xFE && b1 == 0xFF) return StandardCharsets.UTF_16BE
                }
                check.add(buf, n)
                total += n
                onProgress((total.toFloat() / size).coerceIn(0f, 1f))
            }
        }
        return if (check.looksLikeUtf8()) StandardCharsets.UTF_8 else fallback
    }

    /**
     * The code page for files that are not UTF-8: the one of the system if it has a classic one
     * (Windows), otherwise the usual Windows code page of the UI language.
     */
    fun fallbackCharset(languageTag: String, nativeEncoding: String? = System.getProperty("native.encoding")): Charset {
        val native = nativeEncoding?.let { runCatching { Charset.forName(it) }.getOrNull() }
        if (native != null && native != StandardCharsets.UTF_8 && native != StandardCharsets.US_ASCII) return native
        val name = when (languageTag) {
            "zh" -> "GB18030"
            "ru" -> "windows-1251"
            "ar", "ur" -> "windows-1256"
            else -> "windows-1252"
        }
        return runCatching { Charset.forName(name) }.getOrDefault(StandardCharsets.ISO_8859_1)
    }
}

/** Counts valid and invalid multi-byte sequences; single damaged bytes do not rule out UTF-8. */
class Utf8Check {
    private var valid = 0L
    private var invalid = 0L
    private var pending = 0 // continuation bytes still expected

    fun add(bytes: ByteArray, count: Int) {
        for (i in 0 until count) {
            val b = bytes[i].toInt() and 0xFF
            if (pending > 0) {
                if (b in 0x80..0xBF) {
                    if (--pending == 0) valid++
                    continue
                }
                invalid++
                pending = 0
            }
            when {
                b < 0x80 -> Unit
                b in 0xC2..0xDF -> pending = 1
                b in 0xE0..0xEF -> pending = 2
                b in 0xF0..0xF4 -> pending = 3
                else -> invalid++
            }
        }
    }

    fun looksLikeUtf8(): Boolean = invalid == 0L || valid > invalid * 4
}
