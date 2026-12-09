package com.gamecore.data.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The digest cache is a startup optimisation with one correctness rule: it may answer only for the
 * exact APK that produced it. These tests cover that rule and the damaged-file cases, because a cache
 * that answered wrongly would give two different builds the same plugin identity.
 */
class BundledPluginDigestCacheTest {

    private val stamp = BundledPluginDigestCache.Stamp(versionCode = 81, apkMillis = 1_700_000_000_000L)
    private val alpha = "0123456789abcdef".repeat(4)
    private val beta = "fedcba9876543210".repeat(4)

    @Test
    fun `round trip keeps every valid digest`() {
        val escaped = linkedMapOf("alpha" to alpha, "beta" to beta)

        val parsed = BundledPluginDigestCache.parse(
            BundledPluginDigestCache.format(stamp, escaped),
            stamp,
        )

        assertEquals(escaped, parsed)
    }

    @Test
    fun `a different version code is a miss`() {
        val text = BundledPluginDigestCache.format(stamp, mapOf("alpha" to alpha))

        assertTrue(
            BundledPluginDigestCache.parse(text, stamp.copy(versionCode = 82)).isEmpty(),
        )
    }

    @Test
    fun `a different APK date is a miss`() {
        val text = BundledPluginDigestCache.format(stamp, mapOf("alpha" to alpha))

        assertTrue(
            BundledPluginDigestCache.parse(text, stamp.copy(apkMillis = stamp.apkMillis + 1)).isEmpty(),
        )
    }

    @Test
    fun `a missing or damaged header is a miss`() {
        val text = BundledPluginDigestCache.format(stamp, mapOf("alpha" to alpha))

        assertTrue(BundledPluginDigestCache.parse("", stamp).isEmpty())
        assertTrue(BundledPluginDigestCache.parse("not the cache\n$text", stamp).isEmpty())
        assertTrue(BundledPluginDigestCache.parse(text.replace("v1", "v2"), stamp).isEmpty())
    }

    @Test
    fun `damaged entries are ignored without losing the good ones`() {
        val text = buildString {
            append(BundledPluginDigestCache.format(stamp, mapOf("alpha" to alpha)))
            append("no-separator\n")
            append("bad-digest\t${"a".repeat(63)}\n")
            append("uppercase\t${alpha.uppercase()}\n")
            append("empty-directory\t\t$alpha\n")
            append("good-again\t$beta\n")
        }

        val parsed = BundledPluginDigestCache.parse(text, stamp)

        assertEquals(mapOf("alpha" to alpha, "good-again" to beta), parsed)
    }

    @Test
    fun `format is sorted and ends with a newline`() {
        val text = BundledPluginDigestCache.format(stamp, mapOf("zulu" to beta, "alpha" to alpha))

        val lines = text.lines()
        assertEquals(4, lines.size)
        assertTrue(lines[0].startsWith("gamecore.plugin-digests.v1\t"))
        assertTrue(lines[1].startsWith("alpha\t"))
        assertTrue(lines[2].startsWith("zulu\t"))
        assertEquals("", lines[3])
    }
}
