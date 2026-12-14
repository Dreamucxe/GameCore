package com.gamecore.data.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The id-to-directory map is a startup optimisation with the same one correctness rule as the digest
 * cache: it answers only for the exact APK that produced it. A wrong answer cannot do more than fail
 * to find a plugin — the manifest read through it is still decoded and its id checked — but a stale
 * entry would still cost a wasted read, and a map from another build would point at directories that
 * are no longer there. These tests pin the stamp rule and the damaged-file behaviour.
 */
class BundledPluginLocationCacheTest {

    private val stamp = BundledPluginLocationCache.Stamp(versionCode = 82, apkMillis = 1_700_000_000_000L)

    @Test
    fun `round trip keeps every location`() {
        val locations = linkedMapOf(
            "com.dreamucxe.gamecore.abyssal" to "abyssal",
            "com.dreamucxe.gamecore.aic.art100026" to "aic-100026-studies-of-pierre-renoir-his-mother",
        )

        val parsed = BundledPluginLocationCache.parse(
            BundledPluginLocationCache.format(stamp, locations),
            stamp,
        )

        assertEquals(locations, parsed)
    }

    @Test
    fun `a different version code is a miss`() {
        val text = BundledPluginLocationCache.format(stamp, mapOf("a" to "dir"))

        assertTrue(BundledPluginLocationCache.parse(text, stamp.copy(versionCode = 83)).isEmpty())
    }

    @Test
    fun `a different APK date is a miss`() {
        val text = BundledPluginLocationCache.format(stamp, mapOf("a" to "dir"))

        assertTrue(
            BundledPluginLocationCache.parse(text, stamp.copy(apkMillis = stamp.apkMillis + 1)).isEmpty(),
        )
    }

    @Test
    fun `a missing or damaged header is a miss`() {
        val text = BundledPluginLocationCache.format(stamp, mapOf("a" to "dir"))

        assertTrue(BundledPluginLocationCache.parse("", stamp).isEmpty())
        assertTrue(BundledPluginLocationCache.parse("not the cache\n$text", stamp).isEmpty())
    }

    @Test
    fun `damaged entries are ignored without losing the good ones`() {
        val text = buildString {
            append(BundledPluginLocationCache.format(stamp, mapOf("alpha" to "alpha-dir")))
            append("no-separator\n")
            append("\tmissing-id\n")
            append("missing-directory\t\n")
            // A directory that is not one path segment could not be an asset directory.
            append("nested\tone/two\n")
            append("parent\t..\n")
            append("good-again\tgood-dir\n")
        }

        val parsed = BundledPluginLocationCache.parse(text, stamp)

        assertEquals(mapOf("alpha" to "alpha-dir", "good-again" to "good-dir"), parsed)
    }

    @Test
    fun `format is sorted and ends with a newline`() {
        val text = BundledPluginLocationCache.format(stamp, mapOf("zulu" to "z", "alpha" to "a"))

        val lines = text.lines()
        assertEquals(4, lines.size)
        assertTrue(lines[0].startsWith("gamecore.plugin-locations.v1\t"))
        assertTrue(lines[1].startsWith("alpha\t"))
        assertTrue(lines[2].startsWith("zulu\t"))
        assertEquals("", lines[3])
    }
}
