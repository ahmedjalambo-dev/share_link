package com.example.share_link

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

/**
 * Start/stop actions with their pre-checks, shared by the app ([MainActivity]) and the Quick
 * Settings tile ([ShareTileService]). Failures are reported through [ShareState], so the app
 * shows the same error card whichever started it.
 */
object AppActions {

    /** Runs the pre-start checks and starts sharing. False if a check failed (state shows why). */
    fun startSharing(context: Context): Boolean {
        val status = ShareState.current.status
        if (status == ShareStatus.STARTING || status == ShareStatus.RUNNING) return true

        val error = sharePreflightError(context)
        if (error != null) {
            ShareState.update { ShareSnapshot(status = ShareStatus.ERROR, errorCode = error) }
            return false
        }
        ShareService.start(context)
        return true
    }

    fun stopSharing(context: Context) {
        ShareService.stop(context)
        // Clears an error left by a failed start (the service may not be running at all).
        ShareState.update { if (it.status == ShareStatus.ERROR) ShareSnapshot() else it }
    }

    /** Also run by [ShareService] itself when started from the notification's Start button. */
    internal fun sharePreflightError(context: Context): String? {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)) {
            return ErrorCodes.P2P_UNSUPPORTED
        }
        if (!hasRequiredPermissions(context)) return ErrorCodes.PERMISSION_DENIED
        if (!wifiManager(context).isWifiEnabled) return ErrorCodes.WIFI_DISABLED
        val wifi = NetworkUtils.findWifiNetwork(context) ?: return ErrorCodes.WIFI_NOT_CONNECTED
        // A router on 192.168.49.x clashes with the group's addresses and this phone's internet
        // would stop as soon as sharing starts.
        val link = context.getSystemService(ConnectivityManager::class.java)?.getLinkProperties(wifi)
        if (link != null && NetworkUtils.isOnDirectSubnet(link)) return ErrorCodes.WIFI_SUBNET_CONFLICT
        if (locationRequiredButOff(context)) return ErrorCodes.LOCATION_DISABLED
        return null
    }

    /** Permissions without which Wi-Fi Direct can't work. */
    fun requiredPermissions(): List<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun isGranted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun hasRequiredPermissions(context: Context) = requiredPermissions().all { isGranted(context, it) }

    private fun wifiManager(context: Context) =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    /** Android 12 and below only allow Wi-Fi Direct while Location is on. */
    private fun locationRequiredButOff(context: Context): Boolean {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.S_V2) return false
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return !LocationManagerCompat.isLocationEnabled(locationManager)
    }
}
