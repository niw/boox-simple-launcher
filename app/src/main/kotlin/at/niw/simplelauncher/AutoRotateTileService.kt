package at.niw.simplelauncher

import android.app.PendingIntent
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.Display
import android.view.Surface

// NOTE: Toggles the system-wide auto-rotate setting from a Quick Settings tile.
// Writing ACCELEROMETER_ROTATION needs the WRITE_SETTINGS special permission, which a
// non-system app can only get through a one-time manual grant, so an ungranted tap
// bounces to that grant screen instead of failing silently.
class AutoRotateTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.System.canWrite(this)) {
            requestWriteSettings()
            return
        }
        if (isAutoRotateEnabled()) {
            disableAutoRotate()
        } else {
            Settings.System.putInt(
                contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                1,
            )
        }
        updateTile()
    }

    // NOTE: Turning off auto-rotate locks the display to USER_ROTATION. Pin that to the
    // orientation currently on screen first, otherwise the display snaps back to the
    // stale locked rotation instead of staying where the user left it.
    private fun disableAutoRotate() {
        Settings.System.putInt(
            contentResolver,
            Settings.System.USER_ROTATION,
            currentRotation(),
        )
        Settings.System.putInt(
            contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            0,
        )
    }

    private fun currentRotation(): Int {
        val display = getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
        return display?.rotation ?: Surface.ROTATION_0
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val enabled = Settings.System.canWrite(this) && isAutoRotateEnabled()
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    private fun isAutoRotateEnabled(): Boolean =
        Settings.System.getInt(
            contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            0,
        ) == 1

    private fun requestWriteSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.fromParts("package", packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent =
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
