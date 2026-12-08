package io.github.w3irdrobot.damnyou15s.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Coverage is what keeps a pending Undo's movements kind-locked. */
class PendingRestoresTest {
    @Test
    fun twoOffersCanCoverOneMovement() {
        val pendingRestores = PendingRestores()

        val first = pendingRestores.cover(listOf(1L))
        val second = pendingRestores.cover(listOf(1L))

        assertTrue(pendingRestores.covers(1L))
        assertEquals(mapOf(1L to 2), pendingRestores.covered.value)

        first.release()
        assertTrue(pendingRestores.covers(1L))

        second.release()
        assertFalse(pendingRestores.covers(1L))
        assertEquals(emptyMap<Long, Int>(), pendingRestores.covered.value)
    }

    @Test
    fun aSecondReleaseOfTheSameRegistrationReleasesNothing() {
        val pendingRestores = PendingRestores()

        val first = pendingRestores.cover(listOf(1L))
        pendingRestores.cover(listOf(1L))

        first.release()
        first.release()

        // The other offer still covers the movement; the double release took nothing.
        assertTrue(pendingRestores.covers(1L))
        assertEquals(mapOf(1L to 1), pendingRestores.covered.value)
    }

    @Test
    fun coveringNothingCoversNothing() {
        val pendingRestores = PendingRestores()

        val registration = pendingRestores.cover(emptyList())

        assertEquals(emptyMap<Long, Int>(), pendingRestores.covered.value)
        registration.release()
        assertEquals(emptyMap<Long, Int>(), pendingRestores.covered.value)
    }
}
