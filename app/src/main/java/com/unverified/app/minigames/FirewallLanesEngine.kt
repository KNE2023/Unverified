package com.unverified.app.minigames

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

@Serializable
enum class FirewallLanesPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

/**
 * Persisted linear state for Mini Game 3 (Firewall Lanes).
 * Strict one-way progression: ROUND_0 -> LEVEL_1 -> LEVEL_2 -> LEVEL_3 -> COMPLETED_ENDLESS_LEVEL_3.
 */
@Serializable
data class FirewallLanesState(
    val phase: FirewallLanesPhase = FirewallLanesPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val clearancesEarned: Int = 0,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float
        get() = if (phase == FirewallLanesPhase.ROUND_0) {
            (round0Clicks.coerceIn(0, FirewallLanesEngine.ROUND_0_TARGET)) / FirewallLanesEngine.ROUND_0_TARGET.toFloat()
        } else {
            1f
        }

    val isRound0ButtonActive: Boolean
        get() = phase == FirewallLanesPhase.ROUND_0

    val areActionButtonsEnabled: Boolean
        get() = phase != FirewallLanesPhase.ROUND_0 && !awaitingAdvance

    val actionButtonsAlpha: Float
        get() = when {
            phase == FirewallLanesPhase.ROUND_0 -> 0f
            awaitingAdvance -> 0.2f
            else -> 1f
        }

    val advanceButtonLabel: String?
        get() = when {
            awaitingAdvance && phase == FirewallLanesPhase.LEVEL_1 -> "LEVEL 2"
            awaitingAdvance && phase == FirewallLanesPhase.LEVEL_2 -> "LEVEL 3"
            else -> null
        }

    val laneCount: Int
        get() = FirewallLanesEngine.configFor(phase).laneCount

    val passLength: Int
        get() = FirewallLanesEngine.configFor(phase).passLength
}

data class FirewallLevelConfig(
    val laneCount: Int,
    val passLength: Int,
    val spawnIntervalSec: Float,
    val travelTimeSec: Float
) {
    val defaultLane: Int get() = if (laneCount == 3) 1 else 1
    /** Normalized arena-width velocity so travel from x=0.0f to PLAYER_X=0.82f takes exact travelTimeSec. */
    val speedPerSec: Float get() = FirewallLanesEngine.PLAYER_X / travelTimeSec
}

data class FirewallObstacleColumn(
    val id: Long,
    val x: Float,
    val lanes: Set<Int>,
    val isSweeper: Boolean = false,
    val shiftDelta: Int = 0, // -1 = UP (▲), +1 = DOWN (▼), 0 = static
    val shifted: Boolean = false,
    val cleared: Boolean = false
)

data class FirewallRuntimeState(
    val playerLane: Int = 1,
    val passProgress: Int = 0,
    val obstacles: List<FirewallObstacleColumn> = emptyList(),
    val spawnTimerSec: Float = 0f,
    val awaitingFirstTap: Boolean = true,
    val nextObstacleId: Long = 1L
)

enum class FirewallStepEvent {
    NONE,
    COLUMN_CLEARED,
    CLEARANCE_EARNED,
    COLLISION_RED_X
}

data class FirewallTickResult(
    val runtime: FirewallRuntimeState,
    val events: List<FirewallStepEvent>
)

enum class FirewallTransitionEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    CLEARANCE_EARNED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED
}

data class FirewallTransitionResult(
    val nextState: FirewallLanesState,
    val effect: FirewallTransitionEffect
)

/**
 * Pure deterministic engine for Mini Game 3 (Firewall Lanes):
 * - Persisted one-way linear state transitions (Round 0 -> L1 -> L2 -> L3 -> Endless)
 * - Real-time scrolling column simulation with anti-camping spawner (>=75% targeting player lane),
 *   Level 2 double-stacked walls, Level 3 triple-stacked walls + shifting red sweepers (snap at 45%),
 *   and 1.0s guaranteed clean recovery gap on collision.
 */
object FirewallLanesEngine {

    const val ROUND_0_TARGET = 200
    const val TARGET_CLEARANCES_PER_LEVEL = 100
    const val PLAYER_X = 0.82f
    const val PLAYER_HALF_W = 0.028f
    const val OBSTACLE_HALF_W = 0.036f
    const val SWEEPER_SHIFT_X = 0.45f
    const val RECOVERY_GAP_SEC = 1.0f

    private val LEVEL_1_CONFIG = FirewallLevelConfig(
        laneCount = 3,
        passLength = 5,
        spawnIntervalSec = 0.65f,
        travelTimeSec = 1.95f
    )
    private val LEVEL_2_CONFIG = FirewallLevelConfig(
        laneCount = 3,
        passLength = 7,
        spawnIntervalSec = 0.55f,
        travelTimeSec = 1.65f
    )
    private val LEVEL_3_CONFIG = FirewallLevelConfig(
        laneCount = 4,
        passLength = 9,
        spawnIntervalSec = 0.48f,
        travelTimeSec = 1.45f
    )

    fun configFor(phase: FirewallLanesPhase): FirewallLevelConfig = when (phase) {
        FirewallLanesPhase.ROUND_0, FirewallLanesPhase.LEVEL_1 -> LEVEL_1_CONFIG
        FirewallLanesPhase.LEVEL_2 -> LEVEL_2_CONFIG
        FirewallLanesPhase.LEVEL_3, FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3 -> LEVEL_3_CONFIG
    }

    fun initialRuntime(phase: FirewallLanesPhase): FirewallRuntimeState {
        val cfg = configFor(phase)
        return FirewallRuntimeState(
            playerLane = cfg.defaultLane,
            passProgress = 0,
            obstacles = emptyList(),
            spawnTimerSec = 0f,
            awaitingFirstTap = true,
            nextObstacleId = 1L
        )
    }

    // ==================== PERSISTED LINEAR TRANSITIONS ====================

    fun tapRound0(state: FirewallLanesState): FirewallTransitionResult {
        if (!state.isRound0ButtonActive) {
            return FirewallTransitionResult(state, FirewallTransitionEffect.NONE)
        }
        val nextClicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(
            round0Clicks = nextClicks,
            totalTaps = state.totalTaps + 1L
        )
        if (nextClicks >= ROUND_0_TARGET) {
            return FirewallTransitionResult(
                counted.copy(
                    phase = FirewallLanesPhase.LEVEL_1,
                    clearancesEarned = 0,
                    awaitingAdvance = false
                ),
                FirewallTransitionEffect.ROUND0_COMPLETE
            )
        }
        return FirewallTransitionResult(counted, FirewallTransitionEffect.ROUND0_CLICK)
    }

    fun recordClearance(state: FirewallLanesState): FirewallTransitionResult {
        if (!state.areActionButtonsEnabled) {
            return FirewallTransitionResult(state, FirewallTransitionEffect.NONE)
        }
        val nextClearances = state.clearancesEarned + 1
        return when (state.phase) {
            FirewallLanesPhase.LEVEL_1, FirewallLanesPhase.LEVEL_2 -> {
                if (nextClearances >= TARGET_CLEARANCES_PER_LEVEL) {
                    FirewallTransitionResult(
                        state.copy(
                            clearancesEarned = TARGET_CLEARANCES_PER_LEVEL,
                            awaitingAdvance = true
                        ),
                        FirewallTransitionEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    FirewallTransitionResult(
                        state.copy(clearancesEarned = nextClearances),
                        FirewallTransitionEffect.CLEARANCE_EARNED
                    )
                }
            }

            FirewallLanesPhase.LEVEL_3 -> {
                if (nextClearances >= TARGET_CLEARANCES_PER_LEVEL) {
                    // 100th clearance in Level 3: complete permanently, unlock Cadence Ring,
                    // transition seamlessly to COMPLETED_ENDLESS_LEVEL_3 with NO halt and NO Button 3!
                    FirewallTransitionResult(
                        state.copy(
                            phase = FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3,
                            clearancesEarned = TARGET_CLEARANCES_PER_LEVEL,
                            awaitingAdvance = false,
                            completed = true
                        ),
                        FirewallTransitionEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    FirewallTransitionResult(
                        state.copy(clearancesEarned = nextClearances),
                        FirewallTransitionEffect.CLEARANCE_EARNED
                    )
                }
            }

            FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                FirewallTransitionResult(
                    state.copy(clearancesEarned = nextClearances),
                    FirewallTransitionEffect.CLEARANCE_EARNED
                )
            }

            FirewallLanesPhase.ROUND_0 -> FirewallTransitionResult(state, FirewallTransitionEffect.NONE)
        }
    }

    fun tapAdvance(state: FirewallLanesState): FirewallTransitionResult {
        if (!state.awaitingAdvance) {
            return FirewallTransitionResult(state, FirewallTransitionEffect.NONE)
        }
        val nextPhase = when (state.phase) {
            FirewallLanesPhase.LEVEL_1 -> FirewallLanesPhase.LEVEL_2
            FirewallLanesPhase.LEVEL_2 -> FirewallLanesPhase.LEVEL_3
            else -> return FirewallTransitionResult(state, FirewallTransitionEffect.NONE)
        }
        return FirewallTransitionResult(
            state.copy(
                phase = nextPhase,
                clearancesEarned = 0,
                awaitingAdvance = false,
                totalTaps = state.totalTaps + 1L
            ),
            FirewallTransitionEffect.ADVANCED_LEVEL
        )
    }

    // ==================== LIVE STREAM CONTROLS & TICK SIMULATION ====================

    /**
     * Snaps the Human Signal 1 lane upward (`delta = -1`) or downward (`delta = +1`), clamped to bounds.
     * On the very first tap after entering a level, unpauses scrolling and spawns the opening column cleanly.
     */
    fun stepPlayerLane(
        runtime: FirewallRuntimeState,
        phase: FirewallLanesPhase,
        delta: Int,
        rng: Random = Random.Default
    ): FirewallRuntimeState {
        val cfg = configFor(phase)
        val nextLane = (runtime.playerLane + delta).coerceIn(0, cfg.laneCount - 1)
        if (runtime.awaitingFirstTap) {
            val firstCol = spawnColumn(
                id = runtime.nextObstacleId,
                phase = phase,
                playerLane = nextLane,
                rng = rng
            )
            return runtime.copy(
                playerLane = nextLane,
                awaitingFirstTap = false,
                obstacles = listOf(firstCol),
                spawnTimerSec = 0f,
                nextObstacleId = runtime.nextObstacleId + 1L
            )
        }
        return runtime.copy(playerLane = nextLane)
    }

    /**
     * Spawns a new obstacle column at x = 0f honoring exact level probabilities,
     * anti-camping (>=75% targeting player's current lane — rolled at 80%),
     * and always guaranteeing at least 1 unobstructed safe lane.
     */
    fun spawnColumn(
        id: Long,
        phase: FirewallLanesPhase,
        playerLane: Int,
        rng: Random = Random.Default
    ): FirewallObstacleColumn {
        val cfg = configFor(phase)
        val laneCount = cfg.laneCount
        val safePlayerLane = playerLane.coerceIn(0, laneCount - 1)
        val forceTargetPlayer = rng.nextFloat() < 0.80f // >= 75% anti-camping guarantee

        return when (phase) {
            FirewallLanesPhase.ROUND_0, FirewallLanesPhase.LEVEL_1 -> {
                val blocked = pickBlockedLanes(laneCount, count = 1, mustInclude = if (forceTargetPlayer) safePlayerLane else null, rng = rng)
                FirewallObstacleColumn(id = id, x = 0f, lanes = blocked)
            }

            FirewallLanesPhase.LEVEL_2 -> {
                // 50% single-lane blocks, 50% double-stacked walls (2 of 3 lanes)
                val count = if (rng.nextFloat() < 0.50f) 1 else 2
                val blocked = pickBlockedLanes(laneCount, count = count, mustInclude = if (forceTargetPlayer) safePlayerLane else null, rng = rng)
                FirewallObstacleColumn(id = id, x = 0f, lanes = blocked)
            }

            FirewallLanesPhase.LEVEL_3, FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                // 35% double-stacked walls, 40% triple-stacked walls, 25% shifting red sweepers
                val roll = rng.nextFloat()
                when {
                    roll < 0.35f -> {
                        val blocked = pickBlockedLanes(laneCount, count = 2, mustInclude = if (forceTargetPlayer) safePlayerLane else null, rng = rng)
                        FirewallObstacleColumn(id = id, x = 0f, lanes = blocked)
                    }
                    roll < 0.75f -> {
                        val blocked = pickBlockedLanes(laneCount, count = 3, mustInclude = if (forceTargetPlayer) safePlayerLane else null, rng = rng)
                        FirewallObstacleColumn(id = id, x = 0f, lanes = blocked)
                    }
                    else -> {
                        spawnShiftingSweeper(id = id, laneCount = laneCount, playerLane = safePlayerLane, targetPlayer = forceTargetPlayer, rng = rng)
                    }
                }
            }
        }
    }

    private fun pickBlockedLanes(
        laneCount: Int,
        count: Int,
        mustInclude: Int?,
        rng: Random
    ): Set<Int> {
        val clampedCount = count.coerceIn(1, laneCount - 1)
        val result = mutableSetOf<Int>()
        if (mustInclude != null && mustInclude in 0 until laneCount) {
            result.add(mustInclude)
        }
        val pool = (0 until laneCount).filter { it !in result }.toMutableList()
        pool.shuffle(rng)
        while (result.size < clampedCount && pool.isNotEmpty()) {
            result.add(pool.removeAt(0))
        }
        return result
    }

    /**
     * Spawns a Level 3 shifting red sweeper (1 or 2 lanes) with chevron ▲ (-1) or ▼ (+1).
     * Guarantees every shifted lane remains strictly in [0, laneCount - 1] and leaves >= 1 safe open lane.
     */
    private fun spawnShiftingSweeper(
        id: Long,
        laneCount: Int,
        playerLane: Int,
        targetPlayer: Boolean,
        rng: Random
    ): FirewallObstacleColumn {
        val shiftDelta = when {
            targetPlayer && playerLane == 0 -> -1 // shift lane 1 -> 0
            targetPlayer && playerLane == laneCount - 1 -> +1 // shift lane (N-2) -> (N-1)
            else -> if (rng.nextBoolean()) -1 else +1
        }
        // Valid pre-shift lanes that stay strictly inside 0 until laneCount after +shiftDelta
        val validPool = if (shiftDelta == -1) {
            (1 until laneCount).toMutableList()
        } else {
            (0 until laneCount - 1).toMutableList()
        }
        val lanes = mutableSetOf<Int>()
        if (targetPlayer) {
            val preShiftTarget = playerLane - shiftDelta
            if (preShiftTarget in validPool) {
                lanes.add(preShiftTarget)
                validPool.remove(preShiftTarget)
            }
        }
        val desiredSize = if (rng.nextBoolean()) 2 else 1
        validPool.shuffle(rng)
        while (lanes.size < desiredSize && validPool.isNotEmpty()) {
            lanes.add(validPool.removeAt(0))
        }
        return FirewallObstacleColumn(
            id = id,
            x = 0f,
            lanes = lanes,
            isSweeper = true,
            shiftDelta = shiftDelta,
            shifted = false
        )
    }

    /**
     * Advances live scrolling obstacles by `dtSec`, handles sweeper snaps at x >= 45%,
     * detects collisions (clearing right-half + guaranteeing 1.0s recovery gap),
     * and awards column dodges / clearances continuously with zero pause.
     */
    fun tick(
        runtime: FirewallRuntimeState,
        phase: FirewallLanesPhase,
        dtSec: Float,
        rng: Random = Random.Default
    ): FirewallTickResult {
        if (runtime.awaitingFirstTap || phase == FirewallLanesPhase.ROUND_0 || dtSec <= 0f) {
            return FirewallTickResult(runtime, emptyList())
        }

        val cfg = configFor(phase)
        val dx = cfg.speedPerSec * dtSec
        val events = mutableListOf<FirewallStepEvent>()
        var passProgress = runtime.passProgress
        var spawnTimer = runtime.spawnTimerSec + dtSec
        var nextId = runtime.nextObstacleId

        // 1. Advance every column horizontally and snap sweepers crossing 45% width
        var moved = runtime.obstacles.map { col ->
            val newX = col.x + dx
            if (col.isSweeper && !col.shifted && newX >= SWEEPER_SHIFT_X) {
                val shiftedLanes = col.lanes
                    .map { (it + col.shiftDelta).coerceIn(0, cfg.laneCount - 1) }
                    .toSet()
                col.copy(x = newX, lanes = shiftedLanes, shifted = true)
            } else {
                col.copy(x = newX)
            }
        }

        // 2. Collision check against Human Signal at PLAYER_X = 0.82f
        val hitThreshold = PLAYER_HALF_W + OBSTACLE_HALF_W
        val collided = moved.any { col ->
            abs(col.x - PLAYER_X) <= hitThreshold && runtime.playerLane in col.lanes
        }

        if (collided) {
            events.add(FirewallStepEvent.COLLISION_RED_X)
            passProgress = 0
            // Clear all obstacles in the right half (>= 0.50f) AND any column within 1.0s of reaching player
            val recoverySafeCutoffX = minOf(
                0.50f,
                (PLAYER_X - hitThreshold) - (cfg.speedPerSec * RECOVERY_GAP_SEC)
            )
            moved = moved.filter { it.x < recoverySafeCutoffX }
            // Reset spawn timer so no new column spawns immediately on the same frame
            spawnTimer = 0f
            return FirewallTickResult(
                runtime = runtime.copy(
                    passProgress = passProgress,
                    obstacles = moved,
                    spawnTimerSec = spawnTimer,
                    nextObstacleId = nextId
                ),
                events = events
            )
        }

        // 3. Award column clears for obstacles passing completely behind the Human Signal
        val passedList = mutableListOf<FirewallObstacleColumn>()
        for (col in moved) {
            if (!col.cleared && col.x > PLAYER_X + hitThreshold) {
                passProgress += 1
                if (passProgress >= cfg.passLength) {
                    passProgress = 0
                    events.add(FirewallStepEvent.CLEARANCE_EARNED)
                } else {
                    events.add(FirewallStepEvent.COLUMN_CLEARED)
                }
                if (col.x <= 1.08f) {
                    passedList.add(col.copy(cleared = true))
                }
            } else if (col.x <= 1.08f) {
                passedList.add(col)
            }
        }

        // 4. Spawn new column when spawnIntervalSec elapses
        if (spawnTimer >= cfg.spawnIntervalSec) {
            spawnTimer -= cfg.spawnIntervalSec
            // Prevent multiple stacked spawns on a slow frame
            if (spawnTimer >= cfg.spawnIntervalSec) spawnTimer = 0f
            passedList.add(
                spawnColumn(
                    id = nextId++,
                    phase = phase,
                    playerLane = runtime.playerLane,
                    rng = rng
                )
            )
        }

        return FirewallTickResult(
            runtime = runtime.copy(
                passProgress = passProgress,
                obstacles = passedList,
                spawnTimerSec = spawnTimer,
                nextObstacleId = nextId
            ),
            events = events
        )
    }
}
