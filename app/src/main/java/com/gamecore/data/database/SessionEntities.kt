package com.gamecore.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A recorded session.
 *
 * Every aggregate is nullable in the column as well as in the model, so "the device did not
 * expose CPU statistics during this session" is stored as NULL and read back as absent. A
 * NOT NULL column with a 0 default would make a session on a locked-down device
 * indistinguishable from a session where the game was never on screen, and the history screen
 * would show a graph of zeroes.
 *
 * Note what is not here: no per-app memory figures, no process lists, no window titles. The
 * session record is about the device while a game was running, not about the game.
 */
@Entity(
    tableName = "sessions",
    indices = [Index("package_name"), Index("started_at")],
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long,

    @ColumnInfo(name = "package_name")
    val packageName: String,

    @ColumnInfo(name = "game_label")
    val gameLabel: String,

    @ColumnInfo(name = "started_at")
    val startedAtMillis: Long,

    /** NULL while running. A session left open by a crash is repaired on next launch. */
    @ColumnInfo(name = "ended_at")
    val endedAtMillis: Long?,

    @ColumnInfo(name = "battery_start")
    val batteryStartPercent: Int,

    @ColumnInfo(name = "battery_end")
    val batteryEndPercent: Int?,

    @ColumnInfo(name = "was_charging")
    val wasCharging: Boolean,

    @ColumnInfo(name = "avg_cpu")
    val averageCpuPercent: Float?,

    @ColumnInfo(name = "peak_cpu")
    val peakCpuPercent: Float?,

    @ColumnInfo(name = "avg_memory")
    val averageMemoryPercent: Float?,

    @ColumnInfo(name = "peak_memory")
    val peakMemoryPercent: Float?,

    @ColumnInfo(name = "avg_temperature")
    val averageTemperatureDeciCelsius: Int?,

    @ColumnInfo(name = "peak_temperature")
    val peakTemperatureDeciCelsius: Int?,

    @ColumnInfo(name = "avg_refresh_rate")
    val averageRefreshRate: Float?,

    @ColumnInfo(name = "avg_frame_rate")
    val averageFrameRate: Float?,

    @ColumnInfo(name = "avg_latency")
    val averageLatencyMillis: Int?,

    /**
     * The screen-read FPS and ping averages, or NULL when no calibration was active this session.
     *
     * Deliberately separate from [averageFrameRate] and [averageLatencyMillis]. Those describe the
     * platform's frame-timing report and GameCore's own network probe; these describe the numbers the
     * game itself drew. Averaging the two pairs together would produce a figure that is neither.
     * Added in schema version 27, so a session recorded earlier reads NULL.
     */
    @ColumnInfo(name = "avg_screen_read_fps")
    val averageScreenReadFps: Float? = null,

    @ColumnInfo(name = "avg_screen_read_ping")
    val averageScreenReadPing: Int? = null,

    @ColumnInfo(name = "profile_applied")
    val profileApplied: Boolean,

    @ColumnInfo(name = "sample_count")
    val sampleCount: Int,

    /**
     * [com.gamecore.core.model.StopReason] by name, or NULL while the session is running.
     *
     * Stored as the name rather than the ordinal for the reason the mapper's own documentation
     * gives: an ordinal silently becomes a different reason the first time the enum is reordered,
     * and an unrecognised name is recoverable where a wrong answer is not.
     */
    @ColumnInfo(name = "stop_reason")
    val stopReason: String? = null,

    /**
     * The name of the colour preset that was on screen while this session ran, sanitised on
     * the way in like every other user-supplied string, or NULL when the display was left
     * alone. Added in schema version 2, so NULL is also what every session recorded before
     * the colour feature existed reads back as — which is the truth about those sessions.
     */
    @ColumnInfo(name = "color_preset")
    val colorPreset: String? = null,

    /**
     * The same correction as a [com.gamecore.core.model.ColorCodec] string.
     *
     * The name alone would not survive the preset being renamed or deleted, and a report of a
     * session six weeks old should say what the screen was doing, not what a row that no longer
     * exists is called now. One column rather than fourteen because a session's colour reading
     * is written once and read once, and is never filtered on.
     */
    @ColumnInfo(name = "color_values")
    val colorValues: String? = null,

    /**
     * The session's probe log, spread across six columns because every one of them is a plain integer
     * and none is ever read without the others. Added in schema version 5.
     *
     * [latencyProbes] is the presence flag: NULL in that column means no log was kept, which is what
     * every session recorded before version 5 honestly reads back as, and 0 means a log was kept and no
     * probe went out. The mapper builds a [com.gamecore.core.model.LatencyLog] only when it is non-NULL,
     * so the distinction survives the round trip rather than collapsing into a row of zeroes that would
     * read as "the connection was perfect".
     *
     * No samples table for latency and no second average: the aggregate lives in `avg_latency`, and a
     * two-hour session's few hundred handshakes are summarised here rather than stored one per row.
     */
    @ColumnInfo(name = "latency_probes")
    val latencyProbes: Int? = null,

    /** Probes that did not complete. Never a packet-loss count — see [com.gamecore.core.model.LatencyLog]. */
    @ColumnInfo(name = "latency_failed")
    val latencyFailed: Int? = null,

    @ColumnInfo(name = "latency_spikes")
    val latencySpikes: Int? = null,

    /** The slowest completed probe, or NULL when none completed. */
    @ColumnInfo(name = "latency_worst")
    val latencyWorst: Int? = null,

    /** Mean absolute deviation between consecutive probes, or NULL below two of them. */
    @ColumnInfo(name = "latency_jitter")
    val latencyJitter: Int? = null,

    /** The longest unbroken run of probes that did not complete. */
    @ColumnInfo(name = "latency_failed_run")
    val latencyFailedRun: Int? = null,

    // ---- 3.5 session summary additions (schema v11). All nullable: a session recorded before the
    // feature ran, or one where the feature was off, has nothing to report and reads back NULL.

    /** How many thermal downshifts happened this session (§B6), or NULL when auto-cooling was off. */
    @ColumnInfo(name = "downshift_count")
    val downshiftCount: Int? = null,

    /** The lowest refresh rate auto-cooling dropped to (Hz), or NULL. */
    @ColumnInfo(name = "lowest_rate_hz")
    val lowestRateHz: Float? = null,

    /**
     * The [com.gamecore.core.model.NetworkTransport] name that carried the session (§C7), or NULL.
     *
     * The one network column added in v11. There is no `avg_latency_ms`, `avg_jitter_ms` or
     * `loss_percent` beside it on purpose: the session's latency average is already `avg_latency` and
     * its variability the `latency_*` columns above, and this app does not store a packet-loss figure
     * it cannot measure (see [latencyFailed]). Transport is the only network fact those columns did not
     * already hold.
     */
    @ColumnInfo(name = "transport")
    val transport: String? = null,

    /** Whether "keep full performance" turned battery saver off this session (§D8), or NULL when off. */
    @ColumnInfo(name = "full_performance_overridden")
    val fullPerformanceOverridden: Boolean? = null,

    /** Whether the system re-enabled battery saver mid-session, or NULL. */
    @ColumnInfo(name = "system_reenabled_saver")
    val systemReenabledSaver: Boolean? = null,

    /**
     * The [com.gamecore.core.model.ResolutionScale] name that was applied while this session ran (§B),
     * or NULL when the resolution was left alone. Added in schema version 12, so NULL is also what
     * every session recorded before the resolution override existed reads back as — the truth about
     * those sessions. Stored by name and parsed defensively like every enum here; NULL is distinct
     * from `FULL`, which would be a real reset-to-native rather than "never touched".
     */
    @ColumnInfo(name = "resolution_applied")
    val resolutionApplied: String? = null,

    /**
     * Instant Replay (§3.6) session record. Both NULLABLE with no default anywhere — a session that
     * predates the feature, or ran with it off, has nothing to report and reads NULL, which the mapper
     * turns back into "not recorded" rather than a `false`/`0` that would read as a real measurement.
     * Added in schema version 14. `instant_replay_used` is whether the buffer ran at all; `clips_saved`
     * is how many clips the user saved from it this session — never a 0 written to mean "off".
     */
    @ColumnInfo(name = "instant_replay_used")
    val instantReplayUsed: Boolean? = null,
    @ColumnInfo(name = "clips_saved")
    val clipsSaved: Int? = null,

    // ---- conditions at session start (schema v19). All nullable, no default: a session recorded before
    // the opening snapshot carried them reads NULL, which the mapper keeps distinct from `false`.

    /**
     * The platform thermal status name at the moment the session opened, or NULL when the device exposes
     * none or the session predates this column. Stored by name and matched defensively on read, like every
     * other enum here.
     */
    @ColumnInfo(name = "thermal_status")
    val thermalStatus: String? = null,

    /** The system power-save flag at the moment the session opened, or NULL when not recorded. */
    @ColumnInfo(name = "power_saver")
    val powerSaver: Boolean? = null,

    /**
     * Whether the display was below the peak rate it reports at the moment the session opened, or NULL
     * when either rate was unreadable. A recorded reading, never a claim about what caused a later frame
     * rate.
     */
    @ColumnInfo(name = "refresh_capped")
    val refreshCapped: Boolean? = null,
)

/**
 * One sample point in a session.
 *
 * These are the highest-volume rows in the database by two orders of magnitude — one every
 * couple of seconds for the length of a session — so the row is deliberately narrow and every
 * column is a fixed-width primitive. No text, no enums-as-strings, nothing that needs a
 * converter.
 *
 * [elapsedMillis] rather than an absolute timestamp: a graph's x-axis is time-since-start, and
 * storing the offset means the session's own start is the only clock reference the report needs.
 * It also survives the device's clock being changed mid-session, which an absolute timestamp
 * does not.
 */
@Entity(
    tableName = "session_samples",
    indices = [Index("session_id")],
)
data class SessionSampleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "session_id")
    val sessionId: Long,

    @ColumnInfo(name = "elapsed_millis")
    val elapsedMillis: Long,

    @ColumnInfo(name = "cpu_percent")
    val cpuPercent: Float?,

    @ColumnInfo(name = "memory_percent")
    val memoryPercent: Float?,

    @ColumnInfo(name = "battery_percent")
    val batteryPercent: Int?,

    /**
     * Battery current magnitude in microamps, and voltage in millivolts.
     *
     * Nullable with no default, and that is the only honest shape: every sample recorded before
     * version 25 was taken without them, and a default of zero would turn "not measured" into a
     * measured no-draw. The two together are what make a watt, which is what the FPS-per-watt
     * readout is built from; neither alone is power.
     */
    @ColumnInfo(name = "current_microamps")
    val currentMicroAmps: Int?,

    @ColumnInfo(name = "voltage_millivolts")
    val voltageMilliVolts: Int?,

    @ColumnInfo(name = "temperature")
    val temperatureDeciCelsius: Int?,

    @ColumnInfo(name = "refresh_rate")
    val refreshRate: Float?,

    @ColumnInfo(name = "frame_rate")
    val frameRate: Float?,

    @ColumnInfo(name = "latency_millis")
    val latencyMillis: Int?,

    /**
     * The FPS and ping the game drew on screen at this sample, or NULL when screen reading was not
     * calibrated or not running.
     *
     * A separate pair of columns from [frameRate] and [latencyMillis] on purpose: those are the
     * platform's frame timing and GameCore's own network probe, and folding a game's own HUD number
     * into either would make one average describe two measurements. Added in schema version 27.
     */
    @ColumnInfo(name = "screen_read_fps")
    val screenReadFps: Float? = null,

    @ColumnInfo(name = "screen_read_ping")
    val screenReadPing: Int? = null,
)

/**
 * A setting GameCore changed and has to put back.
 *
 * This table is the reason a profile can be undone after the process dies. Applying a profile
 * writes the previous value here *before* it writes the new one; unwinding reads the rows back
 * and restores them. If GameCore is killed mid-session — by the user, by a low-memory kill, by
 * a crash — the rows survive and the next launch restores them, so a device is never left pinned
 * to 120 Hz by an app that is no longer running.
 *
 * [key] and [namespace] are stored as the strings the settings provider uses rather than as an
 * enum name, so a restore still works for a key that a later version of GameCore has removed
 * from its allow-list. Restoring a value the app itself wrote is safe regardless of whether the
 * app would still write it.
 */
@Entity(
    tableName = "restore_points",
    primaryKeys = ["namespace", "key"],
)
data class RestorePointEntity(
    @ColumnInfo(name = "namespace")
    val namespace: String,

    @ColumnInfo(name = "key")
    val key: String,

    /** The value before GameCore touched it. NULL means the key was unset. */
    @ColumnInfo(name = "previous_value")
    val previousValue: String?,

    /** Which profile caused this, for the UI to explain what is pending. */
    @ColumnInfo(name = "package_name")
    val packageName: String?,

    @ColumnInfo(name = "recorded_at")
    val recordedAtMillis: Long,
)
