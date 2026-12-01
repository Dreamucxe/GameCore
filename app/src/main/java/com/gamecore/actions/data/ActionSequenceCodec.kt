package com.gamecore.actions.data

import com.gamecore.actions.model.ActionSequence
import com.gamecore.actions.model.ChainLink
import com.gamecore.actions.model.RecordedPoint
import com.gamecore.actions.model.RepeatMode
import com.gamecore.actions.model.RepeatSpec
import com.gamecore.actions.model.TouchPhase
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * The one place an [ActionSequence] becomes a storable document and comes back (§Actions).
 *
 * Pure Kotlin: `org.json` (which ships inside `android.jar` and is on the unit-test classpath) and the
 * `actions.model` classes, no `android.*`, so the round trip, the clamping and the hostile-input handling
 * are all driven directly by a JVM test — the same discipline `ProfileTransferCodec` and the Aim Lab
 * `ConfigCodec` follow.
 *
 * **The document.**
 * ```
 * {
 *   "format": "gamecore.actions.sequence", "version": 1,
 *   "name": "...", "packageName": "..." | null,
 *   "screenWidth": 1080, "screenHeight": 2400, "rotation": 0,
 *   "axis": { "minX": 0, "maxX": 1079, "minY": 0, "maxY": 2399 },
 *   "repeat": { "mode": "ONCE|COUNT|INFINITE", "count": 1, "delayMs": 500 },
 *   "chain": [ { "sequenceId": 4, "delayMs": 500 } ],
 *   "stopAtEvent": null | 12,
 *   "requireForegroundGame": true,
 *   "points": [ [fingerId, "D|M|U|C", timeUs, x, y, rawX, rawY, pressure?] ]
 * }
 * ```
 * Keys are written in a fixed order and each point is a compact array rather than an object: a recording
 * is up to [MAX_POINTS] samples, and repeating seven key names two hundred thousand times is bytes the
 * user pays for to store the same numbers. The 8th pressure element is written only when the recording
 * had one, so a device without pressure does not pretend it reported zeroes.
 *
 * **[decode] is total.** Every rejection is an [IllegalArgumentException] with one short sentence — no
 * `JSONException`, no `ClassCastException`, no stack-trace text — because the caller shows that sentence
 * to a person. The checks are deliberately strict about what would make a replay dangerous: an unknown
 * phase, a finger id outside the kernel's 32 slots, a time beyond a day, a coordinate outside the
 * normalised display, or a raw coordinate outside an `Int`. The stored `durationUs` is never trusted: it
 * is recomputed from the latest sample, so an edited file cannot make a playback engine wait for a
 * duration the points do not describe.
 *
 * **The size guard** rejects a string longer than [MAX_JSON_CHARS] before `org.json` ever sees it, so a
 * pasted multi-gigabyte file costs a length check rather than an allocation proportional to the file.
 */
object ActionSequenceCodec {

    const val FORMAT = "gamecore.actions.sequence"
    const val VERSION = 1

    /** A hard ceiling on one sequence, enforced by the encoder's caller and by [decode]. */
    const val MAX_POINTS = 200_000

    const val MAX_NAME_LENGTH = 120

    /** Chars, not bytes: the guard runs before parsing and must not allocate a second copy. */
    const val MAX_JSON_CHARS = 8 * 1024 * 1024

    const val MAX_CHAIN_LINKS = 32
    const val MAX_CHAIN_DELAY_MS = 3_600_000L

    /** One day of recording. A longer stream is a corrupt file, not a session someone played. */
    const val MAX_TIME_US = 86_400_000_000L

    /** The kernel's tracking-id space: `ABS_MT_TRACKING_ID` is a small non-negative slot. */
    const val MAX_FINGER_ID = 31

    const val MAX_SCREEN_SIZE = 20_000

    private const val DEFAULT_REPEAT_DELAY_MS = 500L

    // ------------------------------------------------------------------------------------------ encode

    /** The storable document. Deterministic: keys in the order below, points as compact arrays. */
    fun encode(sequence: ActionSequence): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("name", sequence.name)
        put("packageName", sequence.packageName ?: JSONObject.NULL)
        put("screenWidth", sequence.screenWidth)
        put("screenHeight", sequence.screenHeight)
        put("rotation", sequence.rotation)
        put(
            "axis",
            JSONObject().apply {
                put("minX", sequence.axisMinX)
                put("maxX", sequence.axisMaxX)
                put("minY", sequence.axisMinY)
                put("maxY", sequence.axisMaxY)
            },
        )
        put(
            "repeat",
            JSONObject().apply {
                put("mode", sequence.repeat.mode.name)
                put("count", sequence.repeat.count)
                put("delayMs", sequence.repeat.delayMs)
            },
        )
        put(
            "chain",
            JSONArray().apply {
                sequence.chain.take(MAX_CHAIN_LINKS).forEach { link -> put(linkToJson(link)) }
            },
        )
        put("stopAtEvent", sequence.stopAtEvent ?: JSONObject.NULL)
        put("requireForegroundGame", sequence.requireForegroundGame)
        put(
            "points",
            JSONArray().apply {
                sequence.points.forEach { point -> put(pointToJson(point)) }
            },
        )
    }.toString()

    private fun linkToJson(link: ChainLink): JSONObject = JSONObject().apply {
        put("sequenceId", link.sequenceId)
        put("delayMs", link.delayMs)
    }

    private fun pointToJson(point: RecordedPoint): JSONArray = JSONArray().apply {
        put(point.fingerId)
        put(phaseLetter(point.phase))
        put(point.timeUs)
        put(point.x.toDouble())
        put(point.y.toDouble())
        put(point.rawX)
        put(point.rawY)
        point.pressure?.let { put(it.toDouble()) }
    }

    private fun phaseLetter(phase: TouchPhase): String = when (phase) {
        TouchPhase.DOWN -> "D"
        TouchPhase.MOVE -> "M"
        TouchPhase.UP -> "U"
        TouchPhase.CANCEL -> "C"
    }

    // ------------------------------------------------------------------------------------------ decode

    /** Parses one document. Never throws: every rejection is a failed [Result] with a short sentence. */
    fun decode(json: String): Result<ActionSequence> {
        if (json.length > MAX_JSON_CHARS) {
            return Result.failure(invalid("The sequence file is too large."))
        }
        return try {
            Result.success(decodeOrThrow(json))
        } catch (error: IllegalArgumentException) {
            Result.failure(error)
        } catch (_: Exception) {
            Result.failure(invalid("The sequence file could not be read."))
        }
    }

    /**
     * The point-count ceiling, exposed to tests so the 200 000 boundary can be asserted without building
     * a four-megabyte string just to reach it.
     */
    internal fun validatePointCount(count: Int) {
        if (count > MAX_POINTS) throw invalid("The sequence has too many points.")
    }

    private fun decodeOrThrow(json: String): ActionSequence {
        val root = try {
            JSONObject(json)
        } catch (_: JSONException) {
            throw invalid("The sequence file is not valid JSON.")
        }

        if (root.optString("format", "") != FORMAT) {
            throw invalid("This is not an Actions sequence file.")
        }
        if (root.optInt("version", -1) != VERSION) {
            throw invalid("This sequence version is not supported.")
        }

        val name = if (root.has("name") && !root.isNull("name")) {
            root.optString("name", "")
        } else {
            ""
        }
        if (name.isBlank()) throw invalid("The sequence has no name.")
        if (name.length > MAX_NAME_LENGTH) throw invalid("The sequence name is too long.")

        val packageName = root.optString("packageName", "").ifBlank { null }

        val screenWidth = intOrNull(root.opt("screenWidth")) ?: 0
        val screenHeight = intOrNull(root.opt("screenHeight")) ?: 0
        if (screenWidth !in 0..MAX_SCREEN_SIZE || screenHeight !in 0..MAX_SCREEN_SIZE) {
            throw invalid("The sequence screen size is invalid.")
        }

        val rotation = intOrNull(root.opt("rotation")) ?: 0
        if (rotation !in 0..3) throw invalid("The sequence rotation is invalid.")

        val axis = root.optJSONObject("axis")
        val axisMinX = axis?.let { intOrNull(it.opt("minX")) ?: 0 } ?: 0
        val axisMaxX = axis?.let { intOrNull(it.opt("maxX")) ?: 0 } ?: 0
        val axisMinY = axis?.let { intOrNull(it.opt("minY")) ?: 0 } ?: 0
        val axisMaxY = axis?.let { intOrNull(it.opt("maxY")) ?: 0 } ?: 0
        if (!validAxis(axisMinX, axisMaxX) || !validAxis(axisMinY, axisMaxY)) {
            throw invalid("The touch axis range is invalid.")
        }

        val repeat = decodeRepeat(root.optJSONObject("repeat"))

        val chain = decodeChain(root.optJSONArray("chain"))

        val stopAtEvent = if (!root.has("stopAtEvent") || root.isNull("stopAtEvent")) {
            null
        } else {
            val value = intOrNull(root.opt("stopAtEvent"))
                ?: throw invalid("The stop position is invalid.")
            if (value < 0) throw invalid("The stop position is invalid.")
            value
        }

        val requireForegroundGame = root.optBoolean("requireForegroundGame", true)

        val pointArray = root.optJSONArray("points")
            ?: throw invalid("The sequence has no point list.")
        validatePointCount(pointArray.length())
        val points = ArrayList<RecordedPoint>(pointArray.length())
        for (index in 0 until pointArray.length()) {
            points += pointFromJson(pointArray, index)
        }

        return ActionSequence(
            id = 0L,
            profileId = null,
            name = name,
            packageName = packageName,
            points = points,
            // Recomputed rather than read: the file has no duration field to trust in the first place.
            durationUs = points.maxOfOrNull { it.timeUs } ?: 0L,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            rotation = rotation,
            axisMinX = axisMinX,
            axisMaxX = axisMaxX,
            axisMinY = axisMinY,
            axisMaxY = axisMaxY,
            repeat = repeat,
            chain = chain,
            stopAtEvent = stopAtEvent,
            requireForegroundGame = requireForegroundGame,
            createdAt = 0L,
            updatedAt = 0L,
        )
    }

    private fun decodeRepeat(json: JSONObject?): RepeatSpec {
        if (json == null) return RepeatSpec()
        val mode = RepeatMode.entries.firstOrNull { it.name == json.optString("mode", "") }
            ?: RepeatMode.ONCE
        val count = intOrNull(json.opt("count")) ?: 1
        val delayMs = longOrNull(json.opt("delayMs")) ?: DEFAULT_REPEAT_DELAY_MS
        return RepeatSpec(mode = mode, count = count, delayMs = delayMs).normalised()
    }

    private fun decodeChain(array: JSONArray?): List<ChainLink> {
        if (array == null) return emptyList()
        val count = minOf(array.length(), MAX_CHAIN_LINKS)
        val out = ArrayList<ChainLink>(count)
        for (index in 0 until count) {
            val entry = array.optJSONObject(index) ?: continue
            val sequenceId = longOrNull(entry.opt("sequenceId")) ?: continue
            if (sequenceId <= 0L) continue
            val delayMs = (longOrNull(entry.opt("delayMs")) ?: DEFAULT_REPEAT_DELAY_MS)
                .coerceIn(0L, MAX_CHAIN_DELAY_MS)
            out += ChainLink(sequenceId = sequenceId, delayMs = delayMs)
        }
        return out
    }

    private fun pointFromJson(points: JSONArray, index: Int): RecordedPoint {
        val array = points.optJSONArray(index)
            ?: throw invalid("A touch sample is not a point array.")
        val size = array.length()
        if (size != 7 && size != 8) throw invalid("A touch sample has the wrong number of values.")

        val fingerId = intOrNull(array.opt(0))
            ?: throw invalid("A touch sample has no finger id.")
        if (fingerId !in 0..MAX_FINGER_ID) {
            throw invalid("A touch sample has an invalid finger id.")
        }

        val phase = phaseFor(array.opt(1))
            ?: throw invalid("A touch sample has an unknown phase.")

        val timeUs = longOrNull(array.opt(2))
            ?: throw invalid("A touch sample has no time.")
        if (timeUs < 0L || timeUs > MAX_TIME_US) {
            throw invalid("A touch sample has an invalid time.")
        }

        val x = doubleOrNull(array.opt(3))
            ?: throw invalid("A touch sample has an invalid x.")
        val y = doubleOrNull(array.opt(4))
            ?: throw invalid("A touch sample has an invalid y.")
        if (!x.isFinite() || x < 0.0 || x > 1.0) {
            throw invalid("A touch sample is outside the screen.")
        }
        if (!y.isFinite() || y < 0.0 || y > 1.0) {
            throw invalid("A touch sample is outside the screen.")
        }

        val rawX = longOrNull(array.opt(5))
            ?: throw invalid("A touch sample has an invalid raw x.")
        val rawY = longOrNull(array.opt(6))
            ?: throw invalid("A touch sample has an invalid raw y.")
        if (rawX < Int.MIN_VALUE || rawX > Int.MAX_VALUE) {
            throw invalid("A touch sample has an invalid raw x.")
        }
        if (rawY < Int.MIN_VALUE || rawY > Int.MAX_VALUE) {
            throw invalid("A touch sample has an invalid raw y.")
        }

        val pressure = if (size == 8) {
            val value = doubleOrNull(array.opt(7))
                ?: throw invalid("A touch sample has an invalid pressure.")
            if (!value.isFinite() || value < 0.0 || value > 1.0) {
                throw invalid("A touch sample has an invalid pressure.")
            }
            value.toFloat()
        } else {
            null
        }

        return RecordedPoint(
            fingerId = fingerId,
            phase = phase,
            timeUs = timeUs,
            x = x.toFloat(),
            y = y.toFloat(),
            rawX = rawX.toInt(),
            rawY = rawY.toInt(),
            pressure = pressure,
        )
    }

    private fun phaseFor(value: Any?): TouchPhase? = when (value) {
        is String -> when (value) {
            "D" -> TouchPhase.DOWN
            "M" -> TouchPhase.MOVE
            "U" -> TouchPhase.UP
            "C" -> TouchPhase.CANCEL
            else -> null
        }
        else -> null
    }

    /** 0/0 means "the device did not report an axis", which is not an error; anything else must be ordered. */
    private fun validAxis(min: Int, max: Int): Boolean =
        (min == 0 && max == 0) || min < max

    private fun invalid(message: String): IllegalArgumentException = IllegalArgumentException(message)

    private fun intOrNull(value: Any?): Int? = when (value) {
        is Number -> value.toInt()
        is String -> value.trim().toIntOrNull()
        else -> null
    }

    private fun longOrNull(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.trim().toLongOrNull()
        else -> null
    }

    private fun doubleOrNull(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value.trim().toDoubleOrNull()
        else -> null
    }
}
