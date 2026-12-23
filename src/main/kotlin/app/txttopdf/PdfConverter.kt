package app.txttopdf

import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class CancelledException : RuntimeException("cancelled")

/** Converts text files to PDF completely offline (page layout of the Android edition). */
object PdfConverter {

    // A4 in PostScript points (72 dpi)
    private const val PAGE_WIDTH = 595f
    private const val PAGE_HEIGHT = 842f
    private const val MARGIN = 42f
    const val FONT_SIZE = 11f
    private const val LINE_SPACING = 1.35f
    const val TEXT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    // Share of the per-file progress for each phase
    private const val P_READ = 0.25f
    private const val P_WRAP = 0.25f
    private const val P_DRAW = 0.40f
    // the remaining 0.10 is finishing the file

    enum class Failure(val text: S?) {
        CREATE_OUTPUT(S.err_create_output),
        SAVE_OUTPUT(S.err_save_output),
        READ(S.err_read),
        OUT_OF_MEMORY(S.err_memory),
        CANCELLED(S.err_cancelled),
        OTHER(null),
    }

    sealed class Result {
        data class Success(val file: File, val pages: Int) : Result()
        data class Error(val failure: Failure, val detail: String? = null) : Result()
    }

    /**
     * Converts a single text file. The PDF is first written to a temporary file in [outputDir]
     * and only replaces an existing PDF once it is complete.
     * @param onProgress progress of this file from 0 to 1
     * @param isCancelled checked regularly; the conversion stops when it returns true
     */
    fun convertFile(
        source: File,
        outputDir: File,
        pdfName: String,
        shaper: TextShaper,
        fallbackCharset: Charset,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): Result {
        var temp: Path? = null
        return try {
            val text = try {
                val (content, charset) = TextDecoder.read(source, fallbackCharset, isCancelled) { onProgress(it * P_READ) }
                DebugLog.log("Read '${source.name}': ${content.length} characters, $charset")
                content
            } catch (e: IOException) {
                DebugLog.log("Cannot read '${source.name}'", e)
                return Result.Error(Failure.READ, e.message)
            }

            val lines = wrapText(text, shaper, TEXT_WIDTH, isCancelled) { onProgress(P_READ + it * P_WRAP) }
            DebugLog.log("Wrapped '${source.name}' into ${lines.size} lines")

            val part = try {
                Files.createFile(outputDir.toPath().resolve(".txt-to-pdf-${System.nanoTime().toString(36)}.part"))
            } catch (e: IOException) {
                DebugLog.log("Cannot create a file in the output folder", e)
                return Result.Error(Failure.CREATE_OUTPUT, e.message)
            }
            temp = part
            part.toFile().deleteOnExit() // if the computer is shut down during a conversion

            val pages = buildPdf(lines, part, pdfName.removeSuffix(".pdf"), shaper, isCancelled) {
                onProgress(P_READ + P_WRAP + it * P_DRAW)
            }

            val target = outputDir.toPath().resolve(pdfName)
            try {
                if (Files.exists(target)) DebugLog.log("Replacing existing '$pdfName'")
                moveReplacing(part, target)
            } catch (e: IOException) {
                DebugLog.log("Cannot save '$pdfName'", e)
                return Result.Error(Failure.SAVE_OUTPUT, e.message)
            }
            temp = null
            onProgress(1f)
            DebugLog.log("Wrote '$pdfName' ($pages pages)")
            Result.Success(target.toFile(), pages)
        } catch (e: CancelledException) {
            DebugLog.log("Cancelled while converting '${source.name}'")
            Result.Error(Failure.CANCELLED)
        } catch (e: OutOfMemoryError) {
            DebugLog.log("Out of memory while converting '${source.name}'")
            Result.Error(Failure.OUT_OF_MEMORY)
        } catch (e: Exception) {
            DebugLog.log("Error while converting '${source.name}'", e)
            Result.Error(Failure.OTHER, e.message ?: e.javaClass.simpleName)
        } finally {
            temp?.let { runCatching { Files.deleteIfExists(it) } }
        }
    }

    private fun moveReplacing(from: Path, to: Path) {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun buildPdf(
        lines: List<String>,
        file: Path,
        title: String,
        shaper: TextShaper,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): Int {
        val lineHeight = FONT_SIZE * LINE_SPACING
        val bottomLimit = PAGE_HEIGHT - MARGIN
        var pages = 0
        Files.newOutputStream(file).buffered(256 * 1024).use { out ->
            val pdf = PdfWriter(out, PAGE_WIDTH, PAGE_HEIGHT, shaper, title)
            var y = MARGIN + FONT_SIZE
            pdf.beginPage()
            lines.forEachIndexed { i, line ->
                if (y > bottomLimit) {
                    pdf.endPage()
                    if (isCancelled()) throw CancelledException()
                    onProgress(i.toFloat() / lines.size)
                    pdf.beginPage()
                    y = MARGIN + FONT_SIZE
                }
                if (line.isNotEmpty()) pdf.drawLine(line, MARGIN, y)
                y += lineHeight
            }
            pdf.endPage()
            onProgress(1f)
            pages = pdf.finish()
        }
        return pages
    }

    /**
     * Wraps the text so that every line fits into [maxWidth].
     * Empty lines and indentation are kept, tabs become four spaces, overlong words are split hard.
     */
    fun wrapText(
        text: String,
        shaper: TextShaper,
        maxWidth: Float,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
    ): List<String> {
        val output = ArrayList<String>()
        val logicalLines = normalize(text).split('\n')

        logicalLines.forEachIndexed { index, line ->
            if (index % 500 == 0) {
                if (isCancelled()) throw CancelledException()
                onProgress(index.toFloat() / logicalLines.size)
            }
            if (line.isEmpty() || shaper.width(line) <= maxWidth) output.add(line)
            else wrapLine(line, shaper, maxWidth, output, isCancelled)
        }
        onProgress(1f)
        return output
    }

    private fun wrapLine(
        line: String,
        shaper: TextShaper,
        maxWidth: Float,
        output: MutableList<String>,
        isCancelled: () -> Boolean,
    ) {
        val current = StringBuilder()
        var currentWidth = 0f
        var first = true

        line.split(' ').forEachIndexed { i, word ->
            if (i % 5_000 == 0 && isCancelled()) throw CancelledException()
            val wordWidth = shaper.width(word)
            val candidateWidth = if (first) wordWidth else currentWidth + shaper.monoAdvance + wordWidth
            if (candidateWidth <= maxWidth) {
                if (!first) current.append(' ')
                current.append(word)
                currentWidth = candidateWidth
            } else {
                if (current.isNotEmpty()) output.add(current.toString())
                current.setLength(0)
                // A single word wider than the page is split between characters
                val rest = if (wordWidth <= maxWidth) word else splitWord(word, shaper, maxWidth, output, isCancelled)
                current.append(rest)
                currentWidth = shaper.width(rest)
            }
            first = false
        }
        if (current.isNotEmpty()) output.add(current.toString())
    }

    /** Adds full lines to [output] and returns the rest that is shorter than a line. */
    private fun splitWord(
        word: String,
        shaper: TextShaper,
        maxWidth: Float,
        output: MutableList<String>,
        isCancelled: () -> Boolean,
    ): String {
        val ends = shaper.characterEnds(word)
        var start = 0 // index in word
        var from = 0 // index in ends
        while (true) {
            if (isCancelled()) throw CancelledException()
            // Largest number of characters that fits; joined scripts have to be measured as a whole
            var low = 1
            var high = 32
            fun fits(count: Int) = shaper.width(word.substring(start, ends[from + count - 1])) <= maxWidth
            while (from + high <= ends.size && fits(high)) {
                low = high
                high *= 2
            }
            high = minOf(high, ends.size - from + 1)
            while (high - low > 1) {
                val middle = (low + high) / 2
                if (fits(middle)) low = middle else high = middle
            }
            if (from + low >= ends.size) return word.substring(start)
            output.add(word.substring(start, ends[from + low - 1]))
            start = ends[from + low - 1]
            from += low
        }
    }

    /** Uniform line ends, tabs as four spaces, no invisible control characters. */
    private fun normalize(text: String): String {
        val sb = StringBuilder(text.length + text.length / 16)
        var i = 0
        while (i < text.length) {
            when (val c = text[i]) {
                '\r' -> {
                    sb.append('\n')
                    if (i + 1 < text.length && text[i + 1] == '\n') i++
                }
                '\n' -> sb.append('\n')
                '\t' -> sb.append("    ")
                else -> if (c >= ' ' && c !in '\u007F'..'\u009F') sb.append(c)
            }
            i++
        }
        return sb.toString()
    }
}
