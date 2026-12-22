package com.gamecore.core.screenread

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Connected components of an ink mask, cleaned up enough to look like a row of digits.
 *
 * Three passes, each answering one failure of the raw components:
 *
 *  - [mergeStacked] rejoins pieces a threshold cut apart vertically (a broken `0`, an `8` split at the waist)
 *    without merging neighbours, which are side by side.
 *  - [filter] drops specks below glyph height.
 *  - [splitWide] cuts touching digits at their darkest column, because a run of two digits is one component
 *    and would otherwise be read as one very wide glyph.
 *
 * Units are pixels; rectangles keep the prototype's inclusive right/bottom convention so every coordinate can
 * be checked against the same corpus.
 */
internal object Components {

    data class Component(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val area: Int,
    ) {
        val width: Int get() = right - left + 1
        val height: Int get() = bottom - top + 1
        fun toRect(): CounterRect = CounterRect(left, top, right, bottom)
    }

    fun segment(mask: BooleanArray, width: Int, height: Int): List<Component> =
        splitWide(filter(mergeStacked(boxes(mask, width, height))), mask, width)

    /**
     * The digit components inside [rect], left to right, or null unless there are exactly [count] of them.
     *
     * Calibration and reading share this rule: the user confirmed "188", so a frame whose segmentation finds
     * two or four blobs in that rectangle is a frame the reader does not understand, and nothing is learned or
     * published from it. A stray label glyph inside the rectangle fails the same test, as does a digit cut in
     * half by a threshold.
     */
    fun digitsIn(components: List<Component>, rect: CounterRect, count: Int): List<Component>? {
        val inside = digitsInside(components, rect) ?: return null
        return if (inside.size == count) inside else null
    }

    private fun digitsInside(components: List<Component>, rect: CounterRect): List<Component>? {
        val inside = components
            .filter { purity(it, rect) >= MIN_PURITY }
            .sortedBy { it.left }
        if (inside.isEmpty()) return null
        var shortest = Int.MAX_VALUE
        var tallest = 0
        for (component in inside) {
            shortest = min(shortest, component.height)
            tallest = max(tallest, component.height)
        }
        if (tallest > HEIGHT_RATIO * shortest) return null
        return inside
    }

    /** How much of a component's box lies inside the rectangle; a letter next door scores near zero. */
    private fun purity(component: Component, rect: CounterRect): Double {
        val overlapX = max(0, min(component.right, rect.right) - max(component.left, rect.left) + 1)
        val overlapY = max(0, min(component.bottom, rect.bottom) - max(component.top, rect.top) + 1)
        val area = component.width * component.height
        return if (area == 0) 0.0 else (overlapX * overlapY).toDouble() / area
    }

    /** Two-pass connected components with union-find, 8-connected. Returns boxes in first-pixel order. */
    private fun boxes(mask: BooleanArray, width: Int, height: Int): List<Component> {
        val labels = IntArray(mask.size)
        val parent = IntArray(mask.size + 1) { it }
        var next = 1

        fun find(start: Int): Int {
            var node = start
            while (parent[node] != node) {
                parent[node] = parent[parent[node]]
                node = parent[node]
            }
            return node
        }

        fun union(a: Int, b: Int) {
            val rootA = find(a)
            val rootB = find(b)
            if (rootA != rootB) parent[rootB] = rootA
        }

        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (!mask[row + x]) continue
                val left = if (x > 0) labels[row + x - 1] else 0
                val upLeft = if (y > 0 && x > 0) labels[row - width + x - 1] else 0
                val up = if (y > 0) labels[row - width + x] else 0
                val upRight = if (y > 0 && x + 1 < width) labels[row - width + x + 1] else 0

                var best = 0
                for (candidate in intArrayOf(left, upLeft, up, upRight)) {
                    if (candidate != 0 && (best == 0 || candidate < best)) best = candidate
                }
                if (best == 0) {
                    labels[row + x] = next
                    parent[next] = next
                    next++
                } else {
                    labels[row + x] = best
                    for (candidate in intArrayOf(left, upLeft, up, upRight)) {
                        if (candidate != 0) union(best, candidate)
                    }
                }
            }
        }

        val merged = LinkedHashMap<Int, Component>()
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val label = labels[row + x]
                if (label == 0) continue
                val root = find(label)
                val existing = merged[root]
                merged[root] = if (existing == null) {
                    Component(x, y, x, y, 1)
                } else {
                    Component(
                        left = min(existing.left, x),
                        top = min(existing.top, y),
                        right = max(existing.right, x),
                        bottom = max(existing.bottom, y),
                        area = existing.area + 1,
                    )
                }
            }
        }
        return merged.values.toList()
    }

    /** Rejoins components stacked in the same columns (i-dot, colon dots, a waist cut by a threshold). */
    private fun mergeStacked(boxes: List<Component>): List<Component> {
        val sorted = boxes.sortedWith(compareBy({ it.left }, { it.top }))
        val out = ArrayList<Component>(sorted.size)
        for (box in sorted) {
            var merged = false
            for (index in out.indices) {
                val other = out[index]
                val overlap = max(0, min(other.right, box.right) - max(other.left, box.left) + 1)
                val smaller = min(other.width, box.width)
                if (smaller <= 0) continue
                val gap = max(other.top, box.top) - min(other.bottom, box.bottom) - 1
                if (overlap.toDouble() / smaller >= MIN_OVERLAP && gap <= MAX_GAP) {
                    out[index] = Component(
                        left = min(other.left, box.left),
                        top = min(other.top, box.top),
                        right = max(other.right, box.right),
                        bottom = max(other.bottom, box.bottom),
                        area = other.area + box.area,
                    )
                    merged = true
                    break
                }
            }
            if (!merged) out += box
        }
        return out
    }

    private fun filter(boxes: List<Component>): List<Component> =
        boxes.filter { it.height >= MIN_HEIGHT && it.area >= MIN_AREA }

    /**
     * Splits a component wider than ~1.45x its height at interior minima of the column ink profile.
     *
     * Touching digits are the common case on a compressed HUD: `1` and `0` join at a blurred edge and arrive
     * as one box. The cut goes where the column is emptiest, which is the joint, not the middle of a stroke.
     */
    private fun splitWide(boxes: List<Component>, mask: BooleanArray, width: Int): List<Component> {
        val out = ArrayList<Component>(boxes.size + 4)
        for (box in boxes) {
            val w = box.width
            val h = box.height
            if (w <= WIDE_RATIO * h || w < MIN_SPLIT_WIDTH) {
                out += box
                continue
            }
            val count = max(2, (w / (0.7 * h)).roundToInt())
            val slack = max(2, w / (3 * count))
            val cuts = ArrayList<Int>(count - 1)
            for (k in 1 until count) {
                val target = box.left + (w.toDouble() * k / count).roundToInt()
                val low = max(box.left + 2, target - slack)
                val high = min(box.right - 2, target + slack)
                var cut = target
                if (low <= high) {
                    var bestInk = Int.MAX_VALUE
                    for (x in low..high) {
                        var ink = 0
                        for (y in box.top..box.bottom) {
                            if (mask[y * width + x]) ink++
                        }
                        if (ink < bestInk) {
                            bestInk = ink
                            cut = x
                        }
                    }
                }
                cuts += cut
            }
            val edges = buildList {
                add(box.left)
                addAll(cuts.distinct().sorted())
                add(box.right)
            }
            for (index in 0 until edges.size - 1) {
                val from = edges[index]
                val to = edges[index + 1]
                if (to > from) out += Component(from, box.top, to, box.bottom, box.area)
            }
        }
        return out
    }

    private const val MIN_PURITY = 0.60
    private const val HEIGHT_RATIO = 2.2
    private const val MIN_OVERLAP = 0.45
    private const val MAX_GAP = 3
    private const val MIN_HEIGHT = 3
    private const val MIN_AREA = 2
    private const val WIDE_RATIO = 1.45
    private const val MIN_SPLIT_WIDTH = 8
}
