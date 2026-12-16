package com.example.share_link

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log

/**
 * Quick Settings tile that starts/stops sharing. Uses the same checks as the app ([AppActions]);
 * when something stops a start, it opens the app, which shows the problem.
 */
class ShareTileService : TileService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    // The service updates the state from any thread; the tile is only touched on the main thread.
    private val shareListener: (ShareSnapshot) -> Unit = { mainHandler.post(::refresh) }

    override fun onStartListening() {
        super.onStartListening()
        ShareState.addListener(shareListener)
        refresh()
    }

    override fun onStopListening() {
        ShareState.removeListener(shareListener)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val status = tileStatus(ShareState.current.status)
        when {
            // Stopping is always allowed, even on the lock screen.
            status.isActive -> stop()
            // The subtitle says "Tap to see the problem".
            status == TileStatus.ERROR -> openApp()
            // Starting shares the phone's connection, so it needs an unlocked phone.
            isLocked -> unlockAndRun { start() }
            else -> start()
        }
    }

    private fun start() {
        val started = try {
            AppActions.startSharing(this)
        } catch (e: IllegalStateException) {
            // Android refused to start a service from here (includes
            // ForegroundServiceStartNotAllowedException); the app can start it.
            Log.w(TAG, "Tile couldn't start the service", e)
            false
        }
        if (!started) openApp()
        refresh()
    }

    private fun stop() {
        AppActions.stopSharing(this)
        refresh()
    }

    /** Collapses the shade and opens the app, which shows any error. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, flags))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val status = tileStatus(ShareState.current.status)
        tile.state = if (status.isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_share)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_share)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = getString(subtitleFor(status))
        tile.updateTile()
    }

    private fun subtitleFor(status: TileStatus) = when (status) {
        TileStatus.OFF -> R.string.tile_off
        TileStatus.STARTING -> R.string.tile_starting
        TileStatus.SHARING -> R.string.tile_sharing
        TileStatus.ERROR -> R.string.tile_error
    }
}
