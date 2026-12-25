package com.unverified.app.minigames

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class BaitTheBotPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

@Serializable
data class BaitTheBotState(
    val phase: BaitTheBotPhase = BaitTheBotPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val botsTrapped: Int = 0,
    val passIndex: Int = 0,          // 0-based within current bot (L1: 0, L2: 0..1, L3/Endless: 0..2)
    val startNotches: Int = 4,       // Starting distance for the current pass
    val currentNotch: Int = 4,       // 0 == inside center target ring; >0 == steps remaining
    val inLockPhase: Boolean = false,
    val lockTapsDone: Int = 0,
    val lockTapsRequired: Int = 3,
    val shieldTriggerSteps: List<Int> = emptyList(),
    val redShieldActive: Boolean = false,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0,
    val rngSeed: Long = 104729L
) {
    val arenaAlpha: Float
        get() = if (phase == BaitTheBotPhase.ROUND_0) {
            (round0Clicks.coerceIn(0, BaitTheBotEngine.ROUND_0_TARGET)) / BaitTheBotEngine.ROUND_0_TARGET.toFloat()
        } else {
            1f
        }

    val passesPerBot: Int
        get() = when (phase) {
            BaitTheBotPhase.ROUND_0 -> 1
            BaitTheBotPhase.LEVEL_1 -> 1
            BaitTheBotPhase.LEVEL_2 -> 2
            BaitTheBotPhase.LEVEL_3, BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3 -> 3
        }

    val isRound0ButtonActive: Boolean
        get() = phase == BaitTheBotPhase.ROUND_0

    val isLureEnabled: Boolean
        get() = when {
            phase == BaitTheBotPhase.ROUND_0 -> false
            awaitingAdvance -> false
            phase == BaitTheBotPhase.LEVEL_1 -> currentNotch > 0
            // Level 2 & Level 3: LURE stays clickable at notch 0 BEFORE first LOCK tap (overshoot risk!),
            // dims/disables once Lock Phase starts, and reactivates when a static red shield triggers!
            else -> !inLockPhase || redShieldActive
        }

    val lureAlpha: Float
        get() = when {
            phase == BaitTheBotPhase.ROUND_0 -> 0f
            awaitingAdvance -> 0.2f
            isLureEnabled -> 1f
            else -> 0.2f
        }

    val isLockEnabled: Boolean
        get() = when {
            phase == BaitTheBotPhase.ROUND_0 -> false
            awaitingAdvance -> false
            else -> currentNotch == 0
        }

    val lockAlpha: Float
        get() = when {
            phase == BaitTheBotPhase.ROUND_0 -> 0f
            awaitingAdvance -> 0.2f
            currentNotch == 0 -> 1f
            else -> 0f
        }

    val advanceButtonLabel: String?
        get() = when {
            !awaitingAdvance -> null
            phase == BaitTheBotPhase.LEVEL_1 -> "LEVEL 2"
            phase == BaitTheBotPhase.LEVEL_2 -> "LEVEL 3"
            else -> null
        }
}

enum class BaitBotTapEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    LURE_STEP,
    LURE_ARRIVED_CENTER,
    SHIELD_SHATTERED,
    LOCK_CLAMP,
    SHIELD_ACTIVATED,
    PASS_COMPLETE,
    BOT_CAPTURED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED,
    RED_X_MISTAKE
}

data class BaitBotActionResult(
    val nextState: BaitTheBotState,
    val effect: BaitBotTapEffect
)

/**
 * Pure zero-waiting, zero-timer deterministic state machine for Mini Game 1 (Bait the Bot).
 * Every single tap registers immediately with strict one-way linear progression.
 */
object BaitTheBotEngine {

    const val ROUND_0_TARGET = 100

    private fun nextRandInt(seed: Long, minInclusive: Int, maxInclusive: Int): Pair<Int, Long> {
        val rng = Random(seed)
        val value = rng.nextInt(minInclusive, maxInclusive + 1)
        val nextSeed = seed * 6364136223846793005L + 1442695040888963407L
        return value to nextSeed
    }

    private fun pickShieldSteps(seed: Long, maxStep: Int, count: Int): Pair<List<Int>, Long> {
        if (count <= 0) return emptyList<Int>() to seed
        val rng = Random(seed)
        val pool = (1..maxStep).toMutableList()
        val chosen = mutableListOf<Int>()
        repeat(count.coerceAtMost(pool.size)) {
            val idx = rng.nextInt(pool.size)
            chosen.add(pool.removeAt(idx))
        }
        chosen.sort()
        val nextSeed = seed * 6364136223846793005L + 1442695040888963407L
        return chosen to nextSeed
    }

    fun spawnPass(state: BaitTheBotState, phase: BaitTheBotPhase, passIndex: Int): BaitTheBotState {
        var seed = state.rngSeed
        val notches: Int
        val lockReq: Int
        val shields: List<Int>

        when (phase) {
            BaitTheBotPhase.ROUND_0, BaitTheBotPhase.LEVEL_1 -> {
                notches = 4
                lockReq = 3
                shields = emptyList()
            }
            BaitTheBotPhase.LEVEL_2 -> {
                val range = if (passIndex == 0) 4..6 else 5..7
                val (n, s1) = nextRandInt(seed, range.first, range.last)
                notches = n
                seed = s1
                lockReq = 5
                shields = emptyList()
            }
            BaitTheBotPhase.LEVEL_3, BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                val range = if (passIndex <= 1) 5..7 else 6..8
                val (n, s1) = nextRandInt(seed, range.first, range.last)
                notches = n
                seed = s1
                lockReq = when (passIndex) {
                    0 -> 6
                    1 -> 7
                    else -> 8
                }
                val (maxStep, shieldCount) = when (passIndex) {
                    0 -> 5 to 1
                    1 -> 6 to 1
                    else -> 7 to 2
                }
                val (sh, s2) = pickShieldSteps(seed, maxStep, shieldCount)
                shields = sh
                seed = s2
            }
        }

        return state.copy(
            phase = phase,
            passIndex = passIndex,
            startNotches = notches,
            currentNotch = notches,
            inLockPhase = false,
            lockTapsDone = 0,
            lockTapsRequired = lockReq,
            shieldTriggerSteps = shields,
            redShieldActive = false,
            awaitingAdvance = false,
            rngSeed = seed
        )
    }

    fun tapRound0(state: BaitTheBotState): BaitBotActionResult {
        if (state.phase != BaitTheBotPhase.ROUND_0) {
            return BaitBotActionResult(state, BaitBotTapEffect.NONE)
        }
        val nextClicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val base = state.copy(round0Clicks = nextClicks, totalTaps = state.totalTaps + 1L)
        return if (nextClicks >= ROUND_0_TARGET) {
            val entered = spawnPass(base.copy(botsTrapped = 0), BaitTheBotPhase.LEVEL_1, passIndex = 0)
            BaitBotActionResult(entered, BaitBotTapEffect.ROUND0_COMPLETE)
        } else {
            BaitBotActionResult(base, BaitBotTapEffect.ROUND0_CLICK)
        }
    }

    fun tapLure(state: BaitTheBotState): BaitBotActionResult {
        if (!state.isLureEnabled) return BaitBotActionResult(state, BaitBotTapEffect.NONE)
        val counted = state.copy(totalTaps = state.totalTaps + 1L)

        // Case 1: Shattering an active static red shield during Level 3 Lock Phase!
        if (counted.redShieldActive) {
            return BaitBotActionResult(
                counted.copy(redShieldActive = false),
                BaitBotTapEffect.SHIELD_SHATTERED
            )
        }

        // Case 2: Overshoot check (Level 2 & Level 3 when bot is already at center ring notch 0!)
        if (counted.currentNotch == 0) {
            val resetPass = counted.copy(
                currentNotch = counted.startNotches,
                inLockPhase = false,
                lockTapsDone = 0,
                redShieldActive = false,
                redXCount = counted.redXCount + 1
            )
            return BaitBotActionResult(resetPass, BaitBotTapEffect.RED_X_MISTAKE)
        }

        // Case 3: Normal 1-notch step closer to center ring
        val nextNotch = counted.currentNotch - 1
        val autoLockOutLure = counted.phase == BaitTheBotPhase.LEVEL_1 && nextNotch == 0
        val stepped = counted.copy(
            currentNotch = nextNotch,
            inLockPhase = if (autoLockOutLure) true else counted.inLockPhase
        )
        return BaitBotActionResult(
            stepped,
            if (nextNotch == 0) BaitBotTapEffect.LURE_ARRIVED_CENTER else BaitBotTapEffect.LURE_STEP
        )
    }

    fun tapLock(state: BaitTheBotState): BaitBotActionResult {
        if (!state.isLockEnabled) return BaitBotActionResult(state, BaitBotTapEffect.NONE)
        val counted = state.copy(totalTaps = state.totalTaps + 1L)

        // Mistake: tapping LOCK while bot's static red shield is active resets current pass to starting notch!
        if (counted.redShieldActive) {
            val resetPass = counted.copy(
                currentNotch = counted.startNotches,
                inLockPhase = false,
                lockTapsDone = 0,
                redShieldActive = false,
                redXCount = counted.redXCount + 1
            )
            return BaitBotActionResult(resetPass, BaitBotTapEffect.RED_X_MISTAKE)
        }

        val nextLocks = counted.lockTapsDone + 1

        // Check if current pass is finished!
        if (nextLocks >= counted.lockTapsRequired) {
            val nextPass = counted.passIndex + 1
            if (nextPass < counted.passesPerBot) {
                // Move to next pass on the same bot (e.g. Pass 2 in L2, Pass 2/3 in L3)
                val kicked = spawnPass(counted, counted.phase, passIndex = nextPass)
                return BaitBotActionResult(kicked, BaitBotTapEffect.PASS_COMPLETE)
            }

            // Full bot captured!
            val nextTrapped = counted.botsTrapped + 1
            val afterCapture = counted.copy(botsTrapped = nextTrapped)

            return when (counted.phase) {
                BaitTheBotPhase.LEVEL_1, BaitTheBotPhase.LEVEL_2 -> {
                    if (nextTrapped >= 100) {
                        val ready = afterCapture.copy(
                            inLockPhase = false,
                            lockTapsDone = counted.lockTapsRequired,
                            awaitingAdvance = true
                        )
                        BaitBotActionResult(ready, BaitBotTapEffect.LEVEL_READY_TO_ADVANCE)
                    } else {
                        val spawned = spawnPass(afterCapture, counted.phase, passIndex = 0)
                        BaitBotActionResult(spawned, BaitBotTapEffect.BOT_CAPTURED)
                    }
                }

                BaitTheBotPhase.LEVEL_3 -> {
                    if (nextTrapped >= 100) {
                        // Permanently complete Mini Game 1 and immediately spawn Bot 101 in endless Level 3!
                        val completedState = spawnPass(
                            afterCapture.copy(completed = true),
                            BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3,
                            passIndex = 0
                        )
                        BaitBotActionResult(completedState, BaitBotTapEffect.MINI_GAME_COMPLETED)
                    } else {
                        val spawned = spawnPass(afterCapture, BaitTheBotPhase.LEVEL_3, passIndex = 0)
                        BaitBotActionResult(spawned, BaitBotTapEffect.BOT_CAPTURED)
                    }
                }

                BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                    val spawned = spawnPass(afterCapture, BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3, passIndex = 0)
                    BaitBotActionResult(spawned, BaitBotTapEffect.BOT_CAPTURED)
                }

                BaitTheBotPhase.ROUND_0 -> BaitBotActionResult(counted, BaitBotTapEffect.NONE)
            }
        }

        // Still inside Lock Phase: first LOCK tap disables LURE (inLockPhase = true)
        val triggerShield = nextLocks in counted.shieldTriggerSteps
        val next = counted.copy(
            inLockPhase = true,
            lockTapsDone = nextLocks,
            redShieldActive = triggerShield
        )
        return BaitBotActionResult(
            next,
            if (triggerShield) BaitBotTapEffect.SHIELD_ACTIVATED else BaitBotTapEffect.LOCK_CLAMP
        )
    }

    fun tapAdvance(state: BaitTheBotState): BaitBotActionResult {
        if (!state.awaitingAdvance) return BaitBotActionResult(state, BaitBotTapEffect.NONE)
        val nextPhase = when (state.phase) {
            BaitTheBotPhase.LEVEL_1 -> BaitTheBotPhase.LEVEL_2
            BaitTheBotPhase.LEVEL_2 -> BaitTheBotPhase.LEVEL_3
            else -> return BaitBotActionResult(state, BaitBotTapEffect.NONE)
        }
        val entered = spawnPass(
            state.copy(botsTrapped = 0, awaitingAdvance = false, totalTaps = state.totalTaps + 1L),
            phase = nextPhase,
            passIndex = 0
        )
        return BaitBotActionResult(entered, BaitBotTapEffect.ADVANCED_LEVEL)
    }
}
