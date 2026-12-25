package com.unverified.app.minigames

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class CursorCrawlPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

/**
 * Persisted linear state for Mini Game 4 (Cursor Crawl).
 * One-way progression: ROUND_0 -> LEVEL_1 -> LEVEL_2 -> LEVEL_3 -> COMPLETED_ENDLESS_LEVEL_3.
 */
@Serializable
data class CursorCrawlState(
    val phase: CursorCrawlPhase = CursorCrawlPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val checksPassed: Int = 0,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float
        get() = if (phase == CursorCrawlPhase.ROUND_0) {
            (round0Clicks.coerceIn(0, CursorCrawlEngine.ROUND_0_TARGET)) / CursorCrawlEngine.ROUND_0_TARGET.toFloat()
        } else {
            1f
        }

    val isRound0ButtonActive: Boolean
        get() = phase == CursorCrawlPhase.ROUND_0

    val areActionButtonsEnabled: Boolean
        get() = phase != CursorCrawlPhase.ROUND_0 && !awaitingAdvance

    val actionButtonsAlpha: Float
        get() = when {
            phase == CursorCrawlPhase.ROUND_0 -> 0f
            awaitingAdvance -> 0.2f
            else -> 1f
        }

    val advanceButtonLabel: String?
        get() = when {
            awaitingAdvance && phase == CursorCrawlPhase.LEVEL_1 -> "LEVEL 2"
            awaitingAdvance && phase == CursorCrawlPhase.LEVEL_2 -> "LEVEL 3"
            else -> null
        }

    val totalTicks: Int
        get() = CursorCrawlEngine.configFor(phase).totalTicks
}

enum class EyeApertureState {
    GREEN,
    YELLOW,
    RED
}

enum class CursorHoldMode {
    HELD,
    ACTIVE
}

data class CursorCrawlLevelConfig(
    val totalTicks: Int,
    val greenMinSec: Float,
    val greenMaxSec: Float,
    val yellowSec: Float,
    val redMinSec: Float,
    val redMaxSec: Float,
    val reactionWindowSec: Float,
    val skipYellowProb: Float
)

data class CursorCrawlRuntime(
    val currentTick: Int = 0,
    val eyeState: EyeApertureState = EyeApertureState.GREEN,
    val eyeTimerSec: Float = 2.0f,
    val cursorMode: CursorHoldMode = CursorHoldMode.HELD,
    val redRingsRequired: Int = 1,
    val redHoldsDone: Int = 0,
    val reactionRemainingSec: Float = 0f,
    val reactionWindowSec: Float = 0.60f,
    val awaitingFirstTap: Boolean = true
) {
    val reactionFraction: Float
        get() = if (eyeState == EyeApertureState.RED && cursorMode == CursorHoldMode.ACTIVE && reactionWindowSec > 0f) {
            (reactionRemainingSec / reactionWindowSec).coerceIn(0f, 1f)
        } else {
            0f
        }
}

enum class CursorCrawlStepEvent {
    NONE,
    MOVED_TICK,
    HOLD_TAP,
    HOLD_LOCKED,
    EYE_YELLOW,
    EYE_RED,
    EYE_GREEN,
    CHECK_PASSED,
    RED_X_MISTAKE
}

data class CursorCrawlRuntimeResult(
    val runtime: CursorCrawlRuntime,
    val events: List<CursorCrawlStepEvent>
)

enum class CursorCrawlTransitionEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    CHECK_PASSED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED
}

data class CursorCrawlTransitionResult(
    val nextState: CursorCrawlState,
    val effect: CursorCrawlTransitionEffect
)

/**
 * Pure deterministic engine for Mini Game 4 (Cursor Crawl).
 * - Round 0: 100 clicks fade in the Verification Track (1% per click).
 * - L1 (20 ticks, 1 hold), L2 (35 ticks, 50% 2-ring hold), L3/Endless (45 ticks, 35% Yellow skip, 1/2/3-ring holds).
 */
object CursorCrawlEngine {

    const val ROUND_0_TARGET = 250
    const val TARGET_CHECKS_PER_LEVEL = 100

    private val LEVEL_1_CONFIG = CursorCrawlLevelConfig(
        totalTicks = 20,
        greenMinSec = 1.8f,
        greenMaxSec = 2.6f,
        yellowSec = 0.75f,
        redMinSec = 0.9f,
        redMaxSec = 1.3f,
        reactionWindowSec = 0.60f,
        skipYellowProb = 0f
    )
    private val LEVEL_2_CONFIG = CursorCrawlLevelConfig(
        totalTicks = 35,
        greenMinSec = 1.4f,
        greenMaxSec = 2.2f,
        yellowSec = 0.50f,
        redMinSec = 0.9f,
        redMaxSec = 1.3f,
        reactionWindowSec = 0.55f,
        skipYellowProb = 0f
    )
    private val LEVEL_3_CONFIG = CursorCrawlLevelConfig(
        totalTicks = 45,
        greenMinSec = 1.2f,
        greenMaxSec = 2.0f,
        yellowSec = 0.40f,
        redMinSec = 0.85f,
        redMaxSec = 1.25f,
        reactionWindowSec = 0.55f,
        skipYellowProb = 0.35f
    )

    fun configFor(phase: CursorCrawlPhase): CursorCrawlLevelConfig = when (phase) {
        CursorCrawlPhase.ROUND_0, CursorCrawlPhase.LEVEL_1 -> LEVEL_1_CONFIG
        CursorCrawlPhase.LEVEL_2 -> LEVEL_2_CONFIG
        CursorCrawlPhase.LEVEL_3, CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3 -> LEVEL_3_CONFIG
    }

    private fun randomBetween(minVal: Float, maxVal: Float, rng: Random): Float {
        return minVal + rng.nextFloat() * (maxVal - minVal)
    }

    fun rollRedRings(phase: CursorCrawlPhase, rng: Random = Random.Default): Int = when (phase) {
        CursorCrawlPhase.ROUND_0, CursorCrawlPhase.LEVEL_1 -> 1
        CursorCrawlPhase.LEVEL_2 -> if (rng.nextFloat() < 0.50f) 2 else 1
        CursorCrawlPhase.LEVEL_3, CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
            val r = rng.nextFloat()
            when {
                r < 0.25f -> 1
                r < 0.70f -> 2
                else -> 3
            }
        }
    }

    fun initialRuntime(phase: CursorCrawlPhase, rng: Random = Random.Default): CursorCrawlRuntime {
        val cfg = configFor(phase)
        return CursorCrawlRuntime(
            currentTick = 0,
            eyeState = EyeApertureState.GREEN,
            eyeTimerSec = randomBetween(cfg.greenMinSec, cfg.greenMaxSec, rng),
            cursorMode = CursorHoldMode.HELD,
            redRingsRequired = 1,
            redHoldsDone = 0,
            reactionRemainingSec = 0f,
            reactionWindowSec = cfg.reactionWindowSec,
            awaitingFirstTap = true
        )
    }

    // ==================== PERSISTED LINEAR TRANSITIONS ====================

    fun tapRound0(state: CursorCrawlState): CursorCrawlTransitionResult {
        if (!state.isRound0ButtonActive) {
            return CursorCrawlTransitionResult(state, CursorCrawlTransitionEffect.NONE)
        }
        val nextClicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(
            round0Clicks = nextClicks,
            totalTaps = state.totalTaps + 1L
        )
        if (nextClicks >= ROUND_0_TARGET) {
            return CursorCrawlTransitionResult(
                counted.copy(
                    phase = CursorCrawlPhase.LEVEL_1,
                    checksPassed = 0,
                    awaitingAdvance = false
                ),
                CursorCrawlTransitionEffect.ROUND0_COMPLETE
            )
        }
        return CursorCrawlTransitionResult(counted, CursorCrawlTransitionEffect.ROUND0_CLICK)
    }

    fun recordCheckPassed(state: CursorCrawlState): CursorCrawlTransitionResult {
        if (!state.areActionButtonsEnabled) {
            return CursorCrawlTransitionResult(state, CursorCrawlTransitionEffect.NONE)
        }
        val nextChecks = state.checksPassed + 1
        return when (state.phase) {
            CursorCrawlPhase.LEVEL_1, CursorCrawlPhase.LEVEL_2 -> {
                if (nextChecks >= TARGET_CHECKS_PER_LEVEL) {
                    CursorCrawlTransitionResult(
                        state.copy(
                            checksPassed = TARGET_CHECKS_PER_LEVEL,
                            awaitingAdvance = true
                        ),
                        CursorCrawlTransitionEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    CursorCrawlTransitionResult(
                        state.copy(checksPassed = nextChecks),
                        CursorCrawlTransitionEffect.CHECK_PASSED
                    )
                }
            }

            CursorCrawlPhase.LEVEL_3 -> {
                if (nextChecks >= TARGET_CHECKS_PER_LEVEL) {
                    CursorCrawlTransitionResult(
                        state.copy(
                            phase = CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3,
                            checksPassed = TARGET_CHECKS_PER_LEVEL,
                            awaitingAdvance = false,
                            completed = true
                        ),
                        CursorCrawlTransitionEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    CursorCrawlTransitionResult(
                        state.copy(checksPassed = nextChecks),
                        CursorCrawlTransitionEffect.CHECK_PASSED
                    )
                }
            }

            CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                CursorCrawlTransitionResult(
                    state.copy(checksPassed = nextChecks),
                    CursorCrawlTransitionEffect.CHECK_PASSED
                )
            }

            CursorCrawlPhase.ROUND_0 -> CursorCrawlTransitionResult(state, CursorCrawlTransitionEffect.NONE)
        }
    }

    fun tapAdvance(state: CursorCrawlState): CursorCrawlTransitionResult {
        if (!state.awaitingAdvance) {
            return CursorCrawlTransitionResult(state, CursorCrawlTransitionEffect.NONE)
        }
        val nextPhase = when (state.phase) {
            CursorCrawlPhase.LEVEL_1 -> CursorCrawlPhase.LEVEL_2
            CursorCrawlPhase.LEVEL_2 -> CursorCrawlPhase.LEVEL_3
            else -> return CursorCrawlTransitionResult(state, CursorCrawlTransitionEffect.NONE)
        }
        return CursorCrawlTransitionResult(
            state.copy(
                phase = nextPhase,
                checksPassed = 0,
                awaitingAdvance = false,
                totalTaps = state.totalTaps + 1L
            ),
            CursorCrawlTransitionEffect.ADVANCED_LEVEL
        )
    }

    // ==================== LIVE MOVE / HOLD & SCANNER SIMULATION ====================

    fun tapMove(
        runtime: CursorCrawlRuntime,
        phase: CursorCrawlPhase,
        rng: Random = Random.Default
    ): CursorCrawlRuntimeResult {
        val cfg = configFor(phase)
        if (runtime.eyeState == EyeApertureState.RED) {
            // Moving while Eye is Red -> immediate Red X, reset track to tick 0 on a fresh Green cycle
            val reset = initialRuntime(phase, rng).copy(awaitingFirstTap = false)
            return CursorCrawlRuntimeResult(reset, listOf(CursorCrawlStepEvent.RED_X_MISTAKE))
        }

        val nextTick = runtime.currentTick + 1
        if (nextTick >= cfg.totalTicks) {
            // Checkbox stamped! Reset cursor cleanly to tick 0 on a fresh Green cycle and continue immediately
            val nextTrack = initialRuntime(phase, rng).copy(awaitingFirstTap = false)
            return CursorCrawlRuntimeResult(nextTrack, listOf(CursorCrawlStepEvent.CHECK_PASSED))
        }

        return CursorCrawlRuntimeResult(
            runtime.copy(
                currentTick = nextTick,
                cursorMode = CursorHoldMode.ACTIVE,
                awaitingFirstTap = false
            ),
            listOf(CursorCrawlStepEvent.MOVED_TICK)
        )
    }

    fun tapHold(
        runtime: CursorCrawlRuntime,
        phase: CursorCrawlPhase
    ): CursorCrawlRuntimeResult {
        val unpaused = runtime.copy(awaitingFirstTap = false)
        return when (unpaused.eyeState) {
            EyeApertureState.GREEN, EyeApertureState.YELLOW -> {
                // Early pre-lock into HELD safely
                CursorCrawlRuntimeResult(
                    unpaused.copy(cursorMode = CursorHoldMode.HELD, redHoldsDone = 0, reactionRemainingSec = 0f),
                    listOf(CursorCrawlStepEvent.HOLD_LOCKED)
                )
            }

            EyeApertureState.RED -> {
                if (unpaused.cursorMode == CursorHoldMode.HELD) {
                    CursorCrawlRuntimeResult(unpaused, listOf(CursorCrawlStepEvent.HOLD_TAP))
                } else {
                    val done = unpaused.redHoldsDone + 1
                    if (done >= unpaused.redRingsRequired) {
                        CursorCrawlRuntimeResult(
                            unpaused.copy(
                                cursorMode = CursorHoldMode.HELD,
                                redHoldsDone = unpaused.redRingsRequired,
                                reactionRemainingSec = 0f
                            ),
                            listOf(CursorCrawlStepEvent.HOLD_LOCKED)
                        )
                    } else {
                        CursorCrawlRuntimeResult(
                            unpaused.copy(redHoldsDone = done),
                            listOf(CursorCrawlStepEvent.HOLD_TAP)
                        )
                    }
                }
            }
        }
    }

    fun tick(
        runtime: CursorCrawlRuntime,
        phase: CursorCrawlPhase,
        dtSec: Float,
        rng: Random = Random.Default
    ): CursorCrawlRuntimeResult {
        if (runtime.awaitingFirstTap || phase == CursorCrawlPhase.ROUND_0 || dtSec <= 0f) {
            return CursorCrawlRuntimeResult(runtime, emptyList())
        }

        val cfg = configFor(phase)
        val events = mutableListOf<CursorCrawlStepEvent>()
        var rt = runtime

        // 1. If currently Red and ACTIVE, drain the reaction window first
        if (rt.eyeState == EyeApertureState.RED && rt.cursorMode == CursorHoldMode.ACTIVE) {
            val nextReact = rt.reactionRemainingSec - dtSec
            if (nextReact <= 0f) {
                // Failed to finish required HOLD taps before reaction ring emptied -> Red X!
                val reset = initialRuntime(phase, rng).copy(awaitingFirstTap = false)
                return CursorCrawlRuntimeResult(reset, listOf(CursorCrawlStepEvent.RED_X_MISTAKE))
            }
            rt = rt.copy(reactionRemainingSec = nextReact)
        }

        // 2. Advance Eye aperture timer
        val nextEyeTimer = rt.eyeTimerSec - dtSec
        if (nextEyeTimer > 0f) {
            return CursorCrawlRuntimeResult(rt.copy(eyeTimerSec = nextEyeTimer), events)
        }

        // Transition Eye state cleanly
        return when (rt.eyeState) {
            EyeApertureState.GREEN -> {
                val skipYellow = cfg.skipYellowProb > 0f && rng.nextFloat() < cfg.skipYellowProb
                if (skipYellow) {
                    val rings = rollRedRings(phase, rng)
                    val redDur = randomBetween(cfg.redMinSec, cfg.redMaxSec, rng)
                    events.add(CursorCrawlStepEvent.EYE_RED)
                    CursorCrawlRuntimeResult(
                        rt.copy(
                            eyeState = EyeApertureState.RED,
                            eyeTimerSec = redDur,
                            redRingsRequired = rings,
                            redHoldsDone = if (rt.cursorMode == CursorHoldMode.HELD) rings else 0,
                            reactionWindowSec = cfg.reactionWindowSec,
                            reactionRemainingSec = if (rt.cursorMode == CursorHoldMode.ACTIVE) cfg.reactionWindowSec else 0f
                        ),
                        events
                    )
                } else {
                    events.add(CursorCrawlStepEvent.EYE_YELLOW)
                    CursorCrawlRuntimeResult(
                        rt.copy(
                            eyeState = EyeApertureState.YELLOW,
                            eyeTimerSec = cfg.yellowSec
                        ),
                        events
                    )
                }
            }

            EyeApertureState.YELLOW -> {
                val rings = rollRedRings(phase, rng)
                val redDur = randomBetween(cfg.redMinSec, cfg.redMaxSec, rng)
                events.add(CursorCrawlStepEvent.EYE_RED)
                CursorCrawlRuntimeResult(
                    rt.copy(
                        eyeState = EyeApertureState.RED,
                        eyeTimerSec = redDur,
                        redRingsRequired = rings,
                        redHoldsDone = if (rt.cursorMode == CursorHoldMode.HELD) rings else 0,
                        reactionWindowSec = cfg.reactionWindowSec,
                        reactionRemainingSec = if (rt.cursorMode == CursorHoldMode.ACTIVE) cfg.reactionWindowSec else 0f
                    ),
                    events
                )
            }

            EyeApertureState.RED -> {
                val greenDur = randomBetween(cfg.greenMinSec, cfg.greenMaxSec, rng)
                events.add(CursorCrawlStepEvent.EYE_GREEN)
                CursorCrawlRuntimeResult(
                    rt.copy(
                        eyeState = EyeApertureState.GREEN,
                        eyeTimerSec = greenDur,
                        redHoldsDone = 0,
                        reactionRemainingSec = 0f
                    ),
                    events
                )
            }
        }
    }
}
