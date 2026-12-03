package com.lensiq.app.feature.accessibility

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale
import java.util.UUID

@Composable
fun TtsTestScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var engine by remember {
        mutableStateOf<TextToSpeech?>(null)
    }

    var isReady by remember {
        mutableStateOf(false)
    }

    var status by remember {
        mutableStateOf("Initializing speech engine...")
    }

    DisposableEffect(context) {

        val handler = Handler(Looper.getMainLooper())
        var disposed = false

        isReady = false
        status = "Initializing speech engine..."

        val tts = TextToSpeech(
            context.applicationContext
        ) { result ->

            handler.post {
                if (!disposed) {
                    if (result == TextToSpeech.SUCCESS) {

                        val languageResult =
                            engine?.setLanguage(Locale.ENGLISH)

                        val voice = engine?.voice

                        android.util.Log.d(
                            "LensIQTTS",
                            "Engine: ${engine?.defaultEngine}, " +
                                    "Voice: ${voice?.name}, " +
                                    "Locale: ${voice?.locale}, " +
                                    "Network required: " +
                                    "${voice?.isNetworkConnectionRequired}"
                        )

                        isReady = languageResult != null &&
                                languageResult >=
                                TextToSpeech.LANG_AVAILABLE

                        status = if (isReady) {
                            "Speech engine ready"
                        } else {
                            "English speech data unavailable"
                        }

                    } else {
                        status = "TTS initialization failed"
                    }
                }
            }
        }

        engine = tts

        onDispose {
            disposed = true
            tts.stop()
            tts.shutdown()

            engine = null
            isReady = false
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        engine?.stop()

        if (isReady) {
            status = "Speech stopped"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement =
            Arrangement.spacedBy(16.dp)
    ) {
        Text("LensIQ — Speech engine test")

        Text(status)

        Button(
            enabled = isReady,
            onClick = {
                if (
                    lifecycleOwner.lifecycle.currentState
                        .isAtLeast(Lifecycle.State.RESUMED)
                ) {
                    engine?.setSpeechRate(1.25f)
                    engine?.setPitch(2.5f)
                    val result = engine?.speak(
                        "Lens IQ is an assistive visual intelligence " +
                                "application that combines local object " +
                                "detection and cloud scene understanding.",
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        UUID.randomUUID().toString()
                    )

                    status = if (
                        result == TextToSpeech.SUCCESS
                    ) {
                        "Speech request accepted"
                    } else {
                        "Unable to request speech"
                    }
                }
            }
        ) {
            Text("Speak test sentence")
        }

        Button(
            enabled = isReady,
            onClick = {
                engine?.stop()
                status = "Speech stopped"
            }
        ) {
            Text("Stop speech")
        }
    }
}