package com.gamecore.ui.threedstats

import com.gamecore.core.model.CoreFrequency

/** Which tier a core belongs to, decided only from the maximum clock the kernel reports. */
enum class CoreTier {
    /** The fastest cluster on the device. Drawn largest, with the deepest bevel. */
    PRIME,

    /** A middle cluster, when the device has three. */
    PERF,

    /** The slowest cluster. Drawn smallest and thinnest. */
    ECO,

    /** No usable clock data: every core gets the same tile, and no tier is claimed. */
    UNIFORM,
}

/** One detected cluster: its tier, the logical core indices in it, and the clock that defined it. */
data class CoreCluster(
    val tier: CoreTier,
    val cores: List<Int>,
    val maxKHz: Long,
)

/**
 * The core arrangement the CPU module draws.
 *
 * [isUniform] is true when the kernel did not report a usable maximum clock for every core, or when
 * every core reports the same one. In that case the screen draws equal tiles instead of inventing a
 * hierarchy: a device whose `cpuinfo_max_freq` is unreadable is not evidence that all cores are equal,
 * and it is equally not evidence that any of them is faster.
 */
data class CoreLayout(
    val clusters: List<CoreCluster>,
    val isUniform: Boolean,
) {
    fun tierOf(coreIndex: Int): CoreTier =
        clusters.firstOrNull { coreIndex in it.cores }?.tier ?: CoreTier.UNIFORM
}

/**
 * Groups logical cores into at most three clusters by their maximum frequency.
 *
 * The grouping is deliberately pure Kotlin: it takes [CoreFrequency] values that have already been
 * read and never touches a file, a shell or an Android API. That is what lets the 4+4, 1+3+4, 2+6,
 * 2+2+4, 12-core and unreadable-clock cases be unit tests rather than things to try on a phone.
 *
 * Clock values within [SAME_CLUSTER_TOLERANCE] of the fastest member are treated as the same cluster.
 * Vendors occasionally publish 2_803_200 kHz on one core and 2_803_000 kHz on another in the same
 * physical cluster; an exact comparison would split it into two tiers and draw a hierarchy that does
 * not exist.
 */
object CoreClusterResolver {

    /** At most prime / performance / efficiency. More than three tiers is not a phone layout. */
    const val MAX_CLUSTERS = 3

    /** A clock within 5% of the cluster's fastest member belongs to that cluster. */
    const val SAME_CLUSTER_TOLERANCE = 0.95f

    fun resolve(coreCount: Int, frequencies: List<CoreFrequency>): CoreLayout {
        val count = coreCount.coerceAtLeast(0)
        if (count == 0) return CoreLayout(emptyList(), isUniform = true)

        val all = (0 until count).toList()
        val maxByCore = frequencies
            .filter { it.coreIndex in 0 until count }
            .associate { it.coreIndex to it.maxKHz }

        // Every core must have a readable maximum. A partial reading is not a licence to rank the
        // cores that happened to answer above the ones that did not.
        if (all.any { (maxByCore[it] ?: 0L) <= 0L }) return uniform(all)

        val sorted = all.sortedByDescending { maxByCore.getValue(it) }
        val groups = mutableListOf<MutableList<Int>>()
        for (core in sorted) {
            val max = maxByCore.getValue(core)
            val current = groups.lastOrNull()
            val currentMax = current?.firstOrNull()?.let { maxByCore.getValue(it) } ?: 0L
            if (current == null || max >= currentMax * SAME_CLUSTER_TOLERANCE) {
                if (current == null) groups.add(mutableListOf(core)) else current.add(core)
            } else {
                groups.add(mutableListOf(core))
            }
        }

        if (groups.size <= 1) return uniform(all)

        // Fold anything past the third group into the efficiency bucket. The user still sees every
        // core, grouped by the clocks the kernel actually reported.
        val folded = if (groups.size > MAX_CLUSTERS) {
            groups.take(MAX_CLUSTERS - 1) + listOf(groups.drop(MAX_CLUSTERS - 1).flatten().toMutableList())
        } else {
            groups
        }

        val tiers = when (folded.size) {
            2 -> listOf(CoreTier.PRIME, CoreTier.ECO)
            else -> listOf(CoreTier.PRIME, CoreTier.PERF, CoreTier.ECO)
        }

        val clusters = folded.mapIndexed { index, cores ->
            CoreCluster(
                tier = tiers[index],
                cores = cores.sorted(),
                maxKHz = cores.maxOf { maxByCore.getValue(it) },
            )
        }
        return CoreLayout(clusters, isUniform = false)
    }

    private fun uniform(cores: List<Int>) = CoreLayout(
        clusters = listOf(CoreCluster(CoreTier.UNIFORM, cores, 0L)),
        isUniform = true,
    )
}
