package com.lensiq.app.feature.photo

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.UUID

class PhotoStorage(context: Context) {

    private val directory = File(
        context.applicationContext.filesDir,
        "photos"
    )

    init {
        if (!directory.isDirectory &&
            !directory.mkdirs() &&
            !directory.isDirectory
        ) {
            throw IOException(
                "Unable to create photo directory"
            )
        }
    }

    fun createPhoto(): CapturedPhoto {
        return CapturedPhoto(
            id = UUID.randomUUID().toString(),
            capturedAtEpochMs = System.currentTimeMillis()
        )
    }

    fun pendingFile(photo: CapturedPhoto): File {
        return File(
            directory,
            "lensiq-${photo.id}.pending.jpg"
        )
    }

    fun fileFor(photo: CapturedPhoto): File {
        return File(directory, photo.fileName)
    }

    fun publish(photo: CapturedPhoto): File {

        val pending = pendingFile(photo)
        val destination = fileFor(photo)

        if (!pending.isFile || pending.length() == 0L) {
            throw IOException("Captured photo is missing or empty")
        }

        if (destination.exists()) {
            throw IOException("Photo already exists")
        }

        if (!pending.renameTo(destination)) {
            throw IOException("Unable to publish photo")
        }

        return destination
    }

    fun discardPending(photo: CapturedPhoto): Boolean {

        val pending = pendingFile(photo)

        return !pending.exists() || pending.delete()
    }

    fun listPublishedPhotos(): List<CapturedPhoto> {

        val files = directory.listFiles()
            ?: throw IOException(
                "Unable to list photo directory"
            )

        return files.mapNotNull { file ->

            val name = file.name

            if (!file.isFile ||
                file.length() == 0L ||
                !name.startsWith("lensiq-") ||
                !name.endsWith(".jpg") ||
                name.endsWith(".pending.jpg")
            ) {
                return@mapNotNull null
            }

            val id = name
                .removePrefix("lensiq-")
                .removeSuffix(".jpg")

            try {
                CapturedPhoto(
                    id = id,
                    capturedAtEpochMs = file.lastModified()
                )
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    fun deletePublishedPhoto(photo: CapturedPhoto) {

        val file = fileFor(photo)

        if (file.exists() && !file.delete()) {

            throw IOException(
                "Unable to delete photograph: ${photo.id}"
            )
        }
    }
}