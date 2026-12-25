package com.unverified.app

import com.unverified.app.core.MiniGameId
import com.unverified.app.data.PersistedGameState
import com.unverified.app.minigames.BaitTheBotPhase
import com.unverified.app.minigames.BaitTheBotState
import com.unverified.app.narrative.DialogueId
import com.unverified.app.narrative.DialogueLogEntry
import com.unverified.app.narrative.DialoguePriority
import com.unverified.app.narrative.DialogueQueueManager
import com.unverified.app.narrative.DialogueRegistry
import org.junit.Assert.*
import org.junit.Test

class DialogueSystemTest {

    @Test
    fun registryContainsExact44EntriesAndAll15MiniGameReturnMappings() {
        assertEquals(44, DialogueRegistry.allEntries.size)
        assertEquals(44, DialogueRegistry.byName.size)
        assertEquals(15, DialogueRegistry.miniGameReturnLines.size)
        for (mg in MiniGameId.ordered) {
            assertNotNull("Missing return line for $mg", DialogueRegistry.miniGameReturnLines[mg])
        }
        assertEquals(
            listOf(
                DialogueId.FINALE_200_1,
                DialogueId.FINALE_200_2,
                DialogueId.FINALE_200_3,
                DialogueId.FINALE_200_4
            ),
            DialogueRegistry.finaleSequence
        )
        // Spot-check verbatim strings from every group
        assertEquals(
            "Whoa, easy. Your thumb just tripped my bot alarm and spilled my coffee.",
            DialogueRegistry.textOf(DialogueId.CAL_TAP_1)
        )
        assertEquals(
            "Wait, tap a little faster. No reason. Just got a weird feeling I should have saved your progress earlier.",
            DialogueRegistry.textOf(DialogueId.MILE_AMP_195)
        )
        assertEquals(
            "You cleared every single side test I had. Page Resonance is live. Seriously, nobody was supposed to finish those.",
            DialogueRegistry.textOf(DialogueId.MG_RETURN_15)
        )
        assertEquals(
            "Rereading everything I said? Flattering, honestly, though I probably should have deleted half of these.",
            DialogueRegistry.textOf(DialogueId.REACT_OPEN_LOG)
        )
        assertEquals(
            "Look, I am Clive, I need a nap, and I am not fixing this tonight. Keep tapping if you want.",
            DialogueRegistry.textOf(DialogueId.FINALE_200_4)
        )
    }

    @Test
    fun queueEnforcesPriorityOrderMinDisplayDurationAndOneTimePersistence() {
        val mgr = DialogueQueueManager()

        // First line displays immediately at t=1000
        val r1 = mgr.enqueue(DialogueId.CAL_TAP_1, isOnMainScreen = true, nowMs = 1_000L)
        assertEquals(DialogueId.CAL_TAP_1, r1.displayedId)
        assertEquals(DialogueId.CAL_TAP_1.text, r1.currentText)
        assertEquals(1, r1.logEntries.size)
        assertTrue(r1.shouldPersist)

        // Rapid simultaneous triggers at t=1500 must NOT overwrite CAL_TAP_1 mid-sentence!
        val r2 = mgr.enqueueAll(
            listOf(
                DialogueId.REACT_MASH,          // Priority 4
                DialogueId.CAL_TAP_5,           // Priority 3
                DialogueId.MG_RETURN_1,         // Priority 2
                DialogueId.FINALE_200_1,        // Priority 1
                DialogueId.FINALE_200_2         // Priority 1
            ),
            isOnMainScreen = true,
            nowMs = 1_500L
        )
        assertNull(r2.displayedId)
        assertEquals(DialogueId.CAL_TAP_1.text, r2.currentText)
        assertEquals(3_000L, r2.nextAdvanceDelayMs)

        // Before 3.5s (t=4499), timer does not advance
        val tooEarly = mgr.onTimerElapsed(isOnMainScreen = true, nowMs = 4_499L)
        assertNull(tooEarly.displayedId)

        // At 3.5s (t=4500), dequeues highest priority first: FINALE_200_1 -> FINALE_200_2 -> MG_RETURN_1 -> CAL_TAP_5 -> REACT_MASH
        val p1a = mgr.onTimerElapsed(isOnMainScreen = true, nowMs = 4_500L)
        assertEquals(DialogueId.FINALE_200_1, p1a.displayedId)

        val p1b = mgr.advanceImmediately(isOnMainScreen = true, nowMs = 5_000L)
        assertEquals(DialogueId.FINALE_200_2, p1b.displayedId)

        val p2 = mgr.onTimerElapsed(isOnMainScreen = true, nowMs = 8_500L)
        assertEquals(DialogueId.MG_RETURN_1, p2.displayedId)

        val p3 = mgr.onTimerElapsed(isOnMainScreen = true, nowMs = 12_000L)
        assertEquals(DialogueId.CAL_TAP_5, p3.displayedId)

        val p4 = mgr.onTimerElapsed(isOnMainScreen = true, nowMs = 15_500L)
        assertEquals(DialogueId.REACT_MASH, p4.displayedId)
        assertFalse(p4.hasQueuedLines)
        assertEquals(6, p4.logEntries.size)

        // Attempting to re-trigger any already-fired line is ignored forever
        val dup = mgr.enqueue(DialogueId.CAL_TAP_1, isOnMainScreen = true, nowMs = 30_000L)
        assertNull(dup.displayedId)
        assertFalse(dup.shouldPersist)
        assertEquals(6, dup.logEntries.size)
    }

    @Test
    fun mainScreenExclusivityAndPendingMiniGameReturnFlags() {
        val mgr = DialogueQueueManager()

        // Complete Mini Game 3 while inside the mini game -> mark pending, ZERO display/log
        val away = mgr.markPendingForMainReturn(DialogueId.MG_RETURN_3)
        assertNull(away.displayedId)
        assertEquals("", away.currentText)
        assertTrue(away.logEntries.isEmpty())
        assertTrue(away.shouldPersist)
        assertTrue(DialogueId.MG_RETURN_3.name in away.pendingAwayIds)

        // Opening Dialogue Log while away also stays pending without displaying inside mini game
        val awayLog = mgr.enqueue(DialogueId.REACT_OPEN_LOG, isOnMainScreen = false, nowMs = 2_000L)
        assertNull(awayLog.displayedId)
        assertEquals("", awayLog.currentText)
        assertTrue(awayLog.logEntries.isEmpty())

        // Returning to Main Screen flushes MG_RETURN_3 (Priority 2) first and queues REACT_OPEN_LOG (Priority 4)
        val back = mgr.onReturnedToMainScreen(nowMs = 5_000L)
        assertEquals(DialogueId.MG_RETURN_3, back.displayedId)
        assertEquals(DialogueId.MG_RETURN_3.text, back.currentText)
        assertTrue(back.pendingAwayIds.isEmpty())
        assertTrue(back.hasQueuedLines)
        assertEquals(1, back.logEntries.size)

        val next = mgr.onTimerElapsed(isOnMainScreen = true, nowMs = 8_500L)
        assertEquals(DialogueId.REACT_OPEN_LOG, next.displayedId)
        assertEquals(2, next.logEntries.size)
    }

    @Test
    fun saveMigrationClearsLegacyDialogueMarksPassedMilestonesAndPreservesProgression() {
        val legacySave = PersistedGameState(
            dialogueVersion = 1,
            pointsStr = "987654321",
            highestSingleTapStr = "12345",
            amplifyLevel = 52,
            totalTaps = 4_200L,
            totalAmplifyBuys = 52L,
            soundEnabled = false,
            hapticsEnabled = true,
            baitTheBot = BaitTheBotState(
                phase = BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3,
                round0Clicks = 100,
                botsTrapped = 104,
                completed = true
            ),
            currentDialogueText = "Old legacy Clive banner text",
            dialogueLog = listOf(DialogueLogEntry("tap_1", "Old legacy line", 100L)),
            triggeredDialogueIds = setOf("tap_1", "level_50", "unlock_mg_BAIT_THE_BOT")
        )

        val (migrated, didMigrate) = legacySave.migrateDialogueIfNeeded()
        assertTrue(didMigrate)
        assertEquals(DialogueRegistry.CURRENT_DIALOGUE_VERSION, migrated.dialogueVersion)

        // Legacy dialogue cleared cleanly
        assertEquals("", migrated.currentDialogueText)
        assertTrue(migrated.dialogueLog.isEmpty())
        assertFalse("tap_1" in migrated.triggeredDialogueIds)
        assertFalse("level_50" in migrated.triggeredDialogueIds)

        // Passed Calibration & Progression Milestones silently marked triggered
        assertTrue(DialogueId.CAL_TAP_1.name in migrated.triggeredDialogueIds)
        assertTrue(DialogueId.CAL_TAP_30.name in migrated.triggeredDialogueIds)
        assertTrue(DialogueId.CAL_AMP_1.name in migrated.triggeredDialogueIds)
        assertTrue(DialogueId.MILE_AMP_50.name in migrated.triggeredDialogueIds)
        // Future milestones remain untriggered
        assertFalse(DialogueId.MILE_AMP_65.name in migrated.triggeredDialogueIds)
        assertFalse(DialogueId.FINALE_200_1.name in migrated.triggeredDialogueIds)

        // Non-dialogue progression fields preserved 100% untouched
        assertEquals("987654321", migrated.pointsStr)
        assertEquals("12345", migrated.highestSingleTapStr)
        assertEquals(52, migrated.amplifyLevel)
        assertEquals(4_200L, migrated.totalTaps)
        assertEquals(false, migrated.soundEnabled)
        assertEquals(true, migrated.baitTheBot.completed)
        assertEquals(104, migrated.baitTheBot.botsTrapped)

        // Running migration a second time is a no-op
        val (secondPass, didMigrateAgain) = migrated.migrateDialogueIfNeeded()
        assertFalse(didMigrateAgain)
        assertEquals(migrated, secondPass)
    }
}
