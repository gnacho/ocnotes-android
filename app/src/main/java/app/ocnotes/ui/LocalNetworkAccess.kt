package app.ocnotes.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

// Android 17 (API 37) blocks app traffic to local network addresses unless the
// runtime ACCESS_LOCAL_NETWORK permission is granted. This app talks to
// self-hosted servers that often live on the LAN, and without the permission a
// TCP connection to a private IP just times out after 30 seconds.
const val LOCAL_NETWORK_PERMISSION_SDK = 37

/** Whether the app still has to ask for ACCESS_LOCAL_NETWORK. */
fun shouldRequestLocalNetworkPermission(sdkInt: Int, granted: Boolean): Boolean =
    sdkInt >= LOCAL_NETWORK_PERMISSION_SDK && !granted

/** Whether the running device and grant state require the runtime request. */
fun needsLocalNetworkPermission(context: Context): Boolean =
    shouldRequestLocalNetworkPermission(
        Build.VERSION.SDK_INT,
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) ==
            PackageManager.PERMISSION_GRANTED,
    )

/**
 * Asks for local network access once the UI is up on Android 17+. The login
 * button checks it again before signing in, so a denial is retried there.
 */
@Composable
fun RequestLocalNetworkPermission() {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (needsLocalNetworkPermission(context)) {
            launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
}
