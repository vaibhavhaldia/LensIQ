package com.lensiq.app.feature.camera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.lensiq.app.R
import com.lensiq.app.feature.library.PhotoLibraryActivity

@Composable
fun CameraScreen(
    modifier: Modifier = Modifier
) {

    val context = LocalContext.current

    fun cameraGranted(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

    var hasPermission by remember {
        mutableStateOf(cameraGranted())
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasPermission = granted
        }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasPermission = cameraGranted()
    }

    if (hasPermission) {

        CameraModeHost(
            modifier = modifier.fillMaxSize()
        )

    } else {

        CameraPermissionScreen(

            modifier = modifier,

            onRequestPermission = {

                permissionLauncher.launch(
                    Manifest.permission.CAMERA
                )
            },

            onOpenSettings = {

                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts(
                            "package",
                            context.packageName,
                            null
                        )
                    )
                )
            },

            onOpenLibrary = {

                context.startActivity(
                    Intent(
                        context,
                        PhotoLibraryActivity::class.java
                    )
                )
            }
        )
    }
}

@Composable
private fun CameraPermissionScreen(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {

    val background = Color(0xFF0B1018)
    val accent = Color(0xFF4CE0C5)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Image(
                painter = painterResource(R.drawable.lensiq_logo),
                contentDescription = null,
                modifier = Modifier.size(120.dp)
            )

            Text(
                text = "LensIQ",
                color = Color.White,
                style = MaterialTheme.typography.displaySmall
            )

            Text(
                text = "Understand your surroundings.",
                color = Color(0xFFA0ABB9),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            Text(
                text = "Camera access is required for object " +
                        "detection, text recognition and spatial mode.",
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = background
                )
            ) {
                Text("Enable camera")
            }

            TextButton(onClick = onOpenSettings) {
                Text(
                    text = "Permission settings",
                    color = accent
                )
            }

            TextButton(onClick = onOpenLibrary) {
                Text(
                    text = "Open photo library",
                    color = Color.White
                )
            }

            Text(
                text = "On-device AI works without internet.",
                color = Color(0xFFA0ABB9),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
        }
    }
}