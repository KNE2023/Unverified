package com.unverified.app.minigames

import kotlinx.serialization.Serializable
import kotlin.random.Random

// =================================================================================================
// MINI GAME 5 (PAGE 5): FACTOR SYNC -> UNLOCKS CHARGED PRESS
// =================================================================================================

@Serializable
enum class FactorSyncPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

@Serializable
data class FactorSyncState(
    val phase: FactorSyncPhase = FactorSyncPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val tokensSynced: Int = 0,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float get() = if (phase == FactorSyncPhase.ROUND_0) round0Clicks.coerceIn(0, FactorSyncEngine.ROUND_0_TARGET) / FactorSyncEngine.ROUND_0_TARGET.toFloat() else 1f
    val isRound0ButtonActive: Boolean get() = phase == FactorSyncPhase.ROUND_0
    val areActionButtonsEnabled: Boolean get() = phase != FactorSyncPhase.ROUND_0 && !awaitingAdvance
    val actionButtonsAlpha: Float get() = when {
        phase == FactorSyncPhase.ROUND_0 -> 0f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val advanceButtonLabel: String? get() = when {
        awaitingAdvance && phase == FactorSyncPhase.LEVEL_1 -> "LEVEL 2"
        awaitingAdvance && phase == FactorSyncPhase.LEVEL_2 -> "LEVEL 3"
        else -> null
    }
    val targetTapsPerToken: Int get() = FactorSyncEngine.targetTapsFor(phase)
}

data class FactorSyncRuntime(
    val barA: Float = 15f, // 0..100
    val barB: Float = 15f, // 0..100
    val bandALow: Float = 48f,
    val bandAHigh: Float = 80f,
    val bandBLow: Float = 48f,
    val bandBHigh: Float = 80f,
    val drainA: Float = 18f,
    val drainB: Float = 22f,
    val currentTokenTaps: Int = 0,
    val hasSwappedBands: Boolean = false,
    val swapGraceRemainingSec: Float = 0f,
    val awaitingFirstTap: Boolean = true
) {
    val inSyncA: Boolean get() = barA in bandALow..bandAHigh
    val inSyncB: Boolean get() = barB in bandBLow..bandBHigh
    val bothInSync: Boolean get() = inSyncA && inSyncB
}

enum class FactorSyncEvent {
    NONE,
    PUMP_ONLY,
    SYNCED_TAP,
    BANDS_SWAPPED,
    TOKEN_COMPLETED,
    OVERLOAD_RED_X
}

data class FactorSyncRuntimeResult(
    val runtime: FactorSyncRuntime,
    val events: List<FactorSyncEvent>
)

enum class LinearThreeLevelEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    UNIT_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED
}

data class FactorSyncTransitionResult(
    val nextState: FactorSyncState,
    val effect: LinearThreeLevelEffect
)

object FactorSyncEngine {
    const val ROUND_0_TARGET = 300
    const val TARGET_TOKENS = 100
    const val PUMP_STEP = 9f
    const val START_BAR_LEVEL = 15f
    const val SWAP_GRACE_SEC = 0.85f

    fun targetTapsFor(phase: FactorSyncPhase): Int = when (phase) {
        FactorSyncPhase.ROUND_0, FactorSyncPhase.LEVEL_1 -> 22
        FactorSyncPhase.LEVEL_2 -> 34
        FactorSyncPhase.LEVEL_3, FactorSyncPhase.COMPLETED_ENDLESS_LEVEL_3 -> 44
    }

    fun initialRuntime(phase: FactorSyncPhase, rng: Random = Random.Default): FactorSyncRuntime {
        return rollTokenConfig(
            base = FactorSyncRuntime(
                barA = START_BAR_LEVEL,
                barB = START_BAR_LEVEL,
                currentTokenTaps = 0,
                hasSwappedBands = false,
                swapGraceRemainingSec = 0f,
                awaitingFirstTap = true
            ),
            phase = phase,
            rng = rng
        )
    }

    private fun rollTokenConfig(
        base: FactorSyncRuntime,
        phase: FactorSyncPhase,
        rng: Random
    ): FactorSyncRuntime = when (phase) {
        FactorSyncPhase.ROUND_0, FactorSyncPhase.LEVEL_1 -> base.copy(
            bandALow = 48f, bandAHigh = 80f,
            bandBLow = 48f, bandBHigh = 80f,
            drainA = 18f, drainB = 22f,
            hasSwappedBands = false, swapGraceRemainingSec = 0f
        )

        FactorSyncPhase.LEVEL_2 -> {
            val bFaster = rng.nextBoolean()
            base.copy(
                bandALow = 52f, bandAHigh = 78f,
                bandBLow = 52f, bandBHigh = 78f,
                drainA = if (bFaster) 18f else 28f,
                drainB = if (bFaster) 28f else 18f,
                hasSwappedBands = false, swapGraceRemainingSec = 0f
            )
        }

        FactorSyncPhase.LEVEL_3, FactorSyncPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
            val aHigh = rng.nextBoolean()
            val bFaster = rng.nextBoolean()
            base.copy(
                bandALow = if (aHigh) 60f else 32f,
                bandAHigh = if (aHigh) 84f else 56f,
                bandBLow = if (aHigh) 32f else 60f,
                bandBHigh = if (aHigh) 56f else 84f,
                drainA = if (bFaster) 20f else 30f,
                drainB = if (bFaster) 30f else 20f,
                hasSwappedBands = false,
                swapGraceRemainingSec = 0f
            )
        }
    }

    fun tapRound0(state: FactorSyncState): FactorSyncTransitionResult {
        if (!state.isRound0ButtonActive) return FactorSyncTransitionResult(state, LinearThreeLevelEffect.NONE)
        val clicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(round0Clicks = clicks, totalTaps = state.totalTaps + 1L)
        if (clicks >= ROUND_0_TARGET) {
            return FactorSyncTransitionResult(
                counted.copy(phase = FactorSyncPhase.LEVEL_1, tokensSynced = 0, awaitingAdvance = false),
                LinearThreeLevelEffect.ROUND0_COMPLETE
            )
        }
        return FactorSyncTransitionResult(counted, LinearThreeLevelEffect.ROUND0_CLICK)
    }

    fun recordTokenCompleted(state: FactorSyncState): FactorSyncTransitionResult {
        if (!state.areActionButtonsEnabled) return FactorSyncTransitionResult(state, LinearThreeLevelEffect.NONE)
        val next = state.tokensSynced + 1
        return when (state.phase) {
            FactorSyncPhase.LEVEL_1, FactorSyncPhase.LEVEL_2 -> {
                if (next >= TARGET_TOKENS) {
                    FactorSyncTransitionResult(
                        state.copy(tokensSynced = TARGET_TOKENS, awaitingAdvance = true),
                        LinearThreeLevelEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    FactorSyncTransitionResult(state.copy(tokensSynced = next), LinearThreeLevelEffect.UNIT_COMPLETED)
                }
            }
            FactorSyncPhase.LEVEL_3 -> {
                if (next >= TARGET_TOKENS) {
                    FactorSyncTransitionResult(
                        state.copy(
                            phase = FactorSyncPhase.COMPLETED_ENDLESS_LEVEL_3,
                            tokensSynced = TARGET_TOKENS,
                            awaitingAdvance = false,
                            completed = true
                        ),
                        LinearThreeLevelEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    FactorSyncTransitionResult(state.copy(tokensSynced = next), LinearThreeLevelEffect.UNIT_COMPLETED)
                }
            }
            FactorSyncPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                FactorSyncTransitionResult(state.copy(tokensSynced = next), LinearThreeLevelEffect.UNIT_COMPLETED)
            }
            FactorSyncPhase.ROUND_0 -> FactorSyncTransitionResult(state, LinearThreeLevelEffect.NONE)
        }
    }

    fun tapAdvance(state: FactorSyncState): FactorSyncTransitionResult {
        if (!state.awaitingAdvance) return FactorSyncTransitionResult(state, LinearThreeLevelEffect.NONE)
        val nextPhase = when (state.phase) {
            FactorSyncPhase.LEVEL_1 -> FactorSyncPhase.LEVEL_2
            FactorSyncPhase.LEVEL_2 -> FactorSyncPhase.LEVEL_3
            else -> return FactorSyncTransitionResult(state, LinearThreeLevelEffect.NONE)
        }
        return FactorSyncTransitionResult(
            state.copy(phase = nextPhase, tokensSynced = 0, awaitingAdvance = false, totalTaps = state.totalTaps + 1L),
            LinearThreeLevelEffect.ADVANCED_LEVEL
        )
    }

    fun tapChannel(
        runtime: FactorSyncRuntime,
        phase: FactorSyncPhase,
        isChannelA: Boolean,
        rng: Random = Random.Default
    ): FactorSyncRuntimeResult {
        val unpaused = runtime.copy(awaitingFirstTap = false)
        val nextA = if (isChannelA) (unpaused.barA + PUMP_STEP).coerceAtMost(100f) else unpaused.barA
        val nextB = if (!isChannelA) (unpaused.barB + PUMP_STEP).coerceAtMost(100f) else unpaused.barB

        val tappedAboveBand = if (isChannelA) nextA > unpaused.bandAHigh else nextB > unpaused.bandBHigh
        val inGrace = unpaused.swapGraceRemainingSec > 0f
        // During Amber Grace Window, the newly lowered band cannot trigger Red X while draining down,
        // unless the player actively pumps it even higher past 84% or pumps the high band past its cap.
        val isLoweredChannelDuringGrace = inGrace && (
            (isChannelA && unpaused.bandAHigh < unpaused.bandBHigh) ||
                (!isChannelA && unpaused.bandBHigh < unpaused.bandAHigh)
            )
        val overload = tappedAboveBand && !isLoweredChannelDuringGrace

        if (overload) {
            val reset = rollTokenConfig(
                base = unpaused.copy(
                    barA = START_BAR_LEVEL,
                    barB = START_BAR_LEVEL,
                    currentTokenTaps = 0,
                    hasSwappedBands = false,
                    swapGraceRemainingSec = 0f,
                    awaitingFirstTap = true
                ),
                phase = phase,
                rng = rng
            )
            return FactorSyncRuntimeResult(reset, listOf(FactorSyncEvent.OVERLOAD_RED_X))
        }

        var nextRt = unpaused.copy(barA = nextA, barB = nextB)
        val bothSynced = nextA in nextRt.bandALow..nextRt.bandAHigh && nextB in nextRt.bandBLow..nextRt.bandBHigh
        if (!bothSynced) {
            return FactorSyncRuntimeResult(nextRt, listOf(FactorSyncEvent.PUMP_ONLY))
        }

        val nextTaps = nextRt.currentTokenTaps + 1
        val target = targetTapsFor(phase)
        val events = mutableListOf<FactorSyncEvent>()

        if (nextTaps >= target) {
            val rolled = rollTokenConfig(nextRt.copy(currentTokenTaps = 0), phase, rng)
            return FactorSyncRuntimeResult(rolled, listOf(FactorSyncEvent.TOKEN_COMPLETED))
        }

        nextRt = nextRt.copy(currentTokenTaps = nextTaps)
        events.add(FactorSyncEvent.SYNCED_TAP)

        // Level 3 mid-token band swap at tap 22 with 0.85s Amber Grace Window
        val isL3 = phase == FactorSyncPhase.LEVEL_3 || phase == FactorSyncPhase.COMPLETED_ENDLESS_LEVEL_3
        if (isL3 && !nextRt.hasSwappedBands && nextTaps == 22) {
            nextRt = nextRt.copy(
                bandALow = nextRt.bandBLow,
                bandAHigh = nextRt.bandBHigh,
                bandBLow = nextRt.bandALow,
                bandBHigh = nextRt.bandAHigh,
                hasSwappedBands = true,
                swapGraceRemainingSec = SWAP_GRACE_SEC
            )
            events.add(FactorSyncEvent.BANDS_SWAPPED)
        }

        return FactorSyncRuntimeResult(nextRt, events)
    }

    fun tick(runtime: FactorSyncRuntime, phase: FactorSyncPhase, dtSec: Float): FactorSyncRuntime {
        if (runtime.awaitingFirstTap || phase == FactorSyncPhase.ROUND_0 || dtSec <= 0f) return runtime
        return runtime.copy(
            barA = (runtime.barA - runtime.drainA * dtSec).coerceAtLeast(0f),
            barB = (runtime.barB - runtime.drainB * dtSec).coerceAtLeast(0f),
            swapGraceRemainingSec = (runtime.swapGraceRemainingSec - dtSec).coerceAtLeast(0f)
        )
    }
}

// =================================================================================================
// MINI GAME 7 (PAGE 7): TILE AUDIT -> UNLOCKS ORBITAL PRECISION (ZERO WAITING)
// =================================================================================================

@Serializable
enum class TileAuditPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

@Serializable
data class TileAuditRow(
    val humanCols: Set<Int>, // subset of {0, 1, 2}
    val checkedCols: Set<Int> = emptySet(),
    val fillNoiseWithRedBots: Boolean = false
)

@Serializable
data class TileAuditState(
    val phase: TileAuditPhase = TileAuditPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val sheetsVerified: Int = 0,
    val sheetRowsCleared: Int = 0,
    val queue: List<TileAuditRow> = emptyList(), // index 0 = bottom Active Row; 1..4 = lookahead
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float get() = if (phase == TileAuditPhase.ROUND_0) round0Clicks.coerceIn(0, TileAuditEngine.ROUND_0_TARGET) / TileAuditEngine.ROUND_0_TARGET.toFloat() else 1f
    val isRound0ButtonActive: Boolean get() = phase == TileAuditPhase.ROUND_0
    val areActionButtonsEnabled: Boolean get() = phase != TileAuditPhase.ROUND_0 && !awaitingAdvance
    val actionButtonsAlpha: Float get() = when {
        phase == TileAuditPhase.ROUND_0 -> 0f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val advanceButtonLabel: String? get() = when {
        awaitingAdvance && phase == TileAuditPhase.LEVEL_1 -> "LEVEL 2"
        awaitingAdvance && phase == TileAuditPhase.LEVEL_2 -> "LEVEL 3"
        else -> null
    }
    val rowsPerSheet: Int get() = TileAuditEngine.rowsPerSheetFor(phase)
}

enum class TileAuditEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    TILE_CHECKED,
    ROW_CLEARED,
    SHEET_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED,
    RED_X_MISTAKE
}

data class TileAuditActionResult(
    val nextState: TileAuditState,
    val effect: TileAuditEffect
)

object TileAuditEngine {
    const val ROUND_0_TARGET = 400
    const val TARGET_SHEETS = 100

    fun rowsPerSheetFor(phase: TileAuditPhase): Int = when (phase) {
        TileAuditPhase.ROUND_0, TileAuditPhase.LEVEL_1 -> 20
        TileAuditPhase.LEVEL_2, TileAuditPhase.LEVEL_3, TileAuditPhase.COMPLETED_ENDLESS_LEVEL_3 -> 25
    }

    fun generateSheetRows(phase: TileAuditPhase, rng: Random = Random.Default): List<TileAuditRow> {
        return when (phase) {
            TileAuditPhase.ROUND_0, TileAuditPhase.LEVEL_1 -> {
                // 20 Single Human rows; never spawn the same column more than 2 rows in a row
                val rows = mutableListOf<TileAuditRow>()
                var prev1 = -1
                var prev2 = -1
                repeat(20) {
                    val candidates = listOf(0, 1, 2).filter { !(it == prev1 && it == prev2) }
                    val col = candidates[rng.nextInt(candidates.size)]
                    prev2 = prev1
                    prev1 = col
                    rows.add(TileAuditRow(humanCols = setOf(col), fillNoiseWithRedBots = false))
                }
                rows
            }

            TileAuditPhase.LEVEL_2 -> {
                // 25 shuffled rows: 15 Single + 10 Double
                val counts = MutableList(15) { 1 } + MutableList(10) { 2 }
                val shuffled = counts.toMutableList().apply { shuffle(rng) }
                shuffled.map { c ->
                    val cols = listOf(0, 1, 2).shuffled(rng).take(c).toSet()
                    TileAuditRow(humanCols = cols, fillNoiseWithRedBots = false)
                }
            }

            TileAuditPhase.LEVEL_3, TileAuditPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                // 25 shuffled rows: 10 Single + 10 Double + 5 Triple; non-human cells are Red Bot Tiles
                val counts = MutableList(10) { 1 } + MutableList(10) { 2 } + MutableList(5) { 3 }
                val shuffled = counts.toMutableList().apply { shuffle(rng) }
                shuffled.map { c ->
                    val cols = listOf(0, 1, 2).shuffled(rng).take(c).toSet()
                    TileAuditRow(humanCols = cols, fillNoiseWithRedBots = true)
                }
            }
        }
    }

    fun spawnSheet(base: TileAuditState, phase: TileAuditPhase, rng: Random = Random.Default): TileAuditState {
        // Ensure at least 5 lookahead rows are always visible even near the end of a sheet
        val rows = generateSheetRows(phase, rng) + generateSheetRows(phase, rng).take(5)
        return base.copy(
            phase = phase,
            sheetRowsCleared = 0,
            queue = rows,
            awaitingAdvance = false
        )
    }

    fun ensureReady(state: TileAuditState, rng: Random = Random.Default): TileAuditState {
        if (state.phase == TileAuditPhase.ROUND_0 || state.awaitingAdvance) return state
        return if (state.queue.size < 5) spawnSheet(state, state.phase, rng) else state
    }

    fun tapRound0(state: TileAuditState, rng: Random = Random.Default): TileAuditActionResult {
        if (!state.isRound0ButtonActive) return TileAuditActionResult(state, TileAuditEffect.NONE)
        val clicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(round0Clicks = clicks, totalTaps = state.totalTaps + 1L)
        if (clicks >= ROUND_0_TARGET) {
            return TileAuditActionResult(
                spawnSheet(counted.copy(sheetsVerified = 0), TileAuditPhase.LEVEL_1, rng),
                TileAuditEffect.ROUND0_COMPLETE
            )
        }
        return TileAuditActionResult(counted, TileAuditEffect.ROUND0_CLICK)
    }

    fun tapColumn(state: TileAuditState, col: Int, rng: Random = Random.Default): TileAuditActionResult {
        if (!state.areActionButtonsEnabled) return TileAuditActionResult(state, TileAuditEffect.NONE)
        val ready = ensureReady(state, rng)
        val activeRow = ready.queue.firstOrNull() ?: return TileAuditActionResult(ready, TileAuditEffect.NONE)
        val counted = ready.copy(totalTaps = ready.totalTaps + 1L)

        // Mistake: blank cell, Red Bot Tile, or already checked tile
        if (col !in activeRow.humanCols || col in activeRow.checkedCols) {
            val reset = spawnSheet(counted.copy(redXCount = counted.redXCount + 1), counted.phase, rng)
            return TileAuditActionResult(reset, TileAuditEffect.RED_X_MISTAKE)
        }

        val updatedChecked = activeRow.checkedCols + col
        if (updatedChecked.size < activeRow.humanCols.size) {
            val nextQueue = listOf(activeRow.copy(checkedCols = updatedChecked)) + counted.queue.drop(1)
            return TileAuditActionResult(counted.copy(queue = nextQueue), TileAuditEffect.TILE_CHECKED)
        }

        // All White Human Tiles on Row 0 checked -> pop Row 0, drop rows down, advance sheet bar
        val nextCleared = counted.sheetRowsCleared + 1
        val targetRows = rowsPerSheetFor(counted.phase)
        if (nextCleared < targetRows) {
            var remaining = counted.queue.drop(1)
            if (remaining.size < 5) {
                remaining = remaining + generateSheetRows(counted.phase, rng).take(5)
            }
            return TileAuditActionResult(
                counted.copy(sheetRowsCleared = nextCleared, queue = remaining),
                TileAuditEffect.ROW_CLEARED
            )
        }

        // Entire sheet verified!
        val nextSheets = counted.sheetsVerified + 1
        return when (counted.phase) {
            TileAuditPhase.LEVEL_1, TileAuditPhase.LEVEL_2 -> {
                if (nextSheets >= TARGET_SHEETS) {
                    TileAuditActionResult(
                        counted.copy(
                            sheetsVerified = TARGET_SHEETS,
                            sheetRowsCleared = targetRows,
                            awaitingAdvance = true
                        ),
                        TileAuditEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    TileAuditActionResult(
                        spawnSheet(counted.copy(sheetsVerified = nextSheets), counted.phase, rng),
                        TileAuditEffect.SHEET_COMPLETED
                    )
                }
            }

            TileAuditPhase.LEVEL_3 -> {
                if (nextSheets >= TARGET_SHEETS) {
                    TileAuditActionResult(
                        spawnSheet(
                            counted.copy(sheetsVerified = TARGET_SHEETS, completed = true),
                            TileAuditPhase.COMPLETED_ENDLESS_LEVEL_3,
                            rng
                        ),
                        TileAuditEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    TileAuditActionResult(
                        spawnSheet(counted.copy(sheetsVerified = nextSheets), TileAuditPhase.LEVEL_3, rng),
                        TileAuditEffect.SHEET_COMPLETED
                    )
                }
            }

            TileAuditPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                TileAuditActionResult(
                    spawnSheet(counted.copy(sheetsVerified = nextSheets), TileAuditPhase.COMPLETED_ENDLESS_LEVEL_3, rng),
                    TileAuditEffect.SHEET_COMPLETED
                )
            }

            TileAuditPhase.ROUND_0 -> TileAuditActionResult(state, TileAuditEffect.NONE)
        }
    }

    fun tapAdvance(state: TileAuditState, rng: Random = Random.Default): TileAuditActionResult {
        if (!state.awaitingAdvance) return TileAuditActionResult(state, TileAuditEffect.NONE)
        val nextPhase = when (state.phase) {
            TileAuditPhase.LEVEL_1 -> TileAuditPhase.LEVEL_2
            TileAuditPhase.LEVEL_2 -> TileAuditPhase.LEVEL_3
            else -> return TileAuditActionResult(state, TileAuditEffect.NONE)
        }
        return TileAuditActionResult(
            spawnSheet(state.copy(sheetsVerified = 0, totalTaps = state.totalTaps + 1L), nextPhase, rng),
            TileAuditEffect.ADVANCED_LEVEL
        )
    }
}

// =================================================================================================
// MINI GAME 8 (PAGE 8): UPRIGHT CHECK -> UNLOCKS AMPLIFY OUTPUT I (ZERO WAITING)
// =================================================================================================

@Serializable
enum class UprightCheckPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

@Serializable
data class DialRingState(
    val currentIndex: Int, // 0..15 clockwise starting at 12 o'clock
    val inverted: Boolean = false, // Red Inverted ring reverses LEFT/RIGHT
    val locked: Boolean = false
)

@Serializable
data class UprightCheckState(
    val phase: UprightCheckPhase = UprightCheckPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val auditsVerified: Int = 0,
    val portraitIndex: Int = 0, // 0, 1, 2 (3 portraits per audit)
    val targetIndex: Int = 0, // 0 on L1-L2; {0, 4, 8, 12} on L3
    val rings: List<DialRingState> = emptyList(), // 1 on L1, 2 on L2, 3 on L3 (index 0 = outermost)
    val activeRingIndex: Int = 0,
    val auditInvertedFlags: List<Boolean> = emptyList(), // pre-rolled per audit to guarantee min Red rings
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float get() = if (phase == UprightCheckPhase.ROUND_0) round0Clicks.coerceIn(0, UprightCheckEngine.ROUND_0_TARGET) / UprightCheckEngine.ROUND_0_TARGET.toFloat() else 1f
    val isRound0ButtonActive: Boolean get() = phase == UprightCheckPhase.ROUND_0
    val areActionButtonsEnabled: Boolean get() = phase != UprightCheckPhase.ROUND_0 && !awaitingAdvance
    val actionButtonsAlpha: Float get() = when {
        phase == UprightCheckPhase.ROUND_0 -> 0f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val advanceButtonLabel: String? get() = when {
        awaitingAdvance && phase == UprightCheckPhase.LEVEL_1 -> "LEVEL 2"
        awaitingAdvance && phase == UprightCheckPhase.LEVEL_2 -> "LEVEL 3"
        else -> null
    }
    val activeRing: DialRingState? get() = rings.getOrNull(activeRingIndex)
    val isAligned: Boolean get() = activeRing?.currentIndex == targetIndex
}

enum class UprightCheckEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    ROTATED,
    RING_LOCKED,
    PORTRAIT_COMPLETE,
    AUDIT_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED,
    RED_X_MISTAKE
}

data class UprightCheckActionResult(
    val nextState: UprightCheckState,
    val effect: UprightCheckEffect
)

object UprightCheckEngine {
    const val ROUND_0_TARGET = 450
    const val TARGET_AUDITS = 100
    const val PORTRAITS_PER_AUDIT = 3
    private val VALID_SPAWN_OFFSETS = listOf(5, 6, 7, 8, 9, 10, 11) // 5..7 CW, 8 opposite, 5..7 CCW (16-5=11, 16-6=10, 16-7=9)
    private val CARDINAL_TARGETS = listOf(0, 4, 8, 12)

    fun ringsPerPortrait(phase: UprightCheckPhase): Int = when (phase) {
        UprightCheckPhase.ROUND_0, UprightCheckPhase.LEVEL_1 -> 1
        UprightCheckPhase.LEVEL_2 -> 2
        UprightCheckPhase.LEVEL_3, UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3 -> 3
    }

    private fun rollAuditInvertedFlags(phase: UprightCheckPhase, rng: Random): List<Boolean> {
        val totalRings = PORTRAITS_PER_AUDIT * ringsPerPortrait(phase)
        return when (phase) {
            UprightCheckPhase.ROUND_0, UprightCheckPhase.LEVEL_1 -> List(totalRings) { false }
            UprightCheckPhase.LEVEL_2 -> {
                val flags = MutableList(totalRings) { rng.nextFloat() < 0.40f }
                while (flags.count { it } < 2) {
                    val whites = flags.indices.filter { !flags[it] }
                    flags[whites[rng.nextInt(whites.size)]] = true
                }
                flags
            }
            UprightCheckPhase.LEVEL_3, UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                val flags = MutableList(totalRings) { rng.nextFloat() < 0.45f }
                while (flags.count { it } < 3) {
                    val whites = flags.indices.filter { !flags[it] }
                    flags[whites[rng.nextInt(whites.size)]] = true
                }
                flags
            }
        }
    }

    private fun buildPortraitRings(
        phase: UprightCheckPhase,
        targetIndex: Int,
        portraitIndex: Int,
        auditFlags: List<Boolean>,
        rng: Random
    ): List<DialRingState> {
        val count = ringsPerPortrait(phase)
        val offsetBase = portraitIndex * count
        return List(count) { i ->
            val offset = VALID_SPAWN_OFFSETS[rng.nextInt(VALID_SPAWN_OFFSETS.size)]
            val idx = (targetIndex + offset) % 16
            val inv = auditFlags.getOrElse(offsetBase + i) { false }
            DialRingState(currentIndex = idx, inverted = inv, locked = false)
        }
    }

    fun spawnAudit(
        base: UprightCheckState,
        phase: UprightCheckPhase,
        rng: Random = Random.Default
    ): UprightCheckState {
        val flags = rollAuditInvertedFlags(phase, rng)
        val target = if (phase == UprightCheckPhase.LEVEL_3 || phase == UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3) {
            val candidates = CARDINAL_TARGETS.filter { it != base.targetIndex }
            candidates[rng.nextInt(candidates.size)]
        } else {
            0
        }
        val rings = buildPortraitRings(phase, target, 0, flags, rng)
        return base.copy(
            phase = phase,
            portraitIndex = 0,
            targetIndex = target,
            rings = rings,
            activeRingIndex = 0,
            auditInvertedFlags = flags,
            awaitingAdvance = false
        )
    }

    fun ensureReady(state: UprightCheckState, rng: Random = Random.Default): UprightCheckState {
        if (state.phase == UprightCheckPhase.ROUND_0 || state.awaitingAdvance) return state
        return if (state.rings.isEmpty()) spawnAudit(state, state.phase, rng) else state
    }

    fun tapRound0(state: UprightCheckState, rng: Random = Random.Default): UprightCheckActionResult {
        if (!state.isRound0ButtonActive) return UprightCheckActionResult(state, UprightCheckEffect.NONE)
        val clicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(round0Clicks = clicks, totalTaps = state.totalTaps + 1L)
        if (clicks >= ROUND_0_TARGET) {
            return UprightCheckActionResult(
                spawnAudit(counted.copy(auditsVerified = 0), UprightCheckPhase.LEVEL_1, rng),
                UprightCheckEffect.ROUND0_COMPLETE
            )
        }
        return UprightCheckActionResult(counted, UprightCheckEffect.ROUND0_CLICK)
    }

    /** `step = -1` for ↺ LEFT button, `step = +1` for RIGHT ↻ button. */
    fun tapRotate(state: UprightCheckState, step: Int, rng: Random = Random.Default): UprightCheckActionResult {
        if (!state.areActionButtonsEnabled) return UprightCheckActionResult(state, UprightCheckEffect.NONE)
        val ready = ensureReady(state, rng)
        val ring = ready.activeRing ?: return UprightCheckActionResult(ready, UprightCheckEffect.NONE)
        val effectiveStep = if (ring.inverted) -step else step
        val nextIdx = (ring.currentIndex + effectiveStep + 16) % 16
        val updatedRings = ready.rings.toMutableList()
        updatedRings[ready.activeRingIndex] = ring.copy(currentIndex = nextIdx)
        return UprightCheckActionResult(
            ready.copy(rings = updatedRings, totalTaps = ready.totalTaps + 1L),
            UprightCheckEffect.ROTATED
        )
    }

    fun tapLock(state: UprightCheckState, rng: Random = Random.Default): UprightCheckActionResult {
        if (!state.areActionButtonsEnabled) return UprightCheckActionResult(state, UprightCheckEffect.NONE)
        val ready = ensureReady(state, rng)
        val ring = ready.activeRing ?: return UprightCheckActionResult(ready, UprightCheckEffect.NONE)
        val counted = ready.copy(totalTaps = ready.totalTaps + 1L)

        if (ring.currentIndex != counted.targetIndex) {
            // Misaligned LOCK -> Red X & reset ONLY current unfinished portrait back to outermost ring
            val resetRings = buildPortraitRings(counted.phase, counted.targetIndex, counted.portraitIndex, counted.auditInvertedFlags, rng)
            return UprightCheckActionResult(
                counted.copy(rings = resetRings, activeRingIndex = 0, redXCount = counted.redXCount + 1),
                UprightCheckEffect.RED_X_MISTAKE
            )
        }

        val updatedRings = counted.rings.toMutableList()
        updatedRings[counted.activeRingIndex] = ring.copy(locked = true)
        val nextRingIdx = counted.activeRingIndex + 1

        if (nextRingIdx < updatedRings.size) {
            return UprightCheckActionResult(
                counted.copy(rings = updatedRings, activeRingIndex = nextRingIdx),
                UprightCheckEffect.RING_LOCKED
            )
        }

        // Portrait complete!
        val nextPortrait = counted.portraitIndex + 1
        if (nextPortrait < PORTRAITS_PER_AUDIT) {
            val nextTarget = if (counted.phase == UprightCheckPhase.LEVEL_3 || counted.phase == UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3) {
                val candidates = CARDINAL_TARGETS.filter { it != counted.targetIndex }
                candidates[rng.nextInt(candidates.size)]
            } else {
                0
            }
            val nextRings = buildPortraitRings(counted.phase, nextTarget, nextPortrait, counted.auditInvertedFlags, rng)
            return UprightCheckActionResult(
                counted.copy(
                    portraitIndex = nextPortrait,
                    targetIndex = nextTarget,
                    rings = nextRings,
                    activeRingIndex = 0
                ),
                UprightCheckEffect.PORTRAIT_COMPLETE
            )
        }

        // Audit complete (3 portraits verified)!
        val nextAudits = counted.auditsVerified + 1
        return when (counted.phase) {
            UprightCheckPhase.LEVEL_1, UprightCheckPhase.LEVEL_2 -> {
                if (nextAudits >= TARGET_AUDITS) {
                    UprightCheckActionResult(
                        counted.copy(
                            auditsVerified = TARGET_AUDITS,
                            rings = updatedRings,
                            awaitingAdvance = true
                        ),
                        UprightCheckEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    UprightCheckActionResult(
                        spawnAudit(counted.copy(auditsVerified = nextAudits), counted.phase, rng),
                        UprightCheckEffect.AUDIT_COMPLETED
                    )
                }
            }

            UprightCheckPhase.LEVEL_3 -> {
                if (nextAudits >= TARGET_AUDITS) {
                    UprightCheckActionResult(
                        spawnAudit(
                            counted.copy(auditsVerified = TARGET_AUDITS, completed = true),
                            UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3,
                            rng
                        ),
                        UprightCheckEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    UprightCheckActionResult(
                        spawnAudit(counted.copy(auditsVerified = nextAudits), UprightCheckPhase.LEVEL_3, rng),
                        UprightCheckEffect.AUDIT_COMPLETED
                    )
                }
            }

            UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                UprightCheckActionResult(
                    spawnAudit(counted.copy(auditsVerified = nextAudits), UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3, rng),
                    UprightCheckEffect.AUDIT_COMPLETED
                )
            }

            UprightCheckPhase.ROUND_0 -> UprightCheckActionResult(state, UprightCheckEffect.NONE)
        }
    }

    fun tapAdvance(state: UprightCheckState, rng: Random = Random.Default): UprightCheckActionResult {
        if (!state.awaitingAdvance) return UprightCheckActionResult(state, UprightCheckEffect.NONE)
        val nextPhase = when (state.phase) {
            UprightCheckPhase.LEVEL_1 -> UprightCheckPhase.LEVEL_2
            UprightCheckPhase.LEVEL_2 -> UprightCheckPhase.LEVEL_3
            else -> return UprightCheckActionResult(state, UprightCheckEffect.NONE)
        }
        return UprightCheckActionResult(
            spawnAudit(state.copy(auditsVerified = 0, totalTaps = state.totalTaps + 1L), nextPhase, rng),
            UprightCheckEffect.ADVANCED_LEVEL
        )
    }
}
