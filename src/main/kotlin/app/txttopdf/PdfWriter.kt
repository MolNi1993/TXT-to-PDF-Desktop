package app.txttopdf

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Font
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathVerb
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import org.jetbrains.skia.TextBlobBuilder
import org.jetbrains.skia.Typeface
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Small PDF writer for plain text pages. Pages are written while they are created, so even very
 * long documents need little memory.
 *
 * Text of the bundled monospace font uses an embedded TrueType subset. Glyphs from the fonts of the
 * computer (Arabic, Devanagari, Chinese, symbols, emoji ...) are stored as outlines in Type 3 fonts.
 * All text stays searchable and can be copied.
 */
class PdfWriter(
    output: OutputStream,
    private val pageWidth: Float,
    private val pageHeight: Float,
    private val shaper: TextShaper,
    private val title: String,
) {
    private val out = CountingOutput(output)
    private val offsets = ArrayList<Long>() // offset of object n+1, -1 while unknown

    private val catalogId = newId()
    private val pagesId = newId()
    private val resourcesId = newId()
    private val monoFontId = newId()

    private class PageGroup(val id: Int) {
        val pages = ArrayList<Int>()
    }

    private val groups = ArrayList<PageGroup>()
    private var content = StringBuilder()
    private var pageCount = 0

    private val monoText = HashMap<Int, Char>() // used glyphs of the monospace font
    private val glyphFonts = HashMap<Int, TypefaceGlyphs>() // by typeface id
    private val outlineFonts = ArrayList<OutlineFont>()

    init {
        out.ascii("%PDF-1.7\n")
        out.write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), 10))
    }

    // ---- Pages ---------------------------------------------------------------

    fun beginPage() {
        content = StringBuilder("BT\n")
    }

    /** Draws one line of text; [y] is the distance of the baseline from the top edge of the page. */
    fun drawLine(text: String, x: Float, y: Float) {
        val baseline = pageHeight - y
        if (shaper.isPlain(text)) {
            val visible = text.trimEnd(' ')
            if (visible.isEmpty()) return
            content.append("/M ").append(num(shaper.fontSize)).append(" Tf 1 0 0 1 ")
                .append(num(x)).append(' ').append(num(baseline)).append(" Tm <")
            for (c in visible) {
                val glyph = shaper.monoGlyph(c)
                monoText.putIfAbsent(glyph, c)
                content.append(hex4(glyph))
            }
            content.append("> Tj\n")
        } else {
            shaper.shape(text).runs.forEach { drawRun(it, x, baseline) }
        }
    }

    fun endPage() {
        content.append("ET\n")
        val contentId = newId()
        writeStream(contentId, "", content.toString().toByteArray(Charsets.ISO_8859_1))
        val group = groups.lastOrNull()?.takeIf { it.pages.size < 100 } ?: PageGroup(newId()).also { groups.add(it) }
        val pageId = newId()
        writeObject(pageId, "<</Type/Page/Parent ${group.id} 0 R/Contents $contentId 0 R>>")
        group.pages.add(pageId)
        pageCount++
    }

    private fun drawRun(run: GlyphRun, x: Float, baseline: Float) {
        val size = shaper.fontSize
        val isMono = shaper.isMono(run.typeface)
        var font: String? = null
        var penX = Float.NaN
        var penY = Float.NaN
        var open = false

        fun closeString() {
            if (open) content.append("> Tj\n")
            open = false
        }

        for (cluster in run.clusters) {
            val glyph = cluster.parts[0].glyph
            val single = cluster.text.singleOrNull()
            val useMono = isMono && cluster.parts.size == 1 && single != null && shaper.monoGlyph(single) == glyph && glyph != 0
            val outline = if (useMono) null else outlineGlyph(run.typeface, cluster)
            val nextFont = outline?.font?.name ?: "M"
            if (nextFont != font) {
                closeString()
                font = nextFont
                content.append('/').append(font).append(' ').append(num(size)).append(" Tf\n")
            }
            val clusterX = x + cluster.x
            val clusterY = baseline - cluster.y
            if (!(abs(clusterX - penX) < 0.02f && abs(clusterY - penY) < 0.02f)) {
                closeString()
                content.append("1 0 0 1 ").append(num(clusterX)).append(' ').append(num(clusterY)).append(" Tm\n")
                penX = clusterX
                penY = clusterY
            }
            if (!open) content.append('<')
            open = true
            if (outline == null) {
                monoText.putIfAbsent(glyph, single!!)
                content.append(hex4(glyph))
                penX += shaper.monoAdvance
            } else {
                content.append(hex2(outline.code))
                penX += outline.procedure.width * size / EM
            }
        }
        closeString()
    }

    // ---- End of the document ---------------------------------------------------

    /** Writes fonts, page tree and cross-reference table; returns the number of pages. */
    fun finish(): Int {
        writeMonoFont()
        outlineFonts.forEach { it.write() }
        writeObject(
            resourcesId,
            "<</Font<</M $monoFontId 0 R${outlineFonts.joinToString("") { "/${it.name} ${it.id} 0 R" }}>>>>",
        )
        for (group in groups) {
            writeObject(
                group.id,
                "<</Type/Pages/Parent $pagesId 0 R/Count ${group.pages.size}/Kids[${refs(group.pages)}]>>",
            )
        }
        writeObject(
            pagesId,
            "<</Type/Pages/Count $pageCount/Kids[${refs(groups.map { it.id })}]" +
                "/MediaBox[0 0 ${num(pageWidth)} ${num(pageHeight)}]/Resources $resourcesId 0 R>>",
        )
        writeObject(catalogId, "<</Type/Catalog/Pages $pagesId 0 R>>")
        val now = ZonedDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.ROOT))
        val infoId = newId()
        writeObject(
            infoId,
            "<</Title${textString(title)}/Producer${textString("${AppInfo.NAME} ${AppInfo.version}")}" +
                "/CreationDate(D:${now}Z)>>",
        )

        val start = out.count
        out.ascii("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { out.ascii(String.format(Locale.ROOT, "%010d 00000 n \n", it)) }
        val id = MessageDigest.getInstance("MD5").digest("$title $now $start".toByteArray())
            .joinToString("") { String.format(Locale.ROOT, "%02X", it) }
        out.ascii(
            "trailer\n<</Size ${offsets.size + 1}/Root $catalogId 0 R/Info $infoId 0 R/ID[<$id><$id>]>>\n" +
                "startxref\n$start\n%%EOF\n",
        )
        out.flush()
        return pageCount
    }

    private fun writeMonoFont() {
        val ttf = TrueTypeSubset(shaper.fontBytes)
        val data = ttf.subset(monoText.keys)
        val name = subsetTag(monoText.keys) + "+NotoSansMono-Regular"
        val scale = EM / ttf.unitsPerEm
        fun units(v: Int) = num(v * scale)

        val fileId = newId()
        writeStream(fileId, "/Length1 ${data.size}", data)
        val descriptorId = newId()
        writeObject(
            descriptorId,
            "<</Type/FontDescriptor/FontName/$name/Flags 33/FontBBox[${ttf.bounds.joinToString(" ") { units(it) }}]" +
                "/ItalicAngle 0/Ascent ${units(ttf.ascent)}/Descent ${units(ttf.descent)}/CapHeight 714/StemV 80" +
                "/FontFile2 $fileId 0 R>>",
        )
        val cidFontId = newId()
        writeObject(
            cidFontId,
            "<</Type/Font/Subtype/CIDFontType2/BaseFont/$name/CIDSystemInfo<</Registry(Adobe)/Ordering(Identity)" +
                "/Supplement 0>>/FontDescriptor $descriptorId 0 R/DW ${(shaper.monoAdvance / shaper.fontSize * EM).roundToInt()}" +
                "/CIDToGIDMap/Identity>>",
        )
        val unicodeId = newId()
        writeStream(unicodeId, "", toUnicode(monoText.entries.sortedBy { it.key }.map { hex4(it.key) to it.value.toString() }, 2))
        writeObject(
            monoFontId,
            "<</Type/Font/Subtype/Type0/BaseFont/$name/Encoding/Identity-H/DescendantFonts[$cidFontId 0 R]" +
                "/ToUnicode $unicodeId 0 R>>",
        )
    }

    private fun subsetTag(glyphs: Set<Int>): String {
        var h = glyphs.sorted().fold(17L) { acc, g -> acc * 31 + g } and Long.MAX_VALUE
        return String(CharArray(6) { ('A' + (h % 26).toInt()).also { h /= 26 } })
    }

    // ---- Outline (Type 3) fonts ----------------------------------------------------

    private class OutlineGlyph(val font: OutlineFont, val code: Int, val procedure: Procedure)

    /** What was used from one typeface of the computer. */
    private class TypefaceGlyphs(typeface: Typeface) {
        val font: Font = TextShaper.plainFont(typeface, EM)
        val codes = HashMap<Pair<Procedure, String>, OutlineGlyph>()
        val procedures = HashMap<List<Int>, Procedure>()
        var current: OutlineFont? = null
    }

    /** The drawing instructions of one cluster. */
    private class Procedure(val id: Int, val width: Float, val bounds: Rect?, val imageIds: List<Int>)

    private inner class OutlineFont {
        val id = newId()
        val name = "F${outlineFonts.size + 1}"
        val glyphs = ArrayList<Pair<Procedure, String>>()

        fun write() {
            val procedures = glyphs.map { it.first }.distinct()
            val images = procedures.flatMap { it.imageIds }.distinct()
            val unicodeId = newId()
            writeStream(unicodeId, "", toUnicode(glyphs.mapIndexed { i, g -> hex2(i) to g.second }, 1))
            val bounds = procedures.mapNotNull { it.bounds }
            val box = listOf(
                minOf(0f, bounds.minOfOrNull { it.left } ?: 0f),
                minOf(-293f, bounds.minOfOrNull { -it.bottom } ?: 0f),
                maxOf(EM, bounds.maxOfOrNull { it.right } ?: 0f),
                maxOf(1069f, bounds.maxOfOrNull { -it.top } ?: 0f),
            )
            writeObject(
                id,
                "<</Type/Font/Subtype/Type3/FontBBox[${box.joinToString(" ", transform = ::num)}]/FontMatrix[0.001 0 0 0.001 0 0]" +
                    "/FirstChar 0/LastChar ${glyphs.size - 1}/Widths[${glyphs.joinToString(" ") { num(it.first.width) }}]" +
                    "/Encoding<</Type/Encoding/Differences[0${glyphs.joinToString("") { "/g${it.first.id}" }}]>>" +
                    "/CharProcs<<${procedures.joinToString("") { "/g${it.id} ${it.id} 0 R" }}>>" +
                    "/Resources<<${if (images.isEmpty()) "" else "/XObject<<${images.joinToString("") { "/I$it $it 0 R" }}>>"}>>" +
                    "/ToUnicode $unicodeId 0 R>>",
            )
        }
    }

    private fun outlineGlyph(typeface: Typeface, cluster: Cluster): OutlineGlyph {
        val used = glyphFonts.getOrPut(typeface.uniqueId) { TypefaceGlyphs(typeface) }
        // Everything in whole units (1/1000 em), so that equal clusters are stored only once
        val scale = EM / shaper.fontSize
        val width = (cluster.advance * scale).roundToInt()
        val shape = listOf(width) +
            cluster.parts.flatMap { listOf(it.glyph, (it.dx * scale).roundToInt(), (it.dy * scale).roundToInt()) }
        val procedure = used.procedures.getOrPut(shape) { writeProcedure(used.font, shape) }
        return used.codes.getOrPut(procedure to cluster.text) {
            val font = used.current?.takeIf { it.glyphs.size < 256 }
                ?: OutlineFont().also { used.current = it; outlineFonts.add(it) }
            font.glyphs.add(procedure to cluster.text)
            OutlineGlyph(font, font.glyphs.size - 1, procedure)
        }
    }

    /** [shape]: width, followed by glyph, x and y of every part. */
    private fun writeProcedure(font: Font, shape: List<Int>): Procedure {
        val sb = StringBuilder()
        val images = ArrayList<Int>()
        var bounds: Rect? = null
        for ((glyph, dx, dy) in shape.drop(1).chunked(3)) {
            val path = font.getPath(glyph.toShort())
            if (path != null && !path.isEmpty) {
                val b = path.bounds.offset(dx.toFloat(), dy.toFloat())
                bounds = bounds?.let { Rect(minOf(it.left, b.left), minOf(it.top, b.top), maxOf(it.right, b.right), maxOf(it.bottom, b.bottom)) } ?: b
                sb.appendPath(path, dx, dy)
            } else {
                writeGlyphImage(font.typeface, glyph, dx, dy, sb)?.let(images::add)
            }
        }
        val width = shape[0]
        val b = bounds
        val start = if (images.isEmpty() && b != null) {
            "$width 0 ${num(b.left)} ${num(-b.bottom)} ${num(b.right)} ${num(-b.top)} d1\n"
        } else "$width 0 d0\n"
        val id = newId()
        writeStream(id, "", (start + sb).toByteArray(Charsets.ISO_8859_1))
        return Procedure(id, width.toFloat(), bounds, images)
    }

    private fun StringBuilder.appendPath(path: Path, dx: Int, dy: Int) {
        // Font coordinates point down in Skia and up in PDF
        fun point(x: Float, y: Float) = append(num(x + dx)).append(' ').append(num(-y - dy)).append(' ')
        fun point(p: Point?) = point(p!!.x, p.y)
        for (s in path) {
            when (s?.verb) {
                PathVerb.MOVE -> point(s.p0).append("m\n")
                PathVerb.LINE -> point(s.p1).append("l\n")
                // conics do not occur in font outlines; they would be treated like quadratic curves
                PathVerb.QUAD, PathVerb.CONIC -> {
                    val from = s.p0!!
                    val control = s.p1!!
                    val to = s.p2!!
                    point(from.x + 2f / 3 * (control.x - from.x), from.y + 2f / 3 * (control.y - from.y))
                    point(to.x + 2f / 3 * (control.x - to.x), to.y + 2f / 3 * (control.y - to.y))
                    point(to).append("c\n")
                }
                PathVerb.CUBIC -> {
                    point(s.p1)
                    point(s.p2)
                    point(s.p3).append("c\n")
                }
                PathVerb.CLOSE -> append("h\n")
                PathVerb.DONE, null -> Unit
            }
        }
        append("f\n")
    }

    /** Colour glyphs without outlines (emoji) are stored as small pictures. */
    private fun writeGlyphImage(typeface: Typeface?, glyph: Int, dx: Int, dy: Int, sb: StringBuilder): Int? {
        if (typeface == null) return null
        val ids = shortArrayOf(glyph.toShort())
        val px = 128f
        TextShaper.plainFont(typeface, px).use { font ->
            val b = font.getBounds(ids)[0]
            if (b.isEmpty) return null
            val w = ceil(b.width).toInt() + 2
            val h = ceil(b.height).toInt() + 2
            if (w > 1024 || h > 1024) return null
            val bitmap = Bitmap()
            bitmap.allocPixels(ImageInfo(ColorInfo(ColorType.RGBA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB), w, h))
            bitmap.erase(0)
            val blob = TextBlobBuilder().apply { appendRun(font, ids, 0f, 0f, null) }.build() ?: return null
            Canvas(bitmap).drawTextBlob(blob, 1 - b.left, 1 - b.top, Paint().apply { isAntiAlias = true })
            val rgba = bitmap.readPixels() ?: return null
            val rgb = ByteArray(w * h * 3)
            val alpha = ByteArray(w * h)
            var any = false
            for (i in 0 until w * h) {
                val a = rgba[i * 4 + 3].toInt() and 0xFF
                alpha[i] = a.toByte()
                if (a == 0) continue
                any = true
                for (k in 0..2) rgb[i * 3 + k] = minOf(255, (rgba[i * 4 + k].toInt() and 0xFF) * 255 / a).toByte()
            }
            if (!any) return null
            val maskId = newId()
            writeStream(maskId, "/Type/XObject/Subtype/Image/Width $w/Height $h/ColorSpace/DeviceGray/BitsPerComponent 8", alpha)
            val imageId = newId()
            writeStream(
                imageId,
                "/Type/XObject/Subtype/Image/Width $w/Height $h/ColorSpace/DeviceRGB/BitsPerComponent 8/SMask $maskId 0 R",
                rgb,
            )
            val scale = EM / px
            sb.append("q ").append(num(w * scale)).append(" 0 0 ").append(num(h * scale)).append(' ')
                .append(num((b.left - 1) * scale + dx)).append(' ').append(num(-(b.top - 1 + h) * scale - dy))
                .append(" cm /I").append(imageId).append(" Do Q\n")
            return imageId
        }
    }

    // ---- Low level -------------------------------------------------------------------

    private fun newId(): Int {
        offsets.add(-1L)
        return offsets.size
    }

    private fun writeObject(id: Int, body: String) {
        offsets[id - 1] = out.count
        out.ascii("$id 0 obj\n$body\nendobj\n")
    }

    private fun writeStream(id: Int, entries: String, data: ByteArray) {
        val packed = ByteArrayOutputStream(data.size / 3 + 64)
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
        DeflaterOutputStream(packed, deflater).use { it.write(data) }
        deflater.end()
        offsets[id - 1] = out.count
        out.ascii("$id 0 obj\n<<$entries/Filter/FlateDecode/Length ${packed.size()}>>\nstream\n")
        out.write(packed.toByteArray())
        out.ascii("\nendstream\nendobj\n")
    }

    private fun refs(ids: List<Int>) = ids.joinToString(" ") { "$it 0 R" }

    private fun textString(s: String): String =
        s.toByteArray(Charsets.UTF_16BE).joinToString("", "<FEFF", ">") { hex2(it.toInt() and 0xFF) }

    private fun toUnicode(map: List<Pair<String, String>>, bytes: Int): ByteArray {
        val range = if (bytes == 2) "<0000> <FFFF>" else "<00> <FF>"
        val sb = StringBuilder(
            "/CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n" +
                "/CIDSystemInfo <</Registry (Adobe) /Ordering (UCS) /Supplement 0>> def\n" +
                "/CMapName /Adobe-Identity-UCS def\n/CMapType 2 def\n" +
                "1 begincodespacerange\n$range\nendcodespacerange\n",
        )
        map.chunked(100).forEach { part ->
            sb.append(part.size).append(" beginbfchar\n")
            part.forEach { (code, text) ->
                sb.append('<').append(code).append("> <")
                text.toByteArray(Charsets.UTF_16BE).forEach { sb.append(hex2(it.toInt() and 0xFF)) }
                sb.append(">\n")
            }
            sb.append("endbfchar\n")
        }
        sb.append("endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    private class CountingOutput(private val out: OutputStream) {
        var count = 0L
            private set

        fun write(bytes: ByteArray) {
            out.write(bytes)
            count += bytes.size
        }

        fun ascii(s: String) = write(s.toByteArray(Charsets.ISO_8859_1))

        fun flush() = out.flush()
    }

    private companion object {
        /** Units per em of the outline fonts. */
        const val EM = 1000f
        const val HEX = "0123456789ABCDEF"

        fun hex2(v: Int) = "${HEX[(v shr 4) and 15]}${HEX[v and 15]}"
        fun hex4(v: Int) = hex2(v shr 8) + hex2(v)

        /** At most two decimals, always with a point. */
        fun num(v: Float): String {
            val n = (v * 100.0).roundToLong()
            if (n % 100 == 0L) return (n / 100).toString()
            val sign = if (n < 0) "-" else ""
            val a = abs(n)
            val fraction = (a % 100).toInt()
            return if (fraction % 10 == 0) "$sign${a / 100}.${fraction / 10}"
            else "$sign${a / 100}.${if (fraction < 10) "0" else ""}$fraction"
        }
    }
}
