package com.unverified.app

import com.unverified.app.minigames.FlipScriptTapEffect
import com.unverified.app.minigames.FlipTheScriptEngine
import com.unverified.app.minigames.FlipTheScriptPhase
import com.unverified.app.minigames.FlipTheScriptState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FlipTheScriptEngineTest {

    @Test
    fun round0_fadesInOnePercentPerClickAndTransitionsAt100() {
        val rng = Random(42)
        var s = FlipTheScriptState()
        assertEquals(0f, s.arenaAlpha, 0.0001f)
        assertTrue(s.isRound0ButtonActive)
        assertFalse(s.areActionButtonsEnabled)

        for (i in 1 until FlipTheScriptEngine.ROUND_0_TARGET) {
            val res = FlipTheScriptEngine.tapRound0(s, rng)
            assertEquals(FlipScriptTapEffect.ROUND0_CLICK, res.effect)
            s = res.nextState
            assertEquals(i, s.round0Clicks)
            assertEquals(i / FlipTheScriptEngine.ROUND_0_TARGET.toFloat(), s.arenaAlpha, 0.0001f)
            assertEquals(FlipTheScriptPhase.ROUND_0, s.phase)
        }

        val finalRes = FlipTheScriptEngine.tapRound0(s, rng)
        assertEquals(FlipScriptTapEffect.ROUND0_COMPLETE, finalRes.effect)
        s = finalRes.nextState
        assertEquals(FlipTheScriptPhase.LEVEL_1, s.phase)
        assertEquals(1f, s.arenaAlpha, 0.0001f)
        assertFalse(s.isRound0ButtonActive)
        assertTrue(s.areActionButtonsEnabled)
        assertEquals(8, s.slices.size)
        assertTrue(s.slices.all { !it.isGold && it.totalClicks == 1 && it.remainingClicks == 1 })
    }

    @Test
    fun level1_oppositeRuleMistakeResetAndExact800ClickCompletion() {
        val rng = Random(101)
        var s = FlipTheScriptEngine.spawnLayer(
            FlipTheScriptState(round0Clicks = 100),
            FlipTheScriptPhase.LEVEL_1,
            layerIndex = 0,
            rng = rng
        )

        // Advance 3 slices then intentionally make a mistake (matching direction on white arrow)
        repeat(3) {
            val expected = FlipTheScriptEngine.expectedTapDirection(s.currentSlice!!)
            s = FlipTheScriptEngine.tapDirection(s, expected, rng).nextState
        }
        assertEquals(3, s.activeSliceIndex)

        val wrongDir = s.currentSlice!!.direction // white arrow requires opposite, so matching is wrong!
        val mistake = FlipTheScriptEngine.tapDirection(s, wrongDir, rng)
        assertEquals(FlipScriptTapEffect.RED_X_MISTAKE, mistake.effect)
        s = mistake.nextState
        assertEquals(0, s.activeSliceIndex)
        assertEquals(0, s.idsStamped)
        assertEquals(1, s.redXCount)

        // Now complete all 100 IDs cleanly — must take exactly 800 clicks!
        val tapsBefore = s.totalTaps
        repeat(100) { idIdx ->
            repeat(8) { sliceIdx ->
                val slice = s.currentSlice!!
                assertFalse(slice.isGold)
                val expected = slice.direction.opposite()
                val res = FlipTheScriptEngine.tapDirection(s, expected, rng)
                s = res.nextState
                if (idIdx == 99 && sliceIdx == 7) {
                    assertEquals(FlipScriptTapEffect.LEVEL_READY_TO_ADVANCE, res.effect)
                }
            }
        }
        assertEquals(800L, s.totalTaps - tapsBefore)
        assertEquals(100, s.idsStamped)
        assertTrue(s.awaitingAdvance)
        assertFalse(s.areActionButtonsEnabled)
        assertEquals("LEVEL 2", s.advanceButtonLabel)

        // Tap Button 3 -> enters LEVEL_2 cleanly with idsStamped reset to 0
        val adv = FlipTheScriptEngine.tapAdvance(s, rng)
        assertEquals(FlipScriptTapEffect.ADVANCED_LEVEL, adv.effect)
        s = adv.nextState
        assertEquals(FlipTheScriptPhase.LEVEL_2, s.phase)
        assertEquals(0, s.idsStamped)
        assertFalse(s.awaitingAdvance)
        assertTrue(s.areActionButtonsEnabled)
        assertEquals(2, s.layersPerId)
        assertEquals(10, s.slices.size)
    }

    @Test
    fun level2_atLeastTwoGoldPerLayer_backSlipPreservesFront_and2000ClicksToAdvance() {
        val rng = Random(202)
        var s = FlipTheScriptEngine.spawnLayer(
            FlipTheScriptState(round0Clicks = 100),
            FlipTheScriptPhase.LEVEL_2,
            layerIndex = 0,
            rng = rng
        )
        assertTrue(s.slices.count { it.isGold } >= 2)

        // Complete Front layer (10 slices) -> advances to Back layer (layerIndex = 1)
        repeat(10) {
            val expected = FlipTheScriptEngine.expectedTapDirection(s.currentSlice!!)
            s = FlipTheScriptEngine.tapDirection(s, expected, rng).nextState
        }
        assertEquals(1, s.layerIndex)
        assertTrue(s.slices.count { it.isGold } >= 2)

        // Advance 4 slices on Back layer, then slip -> Back resets to slice 0 while Front stays locked (layerIndex == 1)
        repeat(4) {
            val expected = FlipTheScriptEngine.expectedTapDirection(s.currentSlice!!)
            s = FlipTheScriptEngine.tapDirection(s, expected, rng).nextState
        }
        assertEquals(4, s.activeSliceIndex)
        val wrong = FlipTheScriptEngine.expectedTapDirection(s.currentSlice!!).opposite()
        val slip = FlipTheScriptEngine.tapDirection(s, wrong, rng)
        assertEquals(FlipScriptTapEffect.RED_X_MISTAKE, slip.effect)
        s = slip.nextState
        assertEquals(1, s.layerIndex)
        assertEquals(0, s.activeSliceIndex)
        assertEquals(0, s.idsStamped)

        // Finish Back layer -> ID 1 stamped!
        repeat(10) {
            val expected = FlipTheScriptEngine.expectedTapDirection(s.currentSlice!!)
            s = FlipTheScriptEngine.tapDirection(s, expected, rng).nextState
        }
        assertEquals(1, s.idsStamped)
        assertEquals(0, s.layerIndex)

        // Complete remaining 99 IDs cleanly (99 * 20 = 1980 clicks)
        val tapsBefore = s.totalTaps
        repeat(99) {
            repeat(2) {
                assertEquals(10, s.slices.size)
                assertTrue(s.slices.count { it.isGold } >= 2)
                repeat(10) {
                    val expected = FlipTheScriptEngine.expectedTapDirection(s.currentSlice!!)
                    s = FlipTheScriptEngine.tapDirection(s, expected, rng).nextState
                }
            }
        }
        assertEquals(1980L, s.totalTaps - tapsBefore)
        assertEquals(100, s.idsStamped)
        assertTrue(s.awaitingAdvance)
        assertEquals("LEVEL 3", s.advanceButtonLabel)

        val adv = FlipTheScriptEngine.tapAdvance(s, rng)
        assertEquals(FlipScriptTapEffect.ADVANCED_LEVEL, adv.effect)
        assertEquals(FlipTheScriptPhase.LEVEL_3, adv.nextState.phase)
        assertEquals(0, adv.nextState.idsStamped)
    }

    @Test
    fun level3_stackedClicksGoldQuotaExact4500ClicksAndEndlessTransition() {
        val rng = Random(303)
        var s = FlipTheScriptEngine.spawnLayer(
            FlipTheScriptState(round0Clicks = 100),
            FlipTheScriptPhase.LEVEL_3,
            layerIndex = 0,
            rng = rng
        )

        val tapsBefore = s.totalTaps
        repeat(100) { idIdx ->
            repeat(3) { layerIdx ->
                assertEquals(layerIdx, s.layerIndex)
                assertEquals(10, s.slices.size)
                assertEquals(6, s.slices.count { it.totalClicks == 1 })
                assertEquals(3, s.slices.count { it.totalClicks == 2 })
                assertEquals(1, s.slices.count { it.totalClicks == 3 })
                assertEquals(15, s.slices.sumOf { it.totalClicks })
                assertTrue(s.slices.count { it.isGold } >= 3)

                for (clickInLayer in 1..15) {
                    val sliceBefore = s.currentSlice!!
                    val expected = FlipTheScriptEngine.expectedTapDirection(sliceBefore)
                    val res = FlipTheScriptEngine.tapDirection(s, expected, rng)
                    if (sliceBefore.remainingClicks > 1) {
                        assertEquals(FlipScriptTapEffect.STACK_HIT, res.effect)
                        assertEquals(sliceBefore.remainingClicks - 1, res.nextState.currentSlice!!.remainingClicks)
                    }
                    if (idIdx == 99 && layerIdx == 2 && clickInLayer == 15) {
                        assertEquals(FlipScriptTapEffect.MINI_GAME_COMPLETED, res.effect)
                    }
                    s = res.nextState
                }
            }
        }

        // Exact 4,500 clicks for Level 3!
        assertEquals(4500L, s.totalTaps - tapsBefore)
        assertTrue(s.completed)
        assertEquals(FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3, s.phase)
        assertEquals(100, s.idsStamped)
        assertFalse(s.awaitingAdvance)
        assertNull(s.advanceButtonLabel)
        assertTrue(s.areActionButtonsEnabled)

        // Endless ID 101 works seamlessly using Level 3 rules (45 clicks)
        repeat(45) {
            val expected = FlipTheScriptEngine.expectedTapDirection(s.currentSlice!!)
            s = FlipTheScriptEngine.tapDirection(s, expected, rng).nextState
        }
        assertEquals(101, s.idsStamped)
        assertEquals(FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3, s.phase)
    }
}
