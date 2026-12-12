package io.github.w3irdrobot.damnyou15s.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SupersetsTest {
    @Test
    fun twoNeighborsSharingAGroupAreOneSuperset() {
        assertEquals(listOf(1..2), supersets(listOf(null, 1, 1, null)))
    }

    @Test
    fun aGroupSplitByAnotherMovementIsNoSuperset() {
        assertEquals(emptyList<IntRange>(), supersets(listOf(1, null, 1)))
    }

    @Test
    fun twoGroupsSideBySideAreTwoSupersets() {
        assertEquals(listOf(0..1, 2..3), supersets(listOf(1, 1, 2, 2)))
    }

    @Test
    fun threeNeighborsSharingAGroupAreOneSupersetOfThree() {
        assertEquals(listOf(0..2), supersets(listOf(1, 1, 1)))
    }

    @Test
    fun aLoneGroupNumberIsNoSuperset() {
        assertEquals(emptyList<IntRange>(), supersets(listOf(5)))
    }

    @Test
    fun movementsWithNoGroupAreNoSuperset() {
        assertEquals(emptyList<IntRange>(), supersets(listOf(null, null)))
    }
}
