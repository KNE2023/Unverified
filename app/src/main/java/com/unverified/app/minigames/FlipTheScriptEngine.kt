package com.unverified.app.minigames

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class FlipTheScriptPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

@Serializable
enum class ArrowDirection {
    LEFT,
    RIGHT;

    fun opposite(): ArrowDirection = if (this == LEFT) RIGHT else LEFT
}

@Serializable
data class FlipSlice(
    val direction: ArrowDirection,
    val isGold: Boolean = false,
    val totalClicks: Int = 1,
    val remainingClicks: Int = 1
)

/**
 * Pure persisted state for Mini Game 2 (Flip the Script).
 * Strict one-way linear progression: ROUND_0 -> LEVEL_1 -> LEVEL_2 -> LEVEL_3 -> COMPLETED_ENDLESS_LEVEL_3.
 * Zero timers, zero decay, zero blocking animations.
 */
@Serializable
data class FlipTheScriptState(
    val phase: FlipTheScriptPhase = FlipTheScriptPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val idsStamped: Int = 0,
    val layerIndex: Int = 0,
    val slices: List<FlipSlice> = emptyList(),
    val activeSliceIndex: Int = 0,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float
        get() = if (phase == FlipTheScriptPhase.ROUND_0) {
            (round0Clicks.coerceIn(0, FlipTheScriptEngine.ROUND_0_TARGET)) / FlipTheScriptEngine.ROUND_0_TARGET.toFloat()
        } else {
            1f
        }

    val isRound0ButtonActive: Boolean
        get() = phase == FlipTheScriptPhase.ROUND_0

    val areActionButtonsEnabled: Boolean
        get() = phase != FlipTheScriptPhase.ROUND_0 && !awaitingAdvance

    val actionButtonsAlpha: Float
        get() = when {
            phase == FlipTheScriptPhase.ROUND_0 -> 0f
            awaitingAdvance -> 0.2f
            else -> 1f
        }

    val advanceButtonLabel: String?
        get() = when {
            awaitingAdvance && phase == FlipTheScriptPhase.LEVEL_1 -> "LEVEL 2"
            awaitingAdvance && phase == FlipTheScriptPhase.LEVEL_2 -> "LEVEL 3"
            else -> null
        }

    val layersPerId: Int
        get() = when (phase) {
            FlipTheScriptPhase.ROUND_0, FlipTheScriptPhase.LEVEL_1 -> 1
            FlipTheScriptPhase.LEVEL_2 -> 2
            FlipTheScriptPhase.LEVEL_3, FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3 -> 3
        }

    val currentSlice: FlipSlice?
        get() = slices.getOrNull(activeSliceIndex)
}

enum class FlipScriptTapEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    STACK_HIT,
    SLICE_STAMPED,
    LAYER_COMPLETE,
    ID_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED,
    RED_X_MISTAKE
}

data class FlipScriptActionResult(
    val nextState: FlipTheScriptState,
    val effect: FlipScriptTapEffect
)

/**
 * Deterministic zero-waiting state machine for Mini Game 2 (Flip the Script).
 * Every tap resolves immediately with zero timers, zero drift, and zero animation delays.
 */
object FlipTheScriptEngine {

    const val ROUND_0_TARGET = 150
    const val TARGET_IDS_PER_LEVEL = 100

    fun expectedTapDirection(slice: FlipSlice): ArrowDirection {
        return if (slice.isGold) slice.direction else slice.direction.opposite()
    }

    /**
     * Generates a fresh randomized layer slice sequence for the given phase:
     * - LEVEL_1: 8 single white arrows (8 clicks/layer, 1 layer = 8 clicks/ID)
     * - LEVEL_2: 10 single arrows, ~30% gold with at least 2 gold (10 clicks/layer, 2 layers = 20 clicks/ID)
     * - LEVEL_3 / COMPLETED_ENDLESS_LEVEL_3: 10 slices (6x1, 3x2, 1x3 = 15 clicks/layer, 3 layers = 45 clicks/ID),
     *   ~40% gold with at least 3 gold
     */
    fun generateLayerSlices(phase: FlipTheScriptPhase, rng: Random = Random.Default): List<FlipSlice> {
        return when (phase) {
            FlipTheScriptPhase.ROUND_0, FlipTheScriptPhase.LEVEL_1 -> {
                List(8) {
                    val dir = if (rng.nextBoolean()) ArrowDirection.LEFT else ArrowDirection.RIGHT
                    FlipSlice(direction = dir, isGold = false, totalClicks = 1, remainingClicks = 1)
                }
            }

            FlipTheScriptPhase.LEVEL_2 -> {
                val golds = MutableList(10) { rng.nextFloat() < 0.30f }
                while (golds.count { it } < 2) {
                    val whiteIndices = golds.indices.filter { !golds[it] }
                    golds[whiteIndices[rng.nextInt(whiteIndices.size)]] = true
                }
                golds.map { isGold ->
                    val dir = if (rng.nextBoolean()) ArrowDirection.LEFT else ArrowDirection.RIGHT
                    FlipSlice(direction = dir, isGold = isGold, totalClicks = 1, remainingClicks = 1)
                }
            }

            FlipTheScriptPhase.LEVEL_3, FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                val stackCounts = mutableListOf(1, 1, 1, 1, 1, 1, 2, 2, 2, 3)
                stackCounts.shuffle(rng)

                val golds = MutableList(10) { rng.nextFloat() < 0.40f }
                while (golds.count { it } < 3) {
                    val whiteIndices = golds.indices.filter { !golds[it] }
                    golds[whiteIndices[rng.nextInt(whiteIndices.size)]] = true
                }

                stackCounts.indices.map { i ->
                    val dir = if (rng.nextBoolean()) ArrowDirection.LEFT else ArrowDirection.RIGHT
                    val clicks = stackCounts[i]
                    FlipSlice(
                        direction = dir,
                        isGold = golds[i],
                        totalClicks = clicks,
                        remainingClicks = clicks
                    )
                }
            }
        }
    }

    fun spawnLayer(
        base: FlipTheScriptState,
        phase: FlipTheScriptPhase,
        layerIndex: Int,
        rng: Random = Random.Default
    ): FlipTheScriptState {
        return base.copy(
            phase = phase,
            layerIndex = layerIndex,
            slices = generateLayerSlices(phase, rng),
            activeSliceIndex = 0,
            awaitingAdvance = false
        )
    }

    /**
     * Ensures a loaded state in L1..Endless always has a valid active slice sequence (e.g., after QA jump).
     */
    fun ensureReady(state: FlipTheScriptState, rng: Random = Random.Default): FlipTheScriptState {
        if (state.phase == FlipTheScriptPhase.ROUND_0 || state.awaitingAdvance) return state
        if (state.slices.isEmpty() || state.activeSliceIndex !in state.slices.indices) {
            return spawnLayer(state, state.phase, state.layerIndex.coerceIn(0, state.layersPerId - 1), rng)
        }
        return state
    }

    fun tapRound0(state: FlipTheScriptState, rng: Random = Random.Default): FlipScriptActionResult {
        if (!state.isRound0ButtonActive) {
            return FlipScriptActionResult(state, FlipScriptTapEffect.NONE)
        }
        val nextClicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(
            round0Clicks = nextClicks,
            totalTaps = state.totalTaps + 1L
        )
        if (nextClicks >= ROUND_0_TARGET) {
            val l1 = spawnLayer(
                base = counted.copy(idsStamped = 0),
                phase = FlipTheScriptPhase.LEVEL_1,
                layerIndex = 0,
                rng = rng
            )
            return FlipScriptActionResult(l1, FlipScriptTapEffect.ROUND0_COMPLETE)
        }
        return FlipScriptActionResult(counted, FlipScriptTapEffect.ROUND0_CLICK)
    }

    fun tapDirection(
        state: FlipTheScriptState,
        tapped: ArrowDirection,
        rng: Random = Random.Default
    ): FlipScriptActionResult {
        if (!state.areActionButtonsEnabled) {
            return FlipScriptActionResult(state, FlipScriptTapEffect.NONE)
        }
        val ready = ensureReady(state, rng)
        val slice = ready.currentSlice ?: return FlipScriptActionResult(ready, FlipScriptTapEffect.NONE)
        val counted = ready.copy(totalTaps = ready.totalTaps + 1L)
        val expected = expectedTapDirection(slice)

        if (tapped != expected) {
            // Wrong tap: flash Red X and reset ONLY the current layer back to slice 0 (never deduct idsStamped)
            val resetLayer = spawnLayer(
                base = counted.copy(redXCount = counted.redXCount + 1),
                phase = counted.phase,
                layerIndex = counted.layerIndex,
                rng = rng
            )
            return FlipScriptActionResult(resetLayer, FlipScriptTapEffect.RED_X_MISTAKE)
        }

        // Correct tap on a stacked slice with more clicks remaining -> remove 1 arrow immediately
        if (slice.remainingClicks > 1) {
            val updatedSlices = counted.slices.toMutableList()
            updatedSlices[counted.activeSliceIndex] = slice.copy(remainingClicks = slice.remainingClicks - 1)
            return FlipScriptActionResult(
                counted.copy(slices = updatedSlices),
                FlipScriptTapEffect.STACK_HIT
            )
        }

        // Final click for this slice -> stamp slice & move to next slice
        val updatedSlices = counted.slices.toMutableList()
        updatedSlices[counted.activeSliceIndex] = slice.copy(remainingClicks = 0)
        val nextSliceIdx = counted.activeSliceIndex + 1

        if (nextSliceIdx < updatedSlices.size) {
            return FlipScriptActionResult(
                counted.copy(
                    slices = updatedSlices,
                    activeSliceIndex = nextSliceIdx
                ),
                FlipScriptTapEffect.SLICE_STAMPED
            )
        }

        // Entire layer completed! Check if more layers remain on this Human ID
        val nextLayerIdx = counted.layerIndex + 1
        if (nextLayerIdx < counted.layersPerId) {
            val nextLayerState = spawnLayer(
                base = counted,
                phase = counted.phase,
                layerIndex = nextLayerIdx,
                rng = rng
            )
            return FlipScriptActionResult(nextLayerState, FlipScriptTapEffect.LAYER_COMPLETE)
        }

        // Entire Human ID stamped!
        val nextIds = counted.idsStamped + 1
        return when (counted.phase) {
            FlipTheScriptPhase.LEVEL_1, FlipTheScriptPhase.LEVEL_2 -> {
                if (nextIds >= TARGET_IDS_PER_LEVEL) {
                    FlipScriptActionResult(
                        counted.copy(
                            idsStamped = TARGET_IDS_PER_LEVEL,
                            slices = updatedSlices,
                            activeSliceIndex = updatedSlices.size,
                            awaitingAdvance = true
                        ),
                        FlipScriptTapEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    val nextIdState = spawnLayer(
                        base = counted.copy(idsStamped = nextIds),
                        phase = counted.phase,
                        layerIndex = 0,
                        rng = rng
                    )
                    FlipScriptActionResult(nextIdState, FlipScriptTapEffect.ID_COMPLETED)
                }
            }

            FlipTheScriptPhase.LEVEL_3 -> {
                if (nextIds >= TARGET_IDS_PER_LEVEL) {
                    // 100th ID in Level 3: complete permanently, unlock Upgrade Rush, skip Button 3, spawn ID 101!
                    val endless = spawnLayer(
                        base = counted.copy(
                            idsStamped = TARGET_IDS_PER_LEVEL,
                            completed = true
                        ),
                        phase = FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3,
                        layerIndex = 0,
                        rng = rng
                    )
                    FlipScriptActionResult(endless, FlipScriptTapEffect.MINI_GAME_COMPLETED)
                } else {
                    val nextIdState = spawnLayer(
                        base = counted.copy(idsStamped = nextIds),
                        phase = FlipTheScriptPhase.LEVEL_3,
                        layerIndex = 0,
                        rng = rng
                    )
                    FlipScriptActionResult(nextIdState, FlipScriptTapEffect.ID_COMPLETED)
                }
            }

            FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                val nextIdState = spawnLayer(
                    base = counted.copy(idsStamped = nextIds),
                    phase = FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3,
                    layerIndex = 0,
                    rng = rng
                )
                FlipScriptActionResult(nextIdState, FlipScriptTapEffect.ID_COMPLETED)
            }

            FlipTheScriptPhase.ROUND_0 -> FlipScriptActionResult(state, FlipScriptTapEffect.NONE)
        }
    }

    fun tapAdvance(state: FlipTheScriptState, rng: Random = Random.Default): FlipScriptActionResult {
        if (!state.awaitingAdvance) return FlipScriptActionResult(state, FlipScriptTapEffect.NONE)
        val nextPhase = when (state.phase) {
            FlipTheScriptPhase.LEVEL_1 -> FlipTheScriptPhase.LEVEL_2
            FlipTheScriptPhase.LEVEL_2 -> FlipTheScriptPhase.LEVEL_3
            else -> return FlipScriptActionResult(state, FlipScriptTapEffect.NONE)
        }
        val advanced = spawnLayer(
            base = state.copy(
                idsStamped = 0,
                awaitingAdvance = false,
                totalTaps = state.totalTaps + 1L
            ),
            phase = nextPhase,
            layerIndex = 0,
            rng = rng
        )
        return FlipScriptActionResult(advanced, FlipScriptTapEffect.ADVANCED_LEVEL)
    }
}
