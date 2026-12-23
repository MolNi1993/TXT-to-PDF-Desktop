package app.txttopdf

import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ConverterTest {

    private val folder: File = Files.createTempDirectory("txt-to-pdf-test").toFile()
    private val shaper = TextShaper(PdfConverter.FONT_SIZE)
    private val windows1252 = Charset.forName("windows-1252")

    @AfterTest fun cleanUp() {
        shaper.close()
        folder.deleteRecursively()
    }

    private fun source(content: ByteArray, name: String = "source.txt") = File(folder, name).apply { writeBytes(content) }

    private fun convert(file: File, isCancelled: () -> Boolean = { false }) =
        PdfConverter.convertFile(file, folder, file.nameWithoutExtension + ".pdf", shaper, windows1252, isCancelled = isCancelled)

    private fun pdfText(file: File): String = Loader.loadPDF(file).use { PDFTextStripper().getText(it) }

    private fun wrap(text: String) = PdfConverter.wrapText(text, shaper, PdfConverter.TEXT_WIDTH)

    // ---- Reading ----

    @Test fun readsUtf8Utf16AndWindowsFiles() {
        val text = "Grüße, œuvre, 5 €"
        fun read(bytes: ByteArray) = TextDecoder.read(source(bytes), windows1252).first
        assertEquals(text, read(text.toByteArray()))
        assertEquals(text, read(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray()))
        assertEquals(text, read(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, read(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)))
        assertEquals(text, read(text.toByteArray(windows1252)))
        assertEquals("", read(ByteArray(0)))
    }

    @Test fun oneDamagedByteDoesNotChangeTheEncoding() {
        val bytes = "äöüßäöüß".toByteArray() + 0xFF.toByte()
        assertEquals("äöüßäöüß\uFFFD", TextDecoder.read(source(bytes), windows1252).first)
    }

    @Test fun codePageForOldFiles() {
        assertEquals("windows-1250", TextDecoder.fallbackCharset("de", "Cp1250").name())
        assertEquals("windows-1252", TextDecoder.fallbackCharset("de", "UTF-8").name())
        assertEquals("windows-1251", TextDecoder.fallbackCharset("ru", "UTF-8").name())
        assertEquals("windows-1256", TextDecoder.fallbackCharset("ar", "UTF-8").name())
    }

    // ---- Wrapping ----

    @Test fun keepsShortLinesEmptyLinesAndIndentation() {
        assertEquals(listOf("a", "", "    b", "        c"), wrap("a\r\n\r    b\n\t\tc"))
    }

    @Test fun wrapsAtSpacesAfter77Characters() {
        val lines = wrap("word ".repeat(40).trim())
        assertEquals(listOf(74, 74, 49), lines.map { it.length })
        assertEquals("word ".repeat(40).trim(), lines.joinToString(" "))
    }

    @Test fun splitsOverlongWords() {
        val lines = wrap("x".repeat(200) + " end")
        assertEquals(listOf("x".repeat(77), "x".repeat(77), "x".repeat(46) + " end"), lines)
    }

    @Test fun neverTearsCharactersApart() {
        val word = "e\u0301".repeat(100) // e with a combining accent
        val lines = wrap(word)
        assertEquals(word, lines.joinToString(""))
        assertTrue(lines.none { it.startsWith("\u0301") })
    }

    // ---- PDF ----

    @Test fun textCanBeCopiedFromThePdf() {
        val text = "Hello World\nGrüße aus Köln – 5 €\n    indented\nПривет, Ελλάδα\n┌──┐ → ok"
        val result = assertIs<PdfConverter.Result.Success>(convert(source(text.toByteArray())))
        assertEquals(1, result.pages)
        assertEquals(text.lines().map { it.trim() }, pdfText(result.file).trimEnd().lines().map { it.trim() })
    }

    /** Works with every font set: missing characters are drawn as boxes but keep their text. */
    @Test fun otherScriptsCanBeCopiedFromThePdf() {
        val text = "हिन्दी की एक पंक्ति\nবাংলা\n中文：天地玄黄\n한국어\nTiếng Việt e\u0301"
        val result = assertIs<PdfConverter.Result.Success>(convert(source(text.toByteArray())))
        assertEquals(text.lines(), pdfText(result.file).trimEnd().lines().map { it.trim() })
    }

    @Test fun textStaysInsideTheMargins() {
        val text = "W".repeat(300) + "\n" + "中文".repeat(150) + "\n" + "हिन्दी की पंक्ति ".repeat(20)
        val result = assertIs<PdfConverter.Result.Success>(convert(source(text.toByteArray())))
        var right = 0f
        Loader.loadPDF(result.file).use { document ->
            object : PDFTextStripper() {
                override fun writeString(string: String?, positions: List<TextPosition>) {
                    right = maxOf(right, positions.maxOf { it.endX })
                }
            }.getText(document)
        }
        assertTrue(right > 500f && right <= 553.1f, "right edge: $right")
    }

    @Test fun startsANewPageAfter51Lines() {
        fun pages(lines: Int): Int {
            val text = (1..lines).joinToString("\n") { "Line $it" }
            return assertIs<PdfConverter.Result.Success>(convert(source(text.toByteArray()))).pages
        }
        assertEquals(1, pages(51))
        assertEquals(2, pages(52))
        assertEquals(1, assertIs<PdfConverter.Result.Success>(convert(source(ByteArray(0)))).pages)
    }

    @Test fun manyPagesFormAValidPageTree() {
        val text = (1..12_000).joinToString("\n") { "Line $it" }
        val result = assertIs<PdfConverter.Result.Success>(convert(source(text.toByteArray())))
        Loader.loadPDF(result.file).use {
            assertEquals(result.pages, it.numberOfPages)
            assertTrue("Line 12000" in PDFTextStripper().apply { startPage = result.pages }.getText(it))
        }
    }

    @Test fun cancellingLeavesTheOldPdfAndNoOtherFiles() {
        val old = File(folder, "source.pdf").apply { writeText("old") }
        val file = source("text".toByteArray())
        assertEquals(PdfConverter.Failure.CANCELLED, assertIs<PdfConverter.Result.Error>(convert(file) { true }).failure)
        assertEquals("old", old.readText())
        assertContentEquals(arrayOf("source.pdf", "source.txt"), folder.list()!!.sortedArray())
    }

    @Test fun pdfThatCannotBeReplacedIsReported() {
        val blocked = File(folder, "source.pdf").apply { mkdir() }
        File(blocked, "content").writeText("x")
        val result = convert(source("text".toByteArray()))
        assertEquals(PdfConverter.Failure.SAVE_OUTPUT, assertIs<PdfConverter.Result.Error>(result).failure)
        assertContentEquals(arrayOf("source.pdf", "source.txt"), folder.list()!!.sortedArray())
    }

    @Test fun missingFileIsReported() {
        val result = convert(File(folder, "missing.txt"))
        assertEquals(PdfConverter.Failure.READ, assertIs<PdfConverter.Result.Error>(result).failure)
        assertFalse(File(folder, "missing.pdf").exists())
    }
}
