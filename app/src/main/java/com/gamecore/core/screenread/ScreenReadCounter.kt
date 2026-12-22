package com.gamecore.core.screenread

import java.util.EnumMap

/** Why calibration refused a game. Both are honest outcomes, shown to the user as "try again", never a guess. */
enum class RefusalReason {
    /** Too few frames had a segmentation matching the confirmed digit counts. */
    NOT_ENOUGH_FRAMES,

    /** The learned glyphs could not reproduce the values the user confirmed on held-back frames. */
    SELF_CHECK_FAILED,
}

sealed interface CalibrationResult {
    data class Learned(val bank: GlyphBank, val framesUsed: Int, val framesSeen: Int) : CalibrationResult

    data class Refused(
        val reason: RefusalReason,
        val framesUsed: Int,
        val framesSeen: Int,
    ) : CalibrationResult
}

/**
 * Reads the FPS and ping out of a calibrated pair of rectangles.
 *
 * Calibration is a two-fold self-check, not just template collection. The frames the user provided are split
 * in half: glyphs learned from one half must reproduce the confirmed values on the other half, by majority,
 * for both numbers. A bank that fails is refused. This is the guard behind "a wrong number is worse than no
 * number" — without it, a contaminated template (the `105`/`155` failure in development) reads confidently
 * wrong on every frame, and a temporal vote only makes it unanimous.
 *
 * Reading a frame tries every binarisation and keeps the one whose digit margins are highest. A candidate
 * that cannot find exactly the confirmed number of glyphs in a rectangle is discarded, so a frame with a
 * missing, merged or shattered digit contributes nothing rather than a different number. Letting the digit
 * count vary at read time was measured and rejected: on a damaged `9` the raw thresholds cut the glyph into
 * two tall fragments and the reader confidently published `99`, the one outcome this feature must not have.
 * A value that crosses a power of ten therefore goes unavailable until the user recalibrates, which is an
 * honest "cannot read" rather than a guess.
 */
class ScreenReadCounter internal constructor(
    private val setup: CounterSetup,
    private val bank: GlyphBank,
) {

    /** Reads both numbers, or an empty map when this frame cannot be read. */
    fun read(frame: GrayImage): Map<CounterKind, String> = readWith(frame, setup, bank) ?: emptyMap()

    companion object {
        /** Four usable frames is the floor for the two-fold check; below it there is nothing to hold back. */
        const val MIN_CALIBRATION_FRAMES = 4

        /** Total digit margin below which a frame is left unread; matches the prototype's `best_score = -1`. */
        private const val MIN_READ_SCORE = -1.0

        /**
         * Learns a game's glyphs from captured calibration frames.
         *
         * [frames] is the short capture the user makes after drawing the rectangles and confirming the two
         * values. Twenty frames is the measured sweet spot (2-4 s at 5-10 Hz); fewer clean frames make the
         * self-check reject good games for lack of evidence.
         */
        fun calibrate(frames: List<GrayImage>, setup: CounterSetup): CalibrationResult {
            val usable = ArrayList<Pair<GrayImage, List<List<GlyphSample>>>>()
            for (frame in frames) {
                val collected = collect(frame, setup)
                if (collected.isNotEmpty()) usable += frame to collected
            }
            if (usable.size < MIN_CALIBRATION_FRAMES) {
                return CalibrationResult.Refused(RefusalReason.NOT_ENOUGH_FRAMES, usable.size, frames.size)
            }

            val half = usable.size / 2
            for (fold in 0..1) {
                val train = if (fold == 0) usable.subList(0, half) else usable.subList(half, usable.size)
                val test = if (fold == 0) usable.subList(half, usable.size) else usable.subList(0, half)
                val bank = bankOf(train)
                val reads = EnumMap<CounterKind, MutableList<String>>(CounterKind::class.java)
                for ((frame, _) in test) {
                    val read = readWith(frame, setup, bank) ?: continue
                    for ((kind, value) in read) reads.getOrPut(kind) { ArrayList() } += value
                }
                for (kind in CounterKind.values()) {
                    val expected = setup.expected(kind)
                    val sequence = reads[kind].orEmpty()
                    if (majority(sequence, expected.length) != expected) {
                        return CalibrationResult.Refused(
                            RefusalReason.SELF_CHECK_FAILED,
                            usable.size,
                            frames.size,
                        )
                    }
                }
            }

            return CalibrationResult.Learned(bankOf(usable), usable.size, frames.size)
        }

        private fun collect(frame: GrayImage, setup: CounterSetup): List<List<GlyphSample>> {
            val out = ArrayList<List<GlyphSample>>()
            for (candidate in Binarizer.candidates(frame)) {
                val components = Components.segment(candidate.ink, frame.width, frame.height)
                val samples = collectCandidate(frame, components, setup) ?: continue
                out += samples
            }
            return out
        }

        /**
         * Templates from one binarisation, or null unless every rectangle holds exactly its confirmed digits.
         *
         * Every passing binarisation contributes, not just the best one: a game whose glyphs are clean under
         * two different cuts teaches templates for both, and the reading stage then has a style to match
         * whichever cut wins on a later frame.
         */
        private fun collectCandidate(
            frame: GrayImage,
            components: List<Components.Component>,
            setup: CounterSetup,
        ): List<GlyphSample>? {
            val samples = ArrayList<GlyphSample>()
            for (kind in CounterKind.values()) {
                val expected = setup.expected(kind)
                val digits = Components.digitsIn(components, setup.rect(kind), expected.length) ?: return null
                for (index in digits.indices) {
                    val vector = GlyphNormalizer.normalize(frame, digits[index].toRect()) ?: return null
                    samples += GlyphSample(expected[index], vector)
                }
            }
            return samples
        }

        private fun readWith(
            frame: GrayImage,
            setup: CounterSetup,
            bank: GlyphBank,
        ): Map<CounterKind, String>? {
            var best: Map<CounterKind, String>? = null
            var bestScore = MIN_READ_SCORE
            for (candidate in Binarizer.candidates(frame)) {
                val components = Components.segment(candidate.ink, frame.width, frame.height)
                val scored = readCandidate(frame, components, setup, bank) ?: continue
                if (scored.second > bestScore) {
                    best = scored.first
                    bestScore = scored.second
                }
            }
            return best
        }

        private fun readCandidate(
            frame: GrayImage,
            components: List<Components.Component>,
            setup: CounterSetup,
            bank: GlyphBank,
        ): Pair<Map<CounterKind, String>, Double>? {
            var score = 0.0
            val read = EnumMap<CounterKind, String>(CounterKind::class.java)
            for (kind in CounterKind.values()) {
                val expected = setup.expected(kind)
                val digits = Components.digitsIn(components, setup.rect(kind), expected.length) ?: return null
                val value = StringBuilder(expected.length)
                for (digit in digits) {
                    val vector = GlyphNormalizer.normalize(frame, digit.toRect()) ?: return null
                    val prediction = bank.classify(vector)
                    value.append(prediction.digit)
                    score += prediction.margin
                }
                read[kind] = value.toString()
            }
            return read to score
        }

        private fun bankOf(frames: List<Pair<GrayImage, List<List<GlyphSample>>>>): GlyphBank {
            val templates = HashMap<Char, MutableList<FloatArray>>()
            for ((_, candidates) in frames) {
                for (samples in candidates) {
                    for (sample in samples) {
                        templates.getOrPut(sample.digit) { ArrayList() } += sample.vector
                    }
                }
            }
            return GlyphBank(templates)
        }

        /** Per-digit majority over readings of [length]; null when fewer than two such readings exist. */
        private fun majority(sequence: List<String>, length: Int): String? {
            val same = sequence.filter { it.length == length }
            if (same.size < 2) return null
            val out = StringBuilder(length)
            for (index in 0 until length) {
                val counts = LinkedHashMap<Char, Int>()
                for (value in same) {
                    counts[value[index]] = (counts[value[index]] ?: 0) + 1
                }
                out.append(counts.maxByOrNull { it.value }?.key ?: return null)
            }
            return out.toString()
        }
    }

    private data class GlyphSample(val digit: Char, val vector: FloatArray)
}

/**
 * Accumulates readings over a window of frames and publishes only when the digits agree.
 *
 * One frame can be misread; the same digit misread the same way on most of twenty frames is the failure the
 * self-check cannot catch alone. Majority-per-digit over a rolling window makes an isolated error harmless
 * and a persistent disagreement visible: below [agreement], nothing is published for that number at all.
 *
 * The window is frames, not seconds, so capture can pace itself. Twenty frames at 5-10 Hz is 2-4 seconds of
 * evidence, about as long as a player takes to notice the value.
 *
 * Readings normally all have the calibrated length: the reader refuses a rectangle with any other count, so a
 * value crossing a power of ten goes unavailable rather than being guessed. The vote still groups by length
 * and takes the dominant one (ties go to the most recent): a stray entry cannot outvote the real values, and
 * a future guarded length-change path would slot in here without changing the agreement rule.
 */
class CounterVote(
    private val setup: CounterSetup,
    private val window: Int = DEFAULT_WINDOW,
    private val agreement: Double = DEFAULT_AGREEMENT,
    private val minSamples: Int = MIN_SAMPLES,
) {
    private val reads = EnumMap<CounterKind, ArrayDeque<String>>(CounterKind::class.java)

    /**
     * Consecutive frames since this kind last produced a value.
     *
     * The queue alone is not enough: it only shrinks when a new value arrives, so a counter that
     * disappears or changes digit count would leave its last twenty reads in place and keep publishing
     * them indefinitely. A full window of silence clears the evidence, which is what lets the HUD say
     * it cannot read the area instead of showing a number from before the game's HUD changed.
     */
    private val misses = EnumMap<CounterKind, Int>(CounterKind::class.java)

    fun offer(read: Map<CounterKind, String>) {
        for (kind in CounterKind.values()) {
            val value = read[kind]
            if (value == null) {
                val missed = (misses[kind] ?: 0) + 1
                if (missed >= window) {
                    reads[kind]?.clear()
                    misses[kind] = 0
                } else {
                    misses[kind] = missed
                }
                continue
            }
            misses[kind] = 0
            val queue = reads.getOrPut(kind) { ArrayDeque() }
            queue.addLast(value)
            while (queue.size > window) queue.removeFirst()
        }
    }

    /**
     * The values the window agrees on. A number with too little agreement is simply absent; the caller shows
     * what is there and leaves the rest unavailable, with the reader's own reason.
     */
    fun publish(): Map<CounterKind, String> {
        val out = EnumMap<CounterKind, String>(CounterKind::class.java)
        for (kind in CounterKind.values()) {
            val expected = setup.expected(kind)
            val all = reads[kind].orEmpty().toList()
            if (all.isEmpty()) continue
            val byLength = all.groupBy { it.length }
            val largest = byLength.values.maxOf { it.size }
            val latestLength = all.last().length
            val sequence = byLength[latestLength]?.takeIf { it.size == largest }
                ?: byLength.values.first { it.size == largest }
            if (sequence.size < minSamples) continue
            val value = StringBuilder(expected.length)
            var agreed = true
            for (index in 0 until sequence.first().length) {
                val counts = LinkedHashMap<Char, Int>()
                for (read in sequence) counts[read[index]] = (counts[read[index]] ?: 0) + 1
                val (digit, count) = counts.maxByOrNull { it.value } ?: continue
                if (count.toDouble() / sequence.size < agreement) {
                    agreed = false
                    break
                }
                value.append(digit)
            }
            if (agreed) out[kind] = value.toString()
        }
        return out
    }

    fun clear() = reads.clear()

    companion object {
        const val DEFAULT_WINDOW = 20
        const val DEFAULT_AGREEMENT = 0.75
        const val MIN_SAMPLES = 4
    }
}
