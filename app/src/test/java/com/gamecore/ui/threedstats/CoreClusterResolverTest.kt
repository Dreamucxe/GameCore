package com.gamecore.ui.threedstats

import com.gamecore.core.model.CoreFrequency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cluster detection across the core layouts the brief names, plus the cases where the kernel will
 * not tell us enough to rank anything.
 *
 * The resolver is pure Kotlin on purpose: these are the tests that make 4+4, 1+3+4, 2+6, 2+2+4 and a
 * twelve-core phone something other than a device farm.
 */
class CoreClusterResolverTest {

    private fun frequencies(vararg maxKHz: Long, offline: Set<Int> = emptySet()): List<CoreFrequency> =
        maxKHz.mapIndexed { index, max ->
            CoreFrequency(
                coreIndex = index,
                currentKHz = max / 2,
                minKHz = 300_000L,
                maxKHz = max,
                isOnline = index !in offline,
            )
        }

    @Test
    fun `four plus four becomes prime and efficiency`() {
        val layout = CoreClusterResolver.resolve(
            coreCount = 8,
            frequencies = frequencies(
                1_800_000L, 1_800_000L, 1_800_000L, 1_800_000L,
                2_800_000L, 2_800_000L, 2_800_000L, 2_800_000L,
            ),
        )
        assertFalse(layout.isUniform)
        assertEquals(listOf(4, 4), layout.clusters.map { it.cores.size })
        assertEquals(listOf(CoreTier.PRIME, CoreTier.ECO), layout.clusters.map { it.tier })
        assertEquals(listOf(4, 5, 6, 7), layout.clusters.first().cores)
        assertEquals(CoreTier.PRIME, layout.tierOf(6))
        assertEquals(CoreTier.ECO, layout.tierOf(1))
    }

    @Test
    fun `one plus three plus four becomes three clusters`() {
        val layout = CoreClusterResolver.resolve(
            coreCount = 8,
            frequencies = frequencies(
                1_800_000L, 1_800_000L, 1_800_000L, 1_800_000L,
                2_400_000L, 2_400_000L, 2_400_000L,
                2_800_000L,
            ),
        )
        assertEquals(listOf(1, 3, 4), layout.clusters.map { it.cores.size })
        assertEquals(listOf(CoreTier.PRIME, CoreTier.PERF, CoreTier.ECO), layout.clusters.map { it.tier })
    }

    @Test
    fun `two plus six is two clusters`() {
        val layout = CoreClusterResolver.resolve(
            coreCount = 8,
            frequencies = frequencies(
                1_800_000L, 1_800_000L, 1_800_000L, 1_800_000L,
                1_800_000L, 1_800_000L,
                2_600_000L, 2_600_000L,
            ),
        )
        assertEquals(listOf(2, 6), layout.clusters.map { it.cores.size })
    }

    @Test
    fun `two plus two plus four keeps every core in three tiers`() {
        val layout = CoreClusterResolver.resolve(
            coreCount = 8,
            frequencies = frequencies(
                1_800_000L, 1_800_000L, 1_800_000L, 1_800_000L,
                2_200_000L, 2_200_000L,
                2_900_000L, 2_900_000L,
            ),
        )
        assertEquals(listOf(2, 2, 4), layout.clusters.map { it.cores.size })
        assertEquals(listOf(CoreTier.PRIME, CoreTier.PERF, CoreTier.ECO), layout.clusters.map { it.tier })
    }

    @Test
    fun `twelve cores fold into at most three clusters without dropping a core`() {
        val layout = CoreClusterResolver.resolve(
            coreCount = 12,
            frequencies = frequencies(
                1_700_000L, 1_700_000L, 1_700_000L, 1_700_000L,
                2_000_000L, 2_000_000L, 2_000_000L, 2_000_000L,
                2_400_000L, 2_400_000L,
                2_900_000L, 2_900_000L,
            ),
        )
        assertEquals(3, layout.clusters.size)
        assertEquals(12, layout.clusters.sumOf { it.cores.size })
        assertEquals(12, layout.clusters.flatMap { it.cores }.distinct().size)
    }

    @Test
    fun `equal maximum clocks are uniform rather than a fake hierarchy`() {
        val layout = CoreClusterResolver.resolve(
            coreCount = 8,
            frequencies = frequencies(
                2_000_000L, 2_000_000L, 2_000_000L, 2_000_000L,
                2_000_000L, 2_000_000L, 2_000_000L, 2_000_000L,
            ),
        )
        assertTrue(layout.isUniform)
        assertEquals(1, layout.clusters.size)
        assertEquals(CoreTier.UNIFORM, layout.tierOf(0))
        assertEquals((0 until 8).toList(), layout.clusters.single().cores)
    }

    @Test
    fun `a missing maximum clock makes the whole layout uniform`() {
        val partial = frequencies(
            1_800_000L, 1_800_000L, 2_800_000L, 2_800_000L,
            2_800_000L, 2_800_000L, 2_800_000L, 2_800_000L,
        ).filterNot { it.coreIndex == 5 }
        val layout = CoreClusterResolver.resolve(coreCount = 8, frequencies = partial)
        assertTrue(layout.isUniform)
        assertEquals((0 until 8).toList(), layout.clusters.single().cores)
    }

    @Test
    fun `a core with no frequency at all is still drawn`() {
        val layout = CoreClusterResolver.resolve(coreCount = 8, frequencies = emptyList())
        assertTrue(layout.isUniform)
        assertEquals(8, layout.clusters.single().cores.size)
    }

    @Test
    fun `clock values within five percent stay in one cluster`() {
        val layout = CoreClusterResolver.resolve(
            coreCount = 8,
            frequencies = frequencies(
                1_800_000L, 1_800_000L, 1_800_000L, 1_800_000L,
                2_800_000L, 2_803_000L, 2_801_000L, 2_799_000L,
            ),
        )
        assertFalse(layout.isUniform)
        assertEquals(listOf(4, 4), layout.clusters.map { it.cores.size })
    }

    @Test
    fun `offline cores keep their cluster and their place`() {
        val layout = CoreClusterResolver.resolve(
            coreCount = 8,
            frequencies = frequencies(
                1_800_000L, 1_800_000L, 1_800_000L, 1_800_000L,
                2_800_000L, 2_800_000L, 2_800_000L, 2_800_000L,
                offline = setOf(6, 7),
            ),
        )
        assertEquals(listOf(4, 4), layout.clusters.map { it.cores.size })
        assertTrue(layout.clusters.first().cores.containsAll(listOf(4, 5, 6, 7)))
    }

    @Test
    fun `frequency entries outside the reported core count are ignored`() {
        val layout = CoreClusterResolver.resolve(
            coreCount = 4,
            frequencies = frequencies(2_800_000L, 2_800_000L, 1_800_000L, 1_800_000L) +
                CoreFrequency(99, 1L, 1L, 3_000_000L, true),
        )
        assertEquals(4, layout.clusters.sumOf { it.cores.size })
        assertTrue(layout.clusters.none { 99 in it.cores })
    }

    @Test
    fun `every core count from two to twelve keeps every core`() {
        listOf(2, 4, 6, 8, 10, 12).forEach { count ->
            val layout = CoreClusterResolver.resolve(
                coreCount = count,
                frequencies = frequencies(*LongArray(count) { 2_000_000L }),
            )
            assertEquals("core count $count", count, layout.clusters.sumOf { it.cores.size })
            assertEquals(
                "core indices $count",
                (0 until count).toList(),
                layout.clusters.flatMap { it.cores }.sorted(),
            )
        }
    }

    @Test
    fun `zero cores is an empty uniform layout`() {
        val layout = CoreClusterResolver.resolve(coreCount = 0, frequencies = emptyList())
        assertTrue(layout.isUniform)
        assertTrue(layout.clusters.isEmpty())
        assertEquals(CoreTier.UNIFORM, layout.tierOf(0))
    }
}
