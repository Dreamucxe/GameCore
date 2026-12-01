package com.gamecore.actions.record

import com.gamecore.actions.model.TouchPhase
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One pointer as the kernel reported it, before any display mapping. */
data class RawPointerSample(
    val trackingId: Int,
    val phase: TouchPhase,
    val rawX: Int,
    val rawY: Int,
    val pressure: Float?,
    val timeUs: Long,
)

/** All pointer changes that arrived in one `SYN_REPORT`. */
data class RawTouchFrame(val timeUs: Long, val samples: List<RawPointerSample>)

/**
 * Parses the kernel's `struct input_event` stream from a touchscreen.
 *
 * The stream is the one `cat /dev/input/eventN` produces under a shell that can read the node. It is
 * deliberately parsed here rather than through `getevent -l`, for two reasons that both matter at
 * 120 Hz: `getevent` prints text, and a pipe makes its `stdout` block-buffered, so a burst of samples
 * can sit in a four-kilobyte buffer while the user's finger is already somewhere else; and the binary
 * record carries the kernel's own `timeval`, which is the only timestamp that has not been through a
 * printf.
 *
 * ### The two protocols
 *
 * Modern panels use the **type B** protocol: `ABS_MT_SLOT` selects a slot, `ABS_MT_TRACKING_ID` opens
 * or closes a finger in it, and `ABS_MT_POSITION_X/Y` update it. The parser keeps a slot map and emits
 * one [RawPointerSample] per changed finger at each `SYN_REPORT`, preserving the finger identity the
 * kernel assigned.
 *
 * Older panels use **type A**: positions arrive as an ordered list of X/Y pairs with no identity. There
 * is no tracking id to preserve, so this parser assigns an id by position in that list and says so.
 * The two are never mixed for one device.
 *
 * ### What it refuses to do
 *
 * It does not guess a coordinate space. Raw values are emitted exactly as the kernel gave them; the
 * mapping to the display is [CoordinateMapper]'s job, and the diagnostics screen is where a wrong
 * mapping is made visible. A `SYN_DROPPED` frame is counted and discarded rather than stitched into a
 * gesture that never happened.
 */
class InputEventParser(
    private val recordSize: Int = 24,
    private val hasSlots: Boolean = true,
    private val pressureMax: Int = 255,
) {

    private data class Slot(
        var trackingId: Int = -1,
        var x: Int = 0,
        var y: Int = 0,
        var pressure: Float? = null,
        var isNew: Boolean = false,
        var isUp: Boolean = false,
        var moved: Boolean = false,
    )

    private val slots = LinkedHashMap<Int, Slot>()
    private var currentSlot = 0
    private var resync = false

    private val record = ByteArray(recordSize)
    private var filled = 0
    private val buffer = ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN)

    // Type A: one ordered list of points per SYN_REPORT, identity assigned by index.
    private val typeAPoints = LinkedHashMap<Int, Triple<Int, Int, Float?>>()
    private var typeAX: Int? = null
    private var typeAY: Int? = null
    private var typeAPressure: Float? = null
    private var typeAIndex = 0
    private var typeAPrevious: Map<Int, Pair<Int, Int>> = emptyMap()

    /** Frames the kernel told us it dropped. Reported, never hidden. */
    var droppedFrames: Int = 0
        private set

    /** How many complete records have been parsed, for the diagnostics screen. */
    var recordsParsed: Long = 0L
        private set

    fun feed(bytes: ByteArray, offset: Int, length: Int, onFrame: (RawTouchFrame) -> Unit) {
        var index = offset
        val end = offset + length
        while (index < end) {
            val take = minOf(recordSize - filled, end - index)
            System.arraycopy(bytes, index, record, filled, take)
            filled += take
            index += take
            if (filled == recordSize) {
                parseRecord(onFrame)
                filled = 0
            }
        }
    }

    fun reset() {
        slots.clear()
        typeAPoints.clear()
        typeAX = null
        typeAY = null
        typeAPressure = null
        typeAIndex = 0
        typeAPrevious = emptyMap()
        filled = 0
        resync = false
        droppedFrames = 0
        recordsParsed = 0
        currentSlot = 0
    }

    private fun parseRecord(onFrame: (RawTouchFrame) -> Unit) {
        recordsParsed++
        buffer.clear()
        val sec: Long
        val usec: Long
        if (recordSize == 24) {
            sec = buffer.long
            usec = buffer.long
        } else {
            sec = buffer.int.toLong()
            usec = buffer.int.toLong()
        }
        val timeUs = sec * 1_000_000L + usec
        val type = buffer.short.toInt() and 0xFFFF
        val code = buffer.short.toInt() and 0xFFFF
        val value = buffer.int

        when (type) {
            EV_SYN -> when (code) {
                SYN_REPORT -> emitFrame(timeUs, onFrame)
                SYN_DROPPED -> {
                    // The kernel's ring buffer overflowed. Everything between here and the next report is
                    // incomplete, so the frame is counted and thrown away rather than stitched.
                    resync = true
                    droppedFrames++
                    clearChanges()
                }
                else -> Unit
            }

            EV_ABS -> if (hasSlots) {
                parseSlotAxis(code, value)
            } else {
                parseTypeAAxis(code, value)
            }

            EV_KEY -> {
                // BTN_TOUCH is the global down/up flag on type A panels. The per-finger list is what the
                // recording uses, so the flag itself is not turned into an event; it would duplicate the
                // first and last point of every gesture.
                if (!hasSlots && code == BTN_TOUCH && value == 0) {
                    // A release with no following positions still has to close the open points.
                    emitTypeA(timeUs, onFrame)
                }
            }
        }
    }

    private fun parseSlotAxis(code: Int, value: Int) {
        when (code) {
            ABS_MT_SLOT -> currentSlot = value
            ABS_MT_TRACKING_ID -> {
                val slot = slots.getOrPut(currentSlot) { Slot() }
                if (value == -1) {
                    if (slot.trackingId >= 0) slot.isUp = true
                } else {
                    // A reused slot without an explicit -1 is malformed, but it does happen. The old
                    // finger is closed first so the new one is never mistaken for it.
                    if (slot.trackingId >= 0 && slot.trackingId != value) slot.isUp = true
                    slot.trackingId = value
                    slot.isNew = true
                    slot.isUp = false
                    slot.moved = false
                }
            }
            ABS_MT_POSITION_X -> {
                val slot = slots.getOrPut(currentSlot) { Slot() }
                slot.x = value
                if (!slot.isNew) slot.moved = true
            }
            ABS_MT_POSITION_Y -> {
                val slot = slots.getOrPut(currentSlot) { Slot() }
                slot.y = value
                if (!slot.isNew) slot.moved = true
            }
            ABS_MT_PRESSURE -> {
                val slot = slots.getOrPut(currentSlot) { Slot() }
                slot.pressure = (value.toFloat() / pressureMax.coerceAtLeast(1)).coerceIn(0f, 1f)
            }
            else -> Unit
        }
    }

    private fun parseTypeAAxis(code: Int, value: Int) {
        when (code) {
            ABS_MT_POSITION_X -> typeAX = value
            ABS_MT_POSITION_Y -> {
                val x = typeAX
                val y = value
                if (x != null) {
                    typeAPoints[typeAIndex] = Triple(x, y, typeAPressure)
                    typeAIndex++
                }
                typeAX = null
                typeAY = null
                typeAPressure = null
            }
            ABS_MT_PRESSURE -> typeAPressure =
                (value.toFloat() / pressureMax.coerceAtLeast(1)).coerceIn(0f, 1f)
            else -> Unit
        }
    }

    private fun emitFrame(timeUs: Long, onFrame: (RawTouchFrame) -> Unit) {
        if (resync) {
            resync = false
            clearChanges()
            return
        }
        if (!hasSlots) {
            emitTypeA(timeUs, onFrame)
            return
        }
        if (slots.isEmpty()) return

        val samples = ArrayList<RawPointerSample>(slots.size)
        val iterator = slots.entries.iterator()
        while (iterator.hasNext()) {
            val slot = iterator.next().value
            if (slot.trackingId < 0) {
                iterator.remove()
                continue
            }
            when {
                slot.isUp -> {
                    samples += RawPointerSample(
                        trackingId = slot.trackingId,
                        phase = TouchPhase.UP,
                        rawX = slot.x,
                        rawY = slot.y,
                        pressure = slot.pressure,
                        timeUs = timeUs,
                    )
                    iterator.remove()
                }
                slot.isNew -> {
                    samples += RawPointerSample(
                        trackingId = slot.trackingId,
                        phase = TouchPhase.DOWN,
                        rawX = slot.x,
                        rawY = slot.y,
                        pressure = slot.pressure,
                        timeUs = timeUs,
                    )
                    slot.isNew = false
                }
                slot.moved -> {
                    samples += RawPointerSample(
                        trackingId = slot.trackingId,
                        phase = TouchPhase.MOVE,
                        rawX = slot.x,
                        rawY = slot.y,
                        pressure = slot.pressure,
                        timeUs = timeUs,
                    )
                }
            }
            slot.moved = false
            slot.isUp = false
        }
        if (samples.isNotEmpty()) onFrame(RawTouchFrame(timeUs, samples))
    }

    private fun emitTypeA(timeUs: Long, onFrame: (RawTouchFrame) -> Unit) {
        if (resync) {
            resync = false
            typeAPoints.clear()
            typeAIndex = 0
            typeAX = null
            typeAY = null
            typeAPressure = null
            return
        }
        if (typeAPoints.isEmpty() && typeAPrevious.isEmpty()) {
            typeAIndex = 0
            return
        }

        val samples = ArrayList<RawPointerSample>(typeAPoints.size + typeAPrevious.size)
        val current = LinkedHashMap<Int, Pair<Int, Int>>(typeAPoints.size)
        for ((index, point) in typeAPoints) {
            val (x, y, pressure) = point
            current[index] = x to y
            val previous = typeAPrevious[index]
            when {
                previous == null -> samples += RawPointerSample(
                    trackingId = index,
                    phase = TouchPhase.DOWN,
                    rawX = x,
                    rawY = y,
                    pressure = pressure,
                    timeUs = timeUs,
                )
                previous.first != x || previous.second != y -> samples += RawPointerSample(
                    trackingId = index,
                    phase = TouchPhase.MOVE,
                    rawX = x,
                    rawY = y,
                    pressure = pressure,
                    timeUs = timeUs,
                )
            }
        }
        for ((index, point) in typeAPrevious) {
            if (index !in current) {
                samples += RawPointerSample(
                    trackingId = index,
                    phase = TouchPhase.UP,
                    rawX = point.first,
                    rawY = point.second,
                    pressure = null,
                    timeUs = timeUs,
                )
            }
        }
        typeAPrevious = current
        typeAPoints.clear()
        typeAIndex = 0
        typeAX = null
        typeAY = null
        typeAPressure = null
        if (samples.isNotEmpty()) onFrame(RawTouchFrame(timeUs, samples))
    }

    private fun clearChanges() {
        for (slot in slots.values) {
            slot.moved = false
            slot.isNew = false
            slot.isUp = false
        }
        typeAPoints.clear()
        typeAIndex = 0
        typeAX = null
        typeAY = null
        typeAPressure = null
    }

    companion object {
        const val EV_SYN = 0x00
        const val EV_KEY = 0x01
        const val EV_ABS = 0x03

        const val SYN_REPORT = 0
        const val SYN_DROPPED = 3

        const val BTN_TOUCH = 0x14A

        const val ABS_MT_SLOT = 0x2F
        const val ABS_MT_POSITION_X = 0x35
        const val ABS_MT_POSITION_Y = 0x36
        const val ABS_MT_TRACKING_ID = 0x39
        const val ABS_MT_PRESSURE = 0x3A
    }
}
