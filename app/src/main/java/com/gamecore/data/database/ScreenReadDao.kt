package com.gamecore.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Reads and writes per-game screen-read calibrations.
 *
 * The geometry is part of every lookup: a game rotated or resized must not silently receive rectangles
 * drawn for the old screen. The repository is the only caller that turns a row into a
 * [com.gamecore.core.screenread.ScreenReadCalibration], and it drops a row whose bank will not decode
 * rather than handing the reader a half bank.
 */
@Dao
interface ScreenReadDao {

    @Query(
        "SELECT * FROM screen_read_calibrations WHERE package_name = :packageName " +
            "ORDER BY updated_at DESC",
    )
    fun observeFor(packageName: String): Flow<List<ScreenReadCalibrationEntity>>

    @Query(
        "SELECT * FROM screen_read_calibrations WHERE package_name = :packageName " +
            "AND display_width = :width AND display_height = :height AND density_dpi = :density " +
            "LIMIT 1",
    )
    suspend fun forGeometry(
        packageName: String,
        width: Int,
        height: Int,
        density: Int,
    ): ScreenReadCalibrationEntity?

    @Query(
        "SELECT * FROM screen_read_calibrations WHERE package_name = :packageName " +
            "ORDER BY updated_at DESC LIMIT 1",
    )
    suspend fun latestFor(packageName: String): ScreenReadCalibrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: ScreenReadCalibrationEntity): Long

    @Query(
        "DELETE FROM screen_read_calibrations WHERE package_name = :packageName " +
            "AND display_width = :width AND display_height = :height AND density_dpi = :density",
    )
    suspend fun deleteForGeometry(packageName: String, width: Int, height: Int, density: Int)

    @Query("DELETE FROM screen_read_calibrations WHERE package_name = :packageName")
    suspend fun deleteFor(packageName: String)
}
