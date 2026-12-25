package com.unverified.app

import com.unverified.app.minigames.FirewallLanesEngine
import com.unverified.app.minigames.FirewallLanesPhase
import com.unverified.app.minigames.FirewallLanesState
import com.unverified.app.minigames.FirewallObstacleColumn
import com.unverified.app.minigames.FirewallRuntimeState
import com.unverified.app.minigames.FirewallStepEvent
import com.unverified.app.minigames.FirewallTransitionEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FirewallLanesEngineTest {

    @Test
    fun round0_fadesInOnePercentPerClickAndTransitionsAt100() {
        var s = FirewallLanesState()
        assertEquals(0f, s.arenaAlpha, 0.0001f)
        assertTrue(s.isRound0ButtonActive)
        assertFalse(s.areActionButtonsEnabled)

        for (i in 1 until FirewallLanesEngine.ROUND_0_TARGET) {
            val res = FirewallLanesEngine.tapRound0(s)
            assertEquals(FirewallTransitionEffect.ROUND0_CLICK, res.effect)
            s = res.nextState
            assertEquals(i, s.round0Clicks)
            assertEquals(i / FirewallLanesEngine.ROUND_0_TARGET.toFloat(), s.arenaAlpha, 0.0001f)
            assertEquals(FirewallLanesPhase.ROUND_0, s.phase)
        }

        val done = FirewallLanesEngine.tapRound0(s)
        assertEquals(FirewallTransitionEffect.ROUND0_COMPLETE, done.effect)
        s = done.nextState
        assertEquals(FirewallLanesPhase.LEVEL_1, s.phase)
        assertEquals(1f, s.arenaAlpha, 0.0001f)
        assertFalse(s.isRound0ButtonActive)
        assertTrue(s.areActionButtonsEnabled)
        assertEquals(3, s.laneCount)
        assertEquals(5, s.passLength)
    }

    @Test
    fun safeStart_holdsPausedUntilFirstTapAndClampsLanes() {
        val rng = Random(7)
        var rt = FirewallLanesEngine.initialRuntime(FirewallLanesPhase.LEVEL_1)
        assertTrue(rt.awaitingFirstTap)
        assertEquals(1, rt.playerLane)

        // Ticking while awaitingFirstTap does nothing
        val idleTick = FirewallLanesEngine.tick(rt, FirewallLanesPhase.LEVEL_1, dtSec = 0.5f, rng = rng)
        assertTrue(idleTick.events.isEmpty())
        assertTrue(idleTick.runtime.obstacles.isEmpty())

        // First tap UP snaps to lane 0, unpauses, and spawns opening column at x=0
        rt = FirewallLanesEngine.stepPlayerLane(rt, FirewallLanesPhase.LEVEL_1, delta = -1, rng = rng)
        assertFalse(rt.awaitingFirstTap)
        assertEquals(0, rt.playerLane)
        assertEquals(1, rt.obstacles.size)
        assertEquals(0f, rt.obstacles.first().x, 0.0001f)

        // Clamping at top lane (0) and bottom lane (2)
        rt = FirewallLanesEngine.stepPlayerLane(rt, FirewallLanesPhase.LEVEL_1, delta = -1, rng = rng)
        assertEquals(0, rt.playerLane)
        rt = FirewallLanesEngine.stepPlayerLane(rt, FirewallLanesPhase.LEVEL_1, delta = +1, rng = rng)
        rt = FirewallLanesEngine.stepPlayerLane(rt, FirewallLanesPhase.LEVEL_1, delta = +1, rng = rng)
        rt = FirewallLanesEngine.stepPlayerLane(rt, FirewallLanesPhase.LEVEL_1, delta = +1, rng = rng)
        assertEquals(2, rt.playerLane)
    }

    @Test
    fun spawner_enforcesAntiCamping_safeGap_andExactLevelObstacleTypes() {
        val rng = Random(99)
        val samples = 1000

        // Level 1: 3 lanes, single blocks only, >=75% target player lane
        var l1HitsPlayer = 0
        repeat(samples) { i ->
            val col = FirewallLanesEngine.spawnColumn(i.toLong(), FirewallLanesPhase.LEVEL_1, playerLane = 1, rng = rng)
            assertEquals(1, col.lanes.size)
            assertFalse(col.isSweeper)
            assertTrue(col.lanes.all { it in 0..2 })
            if (1 in col.lanes) l1HitsPlayer++
        }
        assertTrue("Expected >=75% anti-camping on L1, got $l1HitsPlayer/$samples", l1HitsPlayer >= 750)

        // Level 2: 3 lanes, 1 or 2 blocked lanes (never 3), >=75% target player lane
        var l2Doubles = 0
        var l2HitsPlayer = 0
        repeat(samples) { i ->
            val col = FirewallLanesEngine.spawnColumn(i.toLong(), FirewallLanesPhase.LEVEL_2, playerLane = 0, rng = rng)
            assertTrue(col.lanes.size in 1..2)
            assertFalse(col.isSweeper)
            if (col.lanes.size == 2) l2Doubles++
            if (0 in col.lanes) l2HitsPlayer++
        }
        assertTrue("Expected ~50% double walls on L2, got $l2Doubles/$samples", l2Doubles in 420..580)
        assertTrue("Expected >=75% anti-camping on L2, got $l2HitsPlayer/$samples", l2HitsPlayer >= 750)

        // Level 3: 4 lanes, double (35%), triple (40%), sweepers (25%), always >=1 safe lane pre & post shift
        var l3Sweepers = 0
        var l3Triples = 0
        repeat(samples) { i ->
            val col = FirewallLanesEngine.spawnColumn(i.toLong(), FirewallLanesPhase.LEVEL_3, playerLane = 2, rng = rng)
            assertTrue(col.lanes.size in 1..3)
            assertTrue(col.lanes.all { it in 0..3 })
            if (col.isSweeper) {
                l3Sweepers++
                assertTrue(col.lanes.size in 1..2)
                assertTrue(col.shiftDelta == -1 || col.shiftDelta == +1)
                val postShift = col.lanes.map { it + col.shiftDelta }.toSet()
                assertTrue("Sweeper post-shift out of bounds: $postShift", postShift.all { it in 0..3 })
                assertTrue("Sweeper must leave >=1 safe lane", postShift.size < 4)
            } else if (col.lanes.size == 3) {
                l3Triples++
            }
        }
        assertTrue("Expected ~25% sweepers on L3, got $l3Sweepers/$samples", l3Sweepers in 190..310)
        assertTrue("Expected ~40% triple walls on L3, got $l3Triples/$samples", l3Triples in 330..470)
    }

    @Test
    fun sweeper_snapsOneLaneAt45PercentThreshold() {
        val rng = Random(12)
        val sweeper = FirewallObstacleColumn(
            id = 1L,
            x = 0.44f,
            lanes = setOf(1, 2),
            isSweeper = true,
            shiftDelta = -1,
            shifted = false
        )
        val rt = FirewallRuntimeState(
            playerLane = 3,
            passProgress = 0,
            obstacles = listOf(sweeper),
            spawnTimerSec = 0f,
            awaitingFirstTap = false,
            nextObstacleId = 2L
        )
        // Advance 0.05s at L3 speed (~0.5655/s -> +0.028x -> x ~ 0.468 >= 0.45)
        val res = FirewallLanesEngine.tick(rt, FirewallLanesPhase.LEVEL_3, dtSec = 0.05f, rng = rng)
        val moved = res.runtime.obstacles.first { it.id == 1L }
        assertTrue(moved.shifted)
        assertEquals(setOf(0, 1), moved.lanes)
    }

    @Test
    fun collision_resetsPassProgressAndGuaranteesOneSecondRecoveryGap() {
        val rng = Random(55)
        val cfg = FirewallLanesEngine.configFor(FirewallLanesPhase.LEVEL_3)
        // Place colliding obstacle at player x=0.82, another at 0.55 (right half), another at 0.35 (too close for 1.0s gap),
        // and one far left at 0.05 (more than 1.0s away)
        val rt = FirewallRuntimeState(
            playerLane = 1,
            passProgress = 6,
            obstacles = listOf(
                FirewallObstacleColumn(1L, x = 0.81f, lanes = setOf(1)),
                FirewallObstacleColumn(2L, x = 0.55f, lanes = setOf(0, 1)),
                FirewallObstacleColumn(3L, x = 0.35f, lanes = setOf(1, 2)),
                FirewallObstacleColumn(4L, x = 0.05f, lanes = setOf(2, 3))
            ),
            spawnTimerSec = 0.40f,
            awaitingFirstTap = false,
            nextObstacleId = 5L
        )
        val res = FirewallLanesEngine.tick(rt, FirewallLanesPhase.LEVEL_3, dtSec = 0.016f, rng = rng)
        assertEquals(listOf(FirewallStepEvent.COLLISION_RED_X), res.events)
        assertEquals(0, res.runtime.passProgress)
        // Right-half and <1.0s obstacles cleared; only far-left obstacle (id=4) survives with >=1.0s travel time remaining!
        assertEquals(listOf(4L), res.runtime.obstacles.map { it.id })
        val distToHit = (FirewallLanesEngine.PLAYER_X - FirewallLanesEngine.PLAYER_HALF_W - FirewallLanesEngine.OBSTACLE_HALF_W) - res.runtime.obstacles.first().x
        assertTrue("Expected >=1.0s recovery gap, got ${distToHit / cfg.speedPerSec}s", distToHit / cfg.speedPerSec >= 1.0f)
    }

    @Test
    fun progression_advancesL1toL2toL3AndEntersEndlessSeamlesslyAt100() {
        var s = FirewallLanesState(phase = FirewallLanesPhase.LEVEL_1, round0Clicks = 100, clearancesEarned = 99)
        val l1Done = FirewallLanesEngine.recordClearance(s)
        assertEquals(FirewallTransitionEffect.LEVEL_READY_TO_ADVANCE, l1Done.effect)
        s = l1Done.nextState
        assertEquals(100, s.clearancesEarned)
        assertTrue(s.awaitingAdvance)
        assertFalse(s.areActionButtonsEnabled)
        assertEquals("LEVEL 2", s.advanceButtonLabel)

        s = FirewallLanesEngine.tapAdvance(s).nextState
        assertEquals(FirewallLanesPhase.LEVEL_2, s.phase)
        assertEquals(0, s.clearancesEarned)
        assertFalse(s.awaitingAdvance)
        assertEquals(7, s.passLength)

        // Level 2 -> 100 -> LEVEL 3
        s = s.copy(clearancesEarned = 99)
        val l2Done = FirewallLanesEngine.recordClearance(s)
        assertEquals(FirewallTransitionEffect.LEVEL_READY_TO_ADVANCE, l2Done.effect)
        s = l2Done.nextState
        assertEquals("LEVEL 3", s.advanceButtonLabel)

        s = FirewallLanesEngine.tapAdvance(s).nextState
        assertEquals(FirewallLanesPhase.LEVEL_3, s.phase)
        assertEquals(0, s.clearancesEarned)
        assertEquals(4, s.laneCount)
        assertEquals(9, s.passLength)

        // Level 3 -> 100 -> COMPLETED_ENDLESS_LEVEL_3 with NO awaitingAdvance and NO Button 3!
        s = s.copy(clearancesEarned = 99)
        val l3Done = FirewallLanesEngine.recordClearance(s)
        assertEquals(FirewallTransitionEffect.MINI_GAME_COMPLETED, l3Done.effect)
        s = l3Done.nextState
        assertEquals(FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3, s.phase)
        assertTrue(s.completed)
        assertEquals(100, s.clearancesEarned)
        assertFalse(s.awaitingAdvance)
        assertNull(s.advanceButtonLabel)
        assertTrue(s.areActionButtonsEnabled)

        // Endless clearance 101 continues seamlessly
        val endless101 = FirewallLanesEngine.recordClearance(s)
        assertEquals(FirewallTransitionEffect.CLEARANCE_EARNED, endless101.effect)
        assertEquals(101, endless101.nextState.clearancesEarned)
    }
}
