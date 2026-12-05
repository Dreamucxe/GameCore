package com.gamecore.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.gamecore.MainActivity
import com.gamecore.R
import com.gamecore.data.repository.StatsSnapshotCache
import com.gamecore.ui.Destination
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The Quick Settings reading: CPU and temperature from the last snapshot the monitor took.
 *
 * This tile does not sample anything. It reads [StatsSnapshotCache], which the one
 * monitor loop fills while it is already running, so adding the tile cannot start a
 * second `/proc/stat` reader or keep the app awake. When the cache is older than the
 * window the cache considers current, the tile says there is no recent reading rather
 * than presenting a stale number as live.
 *
 * Tapping opens the Performance screen, where the same figures have their full
 * context. Like the quick-trigger tile, this is a button rather than a switch:
 * `STATE_INACTIVE` is the honest state, because the tile does not control anything.
 */
@AndroidEntryPoint
class StatsTileService : TileService() {

    @Inject lateinit var cache: StatsSnapshotCache

    override fun onStartListening() {
        super.onStartListening()
        describe()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        describe()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { openPerformance() } else openPerformance()
    }

    private fun describe() {
        val tile = qsTile ?: return
        val summary = cache.latest()?.summary(System.currentTimeMillis())
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = getString(R.string.tile_stats_label)
            tile.subtitle = summary ?: getString(R.string.tile_stats_no_reading)
        } else {
            // Subtitles arrived in API 29. Below that the label is the only line the
            // tile has, so the reading goes there; with nothing fresh, the app name
            // identifies the tile instead of leaving it blank.
            tile.label = summary ?: getString(R.string.tile_stats_label)
        }
        tile.updateTile()
    }

    private fun openPerformance() {
        val intent = Intent(this, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .putExtra(MainActivity.EXTRA_DESTINATION, Destination.Performance.EXTERNAL)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapseOnUpsideDownCake(intent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun startActivityAndCollapseOnUpsideDownCake(intent: Intent) {
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        startActivityAndCollapse(pending)
    }
}
