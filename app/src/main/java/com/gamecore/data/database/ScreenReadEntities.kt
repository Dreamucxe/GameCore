package com.gamecore.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One game's screen-read calibration, added in schema version 27.
 *
 * The rectangles are pixel coordinates on the display the calibration was made for, so the geometry
 * columns are part of the identity rather than metadata: the same game rotated or resized is a different
 * row, and the reader refuses a row that does not match the frame it is looking at. [bank] is the encoded
 * glyph templates — normalised shapes, never pixels or frames — through
 * [com.gamecore.core.screenread.GlyphBankCodec].
 *
 * [fpsValue] and [pingValue] are the values the user confirmed. They are not a stored reading; they are
 * the digit counts the reader must find in each rectangle, which is what keeps a shattered glyph from
 * being read as a different-length number.
 */
@Entity(
    tableName = "screen_read_calibrations",
    indices = [
        Index(
            value = ["package_name", "display_width", "display_height", "density_dpi"],
            unique = true,
        ),
    ],
)
data class ScreenReadCalibrationEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "package_name")
    val packageName: String,

    @ColumnInfo(name = "display_width")
    val displayWidth: Int,

    @ColumnInfo(name = "display_height")
    val displayHeight: Int,

    @ColumnInfo(name = "density_dpi")
    val densityDpi: Int,

    @ColumnInfo(name = "fps_left")
    val fpsLeft: Int,

    @ColumnInfo(name = "fps_top")
    val fpsTop: Int,

    @ColumnInfo(name = "fps_right")
    val fpsRight: Int,

    @ColumnInfo(name = "fps_bottom")
    val fpsBottom: Int,

    @ColumnInfo(name = "ping_left")
    val pingLeft: Int,

    @ColumnInfo(name = "ping_top")
    val pingTop: Int,

    @ColumnInfo(name = "ping_right")
    val pingRight: Int,

    @ColumnInfo(name = "ping_bottom")
    val pingBottom: Int,

    @ColumnInfo(name = "fps_value")
    val fpsValue: Int,

    @ColumnInfo(name = "ping_value")
    val pingValue: Int,

    /** [com.gamecore.core.screenread.GlyphBankCodec] output. Nullable so a damaged row degrades to "recalibrate". */
    @ColumnInfo(name = "bank")
    val bank: ByteArray?,

    @ColumnInfo(name = "updated_at")
    val updatedAtMillis: Long,
) {
    // Room warns about equals/hashCode on an entity carrying a ByteArray; it is never used as a map key.
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = id.hashCode()
}
