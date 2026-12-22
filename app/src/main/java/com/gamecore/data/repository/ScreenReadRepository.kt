package com.gamecore.data.repository

import com.gamecore.core.common.IoDispatcher
import com.gamecore.core.screenread.CounterRect
import com.gamecore.core.screenread.CounterSetup
import com.gamecore.core.screenread.GlyphBankCodec
import com.gamecore.core.screenread.ScreenReadCalibration
import com.gamecore.core.system.DisplayReader
import com.gamecore.data.database.ScreenReadCalibrationEntity
import com.gamecore.data.database.ScreenReadDao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The per-game calibrations behind screen-read FPS and ping.
 *
 * A calibration is only valid for the display it was made on. [calibrationFor] therefore reads the
 * current display and requires an exact geometry match; a game rotated or resized is answered with null
 * and the UI offers to calibrate again, rather than aiming yesterday's rectangles at today's screen.
 *
 * A row whose glyph bank will not decode is treated the same way. The alternative — handing the reader
 * an empty or partial bank — would classify every digit against whatever few templates survived, which is
 * exactly the confident-wrong outcome the self-check exists to prevent.
 */
@Singleton
class ScreenReadRepository @Inject constructor(
    private val dao: ScreenReadDao,
    private val display: DisplayReader,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    fun observe(packageName: String): Flow<List<ScreenReadCalibration>> =
        dao.observeFor(packageName).map { rows -> rows.mapNotNull(::toModel) }

    /**
     * The calibration for [packageName] on the display as it is right now, or null.
     *
     * The display read is the same one the sampler will mirror, so a match here is a match against the
     * pixels the reader will actually see.
     */
    suspend fun calibrationFor(packageName: String): ScreenReadCalibration? = withContext(io) {
        val reading = display.read()
        if (reading.widthPixels <= 0 || reading.heightPixels <= 0) return@withContext null
        val row = dao.forGeometry(
            packageName = packageName,
            width = reading.widthPixels,
            height = reading.heightPixels,
            density = reading.densityDpi,
        ) ?: return@withContext null
        toModel(row)
    }

    /** The newest calibration for a game, whatever screen it was made on. Used to prefill the editor. */
    suspend fun latestFor(packageName: String): ScreenReadCalibration? = withContext(io) {
        dao.latestFor(packageName)?.let(::toModel)
    }

    suspend fun save(calibration: ScreenReadCalibration): Unit = withContext(io) {
        dao.upsert(
            ScreenReadCalibrationEntity(
                packageName = calibration.packageName,
                displayWidth = calibration.displayWidth,
                displayHeight = calibration.displayHeight,
                densityDpi = calibration.densityDpi,
                fpsLeft = calibration.setup.fpsRect.left,
                fpsTop = calibration.setup.fpsRect.top,
                fpsRight = calibration.setup.fpsRect.right,
                fpsBottom = calibration.setup.fpsRect.bottom,
                pingLeft = calibration.setup.pingRect.left,
                pingTop = calibration.setup.pingRect.top,
                pingRight = calibration.setup.pingRect.right,
                pingBottom = calibration.setup.pingRect.bottom,
                fpsValue = calibration.setup.fps,
                pingValue = calibration.setup.ping,
                bank = GlyphBankCodec.encode(calibration.bank),
                updatedAtMillis = calibration.updatedAtMillis,
            ),
        )
    }

    /** Removes every calibration for a game, across every screen it was made on. */
    suspend fun deleteFor(packageName: String): Unit = withContext(io) {
        dao.deleteFor(packageName)
    }

    suspend fun deleteForGeometry(
        packageName: String,
        width: Int,
        height: Int,
        density: Int,
    ): Unit = withContext(io) {
        dao.deleteForGeometry(packageName, width, height, density)
    }

    /**
     * Maps a row, or null when any part of it is unusable.
     *
     * Deliberately total: a corrupt row is one game asking to be calibrated again, not an exception on
     * the way to drawing a HUD.
     */
    private fun toModel(row: ScreenReadCalibrationEntity): ScreenReadCalibration? {
        val bank = GlyphBankCodec.decode(row.bank) ?: return null
        if (row.displayWidth <= 0 || row.displayHeight <= 0) return null
        val setup = runCatching {
            val fpsRect = CounterRect(row.fpsLeft, row.fpsTop, row.fpsRight, row.fpsBottom)
            val pingRect = CounterRect(row.pingLeft, row.pingTop, row.pingRight, row.pingBottom)
            if (fpsRect.right >= row.displayWidth || pingRect.right >= row.displayWidth) return null
            if (fpsRect.bottom >= row.displayHeight || pingRect.bottom >= row.displayHeight) return null
            CounterSetup(
                fps = row.fpsValue,
                ping = row.pingValue,
                fpsRect = fpsRect,
                pingRect = pingRect,
            )
        }.getOrNull() ?: return null
        return ScreenReadCalibration(
            packageName = row.packageName,
            displayWidth = row.displayWidth,
            displayHeight = row.displayHeight,
            densityDpi = row.densityDpi,
            setup = setup,
            bank = bank,
            updatedAtMillis = row.updatedAtMillis,
        )
    }
}
