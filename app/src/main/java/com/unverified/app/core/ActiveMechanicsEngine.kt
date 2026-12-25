package com.unverified.app.core

import java.math.BigInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Snapshot of the 15 single-tier main-screen active perks.
 * Each perk unlocks ONLY upon completing EVERY level of its corresponding self-contained mini-game.
 */
data class UnlockedPerks(
    val precisionCore: Boolean = false,     // Page 1: Bait the Bot (1.25x center taps)
    val upgradeRush: Boolean = false,       // Page 2: Opposite Stamp (20 taps @ 2x after Amplify)
    val cadenceRing: Boolean = false,       // Page 3: Firewall Lanes (steady rhythm up to 1.5x)
    val tapBoost1: Boolean = false,         // Page 4: Crosswalk Freeze (+13.6% permanent active tap output, 100/88)
    val chargedPress: Boolean = false,      // Page 5: Inbox Catch (0.8s hold -> 5x base strike)
    val cycleSurge: Boolean = false,        // Page 6: Conveyor Press (every 25th tap -> 4x)
    val orbitalPrecision: Boolean = false,  // Page 7: Signal Flip (aligned arc -> 1.75x)
    val amplifyOutput1: Boolean = false,    // Page 8: Beam Balance (1.25x permanent active tap output)
    val rhythmReserve: Boolean = false,     // Page 9: Paper Peel (15% max-cadence skim switch)
    val focusChain: Boolean = false,        // Page 10: Scanner Shaft (up to 5 stacks = +50%)
    val tighterSurge: Boolean = false,      // Page 11: Glitch Watch (25 -> 18 surge notches)
    val tapBoost2: Boolean = false,         // Page 12: Fuse Trim (+25% permanent active tap output)
    val echoStrike: Boolean = false,        // Page 13: Shape Chute (rhythmic second full Surge hit)
    val amplifyOutput2: Boolean = false,    // Page 14: Ring Catch (1.35x permanent active tap output)
    val pageResonance: Boolean = false,     // Page 15: The Final Queue (1.05^completedPages)
    val completedMiniGamesCount: Int = 0
) {
    val surgeNotchCount: Int get() = if (tighterSurge) 18 else 25
    val chargedHoldMs: Long get() = if (chargedPress) 800L else Long.MAX_VALUE
    val maxFocusStacks: Int get() = if (focusChain) 5 else 0
    val maxCadenceMultiplier: Double get() = if (cadenceRing) 1.50 else 1.0
    val upgradeRushTapLimit: Int get() = if (upgradeRush) 20 else 0
    val upgradeRushMultiplier: Double get() = if (upgradeRush) 2.0 else 1.0

    fun permanentActiveMultiplier(): Double {
        var mult = 1.0
        if (amplifyOutput1) mult *= 1.25
        if (amplifyOutput2) mult *= 1.35
        if (tapBoost1) mult *= (100.0 / 88.0)
        if (tapBoost2) mult *= 1.25
        if (pageResonance) mult *= 1.05.pow(completedMiniGamesCount)
        return mult
    }

    companion object {
        fun fromCompletedSet(completed: Set<MiniGameId>): UnlockedPerks {
            return UnlockedPerks(
                precisionCore = MiniGameId.BAIT_THE_BOT in completed,
                upgradeRush = MiniGameId.OPPOSITE_STAMP in completed,
                cadenceRing = MiniGameId.FIREWALL_LANES in completed,
                tapBoost1 = MiniGameId.CROSSWALK_FREEZE in completed,
                chargedPress = MiniGameId.INBOX_CATCH in completed,
                cycleSurge = MiniGameId.CONVEYOR_PRESS in completed,
                orbitalPrecision = MiniGameId.SIGNAL_FLIP in completed,
                amplifyOutput1 = MiniGameId.BEAM_BALANCE in completed,
                rhythmReserve = MiniGameId.PAPER_PEEL in completed,
                focusChain = MiniGameId.SCANNER_SHAFT in completed,
                tighterSurge = MiniGameId.GLITCH_WATCH in completed,
                tapBoost2 = MiniGameId.FUSE_TRIM in completed,
                echoStrike = MiniGameId.SHAPE_CHUTE in completed,
                amplifyOutput2 = MiniGameId.RING_CATCH in completed,
                pageResonance = MiniGameId.THE_FINAL_QUEUE in completed,
                completedMiniGamesCount = completed.size
            )
        }
    }
}

data class ActiveSystemsState(
    val upgradeRushTapsRemaining: Int = 0,
    val surgeNotchProgress: Int = 0,
    val focusChainStacks: Int = 0,
    val cadenceLevel: Float = 0f,
    val cadenceAnchorIntervalMs: Long = 0L,
    val lastTapTimestampMs: Long = 0L,
    val echoWindowsRemaining: Int = 0,
    val echoWindowOpenAtMs: Long = 0L,
    val echoWindowCloseAtMs: Long = 0L,
    val lastSurgeMultiplier: Double = 4.0,
    val rhythmReserveStored: BigInteger = BigInteger.ZERO,
    val rhythmReserveFillFraction: Float = 0f
)

data class TapInput(
    val nowMs: Long,
    val normDx: Float,
    val normDy: Float,
    val holdDurationMs: Long,
    val orbitalAngleDeg: Float
)

enum class CadenceBreakReason {
    NONE,
    TOO_FAST,
    PAUSED
}

data class TapOutcome(
    val nextState: ActiveSystemsState,
    val pointsEarned: BigInteger,
    val reserveSkimmed: BigInteger,
    val totalMultiplier: Double,
    val hitPrecisionCore: Boolean,
    val hitOrbitalPrecision: Boolean,
    val triggeredChargedPress: Boolean,
    val triggeredCycleSurge: Boolean,
    val triggeredEchoStrike: Boolean,
    val brokeFullFocusChain: Boolean,
    val cadenceBreakReason: CadenceBreakReason
)

/**
 * Evaluates a single intentional main-button tap across all unlocked single-tier active perks.
 */
object ActiveMechanicsEngine {

    const val PRECISION_CORE_RADIUS_RATIO = 0.44f
    private const val MIN_STEADY_INTERVAL_MS = 190L
    private const val MAX_STEADY_INTERVAL_MS = 1280L
    private const val ECHO_LEAD_MS = 220L
    private const val ECHO_WINDOW_WIDTH_MS = 460L

    fun evaluateTap(
        level: Int,
        perks: UnlockedPerks,
        state: ActiveSystemsState,
        input: TapInput
    ): TapOutcome {
        val basePoints = EconomyEngine.basePointsPerTap(level)
        var multiplier = perks.permanentActiveMultiplier()

        // 1. Precision Core + Orbital Precision + Focus Chain
        val distFromCenter = hypot(input.normDx.toDouble(), input.normDy.toDouble()).toFloat()
        val insideCore = distFromCenter <= PRECISION_CORE_RADIUS_RATIO
        var hitPrecision = false
        var hitOrbital = false
        var nextFocusStacks = state.focusChainStacks
        var brokeFullFocus = false

        if (perks.precisionCore) {
            if (insideCore) {
                hitPrecision = true
                if (perks.orbitalPrecision) {
                    val tapAngle = if (distFromCenter < 0.08f) {
                        270f
                    } else {
                        ((atan2(input.normDy.toDouble(), input.normDx.toDouble()) * 180.0 / PI) + 360.0).toFloat() % 360f
                    }
                    val angleDiff = shortestAngleDelta(tapAngle, input.orbitalAngleDeg)
                    if (angleDiff <= 38f) {
                        hitOrbital = true
                        multiplier *= 1.75
                    } else {
                        multiplier *= 1.25
                    }
                } else {
                    multiplier *= 1.25
                }

                if (perks.focusChain) {
                    nextFocusStacks = (state.focusChainStacks + 1).coerceAtMost(5)
                    multiplier *= 1.0 + (nextFocusStacks * 0.10)
                }
            } else {
                if (perks.focusChain && state.focusChainStacks >= 5) {
                    brokeFullFocus = true
                }
                nextFocusStacks = 0
            }
        }

        // 2. Adaptive Cadence Ring
        var nextCadenceLevel = state.cadenceLevel
        var nextAnchorMs = state.cadenceAnchorIntervalMs
        var cadenceBreak = CadenceBreakReason.NONE

        if (perks.cadenceRing) {
            val dt = if (state.lastTapTimestampMs > 0L) input.nowMs - state.lastTapTimestampMs else -1L
            if (dt <= 0L) {
                nextCadenceLevel = 0.08f
                nextAnchorMs = 0L
            } else if (dt < MIN_STEADY_INTERVAL_MS) {
                if (state.cadenceLevel >= 0.45f) cadenceBreak = CadenceBreakReason.TOO_FAST
                nextCadenceLevel = 0f
                nextAnchorMs = 0L
            } else if (dt > MAX_STEADY_INTERVAL_MS) {
                if (state.cadenceLevel >= 0.45f) cadenceBreak = CadenceBreakReason.PAUSED
                nextCadenceLevel = 0.08f
                nextAnchorMs = 0L
            } else if (nextAnchorMs == 0L) {
                nextAnchorMs = dt
                nextCadenceLevel = (state.cadenceLevel + 0.12f).coerceAtMost(1f)
            } else {
                val allowedDeviation = (nextAnchorMs * 0.28).coerceAtLeast(85.0)
                if (abs(dt - nextAnchorMs) <= allowedDeviation) {
                    nextAnchorMs = ((nextAnchorMs * 3L) + dt) / 4L
                    nextCadenceLevel = (state.cadenceLevel + 0.11f).coerceAtMost(1f)
                } else if (dt < nextAnchorMs - allowedDeviation) {
                    if (state.cadenceLevel >= 0.45f) cadenceBreak = CadenceBreakReason.TOO_FAST
                    nextCadenceLevel = 0f
                    nextAnchorMs = 0L
                } else {
                    if (state.cadenceLevel >= 0.45f) cadenceBreak = CadenceBreakReason.PAUSED
                    nextCadenceLevel = 0.08f
                    nextAnchorMs = dt
                }
            }
            val cadenceMult = 1.0 + (perks.maxCadenceMultiplier - 1.0) * nextCadenceLevel.toDouble()
            multiplier *= cadenceMult
        }

        // 3. Upgrade Rush
        var nextRushTaps = state.upgradeRushTapsRemaining
        if (perks.upgradeRush && nextRushTaps > 0) {
            multiplier *= perks.upgradeRushMultiplier
            nextRushTaps -= 1
        }

        // 4. Charged Press (0.8s hold -> 5x base strike)
        var triggeredCharged = false
        if (perks.chargedPress && input.holdDurationMs >= perks.chargedHoldMs) {
            triggeredCharged = true
            multiplier *= 5.0
        }

        // 5. Echo Strike
        var triggeredEcho = false
        var nextEchoRemaining = state.echoWindowsRemaining
        var nextEchoOpen = state.echoWindowOpenAtMs
        var nextEchoClose = state.echoWindowCloseAtMs

        if (perks.echoStrike && state.echoWindowsRemaining > 0) {
            if (input.nowMs in state.echoWindowOpenAtMs..state.echoWindowCloseAtMs) {
                triggeredEcho = true
                multiplier *= state.lastSurgeMultiplier
                nextEchoRemaining = 0
                nextEchoOpen = 0L
                nextEchoClose = 0L
            } else if (input.nowMs > state.echoWindowCloseAtMs) {
                nextEchoRemaining = 0
                nextEchoOpen = 0L
                nextEchoClose = 0L
            }
        }

        // 6. Cycle Surge (+ Tighter Surge)
        var triggeredSurge = false
        var nextSurgeProgress = state.surgeNotchProgress
        val nextLastSurgeMult = 4.0

        if (perks.cycleSurge) {
            val notches = perks.surgeNotchCount
            val incremented = state.surgeNotchProgress + 1
            if (incremented >= notches) {
                triggeredSurge = true
                nextSurgeProgress = 0
                multiplier *= 4.0
                if (perks.echoStrike) {
                    nextEchoRemaining = 1
                    nextEchoOpen = input.nowMs + ECHO_LEAD_MS
                    nextEchoClose = nextEchoOpen + ECHO_WINDOW_WIDTH_MS
                }
            } else {
                nextSurgeProgress = incremented
            }
        }

        val pointsEarned = EconomyEngine.multiplyPoints(basePoints, multiplier)

        // 7. Rhythm Reserve skimming at max Cadence Ring (15%)
        var skimmed = BigInteger.ZERO
        var nextReserveStored = state.rhythmReserveStored
        var nextReserveFill = state.rhythmReserveFillFraction
        if (perks.rhythmReserve && nextCadenceLevel >= 0.99f) {
            skimmed = EconomyEngine.multiplyPoints(pointsEarned, 0.15)
            val tankCap = EconomyEngine.multiplyPoints(
                basePoints,
                perks.permanentActiveMultiplier() * perks.maxCadenceMultiplier * 50.0
            ).max(BigInteger.valueOf(50L))
            val combined = nextReserveStored.add(skimmed)
            nextReserveStored = if (combined > tankCap) tankCap else combined
            nextReserveFill = (nextReserveStored.toDouble() / tankCap.toDouble()).toFloat().coerceIn(0f, 1f)
        } else if (perks.rhythmReserve && nextReserveStored > BigInteger.ZERO) {
            val tankCap = EconomyEngine.multiplyPoints(
                basePoints,
                perks.permanentActiveMultiplier() * perks.maxCadenceMultiplier * 50.0
            ).max(BigInteger.valueOf(50L))
            nextReserveFill = (nextReserveStored.toDouble() / tankCap.toDouble()).toFloat().coerceIn(0f, 1f)
        }

        val nextState = ActiveSystemsState(
            upgradeRushTapsRemaining = nextRushTaps,
            surgeNotchProgress = nextSurgeProgress,
            focusChainStacks = nextFocusStacks,
            cadenceLevel = nextCadenceLevel,
            cadenceAnchorIntervalMs = nextAnchorMs,
            lastTapTimestampMs = input.nowMs,
            echoWindowsRemaining = nextEchoRemaining,
            echoWindowOpenAtMs = nextEchoOpen,
            echoWindowCloseAtMs = nextEchoClose,
            lastSurgeMultiplier = nextLastSurgeMult,
            rhythmReserveStored = nextReserveStored,
            rhythmReserveFillFraction = nextReserveFill
        )

        return TapOutcome(
            nextState = nextState,
            pointsEarned = pointsEarned,
            reserveSkimmed = skimmed,
            totalMultiplier = multiplier,
            hitPrecisionCore = hitPrecision,
            hitOrbitalPrecision = hitOrbital,
            triggeredChargedPress = triggeredCharged,
            triggeredCycleSurge = triggeredSurge,
            triggeredEchoStrike = triggeredEcho,
            brokeFullFocusChain = brokeFullFocus,
            cadenceBreakReason = cadenceBreak
        )
    }

    fun withdrawReserve(state: ActiveSystemsState): Pair<BigInteger, ActiveSystemsState> {
        if (state.rhythmReserveStored <= BigInteger.ZERO) return BigInteger.ZERO to state
        return state.rhythmReserveStored to state.copy(
            rhythmReserveStored = BigInteger.ZERO,
            rhythmReserveFillFraction = 0f
        )
    }

    fun onAmplifyPurchased(perks: UnlockedPerks, state: ActiveSystemsState): ActiveSystemsState {
        return if (perks.upgradeRush) {
            state.copy(upgradeRushTapsRemaining = perks.upgradeRushTapLimit)
        } else {
            state
        }
    }

    private fun shortestAngleDelta(a: Float, b: Float): Float {
        val diff = ((a - b + 540f) % 360f) - 180f
        return abs(diff)
    }
}
