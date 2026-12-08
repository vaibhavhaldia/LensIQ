package com.lensiq.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.lensiq.app.feature.accessibility.TtsTestScreen
import com.lensiq.app.feature.camera.CameraModeHost
import com.lensiq.app.feature.camera.CameraScreen
import com.lensiq.app.ui.theme.LensIQTheme
import com.lensiq.app.feature.ocr.OcrTestScreen
import com.lensiq.app.feature.spatial.ArCoreCapabilityScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LensIQTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->

//                    CameraScreen(
                    CameraModeHost(
                        modifier = Modifier.padding(innerPadding)
                    )
//                Scaffold(
//                    modifier = Modifier.fillMaxSize()
//                ) { innerPadding ->
//                    //GeminiTestScreen(
//                    //TtsTestScreen(
////                    OcrTestScreen(
////                    modifier = Modifier.padding(innerPadding)
////                )
//                    ArCoreCapabilityScreen(
//                        activity = this@MainActivity,
//                        modifier = Modifier.padding(innerPadding)
//                    )
                }
            }
        }
    }
}