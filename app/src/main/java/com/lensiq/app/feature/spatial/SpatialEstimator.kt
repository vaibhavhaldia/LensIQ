package com.lensiq.app.feature.spatial

import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.TrackingState

enum class SpatialSource {
    DEPTH,
    PLANE,
    FEATURE_POINT
}

sealed interface SpatialEstimate {

    data class Available(
        val distanceMeters: Float,
        val source: SpatialSource
    ) : SpatialEstimate

    data class Unavailable(
        val reason: String
    ) : SpatialEstimate
}

internal fun estimateSurfaceDistance(
    frame: Frame,
    xPx: Float,
    yPx: Float
): SpatialEstimate {

    if (frame.camera.trackingState != TrackingState.TRACKING) {
        return SpatialEstimate.Unavailable(
            "Spatial tracking unavailable"
        )
    }

    for (hit in frame.hitTest(xPx, yPx)) {

        val trackable = hit.trackable

        if (trackable.trackingState != TrackingState.TRACKING) {
            continue
        }

        val source = when (trackable) {

            is DepthPoint -> SpatialSource.DEPTH

            is Plane -> {
                if (!trackable.isPoseInPolygon(hit.hitPose)) {
                    continue
                }

                SpatialSource.PLANE
            }

            is Point -> {
                if (
                    trackable.orientationMode !=
                    Point.OrientationMode.ESTIMATED_SURFACE_NORMAL
                ) {
                    continue
                }

                SpatialSource.FEATURE_POINT
            }

            else -> continue
        }

        val distance = hit.distance

        if (!distance.isFinite() || distance <= 0f) {
            continue
        }

        return SpatialEstimate.Available(
            distanceMeters = distance,
            source = source
        )
    }

    return SpatialEstimate.Unavailable(
        "No suitable spatial surface detected"
    )
}