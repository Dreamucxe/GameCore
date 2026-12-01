package com.gamecore.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One game's Actions profile, added in schema version 26.
 *
 * [packageName] is the identity the feature is keyed by, and the unique index is what makes "one profile
 * per game" a database invariant rather than a rule the repository has to remember. The two volume
 * columns store a [com.gamecore.actions.model.VolumeAction] name, not an ordinal, so a name written by a
 * newer build that added an action still reads back as something a person can see; the mapper degrades
 * an unrecognised name to `NONE`. The sequence ids are nullable because most volume keys do nothing and
 * a binding to a deleted sequence is the absence of a binding, not a broken one.
 *
 * There are deliberately no foreign keys from any of the three Actions tables. The cascade a profile
 * delete needs is written once in [ActionsDao.deleteProfileCascade], in one transaction, matching the
 * explicit-cascade discipline the dashboard and HUD tables keep. A foreign key here would also make an
 * import order-sensitive for no benefit: the rows are small and always written together.
 */
@Entity(
    tableName = "action_profiles",
    indices = [Index(value = ["package_name"], unique = true)],
)
data class ActionProfileEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "package_name")
    val packageName: String,

    @ColumnInfo(name = "name")
    val name: String,

    /** A [com.gamecore.actions.model.VolumeAction] name; parsed defensively by [ActionsMappers]. */
    @ColumnInfo(name = "volume_up")
    val volumeUp: String,

    /** A [com.gamecore.actions.model.VolumeAction] name; parsed defensively by [ActionsMappers]. */
    @ColumnInfo(name = "volume_down")
    val volumeDown: String,

    @ColumnInfo(name = "volume_up_sequence_id")
    val volumeUpSequenceId: Long?,

    @ColumnInfo(name = "volume_down_sequence_id")
    val volumeDownSequenceId: Long?,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

/**
 * A saved touch recording, added in schema version 26.
 *
 * **Why [document] is one column instead of a point table.** A recording can carry up to
 * [com.gamecore.actions.data.ActionSequenceCodec.MAX_POINTS] samples. Storing one row per sample would
 * turn saving one sequence into up to two hundred thousand inserts and loading it into a two-hundred-
 * thousand-row join, and it would either repeat the sequence's metadata (name, geometry, repeat, chain)
 * on every row or split a single user-visible object across a parent/child pair that has no independent
 * meaning. The variable-length point list therefore lives in one versioned JSON document produced and
 * consumed only by [com.gamecore.actions.data.ActionSequenceCodec]. The document is written and read
 * atomically with the row, and the codec's hard point cap is what keeps a single row from being
 * unbounded. The other columns are denormalised out of the document for list queries, which must show
 * names and durations without parsing every recording on the device.
 *
 * [profileId] is nullable because an imported sequence can belong to no game yet; [packageName] is kept
 * even when a profile is deleted so an export can still say where a recording came from. The index on
 * [profileId] keeps a profile's sequence list off a full-table scan. [rotation] is the display rotation
 * the recording was captured in, stored as the platform's 0..3 surface-rotation value.
 */
@Entity(
    tableName = "action_sequences",
    indices = [Index("profile_id")],
)
data class ActionSequenceEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "profile_id")
    val profileId: Long?,

    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "package_name")
    val packageName: String?,

    /** The versioned JSON from [com.gamecore.actions.data.ActionSequenceCodec]; see the class note. */
    @ColumnInfo(name = "document")
    val document: String,

    @ColumnInfo(name = "point_count")
    val pointCount: Int,

    @ColumnInfo(name = "duration_us")
    val durationUs: Long,

    @ColumnInfo(name = "screen_width")
    val screenWidth: Int,

    @ColumnInfo(name = "screen_height")
    val screenHeight: Int,

    @ColumnInfo(name = "rotation")
    val rotation: Int,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

/**
 * One of the ten floating trigger buttons for a profile, added in schema version 26.
 *
 * The unique index on `(profile_id, slot)` is the invariant that makes "slot 3" mean one thing: a save
 * replaces a profile's trigger set wholesale, and a duplicate slot would otherwise leave two buttons
 * claiming the same place. [slot] is deliberately stored as given rather than clamped by the database;
 * the mapper drops a row outside `0 until ActionTrigger.MAX_SLOTS` so a hand-edited or future-version row
 * cannot render an eleventh button.
 *
 * [visible] is an `INTEGER NOT NULL` column because SQLite has no boolean type. Room maps a Kotlin
 * `Boolean` to `INTEGER` 0/1, and the migration spells the column `INTEGER` so a migrated table and a
 * fresh install's table compare equal under Room's open-time schema check. The entity field stays a
 * `Boolean`; the storage detail never reaches the domain model.
 */
@Entity(
    tableName = "action_triggers",
    indices = [Index(value = ["profile_id", "slot"], unique = true)],
)
data class ActionTriggerEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "profile_id")
    val profileId: Long,

    @ColumnInfo(name = "slot")
    val slot: Int,

    @ColumnInfo(name = "sequence_id")
    val sequenceId: Long?,

    @ColumnInfo(name = "label")
    val label: String,

    @ColumnInfo(name = "x_fraction")
    val xFraction: Float,

    @ColumnInfo(name = "y_fraction")
    val yFraction: Float,

    @ColumnInfo(name = "size_dp")
    val sizeDp: Int,

    @ColumnInfo(name = "opacity_percent")
    val opacityPercent: Int,

    @ColumnInfo(name = "visible")
    val visible: Boolean,
)
