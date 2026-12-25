package com.unverified.app

import com.unverified.app.minigames.BiometricRingEngine
import com.unverified.app.minigames.BiometricRingPhase
import com.unverified.app.minigames.BiometricRingRuntime
import com.unverified.app.minigames.BiometricRingState
import com.unverified.app.minigames.BiometricStepEvent
import com.unverified.app.minigames.BiometricTransitionEffect
import com.unverified.app.minigames.BotFilterEngine
import com.unverified.app.minigames.BotFilterPhase
import com.unverified.app.minigames.BotFilterState
import com.unverified.app.minigames.BotFilterStepEvent
import com.unverified.app.minigames.BotFilterTransitionEffect
import com.unverified.app.minigames.CursorCrawlEngine
import com.unverified.app.minigames.CursorCrawlPhase
import com.unverified.app.minigames.CursorCrawlState
import com.unverified.app.minigames.CursorCrawlStepEvent
import com.unverified.app.minigames.CursorCrawlTransitionEffect
import com.unverified.app.minigames.CursorHoldMode
import com.unverified.app.minigames.EyeApertureState
import com.unverified.app.minigames.PlannedSpawnType
import com.unverified.app.minigames.SyncNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MiniGames4_6_14EngineTest {

    // ==================== MINI GAME 4: CURSOR CRAWL ====================

    @Test
    fun cursorCrawl_round0_moveHoldRedWindow_andProgression() {
        val rng = Random(404)
        var s = CursorCrawlState()
        for (i in 1 until CursorCrawlEngine.ROUND_0_TARGET) {
            s = CursorCrawlEngine.tapRound0(s).nextState
            assertEquals(i / CursorCrawlEngine.ROUND_0_TARGET.toFloat(), s.arenaAlpha, 0.0001f)
        }
        val r0Done = CursorCrawlEngine.tapRound0(s)
        assertEquals(CursorCrawlTransitionEffect.ROUND0_COMPLETE, r0Done.effect)
        s = r0Done.nextState
        assertEquals(CursorCrawlPhase.LEVEL_1, s.phase)
        assertEquals(20, s.totalTicks)

        // Safe start holds Eye paused until first tap
        var rt = CursorCrawlEngine.initialRuntime(CursorCrawlPhase.LEVEL_1, rng)
        assertTrue(rt.awaitingFirstTap)
        assertEquals(EyeApertureState.GREEN, rt.eyeState)

        // Move 19 ticks -> still in progress; 20th tick stamps check
        repeat(19) {
            val moveRes = CursorCrawlEngine.tapMove(rt, CursorCrawlPhase.LEVEL_1, rng)
            assertEquals(listOf(CursorCrawlStepEvent.MOVED_TICK), moveRes.events)
            rt = moveRes.runtime
        }
        assertEquals(19, rt.currentTick)
        assertEquals(CursorHoldMode.ACTIVE, rt.cursorMode)
        val passRes = CursorCrawlEngine.tapMove(rt, CursorCrawlPhase.LEVEL_1, rng)
        assertEquals(listOf(CursorCrawlStepEvent.CHECK_PASSED), passRes.events)
        assertEquals(0, passRes.runtime.currentTick)

        // Red scan with 3 concentric rings requires 3 rapid HOLD taps before reaction window empties
        var redRt = CursorCrawlEngine.initialRuntime(CursorCrawlPhase.LEVEL_3, rng).copy(
            currentTick = 12,
            eyeState = EyeApertureState.RED,
            eyeTimerSec = 1.0f,
            cursorMode = CursorHoldMode.ACTIVE,
            redRingsRequired = 3,
            redHoldsDone = 0,
            reactionRemainingSec = 0.55f,
            reactionWindowSec = 0.55f,
            awaitingFirstTap = false
        )
        redRt = CursorCrawlEngine.tapHold(redRt, CursorCrawlPhase.LEVEL_3).runtime
        assertEquals(CursorHoldMode.ACTIVE, redRt.cursorMode)
        redRt = CursorCrawlEngine.tapHold(redRt, CursorCrawlPhase.LEVEL_3).runtime
        assertEquals(CursorHoldMode.ACTIVE, redRt.cursorMode)
        val lockRes = CursorCrawlEngine.tapHold(redRt, CursorCrawlPhase.LEVEL_3)
        assertEquals(listOf(CursorCrawlStepEvent.HOLD_LOCKED), lockRes.events)
        assertEquals(CursorHoldMode.HELD, lockRes.runtime.cursorMode)

        // Moving while Red triggers Red X and resets only current tick to 0
        val mistake = CursorCrawlEngine.tapMove(lockRes.runtime, CursorCrawlPhase.LEVEL_3, rng)
        assertEquals(listOf(CursorCrawlStepEvent.RED_X_MISTAKE), mistake.events)
        assertEquals(0, mistake.runtime.currentTick)

        // Level 3 -> 100 unlocks endless without Button 3
        val l3Done = CursorCrawlEngine.recordCheckPassed(
            CursorCrawlState(phase = CursorCrawlPhase.LEVEL_3, round0Clicks = 100, checksPassed = 99)
        )
        assertEquals(CursorCrawlTransitionEffect.MINI_GAME_COMPLETED, l3Done.effect)
        assertEquals(CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3, l3Done.nextState.phase)
        assertTrue(l3Done.nextState.completed)
        assertNull(l3Done.nextState.advanceButtonLabel)
    }

    // ==================== MINI GAME 6: BOT FILTER ====================

    @Test
    fun botFilter_decksSpacingVerifyMultiRingAndAlternatingSpeed() {
        val rng = Random(606)

        // Verify exact deck compositions & guaranteed click counts
        val d1 = BotFilterEngine.buildShuffledBatchDeck(BotFilterPhase.LEVEL_1, rng)
        assertEquals(10, d1.size)
        assertEquals(10, d1.count { !it.isBot && it.rings == 1 })

        val d2 = BotFilterEngine.buildShuffledBatchDeck(BotFilterPhase.LEVEL_2, rng)
        assertEquals(16, d2.size)
        assertEquals(6, d2.count { !it.isBot && it.rings == 1 })
        assertEquals(6, d2.count { !it.isBot && it.rings == 2 })
        assertEquals(4, d2.count { it.isBot })

        val d3 = BotFilterEngine.buildShuffledBatchDeck(BotFilterPhase.LEVEL_3, rng)
        assertEquals(21, d3.size)
        assertEquals(3, d3.count { !it.isBot && it.rings == 1 })
        assertEquals(6, d3.count { !it.isBot && it.rings == 2 })
        assertEquals(6, d3.count { !it.isBot && it.rings == 3 })
        assertEquals(6, d3.count { it.isBot })

        // Level 3 alternates travel time smoothly between 1.20s and 0.95s every 5 verified profiles
        assertEquals(1.20f, BotFilterEngine.currentTravelTimeSec(BotFilterPhase.LEVEL_3, 0), 0.001f)
        assertEquals(0.95f, BotFilterEngine.currentTravelTimeSec(BotFilterPhase.LEVEL_3, 5), 0.001f)
        assertEquals(1.20f, BotFilterEngine.currentTravelTimeSec(BotFilterPhase.LEVEL_3, 10), 0.001f)

        // Spacing guard prevents double-stacking within 0.20s
        var rt = BotFilterEngine.initialRuntime(BotFilterPhase.LEVEL_1, rng)
        val q1 = BotFilterEngine.tapQueue(rt, BotFilterPhase.LEVEL_1, rng)
        assertEquals(listOf(BotFilterStepEvent.CARD_QUEUED), q1.events)
        rt = q1.runtime
        val qBlocked = BotFilterEngine.tapQueue(rt, BotFilterPhase.LEVEL_1, rng)
        assertTrue(qBlocked.events.isEmpty())
        assertEquals(1, qBlocked.runtime.activeCards.size)

        // Advance card into Verify Gate center (0.65f) and verify it
        rt = rt.copy(activeCards = listOf(rt.activeCards.first().copy(x = BotFilterEngine.GATE_CENTER_X)))
        val vRes = BotFilterEngine.tapVerify(rt, BotFilterPhase.LEVEL_1, rng)
        assertEquals(listOf(BotFilterStepEvent.HUMAN_VERIFIED), vRes.events)
        assertTrue(vRes.runtime.activeCards.first().verified)
        assertEquals(1, vRes.runtime.batchProgress)

        // Tapping VERIFY on a Red Bot triggers Red X and clears stream
        val botInGate = vRes.runtime.copy(
            activeCards = listOf(
                vRes.runtime.activeCards.first().copy(id = 99L, x = BotFilterEngine.GATE_CENTER_X, isBot = true, verified = false)
            )
        )
        val botMistake = BotFilterEngine.tapVerify(botInGate, BotFilterPhase.LEVEL_2, rng)
        assertEquals(listOf(BotFilterStepEvent.RED_X_MISTAKE), botMistake.events)
        assertTrue(botMistake.runtime.activeCards.isEmpty())
        assertEquals(0, botMistake.runtime.batchProgress)

        // Level 3 -> 100 unlocks Cycle Surge & enters endless seamlessly
        val l3Done = BotFilterEngine.recordBatchCompleted(
            BotFilterState(phase = BotFilterPhase.LEVEL_3, round0Clicks = 100, batchesAudited = 99)
        )
        assertEquals(BotFilterTransitionEffect.MINI_GAME_COMPLETED, l3Done.effect)
        assertEquals(BotFilterPhase.COMPLETED_ENDLESS_LEVEL_3, l3Done.nextState.phase)
        assertTrue(l3Done.nextState.completed)
        assertNull(l3Done.nextState.advanceButtonLabel)
    }

    // ==================== MINI GAME 14: BIOMETRIC RING ====================

    @Test
    fun biometricRing_fiveLevelEscalation_doubleRing2FA_shieldAndFirewallMistakes() {
        val rng = Random(1414)

        // Verify 5-level checkpoint counts & speed scaling
        assertEquals(10, BiometricRingEngine.configFor(BiometricRingPhase.LEVEL_1).checkpointsPerScan)
        assertEquals(12, BiometricRingEngine.configFor(BiometricRingPhase.LEVEL_2).checkpointsPerScan)
        assertEquals(14, BiometricRingEngine.configFor(BiometricRingPhase.LEVEL_3).checkpointsPerScan)
        assertEquals(16, BiometricRingEngine.configFor(BiometricRingPhase.LEVEL_4).checkpointsPerScan)
        assertEquals(20, BiometricRingEngine.configFor(BiometricRingPhase.LEVEL_5).checkpointsPerScan)
        assertEquals(305f, BiometricRingEngine.currentDotSpeedDegPerSec(BiometricRingPhase.LEVEL_3, 13), 0.01f)

        // Verify Level 5 queue: 6 guarded single + 7 Double Ring 2FA = 20 total checkpoints
        val q5 = BiometricRingEngine.buildScanQueue(BiometricRingPhase.LEVEL_5, rng)
        assertEquals(6, q5.count { it == PlannedSpawnType.SHIELDED })
        assertEquals(7, q5.count { it == PlannedSpawnType.DOUBLE_RING_2FA })

        // Level 4 spawns Twin Sync Nodes 140°–180° apart + active Firewall Arc
        val rt4 = BiometricRingEngine.initialRuntime(BiometricRingPhase.LEVEL_4, rng)
        assertEquals(2, rt4.nodes.size)
        val sep = BiometricRingEngine.angleDistance(rt4.nodes[0].centerDeg, rt4.nodes[1].centerDeg)
        assertTrue("Expected Twin Nodes 140°–180° apart, got $sep°", sep in 139.5f..180.5f)
        assertTrue(rt4.firewallCenterDeg != null)

        // Level 5 Double Ring 2FA Node: first SYNC strips outer arc, reverses outward without moving node
        val doubleNode = SyncNode(id = 1L, centerDeg = 90f, widthDeg = 28f, spoofShieldSide = 0, isDoubleRing2FA = true)
        val rt5 = BiometricRingRuntime(
            dotAngleDeg = 90f,
            dotDirection = 1,
            checkpoints = 0,
            nodes = listOf(doubleNode),
            spawnQueue = listOf(PlannedSpawnType.SHIELDED),
            firewallCenterDeg = 270f,
            awaitingFirstTap = false,
            nextNodeId = 2L
        )
        val hit1 = BiometricRingEngine.tapSync(rt5, BiometricRingPhase.LEVEL_5, rng)
        assertEquals(listOf(BiometricStepEvent.DOUBLE_RING_STRIPPED), hit1.events)
        assertEquals(1, hit1.runtime.checkpoints)
        assertEquals(-1, hit1.runtime.dotDirection)
        assertFalse(hit1.runtime.nodes.first().isDoubleRing2FA)
        assertEquals(90f, hit1.runtime.nodes.first().centerDeg, 0.01f)

        // Touching red Spoof Shield triggers Red X and spawns fresh safe node >= 110° away
        val shieldedNode = SyncNode(id = 5L, centerDeg = 120f, widthDeg = 34f, spoofShieldSide = -1, isDoubleRing2FA = false)
        val shieldCenter = BiometricRingEngine.spoofShieldCenterDeg(shieldedNode)!!
        val rtShield = BiometricRingRuntime(
            dotAngleDeg = shieldCenter - 2f,
            dotDirection = 1,
            checkpoints = 5,
            nodes = listOf(shieldedNode),
            spawnQueue = emptyList(),
            awaitingFirstTap = false,
            nextNodeId = 6L
        )
        val shieldHit = BiometricRingEngine.tick(rtShield, BiometricRingPhase.LEVEL_2, dtSec = 0.03f, rng = rng)
        assertEquals(listOf(BiometricStepEvent.RED_X_MISTAKE), shieldHit.events)
        assertEquals(0, shieldHit.runtime.checkpoints)
        val newNodeDist = BiometricRingEngine.angleDistance(shieldHit.runtime.dotAngleDeg, shieldHit.runtime.nodes.first().centerDeg)
        assertTrue("Expected fresh safe node >=110° away, got $newNodeDist°", newNodeDist >= 109.5f)

        // 5-level advance chain L1 -> L2 -> L3 -> L4 -> L5 -> COMPLETED_ENDLESS_LEVEL_5
        var s = BiometricRingState(phase = BiometricRingPhase.LEVEL_1, round0Clicks = 100, scansVerified = 99)
        listOf("LEVEL 2", "LEVEL 3", "LEVEL 4", "LEVEL 5").forEach { expectedBtn ->
            val ready = BiometricRingEngine.recordScanCompleted(s)
            assertEquals(BiometricTransitionEffect.LEVEL_READY_TO_ADVANCE, ready.effect)
            assertEquals(expectedBtn, ready.nextState.advanceButtonLabel)
            s = BiometricRingEngine.tapAdvance(ready.nextState).nextState.copy(scansVerified = 99)
        }
        assertEquals(BiometricRingPhase.LEVEL_5, s.phase)
        val finalDone = BiometricRingEngine.recordScanCompleted(s)
        assertEquals(BiometricTransitionEffect.MINI_GAME_COMPLETED, finalDone.effect)
        assertEquals(BiometricRingPhase.COMPLETED_ENDLESS_LEVEL_5, finalDone.nextState.phase)
        assertTrue(finalDone.nextState.completed)
        assertNull(finalDone.nextState.advanceButtonLabel)
    }
}
