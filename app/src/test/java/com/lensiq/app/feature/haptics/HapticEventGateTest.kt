package com.lensiq.app.feature.haptics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HapticEventGateTest {

    private val person = listOf(
        HapticDetection("person", 0.92f)
    )

    private fun coordinator(
        cooldownMs: Long = 2_000L
    ) = HapticCoordinator(
        sessionStartedAtMs = 0L,
        ocrTtlMs = 2_000L,
        cooldownMs = cooldownMs
    )

    @Test
    fun requiresThreeDistinctObservations() {

        val c = coordinator()

        c.observeObjects(person, 100L, 100L)
        assertNull(c.nextEvent(100L))

        c.observeObjects(person, 300L, 300L)
        assertNull(c.nextEvent(300L))

        c.observeObjects(person, 500L, 500L)

        assertEquals(
            HapticType.PERSON_DETECTED,
            c.nextEvent(500L)?.type
        )
    }

    @Test
    fun duplicateTimestampsDoNotCount() {

        val c = coordinator()

        repeat(10) {
            c.observeObjects(person, 100L, 100L)
        }

        assertNull(c.nextEvent(100L))
    }

    @Test
    fun unchangedSceneDoesNotRepeat() {

        val c = coordinator()

        for (t in 100L..500L step 200L) {
            c.observeObjects(person, t, t)
        }

        assertEquals(
            HapticType.PERSON_DETECTED,
            c.nextEvent(500L)?.type
        )

        for (t in 700L..10_700L step 200L) {

            c.observeObjects(person, t, t)

            assertNull(c.nextEvent(t))
        }
    }

    @Test
    fun confirmedAbsenceRearmsDetection() {

        val c = coordinator(cooldownMs = 0L)

        for (t in 100L..500L step 200L) {
            c.observeObjects(person, t, t)
        }

        assertEquals(
            HapticType.PERSON_DETECTED,
            c.nextEvent(500L)?.type
        )

        for (t in 700L..1_700L step 200L) {

            c.observeObjects(emptyList(), t, t)

            assertNull(c.nextEvent(t))
        }

        for (t in 1_900L..2_300L step 200L) {
            c.observeObjects(person, t, t)
        }

        assertEquals(
            HapticType.PERSON_DETECTED,
            c.nextEvent(2_300L)?.type
        )
    }

    @Test
    fun expiredObservationIsRejected() {

        val c = coordinator()

        c.observeObjects(person, 100L, 1_000L)

        assertNull(c.nextEvent(1_000L))
    }

    @Test
    fun textHasPriorityOverPerson() {

        val c = coordinator()

        for (t in 100L..500L step 200L) {
            c.observeObjects(person, t, t)
        }

        c.observeText(
            OcrHapticSample(300L, true),
            300L
        )

        c.observeText(
            OcrHapticSample(500L, true),
            500L
        )

        assertEquals(
            HapticType.TEXT_DETECTED,
            c.nextEvent(500L)?.type
        )
    }

    @Test
    fun emptyDetectionsRemainSilent() {

        val c = coordinator()

        for (t in 100L..500L step 200L) {
            c.observeObjects(emptyList(), t, t)
        }

        assertNull(c.nextEvent(500L))
    }

    @Test
    fun uncertaintyProducesItsOwnEvent() {

        val c = coordinator()

        val uncertain = listOf(
            HapticDetection("chair", 0.45f)
        )

        for (t in 100L..500L step 200L) {
            c.observeObjects(uncertain, t, t)
        }

        assertEquals(
            HapticType.LOW_CONFIDENCE,
            c.nextEvent(500L)?.type
        )
    }

    @Test
    fun cooldownSuppressesNewAutomaticEvent() {

        val c = coordinator()

        for (t in 100L..500L step 200L) {
            c.observeObjects(person, t, t)
        }

        c.nextEvent(500L)

        val chair = listOf(
            HapticDetection("chair", 0.95f)
        )

        for (t in 700L..1_100L step 200L) {
            c.observeObjects(chair, t, t)
        }

        assertNull(c.nextEvent(1_100L))

        // Keep observing the chair until cooldown ends.
        for (t in 1_300L..2_500L step 200L) {
            c.observeObjects(chair, t, t)
        }

        assertEquals(
            HapticType.OBJECT_DETECTED,
            c.nextEvent(2_500L)?.type
        )
    }

    @Test
    fun captureBypassesAutomaticCooldown() {

        val c = coordinator()

        for (t in 100L..500L step 200L) {
            c.observeObjects(person, t, t)
        }

        c.nextEvent(500L)

        assertEquals(
            HapticType.PHOTO_CAPTURED,
            c.onPhotoCaptured(600L).type
        )
    }

    @Test
    fun captureRestartsAutomaticCooldown() {

        val c = coordinator()

        for (t in 100L..500L step 200L) {
            c.observeObjects(person, t, t)
        }

        assertEquals(
            HapticType.PERSON_DETECTED,
            c.nextEvent(500L)?.type
        )

        assertEquals(
            HapticType.PHOTO_CAPTURED,
            c.onPhotoCaptured(600L).type
        )

        val chair = listOf(
            HapticDetection("chair", 0.95f)
        )

        for (t in 700L..2_500L step 200L) {

            c.observeObjects(chair, t, t)

            assertNull(c.nextEvent(t))
        }

        c.observeObjects(chair, 2_700L, 2_700L)

        assertEquals(
            HapticType.OBJECT_DETECTED,
            c.nextEvent(2_700L)?.type
        )
    }

    @Test
    fun expiredCandidateIsNotReplayedAfterCooldown() {

        val c = coordinator()

        for (t in 100L..500L step 200L) {
            c.observeObjects(person, t, t)
        }

        c.nextEvent(500L)

        val chair = listOf(
            HapticDetection("chair", 0.95f)
        )

        for (t in 700L..1_100L step 200L) {
            c.observeObjects(chair, t, t)
        }

        assertNull(c.nextEvent(1_100L))

        // Cooldown expires, but the observation is stale.
        assertNull(c.nextEvent(2_500L))
    }

    @Test
    fun missingObservationsDoNotRearmDetection() {

        val c = coordinator(cooldownMs = 0L)

        for (t in 100L..500L step 200L) {
            c.observeObjects(person, t, t)
        }

        assertEquals(
            HapticType.PERSON_DETECTED,
            c.nextEvent(500L)?.type
        )

        c.invalidateObjects()

        for (t in 2_000L..2_400L step 200L) {

            c.observeObjects(person, t, t)

            assertNull(c.nextEvent(t))
        }
    }
}