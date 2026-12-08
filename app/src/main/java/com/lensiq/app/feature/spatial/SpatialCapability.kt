package com.lensiq.app.feature.spatial

import com.google.ar.core.Config
import com.google.ar.core.Session

enum class SpatialCapability {
    DEPTH,
    GEOMETRY,
    UNAVAILABLE
}

internal fun configureSpatialSession(
    session: Session
): SpatialCapability {

    val depthSupported = session.isDepthModeSupported(
        Config.DepthMode.AUTOMATIC
    )

    val config = session.config.apply {

        planeFindingMode =
            Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL

        depthMode = if (depthSupported) {
            Config.DepthMode.AUTOMATIC
        } else {
            Config.DepthMode.DISABLED
        }
    }

    session.configure(config)

    return if (depthSupported) {
        SpatialCapability.DEPTH
    } else {
        SpatialCapability.GEOMETRY
    }
}