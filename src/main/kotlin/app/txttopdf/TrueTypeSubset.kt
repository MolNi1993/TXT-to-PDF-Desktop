package app.txttopdf

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * Reduces a TrueType font to the glyphs that are really used. Glyph numbers stay the same,
 * the data of unused glyphs is left out.
 */
class TrueTypeSubset(private val font: ByteArray) {
    private class Table(val offset: Int, val length: Int)

    private val data: ByteBuffer = ByteBuffer.wrap(font)
    private val tables = HashMap<String, Table>()

    init {
        for (i in 0 until data.getShort(4)) {
            val entry = 12 + i * 16
            tables[String(font, entry, 4, Charsets.ISO_8859_1)] = Table(data.getInt(entry + 8), data.getInt(entry + 12))
        }
    }

    private fun table(tag: String): Table = tables[tag] ?: error("Font table $tag is missing")

    val unitsPerEm: Int get() = u16(table("head").offset + 18)
    val bounds: List<Int> get() = (0..3).map { data.getShort(table("head").offset + 36 + it * 2).toInt() }
    val ascent: Int get() = data.getShort(table("hhea").offset + 4).toInt()
    val descent: Int get() = data.getShort(table("hhea").offset + 6).toInt()

    fun subset(glyphs: Collection<Int>): ByteArray {
        val count = u16(table("maxp").offset + 4)
        val longLoca = u16(table("head").offset + 50) == 1
        val loca = table("loca").offset
        val glyf = table("glyf").offset
        fun location(g: Int) = if (longLoca) data.getInt(loca + g * 4) else u16(loca + g * 2) * 2

        // glyph 0 and the parts of composite glyphs are needed as well
        val used = sortedSetOf(0)
        val queue = ArrayDeque(glyphs + 0)
        val visited = HashSet<Int>()
        while (queue.isNotEmpty()) {
            val g = queue.removeFirst()
            if (g !in 0 until count || !visited.add(g)) continue
            used.add(g)
            val start = location(g)
            if (location(g + 1) > start && data.getShort(glyf + start) < 0) queue.addAll(components(glyf + start))
        }

        val newGlyf = ByteArrayOutputStream()
        val newLoca = ByteBuffer.allocate((count + 1) * 4)
        for (g in 0 until count) {
            newLoca.putInt(newGlyf.size())
            if (g in used) {
                newGlyf.write(font, glyf + location(g), location(g + 1) - location(g))
                while (newGlyf.size() % 4 != 0) newGlyf.write(0)
            }
        }
        newLoca.putInt(newGlyf.size())

        val head = copy("head")
        ByteBuffer.wrap(head).putInt(8, 0).putShort(50, 1) // checksum adjustment, long loca format
        val parts = sortedMapOf("head" to head, "glyf" to newGlyf.toByteArray(), "loca" to newLoca.array())
        for (tag in listOf("hhea", "maxp", "hmtx", "cvt ", "fpgm", "prep")) if (tag in tables) parts[tag] = copy(tag)
        return assemble(parts)
    }

    private fun components(glyph: Int): List<Int> {
        val result = ArrayList<Int>()
        var p = glyph + 10
        while (true) {
            val flags = u16(p)
            result.add(u16(p + 2))
            p += 4 + if (flags and 0x0001 != 0) 4 else 2
            p += when {
                flags and 0x0008 != 0 -> 2
                flags and 0x0040 != 0 -> 4
                flags and 0x0080 != 0 -> 8
                else -> 0
            }
            if (flags and 0x0020 == 0) return result
        }
    }

    private fun assemble(parts: Map<String, ByteArray>): ByteArray {
        val headerSize = 12 + parts.size * 16
        val total = headerSize + parts.values.sumOf { (it.size + 3) / 4 * 4 }
        val out = ByteBuffer.allocate(total)
        val log = 31 - Integer.numberOfLeadingZeros(parts.size)
        out.putInt(0x00010000).putShort(parts.size.toShort())
            .putShort((16 shl log).toShort()).putShort(log.toShort()).putShort(((parts.size - (1 shl log)) * 16).toShort())
        var offset = headerSize
        var headOffset = 0
        for ((tag, bytes) in parts) {
            if (tag == "head") headOffset = offset
            out.put(tag.toByteArray(Charsets.ISO_8859_1)).putInt(checksum(bytes)).putInt(offset).putInt(bytes.size)
            System.arraycopy(bytes, 0, out.array(), offset, bytes.size)
            offset += (bytes.size + 3) / 4 * 4
        }
        out.putInt(headOffset + 8, 0xB1B0AFBA.toInt() - checksum(out.array()))
        return out.array()
    }

    private fun checksum(bytes: ByteArray): Int {
        var sum = 0
        for (i in bytes.indices) sum += (bytes[i].toInt() and 0xFF) shl (24 - (i % 4) * 8)
        return sum
    }

    private fun copy(tag: String): ByteArray = table(tag).let { font.copyOfRange(it.offset, it.offset + it.length) }

    private fun u16(offset: Int): Int = data.getShort(offset).toInt() and 0xFFFF
}
