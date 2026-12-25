package com.unverified.app

import com.unverified.app.core.ActiveMechanicsEngine
import com.unverified.app.core.ActiveSystemsState
import com.unverified.app.core.EconomyEngine
import com.unverified.app.core.MiniGameId
import com.unverified.app.core.TapInput
import com.unverified.app.core.UnlockedPerks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class EconomyAndMechanicsTest {

    @Test
    fun verifyEconomyCheckpointsAndBigIntegerScaling() {
        assertEquals(BigInteger.ONE, EconomyEngine.basePointsPerTap(0))
        assertEquals(BigInteger.valueOf(20), EconomyEngine.unreducedUpgradeCost(0))
        assertEquals(BigInteger.valueOf(24), EconomyEngine.basePointsPerTap(10))
        assertEquals(BigInteger.valueOf(251), EconomyEngine.baselineTapsPerUpgrade(10))
        assertEquals(BigInteger.valueOf(6024), EconomyEngine.unreducedUpgradeCost(10))
        assertEquals(BigInteger.valueOf(82), EconomyEngine.basePointsPerTap(25))
        assertEquals(BigInteger.valueOf(614), EconomyEngine.baselineTapsPerUpgrade(25))
        assertEquals(BigInteger.valueOf(50348), EconomyEngine.unreducedUpgradeCost(25))
        assertEquals(BigInteger.valueOf(1183), EconomyEngine.basePointsPerTap(50))

        // Cumulative Amplify milestones: running sum of unreducedUpgradeCost(0..level)
        assertEquals(BigInteger.valueOf(20), EconomyEngine.amplifyMilestone(0))
        assertEquals(BigInteger.valueOf(146), EconomyEngine.amplifyMilestone(1))
        assertEquals(BigInteger.valueOf(471), EconomyEngine.amplifyMilestone(2))

        // Post-Level 250 infinite scaling never overflows BigInteger
        val cost300 = EconomyEngine.unreducedUpgradeCost(300)
        assertTrue(cost300 > EconomyEngine.unreducedUpgradeCost(250))
        assertTrue(EconomyEngine.formatNumber(cost300).isNotEmpty())
    }

    @Test
    fun verifyAmplifyMilestonesMatchSummedCostsPastLevel200() {
        var running = BigInteger.ZERO
        for (level in 0..260) {
            running = running.add(EconomyEngine.unreducedUpgradeCost(level))
            assertEquals("milestone $level", running, EconomyEngine.amplifyMilestone(level))
        }
        // Each step between milestones equals exactly the old per-level price (difficulty unchanged)
        assertEquals(
            EconomyEngine.unreducedUpgradeCost(201),
            EconomyEngine.amplifyMilestone(201).subtract(EconomyEngine.amplifyMilestone(200))
        )
    }

    @Test
    fun verifyTapBoostsReplaceCostTrimsAsOutputMultipliers() {
        val boost1 = UnlockedPerks.fromCompletedSet(setOf(MiniGameId.CROSSWALK_FREEZE))
        assertTrue(boost1.tapBoost1)
        assertFalse(boost1.tapBoost2)
        assertEquals(100.0 / 88.0, boost1.permanentActiveMultiplier(), 1e-9)

        val boost2 = UnlockedPerks.fromCompletedSet(setOf(MiniGameId.FUSE_TRIM))
        assertTrue(boost2.tapBoost2)
        assertEquals(1.25, boost2.permanentActiveMultiplier(), 1e-9)

        val both = UnlockedPerks.fromCompletedSet(setOf(MiniGameId.CROSSWALK_FREEZE, MiniGameId.FUSE_TRIM))
        // 1 / (0.88 * 0.80) = 1 / 0.704 -> identical effect to the old 70.4% compounded discount
        assertEquals(1.0 / 0.704, both.permanentActiveMultiplier(), 1e-9)
    }

    @Test
    fun verifyOneTimeCumulativeAmplifySaveMigration() {
        val legacy = com.unverified.app.data.PersistedGameState(pointsStr = "50", amplifyLevel = 2)
        val (migrated, ran) = legacy.migrateCumulativeAmplifyIfNeeded()
        assertTrue(ran)
        // Level 2 save gains amplifyMilestone(1) = 146 once
        assertEquals("196", migrated.pointsStr)
        assertTrue(migrated.amplifyCumulativeMigrated)

        val (again, ranAgain) = migrated.migrateCumulativeAmplifyIfNeeded()
        assertFalse(ranAgain)
        assertEquals("196", again.pointsStr)

        val level0 = com.unverified.app.data.PersistedGameState(pointsStr = "12", amplifyLevel = 0)
        val (level0Migrated, _) = level0.migrateCumulativeAmplifyIfNeeded()
        assertEquals("12", level0Migrated.pointsStr)
        assertTrue(level0Migrated.amplifyCumulativeMigrated)
    }

    @Test
    fun verifyAll15MiniGameStructureAndIsolationPerks() {
        assertEquals(15, MiniGameId.ordered.size)
        val expectedUnlocks = listOf(6, 16, 28, 42, 55, 70, 84, 98, 112, 126, 140, 154, 168, 180, 192)
        assertEquals(expectedUnlocks, MiniGameId.ordered.map { it.unlockLevel })

        // Games 1..10 have 3 levels; Games 11..15 have 5 levels (55 levels total!)
        for (id in MiniGameId.ordered) {
            val expectedLevels = if (id.pageNumber <= 10) 3 else 5
            assertEquals("Page ${id.pageNumber} level count", expectedLevels, id.totalLevels)
            assertEquals(expectedLevels, id.levelFarmTargets.size)
            assertEquals(expectedLevels, id.miniButtonThresholds.size)
        }
        assertEquals(55, MiniGameId.ordered.sumOf { it.totalLevels })

        // Completing 0 mini-games unlocks zero perks
        val emptyPerks = UnlockedPerks.fromCompletedSet(emptySet())
        assertFalse(emptyPerks.precisionCore)
        assertEquals(1.0, emptyPerks.permanentActiveMultiplier(), 0.0001)

        // Completing all 15 unlocks all 15 single-tier perks and Page Resonance 1.05^15
        val allPerks = UnlockedPerks.fromCompletedSet(MiniGameId.ordered.toSet())
        assertEquals(18, allPerks.surgeNotchCount)
        assertEquals(800L, allPerks.chargedHoldMs)
        assertEquals(5, allPerks.maxFocusStacks)

        val state = ActiveSystemsState(
            upgradeRushTapsRemaining = 10,
            surgeNotchProgress = 17,
            focusChainStacks = 4,
            cadenceLevel = 0.9f,
            cadenceAnchorIntervalMs = 400L,
            lastTapTimestampMs = 1000L
        )
        val out = ActiveMechanicsEngine.evaluateTap(
            level = 50,
            perks = allPerks,
            state = state,
            input = TapInput(1400L, 0f, 0f, 900L, 270f)
        )
        assertTrue(out.hitPrecisionCore)
        assertTrue(out.hitOrbitalPrecision)
        assertTrue(out.triggeredChargedPress)
        assertTrue(out.triggeredCycleSurge)
        assertEquals(5, out.nextState.focusChainStacks)
        assertEquals(1, out.nextState.echoWindowsRemaining)

        val echoOut = ActiveMechanicsEngine.evaluateTap(
            level = 50,
            perks = allPerks,
            state = out.nextState,
            input = TapInput(out.nextState.echoWindowOpenAtMs + 100L, 0f, 0f, 50L, 180f)
        )
        assertTrue(echoOut.triggeredEchoStrike)
        assertEquals(0, echoOut.nextState.echoWindowsRemaining)
    }

    @Test
    fun verifyCliveNameNeverAppearsBeforeFinaleBeat4() {
        for (id in com.unverified.app.narrative.DialogueRegistry.allEntries) {
            if (id == com.unverified.app.narrative.DialogueId.FINALE_200_4) {
                assertTrue(id.text.contains("Clive"))
            } else {
                assertFalse("Clive must not appear in $id", id.text.contains("Clive", ignoreCase = true))
            }
        }
    }
}
