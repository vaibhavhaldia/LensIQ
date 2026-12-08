package com.lensiq.app.feature.camera

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.ar.core.examples.kotlin.helloar.HelloArActivity

@Composable
fun CameraModeHost(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var spatialOpen by rememberSaveable {
        mutableStateOf(false)
    }

    var cameraGeneration by rememberSaveable {
        mutableIntStateOf(0)
    }

    val spatialLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            spatialOpen = false
            cameraGeneration++
        }

    if (spatialOpen) {

        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Spatial mode")
        }

    } else {

        key(cameraGeneration) {

            CameraPreview(
                modifier = modifier,

                onSpatialHandoff = { cameraReleased ->

                    if (cameraReleased) {

                        try {
                            spatialOpen = true

                            spatialLauncher.launch(
                                Intent(
                                    context,
                                    HelloArActivity::class.java
                                )
                            )

                        } catch (e: Exception) {

                            spatialOpen = false
                            cameraGeneration++

                            Toast.makeText(
                                context,
                                "Unable to open spatial mode",
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                    } else {

                        cameraGeneration++

                        Toast.makeText(
                            context,
                            "Camera handoff failed. Restarting camera.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )
        }
    }
}