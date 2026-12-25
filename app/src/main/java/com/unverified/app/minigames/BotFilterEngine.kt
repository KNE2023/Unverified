package com.unverified.app.minigames

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

@Serializable
enum class BotFilterPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    COMPLETED_ENDLESS_LEVEL_3
}

/**
 * Persisted linear state for Mini Game 6 (Bot Filter).
 * One-way progression: ROUND_0 -> LEVEL_1 -> LEVEL_2 -> LEVEL_3 -> COMPLETED_ENDLESS_LEVEL_3.
 */
@Serializable
data class BotFilterState(
    val phase: BotFilterPhase = BotFilterPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val batchesAudited: Int = 0,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float
        get() = if (phase == BotFilterPhase.ROUND_0) {
            (round0Clicks.coerceIn(0, BotFilterEngine.ROUND_0_TARGET)) / BotFilterEngine.ROUND_0_TARGET.toFloat()
        } else {
            1f
        }

    val isRound0ButtonActive: Boolean
        get() = phase == BotFilterPhase.ROUND_0

    val areActionButtonsEnabled: Boolean
        get() = phase != BotFilterPhase.ROUND_0 && !awaitingAdvance

    val actionButtonsAlpha: Float
        get() = when {
            phase == BotFilterPhase.ROUND_0 -> 0f
            awaitingAdvance -> 0.2f
            else -> 1f
        }

    val advanceButtonLabel: String?
        get() = when {
            awaitingAdvance && phase == BotFilterPhase.LEVEL_1 -> "LEVEL 2"
            awaitingAdvance && phase == BotFilterPhase.LEVEL_2 -> "LEVEL 3"
            else -> null
        }

    val requiredHumansPerBatch: Int
        get() = BotFilterEngine.configFor(phase).requiredHumansPerBatch
}

data class BotFilterLevelConfig(
    val singleHumans: Int,
    val doubleHumans: Int,
    val tripleHumans: Int,
    val redBots: Int,
    val gateWidthFraction: Float,
    val travelTimeSlowSec: Float,
    val travelTimeFastSec: Float
) {
    val requiredHumansPerBatch: Int get() = singleHumans + doubleHumans + tripleHumans
    val totalCardsPerBatch: Int get() = requiredHumansPerBatch + redBots
}

data class ProfileCardSpec(
    val isBot: Boolean,
    val rings: Int // 0 for bot, 1..3 for human
)

data class ActiveProfileCard(
    val id: Long,
    val x: Float, // 0.0 (left edge) -> 1.0 (right edge)
    val isBot: Boolean,
    val totalRings: Int,
    val remainingRings: Int,
    val verified: Boolean = false
)

data class BotFilterRuntime(
    val deck: List<ProfileCardSpec> = emptyList(),
    val activeCards: List<ActiveProfileCard> = emptyList(),
    val batchProgress: Int = 0,
    val totalVerifiedInPhase: Int = 0,
    val timeSinceLastQueueSec: Float = 1.0f,
    val streamStarted: Boolean = false,
    val nextCardId: Long = 1L
)

enum class BotFilterStepEvent {
    NONE,
    CARD_QUEUED,
    RING_STRIPPED,
    HUMAN_VERIFIED,
    BATCH_COMPLETED,
    RED_X_MISTAKE
}

data class BotFilterRuntimeResult(
    val runtime: BotFilterRuntime,
    val events: List<BotFilterStepEvent>
)

enum class BotFilterTransitionEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    BATCH_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED
}

data class BotFilterTransitionResult(
    val nextState: BotFilterState,
    val effect: BotFilterTransitionEffect
)

/**
 * Pure deterministic engine for Mini Game 6 (Bot Filter).
 * - Shuffled deterministic batch decks (L1: 10 single; L2: 6 single + 6 double + 4 bots;
 *   L3/Endless: 3 single + 6 double + 6 triple + 6 bots with alternating 1.20s / 0.95s travel time every 5 verified).
 * - 0.20s spacing guard on QUEUE; auto-refill from next batch deck so flow never stalls.
 */
object BotFilterEngine {

    const val ROUND_0_TARGET = 350
    const val TARGET_BATCHES_PER_LEVEL = 100
    const val GATE_CENTER_X = 0.65f
    const val CARD_HALF_W = 0.036f
    const val MIN_QUEUE_SPACING_SEC = 0.20f

    private val LEVEL_1_CONFIG = BotFilterLevelConfig(
        singleHumans = 10,
        doubleHumans = 0,
        tripleHumans = 0,
        redBots = 0,
        gateWidthFraction = 0.22f,
        travelTimeSlowSec = 1.45f,
        travelTimeFastSec = 1.45f
    )
    private val LEVEL_2_CONFIG = BotFilterLevelConfig(
        singleHumans = 6,
        doubleHumans = 6,
        tripleHumans = 0,
        redBots = 4,
        gateWidthFraction = 0.19f,
        travelTimeSlowSec = 1.25f,
        travelTimeFastSec = 1.25f
    )
    private val LEVEL_3_CONFIG = BotFilterLevelConfig(
        singleHumans = 3,
        doubleHumans = 6,
        tripleHumans = 6,
        redBots = 6,
        gateWidthFraction = 0.17f,
        travelTimeSlowSec = 1.20f,
        travelTimeFastSec = 0.95f
    )

    fun configFor(phase: BotFilterPhase): BotFilterLevelConfig = when (phase) {
        BotFilterPhase.ROUND_0, BotFilterPhase.LEVEL_1 -> LEVEL_1_CONFIG
        BotFilterPhase.LEVEL_2 -> LEVEL_2_CONFIG
        BotFilterPhase.LEVEL_3, BotFilterPhase.COMPLETED_ENDLESS_LEVEL_3 -> LEVEL_3_CONFIG
    }

    fun currentTravelTimeSec(phase: BotFilterPhase, totalVerifiedInPhase: Int): Float {
        val cfg = configFor(phase)
        if (cfg.travelTimeSlowSec == cfg.travelTimeFastSec) return cfg.travelTimeSlowSec
        // Alternate smoothly between 1.20s and 0.95s every 5 verified profiles
        return if ((totalVerifiedInPhase / 5) % 2 == 0) cfg.travelTimeSlowSec else cfg.travelTimeFastSec
    }

    fun buildShuffledBatchDeck(phase: BotFilterPhase, rng: Random = Random.Default): List<ProfileCardSpec> {
        val cfg = configFor(phase)
        val deck = mutableListOf<ProfileCardSpec>()
        repeat(cfg.singleHumans) { deck.add(ProfileCardSpec(isBot = false, rings = 1)) }
        repeat(cfg.doubleHumans) { deck.add(ProfileCardSpec(isBot = false, rings = 2)) }
        repeat(cfg.tripleHumans) { deck.add(ProfileCardSpec(isBot = false, rings = 3)) }
        repeat(cfg.redBots) { deck.add(ProfileCardSpec(isBot = true, rings = 0)) }
        deck.shuffle(rng)
        return deck
    }

    fun initialRuntime(phase: BotFilterPhase, rng: Random = Random.Default): BotFilterRuntime {
        return BotFilterRuntime(
            deck = buildShuffledBatchDeck(phase, rng),
            activeCards = emptyList(),
            batchProgress = 0,
            totalVerifiedInPhase = 0,
            timeSinceLastQueueSec = 1.0f,
            streamStarted = false,
            nextCardId = 1L
        )
    }

    // ==================== PERSISTED LINEAR TRANSITIONS ====================

    fun tapRound0(state: BotFilterState): BotFilterTransitionResult {
        if (!state.isRound0ButtonActive) {
            return BotFilterTransitionResult(state, BotFilterTransitionEffect.NONE)
        }
        val nextClicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(
            round0Clicks = nextClicks,
            totalTaps = state.totalTaps + 1L
        )
        if (nextClicks >= ROUND_0_TARGET) {
            return BotFilterTransitionResult(
                counted.copy(
                    phase = BotFilterPhase.LEVEL_1,
                    batchesAudited = 0,
                    awaitingAdvance = false
                ),
                BotFilterTransitionEffect.ROUND0_COMPLETE
            )
        }
        return BotFilterTransitionResult(counted, BotFilterTransitionEffect.ROUND0_CLICK)
    }

    fun recordBatchCompleted(state: BotFilterState): BotFilterTransitionResult {
        if (!state.areActionButtonsEnabled) {
            return BotFilterTransitionResult(state, BotFilterTransitionEffect.NONE)
        }
        val nextBatches = state.batchesAudited + 1
        return when (state.phase) {
            BotFilterPhase.LEVEL_1, BotFilterPhase.LEVEL_2 -> {
                if (nextBatches >= TARGET_BATCHES_PER_LEVEL) {
                    BotFilterTransitionResult(
                        state.copy(
                            batchesAudited = TARGET_BATCHES_PER_LEVEL,
                            awaitingAdvance = true
                        ),
                        BotFilterTransitionEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    BotFilterTransitionResult(
                        state.copy(batchesAudited = nextBatches),
                        BotFilterTransitionEffect.BATCH_COMPLETED
                    )
                }
            }

            BotFilterPhase.LEVEL_3 -> {
                if (nextBatches >= TARGET_BATCHES_PER_LEVEL) {
                    BotFilterTransitionResult(
                        state.copy(
                            phase = BotFilterPhase.COMPLETED_ENDLESS_LEVEL_3,
                            batchesAudited = TARGET_BATCHES_PER_LEVEL,
                            awaitingAdvance = false,
                            completed = true
                        ),
                        BotFilterTransitionEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    BotFilterTransitionResult(
                        state.copy(batchesAudited = nextBatches),
                        BotFilterTransitionEffect.BATCH_COMPLETED
                    )
                }
            }

            BotFilterPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                BotFilterTransitionResult(
                    state.copy(batchesAudited = nextBatches),
                    BotFilterTransitionEffect.BATCH_COMPLETED
                )
            }

            BotFilterPhase.ROUND_0 -> BotFilterTransitionResult(state, BotFilterTransitionEffect.NONE)
        }
    }

    fun tapAdvance(state: BotFilterState): BotFilterTransitionResult {
        if (!state.awaitingAdvance) {
            return BotFilterTransitionResult(state, BotFilterTransitionEffect.NONE)
        }
        val nextPhase = when (state.phase) {
            BotFilterPhase.LEVEL_1 -> BotFilterPhase.LEVEL_2
            BotFilterPhase.LEVEL_2 -> BotFilterPhase.LEVEL_3
            else -> return BotFilterTransitionResult(state, BotFilterTransitionEffect.NONE)
        }
        return BotFilterTransitionResult(
            state.copy(
                phase = nextPhase,
                batchesAudited = 0,
                awaitingAdvance = false,
                totalTaps = state.totalTaps + 1L
            ),
            BotFilterTransitionEffect.ADVANCED_LEVEL
        )
    }

    // ==================== LIVE QUEUE / VERIFY & STREAM SIMULATION ====================

    fun overlapsVerifyGate(cardX: Float, phase: BotFilterPhase): Boolean {
        val halfGate = configFor(phase).gateWidthFraction / 2f
        return abs(cardX - GATE_CENTER_X) <= (halfGate + CARD_HALF_W)
    }

    fun tapQueue(
        runtime: BotFilterRuntime,
        phase: BotFilterPhase,
        rng: Random = Random.Default
    ): BotFilterRuntimeResult {
        if (runtime.timeSinceLastQueueSec < MIN_QUEUE_SPACING_SEC) {
            // Respect 0.20s minimum spacing guard so cards never overlap
            return BotFilterRuntimeResult(runtime, emptyList())
        }
        val currentDeck = if (runtime.deck.isEmpty()) buildShuffledBatchDeck(phase, rng) else runtime.deck
        val spec = currentDeck.first()
        val remainingDeck = currentDeck.drop(1)
        val newCard = ActiveProfileCard(
            id = runtime.nextCardId,
            x = 0f,
            isBot = spec.isBot,
            totalRings = spec.rings,
            remainingRings = spec.rings,
            verified = false
        )
        return BotFilterRuntimeResult(
            runtime.copy(
                deck = remainingDeck,
                activeCards = runtime.activeCards + newCard,
                timeSinceLastQueueSec = 0f,
                streamStarted = true,
                nextCardId = runtime.nextCardId + 1L
            ),
            listOf(BotFilterStepEvent.CARD_QUEUED)
        )
    }

    fun tapVerify(
        runtime: BotFilterRuntime,
        phase: BotFilterPhase,
        rng: Random = Random.Default
    ): BotFilterRuntimeResult {
        if (!runtime.streamStarted) {
            // Ignore pre-start verify taps before player releases first card
            return BotFilterRuntimeResult(runtime, emptyList())
        }
        val candidates = runtime.activeCards
            .filter { !it.verified && overlapsVerifyGate(it.x, phase) }
            .sortedBy { abs(it.x - GATE_CENTER_X) }

        val target = candidates.firstOrNull()
        if (target == null || target.isBot) {
            // Empty gate OR Red Bot Profile -> Red X! Clear stream, rebuild shuffled batch deck, reset batch bar to 0
            val reset = BotFilterRuntime(
                deck = buildShuffledBatchDeck(phase, rng),
                activeCards = emptyList(),
                batchProgress = 0,
                totalVerifiedInPhase = runtime.totalVerifiedInPhase,
                timeSinceLastQueueSec = 1.0f,
                streamStarted = true,
                nextCardId = runtime.nextCardId
            )
            return BotFilterRuntimeResult(reset, listOf(BotFilterStepEvent.RED_X_MISTAKE))
        }

        val nextRemaining = (target.remainingRings - 1).coerceAtLeast(0)
        val isNowVerified = nextRemaining == 0
        val updatedCards = runtime.activeCards.map { card ->
            if (card.id == target.id) {
                card.copy(remainingRings = nextRemaining, verified = isNowVerified)
            } else {
                card
            }
        }

        if (!isNowVerified) {
            return BotFilterRuntimeResult(
                runtime.copy(activeCards = updatedCards),
                listOf(BotFilterStepEvent.RING_STRIPPED)
            )
        }

        val cfg = configFor(phase)
        val nextBatchProg = runtime.batchProgress + 1
        val nextTotalVerified = runtime.totalVerifiedInPhase + 1
        if (nextBatchProg >= cfg.requiredHumansPerBatch) {
            return BotFilterRuntimeResult(
                runtime.copy(
                    activeCards = updatedCards,
                    batchProgress = 0,
                    totalVerifiedInPhase = nextTotalVerified
                ),
                listOf(BotFilterStepEvent.BATCH_COMPLETED)
            )
        }

        return BotFilterRuntimeResult(
            runtime.copy(
                activeCards = updatedCards,
                batchProgress = nextBatchProg,
                totalVerifiedInPhase = nextTotalVerified
            ),
            listOf(BotFilterStepEvent.HUMAN_VERIFIED)
        )
    }

    fun tick(
        runtime: BotFilterRuntime,
        phase: BotFilterPhase,
        dtSec: Float,
        rng: Random = Random.Default
    ): BotFilterRuntimeResult {
        if (!runtime.streamStarted || phase == BotFilterPhase.ROUND_0 || dtSec <= 0f) {
            return BotFilterRuntimeResult(runtime, emptyList())
        }

        val cfg = configFor(phase)
        val travelSec = currentTravelTimeSec(phase, runtime.totalVerifiedInPhase)
        val speedPerSec = GATE_CENTER_X / travelSec
        val dx = speedPerSec * dtSec
        val gateRightEdge = GATE_CENTER_X + cfg.gateWidthFraction / 2f

        val moved = runtime.activeCards.map { it.copy(x = it.x + dx) }

        // Check if any unverified white Human Profile slid past the right edge of the Verify Gate
        val missedHuman = moved.any { !it.isBot && !it.verified && (it.x - CARD_HALF_W) > gateRightEdge }
        if (missedHuman) {
            val reset = BotFilterRuntime(
                deck = buildShuffledBatchDeck(phase, rng),
                activeCards = emptyList(),
                batchProgress = 0,
                totalVerifiedInPhase = runtime.totalVerifiedInPhase,
                timeSinceLastQueueSec = 1.0f,
                streamStarted = true,
                nextCardId = runtime.nextCardId
            )
            return BotFilterRuntimeResult(reset, listOf(BotFilterStepEvent.RED_X_MISTAKE))
        }

        val surviving = moved.filter { it.x <= 1.12f }
        return BotFilterRuntimeResult(
            runtime.copy(
                activeCards = surviving,
                timeSinceLastQueueSec = (runtime.timeSinceLastQueueSec + dtSec).coerceAtMost(2f)
            ),
            emptyList()
        )
    }
}
