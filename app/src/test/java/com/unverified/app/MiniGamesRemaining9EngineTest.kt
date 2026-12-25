package com.unverified.app

import com.unverified.app.minigames.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class MiniGamesRemaining9EngineTest {

    // ==================== PAGE 5: FACTOR SYNC ====================

    @Test
    fun allFifteenMiniGamesScaleRound0TargetsFrom100To800By50() {
        val targets = listOf(
            BaitTheBotEngine.ROUND_0_TARGET,
            FlipTheScriptEngine.ROUND_0_TARGET,
            FirewallLanesEngine.ROUND_0_TARGET,
            CursorCrawlEngine.ROUND_0_TARGET,
            FactorSyncEngine.ROUND_0_TARGET,
            BotFilterEngine.ROUND_0_TARGET,
            TileAuditEngine.ROUND_0_TARGET,
            UprightCheckEngine.ROUND_0_TARGET,
            SliderFitEngine.ROUND_0_TARGET,
            CheckBurstEngine.ROUND_0_TARGET,
            TraceVerifyEngine.ROUND_0_TARGET,
            DDoSGuardEngine.ROUND_0_TARGET,
            PasskeyEchoEngine.ROUND_0_TARGET,
            BiometricRingEngine.ROUND_0_TARGET,
            FinalAuditEngine.ROUND_0_TARGET
        )
        assertEquals((1..15).map { 100 + (it - 1) * 50 }, targets)
        assertEquals(targets, com.unverified.app.core.MiniGameId.ordered.map { it.round0Target })

        // Verify Page 15 (Final Audit) stays in Round 0 for 799 clicks and unlocks Level 1 on click 800
        var finalSt = FinalAuditState()
        val rng = Random(15)
        repeat(799) {
            val r = FinalAuditEngine.tapRound0(finalSt, rng)
            assertEquals(FinalAuditEffect.ROUND0_CLICK, r.effect)
            finalSt = r.nextState
        }
        assertEquals(FinalAuditPhase.ROUND_0, finalSt.phase)
        assertEquals(799 / 800f, finalSt.arenaAlpha, 0.0001f)
        val unlocked = FinalAuditEngine.tapRound0(finalSt, rng)
        assertEquals(FinalAuditEffect.ROUND0_COMPLETE, unlocked.effect)
        assertEquals(FinalAuditPhase.LEVEL_1, unlocked.nextState.phase)
        assertEquals(1f, unlocked.nextState.arenaAlpha, 0.0001f)
    }

    @Test
    fun factorSyncRound0AndLevel3MidTokenSwapGraceWindow() {
        var st = FactorSyncState()
        repeat(FactorSyncEngine.ROUND_0_TARGET - 1) {
            val res = FactorSyncEngine.tapRound0(st)
            assertEquals(LinearThreeLevelEffect.ROUND0_CLICK, res.effect)
            st = res.nextState
        }
        val complete0 = FactorSyncEngine.tapRound0(st)
        assertEquals(LinearThreeLevelEffect.ROUND0_COMPLETE, complete0.effect)
        assertEquals(FactorSyncPhase.LEVEL_1, complete0.nextState.phase)

        // Level 3: 44 taps, swap at tap 22 with 0.85s Amber Grace Window
        val rng = Random(42)
        var rt = FactorSyncEngine.initialRuntime(FactorSyncPhase.LEVEL_3, rng).copy(
            bandALow = 58f,
            bandAHigh = 86f,
            bandBLow = 34f,
            bandBHigh = 62f,
            barA = 70f,
            barB = 45f,
            awaitingFirstTap = false
        )
        repeat(21) {
            rt = rt.copy(barA = 70f, barB = 45f)
            val r = FactorSyncEngine.tapChannel(rt, FactorSyncPhase.LEVEL_3, isChannelA = true, rng = rng)
            assertTrue(r.events.contains(FactorSyncEvent.SYNCED_TAP))
            rt = r.runtime
        }
        assertEquals(21, rt.currentTokenTaps)
        assertFalse(rt.hasSwappedBands)

        // 22nd tap triggers mid-token band swap + 0.85s grace window
        rt = rt.copy(barA = 70f, barB = 45f)
        val swapRes = FactorSyncEngine.tapChannel(rt, FactorSyncPhase.LEVEL_3, isChannelA = true, rng = rng)
        assertTrue(swapRes.events.contains(FactorSyncEvent.BANDS_SWAPPED))
        assertTrue(swapRes.runtime.hasSwappedBands)
        assertEquals(FactorSyncEngine.SWAP_GRACE_SEC, swapRes.runtime.swapGraceRemainingSec, 0.001f)
        assertEquals(34f, swapRes.runtime.bandALow, 0.01f)
        assertEquals(58f, swapRes.runtime.bandBLow, 0.01f)

        // Tick 0.5s: still in Amber Grace Window (newly lowered Channel A is protected from Red X)
        val ticked = FactorSyncEngine.tick(swapRes.runtime, FactorSyncPhase.LEVEL_3, 0.50f)
        assertTrue(ticked.swapGraceRemainingSec > 0f)
        val graceProtected = FactorSyncEngine.tapChannel(ticked.copy(barA = 70f), FactorSyncPhase.LEVEL_3, isChannelA = true, rng = rng)
        assertFalse(graceProtected.events.contains(FactorSyncEvent.OVERLOAD_RED_X))

        // Once grace window expires, pumping above the band triggers RED X and resets currentTokenTaps to 0
        val postGrace = FactorSyncEngine.tick(ticked, FactorSyncPhase.LEVEL_3, 0.50f)
        assertEquals(0f, postGrace.swapGraceRemainingSec, 0.001f)
        val overload = FactorSyncEngine.tapChannel(postGrace.copy(barA = 95f), FactorSyncPhase.LEVEL_3, isChannelA = true, rng = rng)
        assertTrue(overload.events.contains(FactorSyncEvent.OVERLOAD_RED_X))
        assertEquals(0, overload.runtime.currentTokenTaps)
        assertTrue(overload.runtime.awaitingFirstTap)

        // Complete Level 3 -> endless
        val nearEnd = FactorSyncState(phase = FactorSyncPhase.LEVEL_3, round0Clicks = 100, tokensSynced = 99)
        val done = FactorSyncEngine.recordTokenCompleted(nearEnd)
        assertEquals(LinearThreeLevelEffect.MINI_GAME_COMPLETED, done.effect)
        assertEquals(FactorSyncPhase.COMPLETED_ENDLESS_LEVEL_3, done.nextState.phase)
        assertTrue(done.nextState.completed)
    }

    // ==================== PAGE 7: TILE AUDIT ====================

    @Test
    fun tileAuditRowCountsNoTripleRepeatAndMistakeReset() {
        val rng = Random(77)

        // Level 1: 20 single rows, no more than 2 identical single columns in a row
        val l1Rows = TileAuditEngine.generateSheetRows(TileAuditPhase.LEVEL_1, rng)
        assertEquals(20, l1Rows.size)
        assertEquals(20, l1Rows.sumOf { it.humanCols.size })
        var streak = 1
        for (i in 1 until l1Rows.size) {
            if (l1Rows[i].humanCols == l1Rows[i - 1].humanCols) streak++ else streak = 1
            assertTrue("Should never repeat same single column 3 times in a row", streak <= 2)
        }

        // Level 2: 25 rows = 15 singles + 10 doubles -> 35 total clicks
        val l2Rows = TileAuditEngine.generateSheetRows(TileAuditPhase.LEVEL_2, rng)
        assertEquals(25, l2Rows.size)
        assertEquals(35, l2Rows.sumOf { it.humanCols.size })

        // Level 3: 25 rows = 10 singles + 10 doubles + 5 triples -> 45 total clicks
        val l3Rows = TileAuditEngine.generateSheetRows(TileAuditPhase.LEVEL_3, rng)
        assertEquals(25, l3Rows.size)
        assertEquals(45, l3Rows.sumOf { it.humanCols.size })
        assertTrue("Level 3 should enable Red Bot noise on rows", l3Rows.any { it.fillNoiseWithRedBots })

        // Mistake on active row resets sheet progress to 0 and increments redXCount
        var st = TileAuditEngine.spawnSheet(
            TileAuditState(phase = TileAuditPhase.LEVEL_1, round0Clicks = 100),
            TileAuditPhase.LEVEL_1,
            rng
        )
        val rightCol = st.queue.first().humanCols.first()
        st = TileAuditEngine.tapColumn(st, rightCol, rng).nextState
        assertEquals(1, st.sheetRowsCleared)

        val wrongCol = (0..2).first { it !in st.queue.first().humanCols }
        val err = TileAuditEngine.tapColumn(st, wrongCol, rng)
        assertEquals(TileAuditEffect.RED_X_MISTAKE, err.effect)
        assertEquals(0, err.nextState.sheetRowsCleared)
        assertEquals(1, err.nextState.redXCount)
    }

    // ==================== PAGE 8: UPRIGHT CHECK ====================

    @Test
    fun uprightCheckSpawnOffsetsInversionAndLevel3Cardinals() {
        val rng = Random(88)

        // Level 1: 1 ring, spawn offset 5..11 from target 0
        repeat(20) {
            val st = UprightCheckEngine.spawnAudit(
                UprightCheckState(phase = UprightCheckPhase.LEVEL_1, round0Clicks = 100),
                UprightCheckPhase.LEVEL_1,
                rng
            )
            assertEquals(1, st.rings.size)
            assertEquals(0, st.targetIndex)
            val cur = st.rings.first().currentIndex
            assertTrue("Offset must be 5..11, was $cur", cur in 5..11)
        }

        // Inverted ring reverses LEFT (-1) and RIGHT (+1)
        val invState = UprightCheckState(
            phase = UprightCheckPhase.LEVEL_2,
            round0Clicks = 100,
            targetIndex = 0,
            rings = listOf(
                DialRingState(currentIndex = 4, inverted = true, locked = false),
                DialRingState(currentIndex = 8, inverted = false, locked = false)
            )
        )
        val rotRight = UprightCheckEngine.tapRotate(invState, step = +1, rng = rng)
        assertEquals(3, rotRight.nextState.rings[0].currentIndex) // reversed!

        // Misaligned lock resets ONLY current unfinished portrait back to outermost ring (keeps portraitIndex)
        val badLock = UprightCheckEngine.tapLock(invState.copy(portraitIndex = 2, activeRingIndex = 1), rng)
        assertEquals(UprightCheckEffect.RED_X_MISTAKE, badLock.effect)
        assertEquals(2, badLock.nextState.portraitIndex)
        assertEquals(0, badLock.nextState.activeRingIndex)
        assertEquals(1, badLock.nextState.redXCount)

        // Level 3: 3 rings, target in {0, 4, 8, 12}
        val l3 = UprightCheckEngine.spawnAudit(
            UprightCheckState(phase = UprightCheckPhase.LEVEL_3, round0Clicks = 100),
            UprightCheckPhase.LEVEL_3,
            rng
        )
        assertEquals(3, l3.rings.size)
        assertTrue(l3.targetIndex in listOf(0, 4, 8, 12))
    }

    // ==================== PAGE 9: SLIDER FIT ====================

    @Test
    fun sliderFitBarrierPairsAreAllSolvableAndPreviewHiddenOnLevel3() {
        // Verify every single one of the 8 Level 3 barrier pairs is solvable with STEP(+1) and JUMP(+3)
        // for all target slots 12, 13, 14
        for (hazards in SliderFitEngine.LEVEL_3_BARRIER_PAIRS) {
            for (target in 12..14) {
                val visited = mutableSetOf(0)
                val queue = ArrayDeque<Int>()
                queue.add(0)
                while (queue.isNotEmpty()) {
                    val u = queue.removeFirst()
                    for (delta in listOf(1, 3)) {
                        val v = u + delta
                        if (v <= target && v !in hazards && visited.add(v)) {
                            queue.add(v)
                        }
                    }
                }
                assertTrue("Target $target should be reachable for hazards $hazards", target in visited)
            }
        }

        // Level 2 shows preview pip; Level 3 hides it
        val l2 = SliderFitState(phase = SliderFitPhase.LEVEL_2, round0Clicks = 100)
        val l3 = SliderFitState(phase = SliderFitPhase.LEVEL_3, round0Clicks = 100)
        assertTrue(l2.showLandingPreviewPip)
        assertFalse(l3.showLandingPreviewPip)

        // Landing on a hazard triggers RED X and resets ONLY the current slider to 0 (preserves completed sliders in card)
        val hazardState = SliderFitState(
            phase = SliderFitPhase.LEVEL_2,
            round0Clicks = 100,
            slidersCompletedInCard = 3,
            currentIndex = 0,
            targetIndex = 13,
            hazardSlots = setOf(3, 7)
        )
        val hit = SliderFitEngine.tapMove(hazardState, delta = 3)
        assertEquals(SliderFitEffect.RED_X_MISTAKE, hit.effect)
        assertEquals(0, hit.nextState.currentIndex)
        assertEquals(3, hit.nextState.slidersCompletedInCard)
        assertEquals(1, hit.nextState.redXCount)
    }

    // ==================== PAGE 10: CHECK BURST ====================

    @Test
    fun checkBurstClickBudgetsAndGoldPriorityRule() {
        val rng = Random(101)

        // Level 1: 5 waves totaling 20 clicks; no two consecutive waves use the same single box
        val w1 = CheckBurstEngine.generatePanelWaves(CheckBurstPhase.LEVEL_1, rng)
        assertEquals(5, w1.size)
        assertEquals(20, w1.sumOf { wave -> wave.slots.sumOf { it.totalCount } })
        for (i in 1 until w1.size) {
            val prevSlot = w1[i - 1].slots.indexOfFirst { it.totalCount > 0 }
            val curSlot = w1[i].slots.indexOfFirst { it.totalCount > 0 }
            assertNotEquals("Consecutive L1 single-target waves must not reuse the same slot", prevSlot, curSlot)
        }

        // Level 2: 5 waves totaling 35 clicks
        val w2 = CheckBurstEngine.generatePanelWaves(CheckBurstPhase.LEVEL_2, rng)
        assertEquals(5, w2.size)
        assertEquals(35, w2.sumOf { wave -> wave.slots.sumOf { it.totalCount } })

        // Level 3: 5 waves totaling 45 clicks
        val w3 = CheckBurstEngine.generatePanelWaves(CheckBurstPhase.LEVEL_3, rng)
        assertEquals(5, w3.size)
        assertEquals(45, w3.sumOf { wave -> wave.slots.sumOf { it.totalCount } })

        // Gold Priority Rule: tapping a Standard White box while a Gold Priority box has clicks left -> RED X
        val priorityWave = BurstWave(
            slots = listOf(
                BurstSlot(kind = BurstSlotKind.GOLD, totalCount = 3, remainingCount = 3),
                BurstSlot(kind = BurstSlotKind.WHITE, totalCount = 3, remainingCount = 3),
                BurstSlot(kind = BurstSlotKind.INACTIVE, totalCount = 0, remainingCount = 0)
            )
        )
        val st = CheckBurstState(
            phase = CheckBurstPhase.LEVEL_2,
            round0Clicks = 100,
            waves = listOf(priorityWave),
            waveIndex = 0
        )
        val badTap = CheckBurstEngine.tapBox(st, slotIdx = 1, rng = rng)
        assertEquals(CheckBurstEffect.RED_X_MISTAKE, badTap.effect)
        assertEquals(1, badTap.nextState.redXCount)

        // Tapping Gold Priority first succeeds
        val goodTap = CheckBurstEngine.tapBox(st, slotIdx = 0, rng = rng)
        assertEquals(CheckBurstEffect.BURST_HIT, goodTap.effect)
        assertEquals(1, goodTap.nextState.panelClicksDone)
    }

    // ==================== PAGE 11: TRACE VERIFY ====================

    @Test
    fun traceVerifyFiveLevelsPathValidityAndObstacles() {
        val rng = Random(111)
        val expectedStepsByPhase = mapOf(
            TraceVerifyPhase.LEVEL_1 to 14,
            TraceVerifyPhase.LEVEL_2 to 18,
            TraceVerifyPhase.LEVEL_3 to 20,
            TraceVerifyPhase.LEVEL_4 to 24,
            TraceVerifyPhase.LEVEL_5 to 28
        )

        for ((phase, expectedLen) in expectedStepsByPhase) {
            val st = TraceVerifyEngine.generateTrace(
                TraceVerifyState(phase = phase, round0Clicks = 100),
                phase,
                rng
            )
            assertEquals("Steps mismatch for $phase", expectedLen, st.expectedSteps.size)
            assertEquals(expectedLen + 1, st.nodes.size)
            assertEquals("No node revisits allowed", st.nodes.size, st.nodes.toSet().size)

            // Every step must move by 1 orthogonally and never go DOWN
            for (i in st.expectedSteps.indices) {
                val a = st.nodes[i]
                val b = st.nodes[i + 1]
                when (st.expectedSteps[i]) {
                    TraceDir.UP -> assertEquals(GridPos(a.col, a.row + 1), b)
                    TraceDir.LEFT -> assertEquals(GridPos(a.col - 1, a.row), b)
                    TraceDir.RIGHT -> assertEquals(GridPos(a.col + 1, a.row), b)
                }
            }

            // Encrypted gaps must only sit on straight runs (same dir before & after)
            for (gapPos in st.encryptedGapNodes) {
                val gapIdx = st.nodes.indexOf(gapPos)
                assertTrue("Encrypted gap must be an interior node", gapIdx in 1 until st.nodes.size - 1)
                assertEquals(st.expectedSteps[gapIdx - 1], st.expectedSteps[gapIdx])
            }
        }

        // Complete an entire Level 5 trace cleanly
        var cur = TraceVerifyEngine.generateTrace(
            TraceVerifyState(phase = TraceVerifyPhase.LEVEL_5, round0Clicks = 100, tracesVerified = 99),
            TraceVerifyPhase.LEVEL_5,
            rng
        )
        for (i in 0 until cur.expectedSteps.size - 1) {
            val r = TraceVerifyEngine.tapDirection(cur, cur.expectedSteps[i], rng)
            assertEquals(TraceVerifyEffect.STEPPED, r.effect)
            cur = r.nextState
        }
        val fin = TraceVerifyEngine.tapDirection(cur, cur.expectedSteps.last(), rng)
        assertEquals(TraceVerifyEffect.MINI_GAME_COMPLETED, fin.effect)
        assertEquals(TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5, fin.nextState.phase)
    }

    // ==================== PAGE 12: DDOS GUARD ====================

    @Test
    fun ddosGuardExactWaveCountsEncryptedDeflectAndSpoofHop() {
        val rng = Random(122)
        val expectedTaps = mapOf(
            DDoSGuardPhase.LEVEL_1 to 14,
            DDoSGuardPhase.LEVEL_2 to 18,
            DDoSGuardPhase.LEVEL_3 to 22,
            DDoSGuardPhase.LEVEL_4 to 24,
            DDoSGuardPhase.LEVEL_5 to 28
        )
        for ((phase, taps) in expectedTaps) {
            val deck = DDoSGuardEngine.buildWaveDeck(phase, rng)
            assertEquals("Bot tap sum mismatch for $phase", taps, deck.sumOf { it.armor })
        }

        // Dry tap on empty lane is harmless (no Red X)
        val emptyRt = DDoSGuardRuntime(awaitingFirstTap = false)
        val dry = DDoSGuardEngine.tapLane(emptyRt, DDoSGuardPhase.LEVEL_1, lane = 1, rng = rng)
        assertEquals(listOf(DDoSGuardStepEvent.DRY_TAP), dry.events)

        // Encrypted packet above 38% deflects tap without destroying or triggering Red X
        val encPkt = ActiveDDoSPacket(
            id = 1L, lane = 0, y = 0.25f, kind = DDoSPacketKind.RED_BOT,
            totalArmor = 2, remainingArmor = 2, speedPerSec = 0.4f, encrypted = true
        )
        val encRes = DDoSGuardEngine.tapLane(DDoSGuardRuntime(packets = listOf(encPkt), awaitingFirstTap = false), DDoSGuardPhase.LEVEL_4, 0, rng)
        assertEquals(listOf(DDoSGuardStepEvent.ENCRYPTED_DEFLECT), encRes.events)
        assertEquals(2, encRes.runtime.packets.first().remainingArmor)

        // Spoof Bot hops horizontally on Hit 1 and remains at armor 1
        val spoofPkt = ActiveDDoSPacket(
            id = 2L, lane = 1, y = 0.55f, kind = DDoSPacketKind.SPOOF_BOT,
            totalArmor = 2, remainingArmor = 2, speedPerSec = 0.35f, spoofDelta = +1, spoofHopped = false
        )
        val spoofRes = DDoSGuardEngine.tapLane(DDoSGuardRuntime(packets = listOf(spoofPkt), awaitingFirstTap = false), DDoSGuardPhase.LEVEL_5, 1, rng)
        assertTrue(spoofRes.events.contains(DDoSGuardStepEvent.BOT_HIT))
        assertEquals(2, spoofRes.runtime.packets.first().lane)
        assertEquals(1, spoofRes.runtime.packets.first().remainingArmor)
        assertTrue(spoofRes.runtime.packets.first().spoofHopped)

        // Tapping White Human triggers RED X and wipes wave
        val humanPkt = ActiveDDoSPacket(
            id = 3L, lane = 2, y = 0.50f, kind = DDoSPacketKind.WHITE_HUMAN,
            totalArmor = 0, remainingArmor = 0, speedPerSec = 0.35f
        )
        val hitHuman = DDoSGuardEngine.tapLane(DDoSGuardRuntime(packets = listOf(humanPkt), awaitingFirstTap = false), DDoSGuardPhase.LEVEL_2, 2, rng)
        assertTrue(hitHuman.events.contains(DDoSGuardStepEvent.RED_X_MISTAKE))
        assertTrue(hitHuman.runtime.packets.isEmpty())
    }

    // ==================== PAGE 13: PASSKEY ECHO ====================

    @Test
    fun passkeyEchoGlyphRulesBlindConfirmAndIsolatedPasskeyReset() {
        val rng = Random(133)

        // Level 1 & 2 disable Triangle (glyph 1, center)
        val l1 = PasskeyEchoEngine.spawnPasskey(
            PasskeyEchoState(phase = PasskeyEchoPhase.LEVEL_1, round0Clicks = 100),
            PasskeyEchoPhase.LEVEL_1,
            passkeyIndex = 0,
            rng = rng
        )
        assertFalse(l1.triangleEnabled)
        assertTrue(l1.sequence.all { it == 0 || it == 2 })
        assertEquals(3, l1.sequence.size)

        // Tapping disabled Triangle (1) on Level 1 does nothing
        val ignored = PasskeyEchoEngine.tapGlyph(l1, glyph = 1, rng = rng)
        assertEquals(PasskeyEchoEffect.NONE, ignored.effect)

        // Level 5 uses all 3 glyphs (5 slots) and 2 Blind Confirms
        val l5 = PasskeyEchoEngine.spawnPasskey(
            PasskeyEchoState(phase = PasskeyEchoPhase.LEVEL_5, round0Clicks = 100),
            PasskeyEchoPhase.LEVEL_5,
            passkeyIndex = 0,
            rng = rng
        )
        assertTrue(l5.triangleEnabled)
        assertEquals(5, l5.sequence.size)
        assertEquals(setOf(0, 1, 2), l5.sequence.toSet())
        assertEquals(2, PasskeyEchoEngine.confirmPassesFor(PasskeyEchoPhase.LEVEL_5))

        // Completing Entry Pass enters Blind Confirm 1; wrong tap in Confirm resets passkeyIndex's current passkey only
        var st = l5.copy(passkeyIndex = 1)
        for (g in st.sequence) {
            st = PasskeyEchoEngine.tapGlyph(st, g, rng).nextState
        }
        assertEquals(1, st.passIndex)
        assertEquals(1, st.passkeyIndex)

        val wrongGlyph = (0..2).first { it != st.sequence[0] }
        val mistake = PasskeyEchoEngine.tapGlyph(st, wrongGlyph, rng)
        assertEquals(PasskeyEchoEffect.RED_X_MISTAKE, mistake.effect)
        assertEquals(1, mistake.nextState.passkeyIndex) // earlier completed passkey preserved!
        assertEquals(0, mistake.nextState.passIndex) // returned to Entry on current passkey
        assertEquals(1, mistake.nextState.redXCount)
    }

    // ==================== PAGE 15: FINAL AUDIT ====================

    @Test
    fun finalAuditExactClickCountsAndAllSixGateTypes() {
        val rng = Random(155)
        val expectedClicks = mapOf(
            FinalAuditPhase.LEVEL_1 to 12,
            FinalAuditPhase.LEVEL_2 to 16,
            FinalAuditPhase.LEVEL_3 to 18,
            FinalAuditPhase.LEVEL_4 to 24,
            FinalAuditPhase.LEVEL_5 to 33
        )

        for ((phase, expected) in expectedClicks) {
            val gates = FinalAuditEngine.generateCertificateGates(phase, rng)
            val totalClicks = gates.sumOf { g ->
                if (g.kind == AuditGateKind.GOLD_BURST_LOCK) g.goldTotal else g.targetPods.size
            }
            assertEquals("Total clicks per cert mismatch for $phase", expected, totalClicks)
        }

        // Verify Red Opposite Arrow rejects CENTER and matching direction, accepts opposite
        val oppGate = FinalAuditGate(
            kind = AuditGateKind.RED_OPPOSITE_ARROW,
            targetPods = setOf(2), // arrowLeft = true -> points LEFT -> must tap RIGHT (2)
            arrowLeft = true
        )
        val stOpp = FinalAuditState(
            phase = FinalAuditPhase.LEVEL_2,
            round0Clicks = 100,
            gates = listOf(oppGate),
            gateIndex = 0
        )
        assertEquals(FinalAuditEffect.RED_X_MISTAKE, FinalAuditEngine.tapPod(stOpp, pod = 0, rng = rng).effect)
        assertEquals(FinalAuditEffect.RED_X_MISTAKE, FinalAuditEngine.tapPod(stOpp, pod = 1, rng = rng).effect)
        assertEquals(FinalAuditEffect.CERTIFICATE_COMPLETED, FinalAuditEngine.tapPod(stOpp, pod = 2, rng = rng).effect)

        // Verify full Level 5 certificate solve reaches COMPLETED_ENDLESS_LEVEL_5 at 100 in exactly 33 taps
        var st = FinalAuditEngine.spawnCertificate(
            FinalAuditState(phase = FinalAuditPhase.LEVEL_5, round0Clicks = 100, certificatesVerified = 99),
            FinalAuditPhase.LEVEL_5,
            rng
        )
        var lastEffect = FinalAuditEffect.NONE
        var taps = 0
        while (lastEffect != FinalAuditEffect.MINI_GAME_COMPLETED && taps < 100) {
            taps++
            val g = st.currentGate!!
            val podToTap = when (g.kind) {
                AuditGateKind.GOLD_BURST_LOCK -> g.targetPods.first()
                AuditGateKind.DUAL_HUMAN_SWEEP, AuditGateKind.TRIPLE_HUMAN_SWEEP ->
                    g.targetPods.first { it !in g.checkedPods }
                else -> g.targetPods.first()
            }
            val res = FinalAuditEngine.tapPod(st, podToTap, rng)
            assertNotEquals("Valid solution should never trigger Red X", FinalAuditEffect.RED_X_MISTAKE, res.effect)
            lastEffect = res.effect
            st = res.nextState
        }
        assertEquals(FinalAuditEffect.MINI_GAME_COMPLETED, lastEffect)
        assertEquals(FinalAuditPhase.COMPLETED_ENDLESS_LEVEL_5, st.phase)
        assertTrue(st.completed)
        assertEquals(33, taps)
    }
}
