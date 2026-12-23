package app.txttopdf

import org.jetbrains.skia.Data
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontHinting
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Point
import org.jetbrains.skia.Typeface
import org.jetbrains.skia.shaper.FontRun
import org.jetbrains.skia.shaper.HbIcuScriptRunIterator
import org.jetbrains.skia.shaper.IcuBidiRunIterator
import org.jetbrains.skia.shaper.RunHandler
import org.jetbrains.skia.shaper.RunInfo
import org.jetbrains.skia.shaper.Shaper
import org.jetbrains.skia.shaper.ShapingOptions
import org.jetbrains.skia.shaper.TrivialLanguageRunIterator
import java.text.Bidi
import java.text.BreakIterator
import java.util.Locale

/** One glyph inside a [Cluster]; the offsets are relative to the cluster. */
data class ClusterPart(val glyph: Int, val dx: Float, val dy: Float)

/** Glyphs that belong together, for example a letter with its accents, and the [text] they stand for. */
class Cluster(val text: String, val x: Float, val y: Float, val advance: Float, val parts: List<ClusterPart>)

/** Consecutive clusters from one typeface in the order in which they are drawn. */
class GlyphRun(val typeface: Typeface, val clusters: List<Cluster>)

class ShapedLine(val runs: List<GlyphRun>, val width: Float)

/**
 * Measures and shapes text. The bundled monospace font covers Latin, Greek and Cyrillic; every
 * other character comes from the fonts installed on the computer. Lines that only consist of
 * characters of the monospace font are handled without shaping, which is much faster.
 *
 * Spaces always come from the monospace font, so words never influence the width of each other.
 */
class TextShaper(val fontSize: Float) : AutoCloseable {
    val fontBytes: ByteArray =
        checkNotNull(TextShaper::class.java.getResourceAsStream(FONT_RESOURCE)).use { it.readBytes() }

    private val fontManager = FontMgr.default
    private val mono: Typeface = checkNotNull(fontManager.makeFromData(Data.makeFromBytes(fontBytes)))
    private val font = plainFont(mono, fontSize)
    private val shaper = Shaper.makeShaperDrivenWrapper(fontManager)

    /** Glyph ids of all characters of the basic plane that have the standard width; 0 = not available. */
    private val monoGlyphs = ShortArray(0x10000)

    /** Advance of every character of the monospace font. */
    val monoAdvance: Float

    private val wideAdvances = HashMap<Int, Float>()

    /** Widths of words that have to be shaped; the oldest ones are dropped. */
    private val wordWidths = object : LinkedHashMap<String, Float>(1024, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Float>) = size > 50_000
    }

    private val language: String = Locale.getDefault().toLanguageTag()
    private val fallbackByCharacter = HashMap<Int, Font>()
    private val fallbackByScript = HashMap<Character.UnicodeScript, Font>()

    init {
        val codePoints = IntArray(0x10000) { if (it in 0xD800..0xDFFF) 0 else it }
        val glyphs = mono.getUTF32Glyphs(codePoints)
        val widths = font.getWidths(glyphs)
        monoAdvance = widths['0'.code]
        for (cp in 0x20..0xFFFF) {
            if (glyphs[cp].toInt() != 0 && kotlin.math.abs(widths[cp] - monoAdvance) < 0.001f && !isMark(cp)) {
                monoGlyphs[cp] = glyphs[cp]
            }
        }
    }

    fun isMono(typeface: Typeface): Boolean = typeface.uniqueId == mono.uniqueId

    /** Glyph of the monospace font, or 0 if the character needs shaping or another font. */
    fun monoGlyph(c: Char): Int = monoGlyphs[c.code].toInt() and 0xFFFF

    fun isPlain(text: String): Boolean = text.all { monoGlyphs[it.code].toInt() != 0 }

    fun width(text: String): Float {
        simpleWidth(text)?.let { return it }
        if (' ' !in text) return wordWidths.getOrPut(text) { shape(text).width }
        val words = text.split(' ')
        return words.fold(0f) { sum, word -> sum + width(word) } + (words.size - 1) * monoAdvance
    }

    /** Width as the sum of single characters, or null if the text really has to be shaped. */
    private fun simpleWidth(text: String): Float? {
        var mono = 0
        var other = 0f
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (monoGlyphs[c.code].toInt() != 0) {
                mono++
                i++
                continue
            }
            val cp = text.codePointAt(i)
            if (!isIndependent(cp)) return null
            other += wideAdvances.getOrPut(cp) { shape(String(Character.toChars(cp))).width }
            i += Character.charCount(cp)
        }
        return mono * monoAdvance + other
    }

    fun shape(text: String): ShapedLine {
        if (text.isEmpty()) return ShapedLine(emptyList(), 0f)
        val leftToRight = !Bidi.requiresBidi(text.toCharArray(), 0, text.length) ||
            Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT).baseIsLeftToRight()
        val options = ShapingOptions.DEFAULT.withLeftToRight(leftToRight)
        val collector = Collector(text)
        IcuBidiRunIterator(text, if (leftToRight) Bidi.DIRECTION_LEFT_TO_RIGHT else Bidi.DIRECTION_RIGHT_TO_LEFT).use { bidi ->
            HbIcuScriptRunIterator(text).use { script ->
                shaper.shape(
                    text, fontRuns(text).iterator(), bidi, script, TrivialLanguageRunIterator(text, language),
                    options, Float.POSITIVE_INFINITY, collector,
                )
            }
        }
        return ShapedLine(collector.runs, collector.width)
    }

    /** Chooses the font for every part of the text. */
    private fun fontRuns(text: String): List<FontRun> {
        val runs = ArrayList<FontRun>()
        var current: Font? = null
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val next = fontFor(cp, current)
            if (current != null && next !== current) runs.add(FontRun(i, current))
            current = next
            i += Character.charCount(cp)
        }
        if (current != null) runs.add(FontRun(text.length, current))
        return runs
    }

    private fun fontFor(cp: Int, current: Font?): Font {
        // Marks, joiners and variation selectors belong to the character before them
        if (current != null && isMark(cp) &&
            (Character.getType(cp) == Character.FORMAT.toInt() || cp in 0xFE00..0xFE0F || current.getUTF32Glyph(cp).toInt() != 0)
        ) return current
        if (font.getUTF32Glyph(cp).toInt() != 0) return font
        return fallbackByCharacter.getOrPut(cp) {
            val script = Character.UnicodeScript.of(cp)
            val shared = script != Character.UnicodeScript.COMMON && script != Character.UnicodeScript.INHERITED
            fallbackByScript[script]?.takeIf { shared && it.getUTF32Glyph(cp).toInt() != 0 }
                ?: fontManager.matchFamilyStyleCharacter(null, FontStyle.NORMAL, arrayOf(language), cp)
                    ?.let { match ->
                        val known = fallbackByCharacter.values.firstOrNull { it.typeface?.uniqueId == match.uniqueId }
                        (known ?: plainFont(match, fontSize)).also { if (shared) fallbackByScript.putIfAbsent(script, it) }
                    }
                ?: font
        }
    }

    /** End positions of all user-perceived characters (a letter together with its accents). */
    fun characterEnds(text: String): IntArray {
        val it = BreakIterator.getCharacterInstance(Locale.ROOT)
        it.setText(text)
        it.first()
        return generateSequence { it.next().takeIf { end -> end != BreakIterator.DONE } }.toList().toIntArray()
    }

    override fun close() {
        shaper.close()
        fallbackByCharacter.values.toSet().forEach { if (it !== font) it.close() }
        font.close()
        mono.close()
    }

    private class Collector(private val text: String) : RunHandler {
        val runs = ArrayList<GlyphRun>()
        var width = 0f

        override fun beginLine() = Unit
        override fun runInfo(info: RunInfo?) = Unit
        override fun commitRunInfo() = Unit
        override fun commitLine() = Unit
        override fun runOffset(info: RunInfo?): Point = Point(width, 0f)

        override fun commitRun(info: RunInfo?, glyphs: ShortArray?, positions: Array<Point?>?, clusters: IntArray?) {
            if (info == null || glyphs == null || positions == null || clusters == null) return
            val typeface = info.font.typeface ?: return
            // Accents and vowel signs belong to the letter before them
            val letters = clusters.toSortedSet().filterNot { it > info.rangeBegin && isMark(text.codePointAt(it)) }.toIntArray()
            val starts = IntArray(glyphs.size) { i ->
                val at = letters.binarySearch(clusters[i])
                letters.getOrElse(if (at >= 0) at else -at - 2) { clusters[i] }
            }
            val end = width + info.advanceX
            val list = ArrayList<Cluster>()
            var i = 0
            while (i < glyphs.size) {
                var next = i + 1
                while (next < glyphs.size && starts[next] == starts[i]) next++
                val origin = positions[i] ?: Point(width, 0f)
                val textEnd = letters.nextAfter(starts[i]) ?: info.rangeEnd
                list.add(
                    Cluster(
                        text = text.substring(starts[i], textEnd),
                        x = origin.x,
                        y = origin.y,
                        advance = (positions.getOrNull(next)?.x ?: end) - origin.x,
                        parts = (i until next).map { k ->
                            val at = positions[k] ?: origin
                            ClusterPart(glyphs[k].toInt() and 0xFFFF, at.x - origin.x, at.y - origin.y)
                        },
                    ),
                )
                i = next
            }
            runs.add(GlyphRun(typeface, list))
            width += info.advanceX
        }

        /** The next larger value in a sorted array. */
        private fun IntArray.nextAfter(value: Int): Int? {
            val at = binarySearch(value)
            return getOrNull(if (at >= 0) at + 1 else -at - 1)
        }
    }

    companion object {
        private const val FONT_RESOURCE = "/font/NotoSansMono-Regular.ttf"

        fun plainFont(typeface: Typeface, size: Float): Font = Font(typeface, size).apply {
            isSubpixel = true
            isLinearMetrics = true
            hinting = FontHinting.NONE
        }

        private fun isMark(cp: Int): Boolean = when (Character.getType(cp).toByte()) {
            Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK, Character.FORMAT -> true
            else -> false
        }

        /** Chinese, Japanese and Korean characters: always drawn one by one, never joined. */
        private fun isIndependent(cp: Int): Boolean = !isMark(cp) && (
            cp in 0x2E80..0x9FFF || cp in 0xAC00..0xD7A3 || cp in 0xF900..0xFAFF ||
                cp in 0xFE30..0xFE4F || cp in 0xFF00..0xFFEF || cp in 0x20000..0x3FFFF
            )
    }
}
