package com.gamecore.actions.record

import com.gamecore.actions.model.InputDeviceInfo

/**
 * Reads the touchscreens `getevent -p` describes.
 *
 * `getevent -p` is the one standard-Android command that reports both a device's event node and the
 * `ABS_MT_POSITION_X/Y` ranges a recording needs in order to normalise its coordinates. It prints a
 * human-oriented report, so this parser is deliberately narrow: it looks for the device header, the
 * quoted name, and the four-hex-code axis lines, and it ignores everything else. A device without both
 * position axes is not a touchscreen and is dropped rather than guessed at.
 *
 * The parser is pure and lives on the JVM so a captured report can be replayed in a test without a
 * phone. The real report from the target device is committed as a fixture in
 * `app/src/test/resources/actions/`.
 */
object InputDeviceCatalog {

    private val DEVICE = Regex("""add device \d+:\s+(/dev/input/event\d+)""")
    private val NAME = Regex("""name:\s+"([^"]*)"""")
    private val AXIS = Regex(
        """([0-9a-fA-F]{4})\s*:\s*value\s+(-?\d+),\s*min\s+(-?\d+),\s*max\s+(-?\d+)""",
    )

    fun parse(output: String): List<InputDeviceInfo> {
        val devices = mutableListOf<InputDeviceInfo>()
        var path: String? = null
        var name: String = ""
        var minX: Int? = null
        var maxX: Int? = null
        var minY: Int? = null
        var maxY: Int? = null
        var hasSlots = false
        var hasTrackingId = false
        var hasPressure = false
        var pressureMax = 255

        fun finish() {
            val currentPath = path ?: return
            val left = minX
            val right = maxX
            val top = minY
            val bottom = maxY
            if (left != null && right != null && top != null && bottom != null && right > left && bottom > top) {
                devices += InputDeviceInfo(
                    path = currentPath,
                    name = name.ifBlank { currentPath.substringAfterLast('/') },
                    minX = left,
                    maxX = right,
                    minY = top,
                    maxY = bottom,
                    hasSlots = hasSlots,
                    hasTrackingId = hasTrackingId,
                    hasPressure = hasPressure,
                    pressureMax = pressureMax,
                )
            }
            path = null
            name = ""
            minX = null
            maxX = null
            minY = null
            maxY = null
            hasSlots = false
            hasTrackingId = false
            hasPressure = false
            pressureMax = 255
        }

        for (line in output.lineSequence()) {
            val device = DEVICE.find(line)
            if (device != null) {
                finish()
                path = device.groupValues[1]
                continue
            }
            if (path == null) continue
            NAME.find(line)?.let { name = it.groupValues[1] }
            for (axis in AXIS.findAll(line)) {
                val code = axis.groupValues[1].toInt(16)
                val min = axis.groupValues[3].toInt()
                val max = axis.groupValues[4].toInt()
                when (code) {
                    InputEventParser.ABS_MT_POSITION_X -> {
                        minX = min
                        maxX = max
                    }
                    InputEventParser.ABS_MT_POSITION_Y -> {
                        minY = min
                        maxY = max
                    }
                    InputEventParser.ABS_MT_SLOT -> hasSlots = true
                    InputEventParser.ABS_MT_TRACKING_ID -> hasTrackingId = true
                    InputEventParser.ABS_MT_PRESSURE -> {
                        hasPressure = true
                        pressureMax = max.coerceAtLeast(1)
                    }
                }
            }
        }
        finish()

        return devices.sortedWith(
            compareByDescending<InputDeviceInfo> { it.name.contains("touch", ignoreCase = true) }
                .thenByDescending { (it.maxX - it.minX).toLong() * (it.maxY - it.minY) },
        )
    }

    /**
     * The one device to offer first. A name containing "touch" wins, then the largest absolute area —
     * a touchscreen covers the panel, a touchpad or a stylus digitizer usually covers less. A device
     * that cannot report both axes was already dropped by [parse].
     */
    fun best(devices: List<InputDeviceInfo>): InputDeviceInfo? = devices.firstOrNull()
}
