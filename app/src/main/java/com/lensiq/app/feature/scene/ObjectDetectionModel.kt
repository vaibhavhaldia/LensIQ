package com.lensiq.app.feature.scene

import android.content.Context
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object ObjectDetectionModel {

    private const val MODEL_NAME =
        "efficientdet_lite0_int8.tflite"

    private var modelBuffer: ByteBuffer? = null

    @Synchronized
    fun getBuffer(context: Context): ByteBuffer {

        val cached = modelBuffer

        if (cached != null) {
            return cached.duplicate()
                .order(ByteOrder.nativeOrder())
        }

        val bytes = context.applicationContext
            .assets
            .open(MODEL_NAME)
            .use { it.readBytes() }

        val buffer = ByteBuffer
            .allocateDirect(bytes.size)
            .order(ByteOrder.nativeOrder())

        buffer.put(bytes)
        buffer.rewind()

        modelBuffer = buffer

        Log.i(
            "LensIQModel",
            "Model loaded into direct buffer: ${bytes.size} bytes"
        )

        return buffer.duplicate()
            .order(ByteOrder.nativeOrder())
    }
}