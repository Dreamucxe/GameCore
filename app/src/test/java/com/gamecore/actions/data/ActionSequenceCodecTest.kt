package com.gamecore.actions.data

import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.ChainLink
import com.gamecore.actions.model.RecordedPoint
import com.gamecore.actions.model.RepeatMode
import com.gamecore.actions.model.RepeatSpec
import com.gamecore.actions.model.TouchPhase
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Actions sequence document, driven directly on the JVM.
 *
 * The codec is pure Kotlin over `org.json`, so everything that matters about it — the full round trip,
 * every rejection the playback engine depends on, and the duration recomputation — can be asserted here
 * without a device or a database. A rejected file is asserted on the *type* and a short sentence, never
 * on a stack trace: the repository shows that sentence to a person.
 */
class ActionSequenceCodecTest {

    // ----------------------------------------------------------------------------------------- round trip

    @Test
    fun `round trip preserves every field`() {
        val original = ActionSequence(
            id = 9L,
            profileId = 3L,
            name = "Boss combo",
            packageName = "com.example.game",
            points = listOf(
                RecordedPoint(0, TouchPhase.DOWN, 0L, 0.25f, 0.5f, 270, 1200, 0.5f),
                RecordedPoint(0, TouchPhase.MOVE, 8_333L, 0.5f, 0.75f, 540, 1800, null),
                RecordedPoint(1, TouchPhase.UP, 16_666L, 1f, 1f, 1080, 2400, 0f),
            ),
            durationUs = 16_666L,
            screenWidth = 1080,
            screenHeight = 2400,
            rotation = 1,
            axisMinX = 0,
            axisMaxX = 1079,
            axisMinY = 0,
            axisMaxY = 2399,
            repeat = RepeatSpec(RepeatMode.COUNT, 3, 250L),
            chain = listOf(ChainLink(4L, 500L), ChainLink(7L, 0L)),
            stopAtEvent = 5,
            requireForegroundGame = false,
            createdAt = 111L,
            updatedAt = 222L,
        )

        val decoded = ActionSequenceCodec.decode(ActionSequenceCodec.encode(original)).getOrThrow()

        // The file format carries neither the row identity nor the timestamps; decode reports them zeroed.
        assertEquals(
            original.copy(id = 0L, profileId = null, createdAt = 0L, updatedAt = 0L),
            decoded,
        )
        assertEquals(3, decoded.points.size)
        assertEquals(0.5f, decoded.points.first().pressure!!, 0f)
        assertNull(decoded.points[1].pressure)
    }

    @Test
    fun `round trip keeps a null package and an absent pressure`() {
        val original = ActionSequence(
            name = "Untitled",
            packageName = null,
            points = listOf(RecordedPoint(0, TouchPhase.CANCEL, 0L, 0f, 0f, 0, 0, null)),
            durationUs = 0L,
            requireForegroundGame = true,
        )

        val decoded = ActionSequenceCodec.decode(ActionSequenceCodec.encode(original)).getOrThrow()

        assertNull(decoded.packageName)
        assertNull(decoded.points.single().pressure)
        assertTrue(decoded.requireForegroundGame)
    }

    // ------------------------------------------------------------------------------------------ rejections

    @Test
    fun `rejects a wrong format`() {
        val error = decodeFailure(sequenceJson(format = "gamecore.profile"))
        assertTrue(error.message!!.contains("not an Actions sequence"))
    }

    @Test
    fun `rejects version 2`() {
        val error = decodeFailure(sequenceJson(version = 2))
        assertTrue(error.message!!.contains("version"))
    }

    @Test
    fun `rejects an unknown phase letter`() {
        val error = decodeFailure(sequenceJson(points = pointArray(point(phase = "X"))))
        assertTrue(error.message!!.contains("phase"))
    }

    @Test
    fun `rejects finger id 32`() {
        val error = decodeFailure(sequenceJson(points = pointArray(point(fingerId = 32))))
        assertTrue(error.message!!.contains("finger"))
    }

    @Test
    fun `rejects an x outside the display`() {
        val error = decodeFailure(sequenceJson(points = pointArray(point(x = 1.5))))
        assertTrue(error.message!!.contains("outside the screen"))
    }

    @Test
    fun `rejects a negative time`() {
        val error = decodeFailure(sequenceJson(points = pointArray(point(timeUs = -1L))))
        assertTrue(error.message!!.contains("time"))
    }

    @Test
    fun `rejects a string over the size guard before parsing`() {
        val oversized = "x".repeat(ActionSequenceCodec.MAX_JSON_CHARS + 1)
        val error = decodeFailure(oversized)
        assertTrue(error.message!!.contains("too large"))
    }

    @Test
    fun `rejects a point with the wrong arity`() {
        val point = JSONArray().apply {
            put(0)
            put("D")
            put(0L)
            put(0.5)
            put(0.5)
            put(100)
        }
        val error = decodeFailure(sequenceJson(points = pointArray(point)))
        assertTrue(error.message!!.contains("number of values"))
    }

    @Test
    fun `rejects an out of range raw coordinate`() {
        val point = point(rawX = Int.MAX_VALUE.toLong() + 1L)
        val error = decodeFailure(sequenceJson(points = pointArray(point)))
        assertTrue(error.message!!.contains("raw x"))
    }

    @Test
    fun `rejects a pressure outside zero to one`() {
        val error = decodeFailure(sequenceJson(points = pointArray(point(pressure = 1.25))))
        assertTrue(error.message!!.contains("pressure"))
    }

    // ---------------------------------------------------------------------------------------- boundaries

    @Test
    fun `accepts the point cap and rejects one past it`() {
        // The helper is the same check decode runs on the array length, exercised without building a
        // four-megabyte JSON string just to reach the boundary.
        ActionSequenceCodec.validatePointCount(ActionSequenceCodec.MAX_POINTS)
        val error = assertThrows(IllegalArgumentException::class.java) {
            ActionSequenceCodec.validatePointCount(ActionSequenceCodec.MAX_POINTS + 1)
        }
        assertTrue(error.message!!.contains("too many points"))
    }

    @Test
    fun `recomputes duration from the latest sample`() {
        val json = sequenceJson(
            points = pointArray(
                point(timeUs = 0L),
                point(timeUs = 4_000L),
                point(timeUs = 9_000L),
            ),
        )

        val decoded = ActionSequenceCodec.decode(json).getOrThrow()

        assertEquals(9_000L, decoded.durationUs)
    }

    @Test
    fun `normalises repeat and clamps chain delays`() {
        val json = sequenceJson(
            repeat = JSONObject().apply {
                put("mode", RepeatMode.COUNT.name)
                put("count", 50_000)
                put("delayMs", 99_999_999L)
            },
            chain = JSONArray().apply {
                put(JSONObject().apply { put("sequenceId", 4L); put("delayMs", 9_999_999L) })
            },
        )

        val decoded = ActionSequenceCodec.decode(json).getOrThrow()

        assertEquals(RepeatSpec.MAX_COUNT, decoded.repeat.count)
        assertEquals(RepeatSpec.MAX_DELAY_MS, decoded.repeat.delayMs)
        assertEquals(3_600_000L, decoded.chain.single().delayMs)
    }

    // ------------------------------------------------------------------------------------------- helpers

    private fun decodeFailure(json: String): IllegalArgumentException {
        val result = ActionSequenceCodec.decode(json)
        assertTrue("expected a failed decode", result.isFailure)
        val error = result.exceptionOrNull()
        assertNotNull(error)
        assertTrue("expected IllegalArgumentException, got $error", error is IllegalArgumentException)
        return error as IllegalArgumentException
    }

    private fun pointArray(vararg points: JSONArray): JSONArray = JSONArray().apply {
        points.forEach { put(it) }
    }

    private fun point(
        fingerId: Any = 0,
        phase: Any = "D",
        timeUs: Any = 0L,
        x: Any = 0.5,
        y: Any = 0.5,
        rawX: Any = 100,
        rawY: Any = 100,
        pressure: Any? = null,
    ): JSONArray = JSONArray().apply {
        put(fingerId)
        put(phase)
        put(timeUs)
        put(x)
        put(y)
        put(rawX)
        put(rawY)
        if (pressure != null) put(pressure)
    }

    private fun sequenceJson(
        format: String = ActionSequenceCodec.FORMAT,
        version: Int = ActionSequenceCodec.VERSION,
        name: String = "Swipe",
        points: JSONArray = pointArray(point()),
        repeat: JSONObject = JSONObject().apply {
            put("mode", RepeatMode.ONCE.name)
            put("count", 1)
            put("delayMs", 500L)
        },
        chain: JSONArray = JSONArray(),
    ): String = JSONObject().apply {
        put("format", format)
        put("version", version)
        put("name", name)
        put("packageName", JSONObject.NULL)
        put("screenWidth", 1080)
        put("screenHeight", 2400)
        put("rotation", 0)
        put(
            "axis",
            JSONObject().apply {
                put("minX", 0)
                put("maxX", 1079)
                put("minY", 0)
                put("maxY", 2399)
            },
        )
        put("repeat", repeat)
        put("chain", chain)
        put("stopAtEvent", JSONObject.NULL)
        put("requireForegroundGame", true)
        put("points", points)
    }.toString()
}
