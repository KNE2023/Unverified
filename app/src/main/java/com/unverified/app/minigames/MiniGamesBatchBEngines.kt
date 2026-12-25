package com.unverified.app.minigames

import kotlinx.serialization.Serializable
import kotlin.random.Random

// =================================================================================================
// MINI GAME 9 (PAGE 9): SLIDER FIT -> UNLOCKS RHYTHM RESERVE (ZERO WAITING)
// =================================================================================================

@Serializable
enum class SliderFitPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

@Serializable
data class SliderFitState(
    val phase: SliderFitPhase = SliderFitPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val cardsVerified: Int = 0,
    val slidersCompletedInCard: Int = 0,
    val currentIndex: Int = 0, // 0..14
    val targetIndex: Int = 13, // 12, 13, or 14
    val hazardSlots: Set<Int> = emptySet(),
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float get() = if (phase == SliderFitPhase.ROUND_0) round0Clicks.coerceIn(0, SliderFitEngine.ROUND_0_TARGET) / SliderFitEngine.ROUND_0_TARGET.toFloat() else 1f
    val isRound0ButtonActive: Boolean get() = phase == SliderFitPhase.ROUND_0
    val areActionButtonsEnabled: Boolean get() = phase != SliderFitPhase.ROUND_0 && !awaitingAdvance
    val actionButtonsAlpha: Float get() = when {
        phase == SliderFitPhase.ROUND_0 -> 0f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val advanceButtonLabel: String? get() = when {
        awaitingAdvance && phase == SliderFitPhase.LEVEL_1 -> "LEVEL 2"
        awaitingAdvance && phase == SliderFitPhase.LEVEL_2 -> "LEVEL 3"
        else -> null
    }
    val slidersPerCard: Int get() = SliderFitEngine.slidersPerCardFor(phase)
    val showLandingPreviewPip: Boolean get() = phase == SliderFitPhase.LEVEL_1 || phase == SliderFitPhase.LEVEL_2
}

enum class SliderFitEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    MOVED,
    SLIDER_FITTED,
    CARD_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED,
    RED_X_MISTAKE
}

data class SliderFitActionResult(
    val nextState: SliderFitState,
    val effect: SliderFitEffect
)

object SliderFitEngine {
    const val ROUND_0_TARGET = 500
    const val TARGET_CARDS = 100
    const val TRACK_SLOTS = 15 // 0..14

    // Exact 8 verified solvable double-wide barrier pairs for Level 3
    val LEVEL_3_BARRIER_PAIRS: List<Set<Int>> = listOf(
        setOf(2, 3, 6, 7),
        setOf(2, 3, 7, 8),
        setOf(2, 3, 9, 10),
        setOf(3, 4, 7, 8),
        setOf(3, 4, 8, 9),
        setOf(3, 4, 9, 10),
        setOf(5, 6, 9, 10),
        setOf(5, 6, 10, 11)
    )

    fun slidersPerCardFor(phase: SliderFitPhase): Int = when (phase) {
        SliderFitPhase.ROUND_0, SliderFitPhase.LEVEL_1 -> 4
        SliderFitPhase.LEVEL_2 -> 6
        SliderFitPhase.LEVEL_3, SliderFitPhase.COMPLETED_ENDLESS_LEVEL_3 -> 7
    }

    fun generateSlider(phase: SliderFitPhase, rng: Random = Random.Default): Pair<Int, Set<Int>> {
        val target = 12 + rng.nextInt(3) // 12, 13, or 14
        val hazards = when (phase) {
            SliderFitPhase.ROUND_0, SliderFitPhase.LEVEL_1 -> emptySet()
            SliderFitPhase.LEVEL_2 -> {
                val pin1 = if (rng.nextBoolean()) 3 else 6
                val pin2Min = pin1 + 3
                val pin2 = pin2Min + rng.nextInt(12 - pin2Min) // pin1+3 .. 11 inclusive
                setOf(pin1, pin2)
            }
            SliderFitPhase.LEVEL_3, SliderFitPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                LEVEL_3_BARRIER_PAIRS[rng.nextInt(LEVEL_3_BARRIER_PAIRS.size)]
            }
        }
        return target to hazards
    }

    fun spawnSlider(
        base: SliderFitState,
        phase: SliderFitPhase,
        slidersCompleted: Int,
        rng: Random = Random.Default
    ): SliderFitState {
        val (target, hazards) = generateSlider(phase, rng)
        return base.copy(
            phase = phase,
            slidersCompletedInCard = slidersCompleted,
            currentIndex = 0,
            targetIndex = target,
            hazardSlots = hazards,
            awaitingAdvance = false
        )
    }

    fun tapRound0(state: SliderFitState, rng: Random = Random.Default): SliderFitActionResult {
        if (!state.isRound0ButtonActive) return SliderFitActionResult(state, SliderFitEffect.NONE)
        val clicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(round0Clicks = clicks, totalTaps = state.totalTaps + 1L)
        if (clicks >= ROUND_0_TARGET) {
            return SliderFitActionResult(
                spawnSlider(counted.copy(cardsVerified = 0), SliderFitPhase.LEVEL_1, 0, rng),
                SliderFitEffect.ROUND0_COMPLETE
            )
        }
        return SliderFitActionResult(counted, SliderFitEffect.ROUND0_CLICK)
    }

    fun tapMove(state: SliderFitState, delta: Int): SliderFitActionResult {
        if (!state.areActionButtonsEnabled) return SliderFitActionResult(state, SliderFitEffect.NONE)
        val counted = state.copy(totalTaps = state.totalTaps + 1L)
        val nextIdx = counted.currentIndex + delta
        if (nextIdx > counted.targetIndex || nextIdx in counted.hazardSlots) {
            // Collision or overshoot -> Red X & reset ONLY current unfinished slider back to 0
            return SliderFitActionResult(
                counted.copy(currentIndex = 0, redXCount = counted.redXCount + 1),
                SliderFitEffect.RED_X_MISTAKE
            )
        }
        return SliderFitActionResult(counted.copy(currentIndex = nextIdx), SliderFitEffect.MOVED)
    }

    fun tapFit(state: SliderFitState, rng: Random = Random.Default): SliderFitActionResult {
        if (!state.areActionButtonsEnabled) return SliderFitActionResult(state, SliderFitEffect.NONE)
        val counted = state.copy(totalTaps = state.totalTaps + 1L)
        if (counted.currentIndex != counted.targetIndex) {
            return SliderFitActionResult(
                counted.copy(currentIndex = 0, redXCount = counted.redXCount + 1),
                SliderFitEffect.RED_X_MISTAKE
            )
        }

        val nextSliders = counted.slidersCompletedInCard + 1
        val neededSliders = slidersPerCardFor(counted.phase)
        if (nextSliders < neededSliders) {
            return SliderFitActionResult(
                spawnSlider(counted, counted.phase, nextSliders, rng),
                SliderFitEffect.SLIDER_FITTED
            )
        }

        val nextCards = counted.cardsVerified + 1
        return when (counted.phase) {
            SliderFitPhase.LEVEL_1, SliderFitPhase.LEVEL_2 -> {
                if (nextCards >= TARGET_CARDS) {
                    SliderFitActionResult(
                        counted.copy(
                            cardsVerified = TARGET_CARDS,
                            slidersCompletedInCard = neededSliders,
                            awaitingAdvance = true
                        ),
                        SliderFitEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    SliderFitActionResult(
                        spawnSlider(counted.copy(cardsVerified = nextCards), counted.phase, 0, rng),
                        SliderFitEffect.CARD_COMPLETED
                    )
                }
            }
            SliderFitPhase.LEVEL_3 -> {
                if (nextCards >= TARGET_CARDS) {
                    SliderFitActionResult(
                        spawnSlider(
                            counted.copy(cardsVerified = TARGET_CARDS, completed = true),
                            SliderFitPhase.COMPLETED_ENDLESS_LEVEL_3,
                            0,
                            rng
                        ),
                        SliderFitEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    SliderFitActionResult(
                        spawnSlider(counted.copy(cardsVerified = nextCards), SliderFitPhase.LEVEL_3, 0, rng),
                        SliderFitEffect.CARD_COMPLETED
                    )
                }
            }
            SliderFitPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                SliderFitActionResult(
                    spawnSlider(counted.copy(cardsVerified = nextCards), SliderFitPhase.COMPLETED_ENDLESS_LEVEL_3, 0, rng),
                    SliderFitEffect.CARD_COMPLETED
                )
            }
            SliderFitPhase.ROUND_0 -> SliderFitActionResult(state, SliderFitEffect.NONE)
        }
    }

    fun tapAdvance(state: SliderFitState, rng: Random = Random.Default): SliderFitActionResult {
        if (!state.awaitingAdvance) return SliderFitActionResult(state, SliderFitEffect.NONE)
        val nextPhase = when (state.phase) {
            SliderFitPhase.LEVEL_1 -> SliderFitPhase.LEVEL_2
            SliderFitPhase.LEVEL_2 -> SliderFitPhase.LEVEL_3
            else -> return SliderFitActionResult(state, SliderFitEffect.NONE)
        }
        return SliderFitActionResult(
            spawnSlider(state.copy(cardsVerified = 0, totalTaps = state.totalTaps + 1L), nextPhase, 0, rng),
            SliderFitEffect.ADVANCED_LEVEL
        )
    }
}

// =================================================================================================
// MINI GAME 10 (PAGE 10): CHECK BURST -> UNLOCKS FOCUS CHAIN (ZERO WAITING)
// =================================================================================================

@Serializable
enum class CheckBurstPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

@Serializable
enum class BurstSlotKind {
    INACTIVE,
    WHITE,
    GOLD,
    RED_TRAP,
    CHECKED
}

@Serializable
data class BurstSlot(
    val kind: BurstSlotKind,
    val totalCount: Int = 0,
    val remainingCount: Int = 0
)

@Serializable
data class BurstWave(
    val slots: List<BurstSlot> // size 3
)

@Serializable
data class CheckBurstState(
    val phase: CheckBurstPhase = CheckBurstPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val panelsVerified: Int = 0,
    val waves: List<BurstWave> = emptyList(), // 5 waves per panel
    val waveIndex: Int = 0,
    val panelClicksDone: Int = 0,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float get() = if (phase == CheckBurstPhase.ROUND_0) round0Clicks.coerceIn(0, CheckBurstEngine.ROUND_0_TARGET) / CheckBurstEngine.ROUND_0_TARGET.toFloat() else 1f
    val isRound0ButtonActive: Boolean get() = phase == CheckBurstPhase.ROUND_0
    val areActionButtonsEnabled: Boolean get() = phase != CheckBurstPhase.ROUND_0 && !awaitingAdvance
    val actionButtonsAlpha: Float get() = when {
        phase == CheckBurstPhase.ROUND_0 -> 0f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val advanceButtonLabel: String? get() = when {
        awaitingAdvance && phase == CheckBurstPhase.LEVEL_1 -> "LEVEL 2"
        awaitingAdvance && phase == CheckBurstPhase.LEVEL_2 -> "LEVEL 3"
        else -> null
    }
    val clicksPerPanel: Int get() = CheckBurstEngine.clicksPerPanelFor(phase)
    val currentWave: BurstWave? get() = waves.getOrNull(waveIndex)
}

enum class CheckBurstEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    BURST_HIT,
    BOX_CHECKED,
    WAVE_CLEARED,
    PANEL_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED,
    RED_X_MISTAKE
}

data class CheckBurstActionResult(
    val nextState: CheckBurstState,
    val effect: CheckBurstEffect
)

object CheckBurstEngine {
    const val ROUND_0_TARGET = 550
    const val TARGET_PANELS = 100

    fun clicksPerPanelFor(phase: CheckBurstPhase): Int = when (phase) {
        CheckBurstPhase.ROUND_0, CheckBurstPhase.LEVEL_1 -> 20
        CheckBurstPhase.LEVEL_2 -> 35
        CheckBurstPhase.LEVEL_3, CheckBurstPhase.COMPLETED_ENDLESS_LEVEL_3 -> 45
    }

    fun generatePanelWaves(phase: CheckBurstPhase, rng: Random = Random.Default): List<BurstWave> {
        return when (phase) {
            CheckBurstPhase.ROUND_0, CheckBurstPhase.LEVEL_1 -> {
                // 5 single-box waves drawing counts from shuffled {3, 4, 4, 4, 5} = 20 clicks; never same slot twice in a row
                val counts = mutableListOf(3, 4, 4, 4, 5).apply { shuffle(rng) }
                var prevSlot = -1
                counts.map { count ->
                    val slotIdx = listOf(0, 1, 2).filter { it != prevSlot }.random(rng)
                    prevSlot = slotIdx
                    val slots = List(3) { i ->
                        if (i == slotIdx) BurstSlot(BurstSlotKind.WHITE, count, count)
                        else BurstSlot(BurstSlotKind.INACTIVE)
                    }
                    BurstWave(slots)
                }
            }

            CheckBurstPhase.LEVEL_2 -> {
                // 5 shuffled waves: 3 Decoy Waves (White {4,5,6} + Red Trap + Inactive = 15) + 2 Priority Pair Waves (Gold 3..4 + White 7..6 = 10 each) = 35 clicks
                val decoyCounts = mutableListOf(4, 5, 6).apply { shuffle(rng) }
                val waveList = mutableListOf<BurstWave>()
                for (wc in decoyCounts) {
                    val order = listOf(0, 1, 2).shuffled(rng)
                    val arr = MutableList(3) { BurstSlot(BurstSlotKind.INACTIVE) }
                    arr[order[0]] = BurstSlot(BurstSlotKind.WHITE, wc, wc)
                    arr[order[1]] = BurstSlot(BurstSlotKind.RED_TRAP)
                    waveList.add(BurstWave(arr))
                }
                repeat(2) {
                    val goldCount = if (rng.nextBoolean()) 3 else 4
                    val whiteCount = 10 - goldCount
                    val order = listOf(0, 1, 2).shuffled(rng)
                    val arr = MutableList(3) { BurstSlot(BurstSlotKind.RED_TRAP) }
                    arr[order[0]] = BurstSlot(BurstSlotKind.GOLD, goldCount, goldCount)
                    arr[order[1]] = BurstSlot(BurstSlotKind.WHITE, whiteCount, whiteCount)
                    waveList.add(BurstWave(arr))
                }
                waveList.shuffle(rng)
                waveList
            }

            CheckBurstPhase.LEVEL_3, CheckBurstPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                // 5 shuffled full-board waves summing to 9 each (45 clicks/panel):
                // 2 Priority Triage Waves, 2 Triple Sweep Waves, 1 Double Trap Sprint Wave
                val pairs = listOf(2 to 7, 3 to 6, 4 to 5, 5 to 4, 6 to 3)
                val waveList = mutableListOf<BurstWave>()
                repeat(2) {
                    val (g, w) = pairs[rng.nextInt(pairs.size)]
                    val order = listOf(0, 1, 2).shuffled(rng)
                    val arr = MutableList(3) { BurstSlot(BurstSlotKind.RED_TRAP) }
                    arr[order[0]] = BurstSlot(BurstSlotKind.GOLD, g, g)
                    arr[order[1]] = BurstSlot(BurstSlotKind.WHITE, w, w)
                    waveList.add(BurstWave(arr))
                }
                repeat(2) {
                    val g = if (rng.nextBoolean()) 2 else 3
                    val rem = 9 - g // 6 or 7
                    val w1 = 2 + rng.nextInt(rem - 3) // at least 2 each
                    val w2 = rem - w1
                    val order = listOf(0, 1, 2).shuffled(rng)
                    val arr = MutableList(3) { BurstSlot(BurstSlotKind.INACTIVE) }
                    arr[order[0]] = BurstSlot(BurstSlotKind.GOLD, g, g)
                    arr[order[1]] = BurstSlot(BurstSlotKind.WHITE, w1, w1)
                    arr[order[2]] = BurstSlot(BurstSlotKind.WHITE, w2, w2)
                    waveList.add(BurstWave(arr))
                }
                // 1 Double Trap Sprint Wave (1 White 9-tap + 2 Red Traps)
                val sprintSlot = rng.nextInt(3)
                waveList.add(
                    BurstWave(
                        List(3) { i ->
                            if (i == sprintSlot) BurstSlot(BurstSlotKind.WHITE, 9, 9)
                            else BurstSlot(BurstSlotKind.RED_TRAP)
                        }
                    )
                )
                waveList.shuffle(rng)
                waveList
            }
        }
    }

    fun spawnPanel(base: CheckBurstState, phase: CheckBurstPhase, rng: Random = Random.Default): CheckBurstState {
        return base.copy(
            phase = phase,
            waves = generatePanelWaves(phase, rng),
            waveIndex = 0,
            panelClicksDone = 0,
            awaitingAdvance = false
        )
    }

    fun ensureReady(state: CheckBurstState, rng: Random = Random.Default): CheckBurstState {
        if (state.phase == CheckBurstPhase.ROUND_0 || state.awaitingAdvance) return state
        return if (state.waves.isEmpty()) spawnPanel(state, state.phase, rng) else state
    }

    fun tapRound0(state: CheckBurstState, rng: Random = Random.Default): CheckBurstActionResult {
        if (!state.isRound0ButtonActive) return CheckBurstActionResult(state, CheckBurstEffect.NONE)
        val clicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(round0Clicks = clicks, totalTaps = state.totalTaps + 1L)
        if (clicks >= ROUND_0_TARGET) {
            return CheckBurstActionResult(
                spawnPanel(counted.copy(panelsVerified = 0), CheckBurstPhase.LEVEL_1, rng),
                CheckBurstEffect.ROUND0_COMPLETE
            )
        }
        return CheckBurstActionResult(counted, CheckBurstEffect.ROUND0_CLICK)
    }

    fun tapBox(state: CheckBurstState, slotIdx: Int, rng: Random = Random.Default): CheckBurstActionResult {
        if (!state.areActionButtonsEnabled) return CheckBurstActionResult(state, CheckBurstEffect.NONE)
        val ready = ensureReady(state, rng)
        val wave = ready.currentWave ?: return CheckBurstActionResult(ready, CheckBurstEffect.NONE)
        val slot = wave.slots.getOrNull(slotIdx) ?: return CheckBurstActionResult(ready, CheckBurstEffect.NONE)
        val counted = ready.copy(totalTaps = ready.totalTaps + 1L)

        val hasActiveGold = wave.slots.any { it.kind == BurstSlotKind.GOLD && it.remainingCount > 0 }
        val valid = when (slot.kind) {
            BurstSlotKind.GOLD -> slot.remainingCount > 0
            BurstSlotKind.WHITE -> !hasActiveGold && slot.remainingCount > 0
            BurstSlotKind.INACTIVE, BurstSlotKind.RED_TRAP, BurstSlotKind.CHECKED -> false
        }

        if (!valid) {
            val reset = spawnPanel(counted.copy(redXCount = counted.redXCount + 1), counted.phase, rng)
            return CheckBurstActionResult(reset, CheckBurstEffect.RED_X_MISTAKE)
        }

        val nextRem = slot.remainingCount - 1
        val updatedSlot = if (nextRem <= 0) {
            slot.copy(kind = BurstSlotKind.CHECKED, remainingCount = 0)
        } else {
            slot.copy(remainingCount = nextRem)
        }
        val updatedSlots = wave.slots.toMutableList().apply { this[slotIdx] = updatedSlot }
        val updatedWaves = counted.waves.toMutableList().apply { this[counted.waveIndex] = BurstWave(updatedSlots) }
        val nextPanelClicks = counted.panelClicksDone + 1

        val waveRemaining = updatedSlots.any { it.kind == BurstSlotKind.GOLD || it.kind == BurstSlotKind.WHITE }
        if (waveRemaining) {
            return CheckBurstActionResult(
                counted.copy(waves = updatedWaves, panelClicksDone = nextPanelClicks),
                if (nextRem <= 0) CheckBurstEffect.BOX_CHECKED else CheckBurstEffect.BURST_HIT
            )
        }

        val nextWaveIdx = counted.waveIndex + 1
        if (nextWaveIdx < updatedWaves.size) {
            return CheckBurstActionResult(
                counted.copy(waves = updatedWaves, waveIndex = nextWaveIdx, panelClicksDone = nextPanelClicks),
                CheckBurstEffect.WAVE_CLEARED
            )
        }

        // All 5 waves cleared -> Panel Verified!
        val nextPanels = counted.panelsVerified + 1
        return when (counted.phase) {
            CheckBurstPhase.LEVEL_1, CheckBurstPhase.LEVEL_2 -> {
                if (nextPanels >= TARGET_PANELS) {
                    CheckBurstActionResult(
                        counted.copy(
                            panelsVerified = TARGET_PANELS,
                            waves = updatedWaves,
                            panelClicksDone = clicksPerPanelFor(counted.phase),
                            awaitingAdvance = true
                        ),
                        CheckBurstEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    CheckBurstActionResult(
                        spawnPanel(counted.copy(panelsVerified = nextPanels), counted.phase, rng),
                        CheckBurstEffect.PANEL_COMPLETED
                    )
                }
            }
            CheckBurstPhase.LEVEL_3 -> {
                if (nextPanels >= TARGET_PANELS) {
                    CheckBurstActionResult(
                        spawnPanel(
                            counted.copy(panelsVerified = TARGET_PANELS, completed = true),
                            CheckBurstPhase.COMPLETED_ENDLESS_LEVEL_3,
                            rng
                        ),
                        CheckBurstEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    CheckBurstActionResult(
                        spawnPanel(counted.copy(panelsVerified = nextPanels), CheckBurstPhase.LEVEL_3, rng),
                        CheckBurstEffect.PANEL_COMPLETED
                    )
                }
            }
            CheckBurstPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                CheckBurstActionResult(
                    spawnPanel(counted.copy(panelsVerified = nextPanels), CheckBurstPhase.COMPLETED_ENDLESS_LEVEL_3, rng),
                    CheckBurstEffect.PANEL_COMPLETED
                )
            }
            CheckBurstPhase.ROUND_0 -> CheckBurstActionResult(state, CheckBurstEffect.NONE)
        }
    }

    fun tapAdvance(state: CheckBurstState, rng: Random = Random.Default): CheckBurstActionResult {
        if (!state.awaitingAdvance) return CheckBurstActionResult(state, CheckBurstEffect.NONE)
        val nextPhase = when (state.phase) {
            CheckBurstPhase.LEVEL_1 -> CheckBurstPhase.LEVEL_2
            CheckBurstPhase.LEVEL_2 -> CheckBurstPhase.LEVEL_3
            else -> return CheckBurstActionResult(state, CheckBurstEffect.NONE)
        }
        return CheckBurstActionResult(
            spawnPanel(state.copy(panelsVerified = 0, totalTaps = state.totalTaps + 1L), nextPhase, rng),
            CheckBurstEffect.ADVANCED_LEVEL
        )
    }
}

// =================================================================================================
// MINI GAME 11 (PAGE 11): TRACE VERIFY -> UNLOCKS TIGHTER SURGE (5 LEVELS, ZERO WAITING)
// =================================================================================================

@Serializable
enum class TraceVerifyPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    LEVEL_4,
    LEVEL_5,
    COMPLETED_ENDLESS_LEVEL_5
}

@Serializable
enum class TraceDir {
    LEFT,
    UP,
    RIGHT
}

@Serializable
data class GridPos(
    val col: Int,
    val row: Int
)

@Serializable
data class TraceVerifyState(
    val phase: TraceVerifyPhase = TraceVerifyPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val tracesVerified: Int = 0,
    val nodes: List<GridPos> = emptyList(), // size = steps + 1
    val expectedSteps: List<TraceDir> = emptyList(),
    val currentStepIndex: Int = 0,
    val forkSpurNodes: List<GridPos> = emptyList(), // white dead-end spur cells
    val forkWallNodes: List<GridPos> = emptyList(), // terminal Red Bot Wall (×) cells
    val encryptedGapNodes: List<GridPos> = emptyList(), // middle nodes of straight 3-node runs ([ ? ])
    val redWireCrossRows: List<Int> = emptyList(), // rows where a perpendicular horizontal Red Bot Wire crosses a vertical straight segment
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float get() = if (phase == TraceVerifyPhase.ROUND_0) round0Clicks.coerceIn(0, TraceVerifyEngine.ROUND_0_TARGET) / TraceVerifyEngine.ROUND_0_TARGET.toFloat() else 1f
    val isRound0ButtonActive: Boolean get() = phase == TraceVerifyPhase.ROUND_0
    val areActionButtonsEnabled: Boolean get() = phase != TraceVerifyPhase.ROUND_0 && !awaitingAdvance
    val actionButtonsAlpha: Float get() = when {
        phase == TraceVerifyPhase.ROUND_0 -> 0f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val advanceButtonLabel: String? get() = when {
        awaitingAdvance && phase == TraceVerifyPhase.LEVEL_1 -> "LEVEL 2"
        awaitingAdvance && phase == TraceVerifyPhase.LEVEL_2 -> "LEVEL 3"
        awaitingAdvance && phase == TraceVerifyPhase.LEVEL_3 -> "LEVEL 4"
        awaitingAdvance && phase == TraceVerifyPhase.LEVEL_4 -> "LEVEL 5"
        else -> null
    }
    val columns: Int get() = TraceVerifyEngine.columnsFor(phase)
    val totalSteps: Int get() = TraceVerifyEngine.stepsFor(phase)
    val cursorPos: GridPos get() = nodes.getOrElse(currentStepIndex) { GridPos(columns / 2, 0) }
}

enum class TraceVerifyEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    STEPPED,
    TRACE_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED,
    RED_X_MISTAKE
}

data class TraceVerifyActionResult(
    val nextState: TraceVerifyState,
    val effect: TraceVerifyEffect
)

object TraceVerifyEngine {
    const val ROUND_0_TARGET = 600
    const val TARGET_TRACES = 100

    fun columnsFor(phase: TraceVerifyPhase): Int = when (phase) {
        TraceVerifyPhase.LEVEL_5, TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5 -> 7
        else -> 5
    }

    fun stepsFor(phase: TraceVerifyPhase): Int = when (phase) {
        TraceVerifyPhase.ROUND_0, TraceVerifyPhase.LEVEL_1 -> 14
        TraceVerifyPhase.LEVEL_2 -> 18
        TraceVerifyPhase.LEVEL_3 -> 20
        TraceVerifyPhase.LEVEL_4 -> 24
        TraceVerifyPhase.LEVEL_5, TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5 -> 28
    }

    /**
     * Non-backtracking path generator:
     * On any row, step strictly LEFT then UP, strictly RIGHT then UP, or straight UP
     * (never reversing horizontal direction on the same row; cap consecutive UP steps at 3).
     */
    fun generateTrace(
        base: TraceVerifyState,
        phase: TraceVerifyPhase,
        rng: Random = Random.Default
    ): TraceVerifyState {
        val cols = columnsFor(phase)
        val totalSteps = stepsFor(phase)
        var col = cols / 2
        var row = 0
        val nodes = mutableListOf(GridPos(col, row))
        val steps = mutableListOf<TraceDir>()
        var rowHorizDir = 0 // 0 = none yet, -1 = moved left on this row, +1 = moved right on this row
        var consecutiveUps = 0

        for (i in 0 until totalSteps) {
            val isLast = i == totalSteps - 1
            val canLeft = col > 0 && rowHorizDir <= 0
            val canRight = col < cols - 1 && rowHorizDir >= 0
            val canUp = consecutiveUps < 3

            val dir = when {
                isLast -> TraceDir.UP // Always end entering the horizontal Verify Gate cleanly upward!
                !canUp -> {
                    val hChoices = buildList {
                        if (canLeft) add(TraceDir.LEFT)
                        if (canRight) add(TraceDir.RIGHT)
                    }
                    if (hChoices.isEmpty()) TraceDir.UP else hChoices[rng.nextInt(hChoices.size)]
                }
                else -> {
                    val choices = buildList {
                        add(TraceDir.UP)
                        if (rowHorizDir == 0) add(TraceDir.UP) // keep healthy upward progress
                        if (canLeft) add(TraceDir.LEFT)
                        if (canRight) add(TraceDir.RIGHT)
                    }
                    choices[rng.nextInt(choices.size)]
                }
            }

            when (dir) {
                TraceDir.LEFT -> {
                    col -= 1
                    rowHorizDir = -1
                    consecutiveUps = 0
                }
                TraceDir.RIGHT -> {
                    col += 1
                    rowHorizDir = +1
                    consecutiveUps = 0
                }
                TraceDir.UP -> {
                    row += 1
                    rowHorizDir = 0
                    consecutiveUps += 1
                }
            }
            steps.add(dir)
            nodes.add(GridPos(col, row))
        }

        val nodeSet = nodes.toSet()

        // 1. Dead-End Bot Forks (L2: 2-3, L3: 2-3, L4: 3, L5: 3-4)
        val forkTarget = when (phase) {
            TraceVerifyPhase.ROUND_0, TraceVerifyPhase.LEVEL_1 -> 0
            TraceVerifyPhase.LEVEL_2, TraceVerifyPhase.LEVEL_3 -> 2 + rng.nextInt(2)
            TraceVerifyPhase.LEVEL_4 -> 3
            TraceVerifyPhase.LEVEL_5, TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5 -> 3 + rng.nextInt(2)
        }
        val spurNodes = mutableListOf<GridPos>()
        val wallNodes = mutableListOf<GridPos>()
        val occupied = nodeSet.toMutableSet()

        if (forkTarget > 0) {
            val candidateIndices = (2 until nodes.size - 2).shuffled(rng)
            for (idx in candidateIndices) {
                if (wallNodes.size >= forkTarget) break
                val anchor = nodes[idx]
                // Try left or right spur (1 or 2 tiles ending in Red Bot Wall ×)
                val horizDirs = listOf(-1, 1).shuffled(rng)
                for (hd in horizDirs) {
                    val p1 = GridPos(anchor.col + hd, anchor.row)
                    val p2 = GridPos(anchor.col + hd * 2, anchor.row)
                    if (p1.col in 0 until cols && p1 !in occupied) {
                        if (p2.col in 0 until cols && p2 !in occupied && rng.nextBoolean()) {
                            spurNodes.add(p1)
                            wallNodes.add(p2)
                            occupied.add(p1)
                            occupied.add(p2)
                        } else {
                            wallNodes.add(p1)
                            occupied.add(p1)
                        }
                        break
                    }
                }
            }
        }

        // 2. Encrypted 1-Tile Gaps ([ ? ]) strictly on middle node of straight 3-node runs (L3: 3, L5: 3-4)
        val gapTarget = when (phase) {
            TraceVerifyPhase.LEVEL_3 -> 3
            TraceVerifyPhase.LEVEL_5, TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5 -> 3 + rng.nextInt(2)
            else -> 0
        }
        val gaps = mutableListOf<GridPos>()
        if (gapTarget > 0) {
            val straightMiddleIndices = (1 until nodes.size - 1).filter { idx ->
                steps[idx - 1] == steps[idx] // exact middle node of a straight 3-node run!
            }.shuffled(rng)
            for (idx in straightMiddleIndices) {
                if (gaps.size >= gapTarget) break
                gaps.add(nodes[idx])
            }
        }

        // 3. Intersecting Red Bot Wire perpendicular '+' crossings on vertical straight segments (never corners!)
        val crossTarget = when (phase) {
            TraceVerifyPhase.LEVEL_4 -> 2 + rng.nextInt(2)
            TraceVerifyPhase.LEVEL_5, TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5 -> 3 + rng.nextInt(2)
            else -> 0
        }
        val crossRows = mutableListOf<Int>()
        if (crossTarget > 0) {
            // Find rows where the white wire passes strictly vertically (UP into row, UP out of row) with no horizontal turns on that row
            val verticalStraightRows = (1 until nodes.size - 1).filter { idx ->
                steps[idx - 1] == TraceDir.UP && steps[idx] == TraceDir.UP
            }.map { nodes[it].row }.distinct().filter { r ->
                nodes.count { it.row == r } == 1
            }.shuffled(rng)
            for (r in verticalStraightRows) {
                if (crossRows.size >= crossTarget) break
                crossRows.add(r)
            }
        }

        return base.copy(
            phase = phase,
            nodes = nodes,
            expectedSteps = steps,
            currentStepIndex = 0,
            forkSpurNodes = spurNodes,
            forkWallNodes = wallNodes,
            encryptedGapNodes = gaps,
            redWireCrossRows = crossRows,
            awaitingAdvance = false
        )
    }

    fun ensureReady(state: TraceVerifyState, rng: Random = Random.Default): TraceVerifyState {
        if (state.phase == TraceVerifyPhase.ROUND_0 || state.awaitingAdvance) return state
        return if (state.expectedSteps.isEmpty()) generateTrace(state, state.phase, rng) else state
    }

    fun tapRound0(state: TraceVerifyState, rng: Random = Random.Default): TraceVerifyActionResult {
        if (!state.isRound0ButtonActive) return TraceVerifyActionResult(state, TraceVerifyEffect.NONE)
        val clicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(round0Clicks = clicks, totalTaps = state.totalTaps + 1L)
        if (clicks >= ROUND_0_TARGET) {
            return TraceVerifyActionResult(
                generateTrace(counted.copy(tracesVerified = 0), TraceVerifyPhase.LEVEL_1, rng),
                TraceVerifyEffect.ROUND0_COMPLETE
            )
        }
        return TraceVerifyActionResult(counted, TraceVerifyEffect.ROUND0_CLICK)
    }

    fun tapDirection(state: TraceVerifyState, dir: TraceDir, rng: Random = Random.Default): TraceVerifyActionResult {
        if (!state.areActionButtonsEnabled) return TraceVerifyActionResult(state, TraceVerifyEffect.NONE)
        val ready = ensureReady(state, rng)
        val expected = ready.expectedSteps.getOrNull(ready.currentStepIndex)
            ?: return TraceVerifyActionResult(ready, TraceVerifyEffect.NONE)
        val counted = ready.copy(totalTaps = ready.totalTaps + 1L)

        if (dir != expected) {
            val reset = generateTrace(counted.copy(redXCount = counted.redXCount + 1), counted.phase, rng)
            return TraceVerifyActionResult(reset, TraceVerifyEffect.RED_X_MISTAKE)
        }

        val nextStep = counted.currentStepIndex + 1
        if (nextStep < counted.expectedSteps.size) {
            return TraceVerifyActionResult(counted.copy(currentStepIndex = nextStep), TraceVerifyEffect.STEPPED)
        }

        // Trace Verified!
        val nextTraces = counted.tracesVerified + 1
        return when (counted.phase) {
            TraceVerifyPhase.LEVEL_1,
            TraceVerifyPhase.LEVEL_2,
            TraceVerifyPhase.LEVEL_3,
            TraceVerifyPhase.LEVEL_4 -> {
                if (nextTraces >= TARGET_TRACES) {
                    TraceVerifyActionResult(
                        counted.copy(
                            tracesVerified = TARGET_TRACES,
                            currentStepIndex = counted.expectedSteps.size,
                            awaitingAdvance = true
                        ),
                        TraceVerifyEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    TraceVerifyActionResult(
                        generateTrace(counted.copy(tracesVerified = nextTraces), counted.phase, rng),
                        TraceVerifyEffect.TRACE_COMPLETED
                    )
                }
            }
            TraceVerifyPhase.LEVEL_5 -> {
                if (nextTraces >= TARGET_TRACES) {
                    TraceVerifyActionResult(
                        generateTrace(
                            counted.copy(tracesVerified = TARGET_TRACES, completed = true),
                            TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5,
                            rng
                        ),
                        TraceVerifyEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    TraceVerifyActionResult(
                        generateTrace(counted.copy(tracesVerified = nextTraces), TraceVerifyPhase.LEVEL_5, rng),
                        TraceVerifyEffect.TRACE_COMPLETED
                    )
                }
            }
            TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5 -> {
                TraceVerifyActionResult(
                    generateTrace(counted.copy(tracesVerified = nextTraces), TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5, rng),
                    TraceVerifyEffect.TRACE_COMPLETED
                )
            }
            TraceVerifyPhase.ROUND_0 -> TraceVerifyActionResult(state, TraceVerifyEffect.NONE)
        }
    }

    fun tapAdvance(state: TraceVerifyState, rng: Random = Random.Default): TraceVerifyActionResult {
        if (!state.awaitingAdvance) return TraceVerifyActionResult(state, TraceVerifyEffect.NONE)
        val nextPhase = when (state.phase) {
            TraceVerifyPhase.LEVEL_1 -> TraceVerifyPhase.LEVEL_2
            TraceVerifyPhase.LEVEL_2 -> TraceVerifyPhase.LEVEL_3
            TraceVerifyPhase.LEVEL_3 -> TraceVerifyPhase.LEVEL_4
            TraceVerifyPhase.LEVEL_4 -> TraceVerifyPhase.LEVEL_5
            else -> return TraceVerifyActionResult(state, TraceVerifyEffect.NONE)
        }
        return TraceVerifyActionResult(
            generateTrace(state.copy(tracesVerified = 0, totalTaps = state.totalTaps + 1L), nextPhase, rng),
            TraceVerifyEffect.ADVANCED_LEVEL
        )
    }
}
