package com.gamecore.core.screenread

import java.nio.ByteBuffer

/**
 * Stores one game's learned glyphs as bytes in the encrypted database.
 *
 * A bank is 10 digits × up to [MAX_TEMPLATES_PER_DIGIT] templates × 24×24 floats. Kept as floats that
 * would be about 100 KB per game; the vectors are already zero-mean and unit-length, so a signed byte
 * per cell at a fixed scale loses almost nothing — the classifier only compares cosines — and brings one
 * game's bank down to tens of kilobytes. No frames and no pixels are stored, only the normalised shapes.
 *
 * The format is deliberately small and versioned:
 *
 * ```
 * "SRB1" | templateCount(10 × u8) | each digit's templates, in class order
 * ```
 *
 * Each template is 576 signed bytes, row-major. A malformed, truncated or future-version blob decodes to
 * null rather than to a partly filled bank: a bank missing a digit would classify that digit as whatever
 * else it resembled, which is the confident-wrong failure the self-check exists to prevent.
 */
object GlyphBankCodec {

    private val MAGIC = byteArrayOf('S'.code.toByte(), 'R'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())

    /** Caps the stored bank regardless of how many calibration frames happened to pass the self-check. */
    const val MAX_TEMPLATES_PER_DIGIT = 24

    private const val GRID = GlyphNormalizer.GRID
    private const val CELLS = GRID * GRID

    /**
     * One byte covers roughly ±0.5 of a normalised vector. Glyph vectors are zero-mean and unit-length,
     * so their individual cells are small; the wider range leaves headroom for a sparse glyph without
     * clamping the very cells that distinguish it.
     */
    private const val SCALE = 256f

    fun encode(bank: GlyphBank): ByteArray {
        val counts = IntArray(GlyphBank.CLASSES.length) { digit ->
            bank.templates[GlyphBank.CLASSES[digit]].orEmpty().size.coerceAtMost(MAX_TEMPLATES_PER_DIGIT)
        }
        val size = MAGIC.size + counts.size + counts.sum() * CELLS
        val out = ByteBuffer.allocate(size)
        out.put(MAGIC)
        counts.forEach { out.put(it.toByte()) }
        for (digit in GlyphBank.CLASSES) {
            val templates = bank.templates[digit].orEmpty().take(MAX_TEMPLATES_PER_DIGIT)
            for (template in templates) {
                for (cell in 0 until CELLS) {
                    val quantised = (template.getOrElse(cell) { 0f } * SCALE)
                        .toInt()
                        .coerceIn(-127, 127)
                    out.put(quantised.toByte())
                }
            }
        }
        return out.array()
    }

    fun decode(bytes: ByteArray?): GlyphBank? {
        if (bytes == null || bytes.size < MAGIC.size + GlyphBank.CLASSES.length) return null
        val buffer = ByteBuffer.wrap(bytes)
        val magic = ByteArray(MAGIC.size)
        buffer.get(magic)
        if (!magic.contentEquals(MAGIC)) return null
        val counts = IntArray(GlyphBank.CLASSES.length) {
            val count = buffer.get().toInt() and 0xFF
            if (count > MAX_TEMPLATES_PER_DIGIT) return null
            count
        }
        val expected = MAGIC.size + counts.size + counts.sum() * CELLS
        if (bytes.size != expected) return null
        val templates = LinkedHashMap<Char, List<FloatArray>>()
        for ((index, digit) in GlyphBank.CLASSES.withIndex()) {
            val list = ArrayList<FloatArray>(counts[index])
            repeat(counts[index]) {
                val vector = FloatArray(CELLS)
                for (cell in 0 until CELLS) {
                    vector[cell] = buffer.get() / SCALE
                }
                list += vector
            }
            templates[digit] = list
        }
        val bank = GlyphBank(templates)
        return if (bank.isEmpty) null else bank
    }
}
