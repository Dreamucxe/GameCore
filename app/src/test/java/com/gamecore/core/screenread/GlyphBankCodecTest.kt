package com.gamecore.core.screenread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bank codec is the boundary between a calibration the user confirmed and the numbers later read
 * out of their game. It has to survive a database round trip without changing a classification, and it
 * has to refuse a damaged row rather than hand the reader a half bank.
 */
class GlyphBankCodecTest {

    @Test
    fun `a bank round-trips and still classifies every digit`() {
        val decoded = GlyphBankCodec.decode(GlyphBankCodec.encode(bank()))
        assertNotNull(decoded)
        assertTrue(!decoded!!.isEmpty)
        for (digit in GlyphBank.CLASSES) {
            val prediction = decoded.classify(vector(digit))
            assertEquals("vector for $digit", digit, prediction.digit)
            assertTrue("margin for $digit", prediction.margin > 0.01f)
        }
    }

    @Test
    fun `encoding caps the templates per digit`() {
        val templates = LinkedHashMap<Char, List<FloatArray>>()
        for (digit in GlyphBank.CLASSES) {
            templates[digit] = List(GlyphBankCodec.MAX_TEMPLATES_PER_DIGIT + 5) { vector(digit) }
        }
        val decoded = GlyphBankCodec.decode(GlyphBankCodec.encode(GlyphBank(templates)))!!
        assertTrue(decoded.templates.values.all { it.size <= GlyphBankCodec.MAX_TEMPLATES_PER_DIGIT })
    }

    @Test
    fun `truncated and foreign blobs are refused`() {
        val bytes = GlyphBankCodec.encode(bank())
        assertNull(GlyphBankCodec.decode(null))
        assertNull(GlyphBankCodec.decode(ByteArray(0)))
        assertNull(GlyphBankCodec.decode(bytes.copyOf(bytes.size - 1)))
        val foreign = bytes.copyOf()
        foreign[0] = 'X'.code.toByte()
        assertNull(GlyphBankCodec.decode(foreign))
    }

    @Test
    fun `an empty bank is refused rather than decoded`() {
        val empty = GlyphBank(GlyphBank.CLASSES.associateWith { emptyList() })
        assertNull(GlyphBankCodec.decode(GlyphBankCodec.encode(empty)))
    }

    /** One template per digit, each a soft version of the digit's own ideal glyph. */
    private fun bank(): GlyphBank {
        val templates = LinkedHashMap<Char, List<FloatArray>>()
        for (digit in GlyphBank.CLASSES) templates[digit] = listOf(vector(digit))
        return GlyphBank(templates)
    }

    /**
     * A 24×24 vector with a bright column whose position is the digit. Every pair is far enough apart
     * that the cosine match is unambiguous even after byte quantisation.
     */
    private fun vector(digit: Char): FloatArray {
        val column = GlyphBank.CLASSES.indexOf(digit) * 2 + 2
        val out = FloatArray(24 * 24)
        for (y in 6..17) {
            for (x in column until column + 2) {
                out[y * 24 + x] = 1f
            }
        }
        var mean = 0f
        for (value in out) mean += value
        mean /= out.size
        var energy = 0f
        for (index in out.indices) {
            out[index] -= mean
            energy += out[index] * out[index]
        }
        val norm = kotlin.math.sqrt(energy)
        for (index in out.indices) out[index] /= norm
        return out
    }

}
