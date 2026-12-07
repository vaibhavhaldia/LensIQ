package com.lensiq.app.feature.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.Color as AndroidColor
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.text.Text as RecognizedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun OcrTestScreen(
    modifier: Modifier = Modifier
) {

    var client by remember {
        mutableStateOf<OcrClient?>(null)
    }

    var bitmap by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var isProcessing by remember {
        mutableStateOf(false)
    }

    var result by remember {
        mutableStateOf<RecognizedText?>(null)
    }

    var latencyMs by remember {
        mutableStateOf<Long?>(null)
    }

    var accuracy by remember {
        mutableStateOf<OcrAccuracy?>(null)
    }

    var error by remember {
        mutableStateOf<String?>(null)
    }

    var textSizePx by remember {
        mutableStateOf(64)
    }

    DisposableEffect(Unit) {

        val instance = OcrClient()
        client = instance

        onDispose {
            instance.close()
            client = null
        }
    }

    LaunchedEffect(textSizePx) {

        bitmap = withContext(Dispatchers.Default) {
            createOcrTestBitmap(
                textSizePx = textSizePx.toFloat()
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),

        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text("LensIQ — OCR Test")

        Text("Text size: $textSizePx px")

        listOf(64, 32, 16, 8)
            .chunked(2)
            .forEach { sizes ->

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {

                    sizes.forEach { size ->

                        Button(
                            modifier = Modifier.weight(1f),

                            enabled = !isProcessing &&
                                    textSizePx != size,

                            onClick = {
                                bitmap = null
                                result = null
                                accuracy = null
                                latencyMs = null
                                error = null

                                textSizePx = size
                            }
                        ) {
                            Text("$size px")
                        }
                    }
                }
            }

        bitmap?.let { image ->

            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Sample image for text recognition",
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(
            enabled = bitmap != null &&
                    client != null &&
                    !isProcessing,

            onClick = {

                val image = bitmap
                val activeClient = client

                if (image != null && activeClient != null) {

                    isProcessing = true
                    error = null
                    result = null
                    latencyMs = null

                    val submittedTextSize = textSizePx

                    activeClient.recognize(
                        bitmap = image,

                        onSuccess = { text, latency ->

                            result = text
                            latencyMs = latency

                            val evaluation = OcrAccuracyEvaluator.evaluate(
                                groundTruth = OCR_GROUND_TRUTH,
                                prediction = text.text
                            )

                            Log.i(
                                "LensIQOCRBenchmark",

                                "textSizePx=$submittedTextSize, " +
                                        "imageWidth=${image.width}, " +
                                        "imageHeight=${image.height}, " +
                                        "latencyMs=$latency, " +
                                        "characterEdits=${evaluation.characterEdits}, " +
                                        "referenceChars=${evaluation.referenceCharacters}, " +
                                        "wordEdits=${evaluation.wordEdits}, " +
                                        "referenceWords=${evaluation.referenceWords}, " +
                                        "cer=${evaluation.cer}, " +
                                        "wer=${evaluation.wer}"
                            )

                            accuracy = evaluation
                            isProcessing = false

                            logOcrStructure(text)
                        },

                        onFailure = { exception ->

                            error = exception.message
                                ?: "Text recognition failed"

                            isProcessing = false
                        }
                    )
                }
            }
        ) {
            Text(
                if (isProcessing) "Recognizing..."
                else "Recognize text"
            )
        }

        error?.let {
            Text("Error: $it")
        }

        latencyMs?.let {
            Text("OCR latency: $it ms")
        }

        accuracy?.let { metrics ->

            Text(
                text = "CER: %.2f%%".format(
                    Locale.US,
                    metrics.cer * 100
                )
            )

            Text(
                text = "WER: %.2f%%".format(
                    Locale.US,
                    metrics.wer * 100
                )
            )

            Text(
                "Character edits: " +
                        "${metrics.characterEdits}/" +
                        "${metrics.referenceCharacters}"
            )

            Text(
                "Word edits: " +
                        "${metrics.wordEdits}/" +
                        "${metrics.referenceWords}"
            )
        }

        result?.let { recognized ->

            Text("Recognized text")

            Text(
                recognized.text.ifBlank {
                    "No text detected"
                }
            )

            Text(
                "Text blocks: ${recognized.textBlocks.size}"
            )
        }
    }
}

private const val OCR_GROUND_TRUTH =
    "LENSIQ OCR TEST\n" +
            "Reception 204\n" +
            "OPEN 9 AM"

private fun createOcrTestBitmap(
    textSizePx: Float
): Bitmap {

    val bitmap = Bitmap.createBitmap(
        1000,
        500,
        Bitmap.Config.ARGB_8888
    )

    val canvas = Canvas(bitmap)

    canvas.drawColor(AndroidColor.WHITE)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.BLACK
        textSize = textSizePx
        typeface = Typeface.create(
            Typeface.SANS_SERIF,
            Typeface.BOLD
        )
    }

    canvas.drawText("LENSIQ OCR TEST", 40f, 110f, paint)
    canvas.drawText("Reception 204", 40f, 210f, paint)
    canvas.drawText("OPEN 9 AM", 40f, 400f, paint)

    return bitmap
}

private fun logOcrStructure(result: RecognizedText) {

    val blocks = result.textBlocks

    val lines = blocks.flatMap { it.lines }

    val elements = lines.flatMap { it.elements }

    val symbols = elements.flatMap { it.symbols }

    Log.i(
        "LensIQOCR",
        "blocks=${blocks.size}, " +
                "lines=${lines.size}, " +
                "elements=${elements.size}, " +
                "symbols=${symbols.size}"
    )

    blocks.forEachIndexed { index, block ->

        Log.d(
            "LensIQOCR",
            "Block $index: box=${block.boundingBox}"
        )
    }
}