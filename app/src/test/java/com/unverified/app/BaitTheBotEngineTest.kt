package com.unverified.app

import com.unverified.app.minigames.BaitBotTapEffect
import com.unverified.app.minigames.BaitTheBotEngine
import com.unverified.app.minigames.BaitTheBotPhase
import com.unverified.app.minigames.BaitTheBotState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BaitTheBotEngineTest {

    @Test
    fun round0UnveilsArenaAtOnePercentPerClickAndEntersLevel1AtClick100() {
        var s = BaitTheBotState()
        assertEquals(BaitTheBotPhase.ROUND_0, s.phase)
        assertEquals(0f, s.arenaAlpha, 0.0001f)
        assertTrue(s.isRound0ButtonActive)
        assertFalse(s.isLureEnabled)
        assertFalse(s.isLockEnabled)
        assertNull(s.advanceButtonLabel)

        repeat(50) {
            val res = BaitTheBotEngine.tapRound0(s)
            assertEquals(BaitBotTapEffect.ROUND0_CLICK, res.effect)
            s = res.nextState
        }
        assertEquals(50, s.round0Clicks)
        assertEquals(0.50f, s.arenaAlpha, 0.0001f)

        repeat(49) {
            s = BaitTheBotEngine.tapRound0(s).nextState
        }
        assertEquals(99, s.round0Clicks)
        assertEquals(BaitTheBotPhase.ROUND_0, s.phase)

        val finalRes = BaitTheBotEngine.tapRound0(s)
        assertEquals(BaitBotTapEffect.ROUND0_COMPLETE, finalRes.effect)
        s = finalRes.nextState
        assertEquals(BaitTheBotPhase.LEVEL_1, s.phase)
        assertEquals(1f, s.arenaAlpha, 0.0001f)
        assertFalse(s.isRound0ButtonActive)
        assertEquals(4, s.currentNotch)
        assertEquals(3, s.lockTapsRequired)
        assertTrue(s.isLureEnabled)
        assertFalse(s.isLockEnabled)
        assertEquals(0f, s.lockAlpha, 0.0001f)
    }

    @Test
    fun level1ExactSevenClicksPerBotNoOvershootAndAdvanceAt100() {
        var s = BaitTheBotState()
        repeat(100) { s = BaitTheBotEngine.tapRound0(s).nextState }

        val startTaps = s.totalTaps
        for (bot in 1..100) {
            assertEquals(4, s.currentNotch)
            repeat(4) { s = BaitTheBotEngine.tapLure(s).nextState }
            assertEquals(0, s.currentNotch)
            // LURE must automatically lock out on Level 1 (overshoot impossible!)
            assertFalse(s.isLureEnabled)
            assertEquals(0.2f, s.lureAlpha, 0.0001f)
            assertTrue(s.isLockEnabled)
            assertEquals(1f, s.lockAlpha, 0.0001f)

            repeat(2) { s = BaitTheBotEngine.tapLock(s).nextState }
            val capRes = BaitTheBotEngine.tapLock(s)
            s = capRes.nextState
            assertEquals(bot, s.botsTrapped)
            if (bot == 100) {
                assertEquals(BaitBotTapEffect.LEVEL_READY_TO_ADVANCE, capRes.effect)
            } else {
                assertEquals(BaitBotTapEffect.BOT_CAPTURED, capRes.effect)
            }
        }

        // Exact 7 clicks/bot * 100 bots = 700 clicks!
        assertEquals(700L, s.totalTaps - startTaps)
        assertTrue(s.awaitingAdvance)
        assertFalse(s.isLureEnabled)
        assertFalse(s.isLockEnabled)
        assertEquals("LEVEL 2", s.advanceButtonLabel)

        val adv = BaitTheBotEngine.tapAdvance(s)
        assertEquals(BaitBotTapEffect.ADVANCED_LEVEL, adv.effect)
        s = adv.nextState
        assertEquals(BaitTheBotPhase.LEVEL_2, s.phase)
        assertEquals(0, s.botsTrapped)
        assertNull(s.advanceButtonLabel)
        assertTrue(s.startNotches in 4..6)
        assertEquals(5, s.lockTapsRequired)
    }

    @Test
    fun level2OvershootResetsCurrentPassOnlyAndTwoPassesAdvanceToLevel3() {
        var s = BaitTheBotEngine.spawnPass(
            BaitTheBotState(phase = BaitTheBotPhase.LEVEL_2, round0Clicks = 100, botsTrapped = 5),
            BaitTheBotPhase.LEVEL_2,
            passIndex = 0
        )
        val initialNotches = s.startNotches
        repeat(initialNotches) { s = BaitTheBotEngine.tapLure(s).nextState }
        assertEquals(0, s.currentNotch)
        // L2 keeps LURE clickable at center ring (overshoot risk!)
        assertTrue(s.isLureEnabled)
        assertTrue(s.isLockEnabled)

        // Deliberate overshoot!
        val over = BaitTheBotEngine.tapLure(s)
        assertEquals(BaitBotTapEffect.RED_X_MISTAKE, over.effect)
        s = over.nextState
        assertEquals(initialNotches, s.currentNotch)
        assertEquals(5, s.botsTrapped) // Never deducts previously trapped bots!
        assertEquals(1, s.redXCount)

        // Now capture cleanly across 2 passes up to 100 bots
        while (!s.awaitingAdvance) {
            repeat(s.currentNotch) { s = BaitTheBotEngine.tapLure(s).nextState }
            // First LOCK tap dims & disables LURE
            s = BaitTheBotEngine.tapLock(s).nextState
            assertFalse(s.isLureEnabled)
            assertEquals(0.2f, s.lureAlpha, 0.0001f)
            repeat(4) { s = BaitTheBotEngine.tapLock(s).nextState }
        }
        assertEquals(100, s.botsTrapped)
        assertEquals("LEVEL 3", s.advanceButtonLabel)

        s = BaitTheBotEngine.tapAdvance(s).nextState
        assertEquals(BaitTheBotPhase.LEVEL_3, s.phase)
        assertEquals(0, s.botsTrapped)
    }

    @Test
    fun level3StaticRedShieldsAndEndlessPostCompletionLoop() {
        var s = BaitTheBotEngine.spawnPass(
            BaitTheBotState(phase = BaitTheBotPhase.LEVEL_3, round0Clicks = 100, botsTrapped = 0),
            BaitTheBotPhase.LEVEL_3,
            passIndex = 0
        )
        assertEquals(1, s.shieldTriggerSteps.size)
        assertTrue(s.shieldTriggerSteps[0] in 1..5)

        // Reach center and trigger static red shield on Pass 1
        repeat(s.currentNotch) { s = BaitTheBotEngine.tapLure(s).nextState }
        val shieldStep = s.shieldTriggerSteps[0]
        repeat(shieldStep) { s = BaitTheBotEngine.tapLock(s).nextState }
        assertTrue(s.redShieldActive)
        assertTrue(s.isLureEnabled)
        assertEquals(1f, s.lureAlpha, 0.0001f)

        // Mistake: tapping LOCK while red shield is active triggers RED_X and resets current pass!
        val badLock = BaitTheBotEngine.tapLock(s)
        assertEquals(BaitBotTapEffect.RED_X_MISTAKE, badLock.effect)
        s = badLock.nextState
        assertEquals(s.startNotches, s.currentNotch)
        assertFalse(s.redShieldActive)

        // Now complete all 100 bots in Level 3 cleanly, verifying Pass 3 has 2 distinct shields in 1..7!
        var sawTwoShieldsPass3 = false
        var completedEffectSeen = false
        while (s.phase == BaitTheBotPhase.LEVEL_3) {
            if (s.passIndex == 2 && s.shieldTriggerSteps.size == 2 && s.shieldTriggerSteps.all { it in 1..7 }) {
                sawTwoShieldsPass3 = true
            }
            if (s.redShieldActive) {
                val shatter = BaitTheBotEngine.tapLure(s)
                assertEquals(BaitBotTapEffect.SHIELD_SHATTERED, shatter.effect)
                s = shatter.nextState
                assertFalse(s.redShieldActive)
                assertFalse(s.isLureEnabled)
            } else if (s.currentNotch > 0) {
                s = BaitTheBotEngine.tapLure(s).nextState
            } else {
                val lockRes = BaitTheBotEngine.tapLock(s)
                if (lockRes.effect == BaitBotTapEffect.MINI_GAME_COMPLETED) {
                    completedEffectSeen = true
                }
                s = lockRes.nextState
            }
        }

        assertTrue(sawTwoShieldsPass3)
        assertTrue(completedEffectSeen)
        assertTrue(s.completed)
        assertEquals(BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3, s.phase)
        assertEquals(100, s.botsTrapped)
        assertNull(s.advanceButtonLabel) // Must NEVER show Button 3 on Level 3 completion!

        // Bot 101 is already spawned and playable indefinitely!
        while (s.botsTrapped < 102) {
            s = when {
                s.redShieldActive -> BaitTheBotEngine.tapLure(s).nextState
                s.currentNotch > 0 -> BaitTheBotEngine.tapLure(s).nextState
                else -> BaitTheBotEngine.tapLock(s).nextState
            }
        }
        assertEquals(102, s.botsTrapped)
        assertEquals(BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3, s.phase)
    }
}
