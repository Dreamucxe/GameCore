package com.gamecore.core.screenread

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.ceil

/**
 * The Stage 1 gate, on the Kotlin reader itself.
 *
 * The corpus is generated synthetic capture: each game has one fixed counter layout rendered forty times
 * with independent blur, JPEG, brightness and noise. It is not committed — the path comes from
 * `SCREENREAD_CORPUS`, because the pack is a test fixture measured in megabytes and the point of the gate is
 * the reader, not a checked-in screenshot set. Only crops are on disk: each frame is a counter crop of a few
 * hundred by a few dozen pixels, never a full screen, and no game identifier is stored.
 *
 * For each game the first twenty frames are calibration and the last twenty are held out. A game counts as
 * read only if the vote publishes; a refusal is reported, never counted as a success. The two asserted
 * numbers are the gate: zero wrong published values, and at least 90% of all values published and correct.
 */
class ScreenReadCorpusTest {

    @Test
    fun `held-out frames produce no wrong values`() {
        val directory = System.getenv("SCREENREAD_CORPUS")?.let(::File)
            ?: File("/root/sr/corpus/kotlin_pack")
        assumeTrue("screen-read corpus not available at ${directory.absolutePath}", directory.isDirectory)

        val games = JSONObject(File(directory, "pack.json").readText()).getJSONArray("games")
        val wrong = ArrayList<String>()
        val refused = ArrayList<String>()
        var published = 0
        var expected = 0

        for (index in 0 until games.length()) {
            val game = games.getJSONObject(index)
            val id = game.getInt("id")
            val setup = CounterSetup(
                fps = game.getInt("fps"),
                ping = game.getInt("ping"),
                fpsRect = rect(game.getJSONArray("fpsRect")),
                pingRect = rect(game.getJSONArray("pingRect")),
            )
            val frames = frameNames(game.getJSONArray("frames")).map { readPgm(File(directory, it)) }
            expected += 2

            when (val result = ScreenReadCounter.calibrate(frames.take(CALIBRATION_FRAMES), setup)) {
                is CalibrationResult.Refused -> {
                    refused += "game $id: ${result.reason} " +
                        "(${result.framesUsed}/${result.framesSeen} frames)"
                }

                is CalibrationResult.Learned -> {
                    val counter = result.bank.counter(setup)
                    val vote = CounterVote(setup)
                    for (frame in frames.drop(CALIBRATION_FRAMES)) vote.offer(counter.read(frame))
                    val read = vote.publish()
                    for ((kind, value) in read) {
                        published++
                        if (value != setup.expected(kind)) {
                            wrong += "game $id $kind: expected ${setup.expected(kind)}, read $value"
                        }
                    }
                }
            }
        }

        println(
            "screen-read corpus: ${games.length()} games, $expected numbers, " +
                "$published published, ${wrong.size} wrong, ${refused.size} refused",
        )
        refused.forEach { println("  refused $it") }
        wrong.forEach { println("  WRONG $it") }

        assertEquals("published values must never be wrong", emptyList<String>(), wrong)
        val required = ceil(READ_RATE * expected).toInt()
        assertTrue(
            "read $published of $expected numbers, gate is $required (90%)",
            published >= required,
        )
    }

    private fun frameNames(frames: JSONArray): List<String> =
        List(frames.length()) { frames.getString(it) }

    private fun rect(values: JSONArray): CounterRect =
        CounterRect(values.getInt(0), values.getInt(1), values.getInt(2), values.getInt(3))

    /** Minimal binary PGM (P5) reader: the corpus format, and a dependency-free test path. */
    private fun readPgm(file: File): GrayImage {
        val bytes = file.readBytes()
        require(bytes.size > 4 && bytes[0].toInt() == 'P'.code && bytes[1].toInt() == '5'.code) {
            "${file.name} is not a binary PGM"
        }
        var cursor = 2

        fun token(): String {
            while (cursor < bytes.size && bytes[cursor].toInt().toChar().isWhitespace()) cursor++
            if (cursor < bytes.size && bytes[cursor].toInt() == '#'.code) {
                while (cursor < bytes.size && bytes[cursor].toInt().toChar() != '\n') cursor++
                return token()
            }
            val start = cursor
            while (cursor < bytes.size && !bytes[cursor].toInt().toChar().isWhitespace()) cursor++
            return String(bytes, start, cursor - start)
        }

        val width = token().toInt()
        val height = token().toInt()
        val maximum = token().toInt()
        require(maximum == 255) { "${file.name} is not 8-bit" }
        cursor++ // the single whitespace byte after maxval
        require(bytes.size >= cursor + width * height) { "${file.name} is truncated" }
        val pixels = IntArray(width * height) { bytes[cursor + it].toInt() and 0xFF }
        return GrayImage(width, height, pixels)
    }

    private fun GlyphBank.counter(setup: CounterSetup): ScreenReadCounter =
        ScreenReadCounter(setup, this)

    private companion object {
        const val CALIBRATION_FRAMES = 20
        const val READ_RATE = 0.90
    }
}
