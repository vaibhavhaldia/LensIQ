package com.lensiq.app.feature.haptics

import android.os.SystemClock
import android.util.Log
import androidx.annotation.MainThread
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner

@MainThread
internal class CameraHapticSession(
    val controller: HapticFeedbackController,
    private val lifecycleOwner: LifecycleOwner
) {

    private var active: HapticCoordinator? = null

    fun start(ocrTtlMs: Long): HapticCoordinator {

        stop()

        return HapticCoordinator(
            sessionStartedAtMs = SystemClock.uptimeMillis(),
            ocrTtlMs = ocrTtlMs
        ).also {
            active = it
        }
    }

    fun isCurrent(
        coordinator: HapticCoordinator
    ): Boolean {

        return active === coordinator &&
                lifecycleOwner.lifecycle.currentState
                    .isAtLeast(Lifecycle.State.RESUMED)
    }

    fun submit(
        coordinator: HapticCoordinator,
        event: HapticEvent
    ): Boolean {

        if (!isCurrent(coordinator)) return false

        return controller.play(event)
    }

    fun stop(
        expected: HapticCoordinator? = null
    ) {

        if (expected != null && active !== expected) {
            return
        }

        active = null

        controller.cancel()
    }

    fun confirmationForCapture(): (Long) -> Unit {

        val coordinator = active ?: return { _ -> }

        if (!isCurrent(coordinator)) return { _ -> }

        var delivered = false

        return confirmation@{ publishedAtNs ->

            if (
                delivered ||
                !isCurrent(coordinator)
            ) {
                return@confirmation
            }

            delivered = true

            val event = coordinator.onPhotoCaptured(
                nowMs = SystemClock.uptimeMillis()
            )

            // Capture takes priority over automatic feedback.
            controller.cancel()

            val dispatchAtNs =
                SystemClock.elapsedRealtimeNanos()

            val submitted = submit(coordinator, event)

            val dispatchMs =
                (dispatchAtNs - publishedAtNs) / 1_000_000.0

            Log.i(
                "LensIQHapticCapture",
                "event=PHOTO_CAPTURED, " +
                        "publicationToDispatchMs=$dispatchMs, " +
                        "submitted=$submitted"
            )
        }
    }
}