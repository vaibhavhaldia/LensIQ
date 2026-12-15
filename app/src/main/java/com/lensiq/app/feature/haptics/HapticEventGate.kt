package com.lensiq.app.feature.haptics

internal class HapticEventGate(
    private val requiredSamples: Int,
    private val ttlMs: Long,
    private val sessionStartedAtMs: Long,
    private val rearmAfterMs: Long = 1_000L
) {

    private data class Track(
        var consecutive: Int = 0,
        var announced: Boolean = false,
        var absentSinceMs: Long? = null,
        var event: HapticEvent? = null
    )

    private val tracks = mutableMapOf<String, Track>()

    private var lastAcceptedMs: Long? = null
    private var latestValidMs: Long? = null

    fun observe(
        timestampMs: Long,
        nowMs: Long,
        candidates: Map<String, HapticEvent>
    ) {

        val age = nowMs - timestampMs

        if (
            timestampMs < sessionStartedAtMs ||
            age !in 0L until ttlMs
        ) {
            invalidate()
            return
        }

        val previous = lastAcceptedMs

        // Never count the same inference result twice.
        if (previous != null && timestampMs <= previous) {
            return
        }

        // A long observation gap breaks continuity.
        if (
            previous != null &&
            timestampMs - previous >= ttlMs
        ) {
            invalidate()
        }

        lastAcceptedMs = timestampMs
        latestValidMs = timestampMs

        val iterator = tracks.iterator()

        while (iterator.hasNext()) {

            val (key, track) = iterator.next()

            if (key in candidates) continue

            track.consecutive = 0
            track.event = null

            if (!track.announced) {
                iterator.remove()
                continue
            }

            val absentSince =
                track.absentSinceMs ?: timestampMs

            track.absentSinceMs = absentSince

            if (
                timestampMs - absentSince >= rearmAfterMs
            ) {
                iterator.remove()
            }
        }

        for ((key, event) in candidates) {

            val track = tracks.getOrPut(key) {
                Track()
            }

            track.absentSinceMs = null

            track.consecutive =
                (track.consecutive + 1)
                    .coerceAtMost(requiredSamples)

            track.event = event
        }
    }

    fun ready(nowMs: Long): Map<String, HapticEvent> {

        val timestamp = latestValidMs
            ?: return emptyMap()

        if (nowMs - timestamp !in 0L until ttlMs) {
            invalidate()
            return emptyMap()
        }

        return tracks.mapNotNull { (key, track) ->

            val event = track.event

            if (
                !track.announced &&
                track.consecutive >= requiredSamples &&
                event != null
            ) {
                key to event
            } else {
                null
            }

        }.toMap()
    }

    fun acknowledge(keys: Set<String>) {

        keys.forEach { key ->
            tracks[key]?.announced = true
        }
    }

    fun invalidate() {

        latestValidMs = null

        val iterator = tracks.iterator()

        while (iterator.hasNext()) {

            val (_, track) = iterator.next()

            if (!track.announced) {

                iterator.remove()

            } else {

                track.consecutive = 0
                track.event = null
                track.absentSinceMs = null
            }
        }
    }
}