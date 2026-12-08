package com.lensiq.app.feature.spatial

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun ArCoreCapabilityScreen(
    activity: Activity,
    modifier: Modifier = Modifier
) {
    var status by remember {
        mutableStateOf("Not checked")
    }

    var checking by remember {
        mutableStateOf(false)
    }

    var installRequested by rememberSaveable {
        mutableStateOf(false)
    }

    LaunchedEffect(checking) {

        if (!checking) return@LaunchedEffect

        try {
            val apk = ArCoreApk.getInstance()

            var availability = apk.checkAvailability(activity)

            repeat(20) {
                if (availability.isTransient) {
                    delay(250L)
                    availability = apk.checkAvailability(activity)
                }
            }

            Log.i("LensIQARCore", "Availability=$availability")

            if (!availability.isSupported) {
                status = "ARCore unavailable: $availability"
                return@LaunchedEffect
            }

            val permissionGranted =
                ContextCompat.checkSelfPermission(
                    activity,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED

            if (!permissionGranted) {
                status = "Grant camera permission first."
                return@LaunchedEffect
            }

            val installation = apk.requestInstall(
                activity,
                !installRequested
            )

            if (
                installation ==
                ArCoreApk.InstallStatus.INSTALL_REQUESTED
            ) {
                installRequested = true
                status = "Complete installation, then check again."
                return@LaunchedEffect
            }

            installRequested = false

            val depthSupported = withContext(Dispatchers.IO) {

                val session = Session(
                    activity.applicationContext
                )

                try {
                    val capability = configureSpatialSession(session)

                    Log.i(
                        "LensIQARCore",
                        "Configured spatial capability: $capability"
                    )

                    capability == SpatialCapability.DEPTH
                } finally {
                    session.close()
                }
            }

            status = "ARCore supported\n" +
                    "Automatic depth supported: $depthSupported"

            Log.i(
                "LensIQARCore",
                "model=${Build.MODEL}, " +
                        "depthSupported=$depthSupported"
            )

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("LensIQARCore", "Capability check failed", e)

            status = "ARCore check failed: " +
                    e.javaClass.simpleName
        } finally {
            checking = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),

        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text("LensIQ — Spatial capability test")

        Text("Device: ${Build.MODEL}")

        Text("Android: ${Build.VERSION.RELEASE}")

        Button(
            enabled = !checking,
            onClick = { checking = true }
        ) {
            Text(
                if (checking) "Checking..."
                else "Check ARCore capabilities"
            )
        }

        Text(status)
    }
}