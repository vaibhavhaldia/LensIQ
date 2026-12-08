package com.google.ar.core.examples.kotlin.helloar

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
            "Tracking unavailable"
        )
    }

    val candidates = frame.hitTest(xPx, yPx)
        .mapNotNull { hit ->

            val trackable = hit.trackable

            if (trackable.trackingState != TrackingState.TRACKING) {
                return@mapNotNull null
            }

            val source = when (trackable) {

                is DepthPoint -> SpatialSource.DEPTH

                is Plane -> {
                    if (trackable.subsumedBy != null ||
                        !trackable.isPoseInPolygon(hit.hitPose)
                    ) {
                        return@mapNotNull null
                    }

                    SpatialSource.PLANE
                }

                is Point -> {
                    if (trackable.orientationMode !=
                        Point.OrientationMode.ESTIMATED_SURFACE_NORMAL
                    ) {
                        return@mapNotNull null
                    }

                    SpatialSource.FEATURE_POINT
                }

                else -> return@mapNotNull null
            }

            val distance = hit.distance

            if (!distance.isFinite() || distance <= 0f) {
                return@mapNotNull null
            }

            SpatialEstimate.Available(distance, source)
        }

    return candidates.minWithOrNull(
        compareBy<SpatialEstimate.Available> {
            it.source.ordinal
        }.thenBy {
            it.distanceMeters
        }
    ) ?: SpatialEstimate.Unavailable(
        "No suitable surface detected"
    )
}