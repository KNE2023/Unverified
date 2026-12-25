package com.unverified.app.minigames

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

@Serializable
enum class BiometricRingPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    LEVEL_4,
    LEVEL_5,
    COMPLETED_ENDLESS_LEVEL_5
}

/**
 * Persisted linear 5-level state for Mini Game 14 (Biometric Ring).
 * One-way progression: ROUND_0 -> LEVEL_1 -> LEVEL_2 -> LEVEL_3 -> LEVEL_4 -> LEVEL_5 -> COMPLETED_ENDLESS_LEVEL_5.
 */
@Serializable
data class BiometricRingState(
    val phase: BiometricRingPhase = BiometricRingPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val scansVerified: Int = 0,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float
        get() = if (phase == BiometricRingPhase.ROUND_0) {
            (round0Clicks.coerceIn(0, BiometricRingEngine.ROUND_0_TARGET)) / BiometricRingEngine.ROUND_0_TARGET.toFloat()
        } else {
            1f
        }

    val isRound0ButtonActive: Boolean
        get() = phase == BiometricRingPhase.ROUND_0

    val areActionButtonsEnabled: Boolean
        get() = phase != BiometricRingPhase.ROUND_0 && !awaitingAdvance

    val actionButtonsAlpha: Float
        get() = when {
            phase == BiometricRingPhase.ROUND_0 -> 0f
            awaitingAdvance -> 0.2f
            else -> 1f
        }

    val advanceButtonLabel: String?
        get() = when {
            awaitingAdvance && phase == BiometricRingPhase.LEVEL_1 -> "LEVEL 2"
            awaitingAdvance && phase == BiometricRingPhase.LEVEL_2 -> "LEVEL 3"
            awaitingAdvance && phase == BiometricRingPhase.LEVEL_3 -> "LEVEL 4"
            awaitingAdvance && phase == BiometricRingPhase.LEVEL_4 -> "LEVEL 5"
            else -> null
        }

    val checkpointsPerScan: Int
        get() = BiometricRingEngine.configFor(phase).checkpointsPerScan
}

data class BiometricLevelConfig(
    val checkpointsPerScan: Int,
    val baseSpeedDegPerSec: Float,
    val speedStepDegPerCheckpoint: Float,
    val nodeWidthDeg: Float,
    val shieldedCountPerScan: Int,
    val isTwinNodes: Boolean = false,
    val doubleRingCountPerScan: Int = 0,
    val firewallSpeedDegPerSec: Float = 0f
)

data class SyncNode(
    val id: Long,
    val centerDeg: Float,
    val widthDeg: Float,
    /** 0 = none, -1 = 14° red Spoof Shield on CCW edge, +1 = 14° red Spoof Shield on CW edge. */
    val spoofShieldSide: Int = 0,
    val isDoubleRing2FA: Boolean = false
)

enum class PlannedSpawnType {
    NORMAL,
    SHIELDED,
    DOUBLE_RING_2FA
}

data class BiometricRingRuntime(
    val dotAngleDeg: Float = 0f, // 0° = 12 o'clock, clockwise positive
    val dotDirection: Int = 1, // +1 = CW, -1 = CCW
    val checkpoints: Int = 0,
    val nodes: List<SyncNode> = emptyList(),
    val spawnQueue: List<PlannedSpawnType> = emptyList(),
    val firewallCenterDeg: Float? = null,
    val firewallDirection: Int = -1,
    val awaitingFirstTap: Boolean = true,
    val nextNodeId: Long = 1L
)

enum class BiometricStepEvent {
    NONE,
    FLIPPED,
    DOUBLE_RING_STRIPPED,
    NODE_CAPTURED,
    SCAN_COMPLETED,
    RED_X_MISTAKE
}

data class BiometricRuntimeResult(
    val runtime: BiometricRingRuntime,
    val events: List<BiometricStepEvent>
)

enum class BiometricTransitionEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    SCAN_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED
}

data class BiometricTransitionResult(
    val nextState: BiometricRingState,
    val effect: BiometricTransitionEffect
)

/**
 * Pure deterministic 5-level engine for Mini Game 14 (Biometric Ring).
 * - L1: 10 cp, 200°/s, 38° node
 * - L2: 12 cp, 230°/s, 34° node, 6/12 facing 14° Spoof Shields
 * - L3: 14 cp, 240°/s (+5°/cp), 32° node, 8/14 facing Spoof Shields
 * - L4: 16 cp, 255°/s (+5°/cp), 30° Twin Nodes (140°–180° apart, 8/16 closer node shielded), 20° Firewall Arc @ 75°/s
 * - L5/Endless: 20 cp, 275°/s (+4°/cp), 28° node, 6 guarded single + 7 Double Ring 2FA nodes, 20° Firewall Arc @ 90°/s
 */
object BiometricRingEngine {

    const val ROUND_0_TARGET = 750
    const val TARGET_SCANS_PER_LEVEL = 100
    const val SPOOF_SHIELD_WIDTH_DEG = 14f
    const val FIREWALL_ARC_WIDTH_DEG = 20f
    const val DOT_HIT_HALF_DEG = 4f

    private val LEVEL_1_CONFIG = BiometricLevelConfig(
        checkpointsPerScan = 10,
        baseSpeedDegPerSec = 200f,
        speedStepDegPerCheckpoint = 0f,
        nodeWidthDeg = 38f,
        shieldedCountPerScan = 0
    )
    private val LEVEL_2_CONFIG = BiometricLevelConfig(
        checkpointsPerScan = 12,
        baseSpeedDegPerSec = 230f,
        speedStepDegPerCheckpoint = 0f,
        nodeWidthDeg = 34f,
        shieldedCountPerScan = 6
    )
    private val LEVEL_3_CONFIG = BiometricLevelConfig(
        checkpointsPerScan = 14,
        baseSpeedDegPerSec = 240f,
        speedStepDegPerCheckpoint = 5f,
        nodeWidthDeg = 32f,
        shieldedCountPerScan = 8
    )
    private val LEVEL_4_CONFIG = BiometricLevelConfig(
        checkpointsPerScan = 16,
        baseSpeedDegPerSec = 255f,
        speedStepDegPerCheckpoint = 5f,
        nodeWidthDeg = 30f,
        shieldedCountPerScan = 8,
        isTwinNodes = true,
        firewallSpeedDegPerSec = 75f
    )
    private val LEVEL_5_CONFIG = BiometricLevelConfig(
        checkpointsPerScan = 20,
        baseSpeedDegPerSec = 275f,
        speedStepDegPerCheckpoint = 4f,
        nodeWidthDeg = 28f,
        shieldedCountPerScan = 6,
        doubleRingCountPerScan = 7,
        firewallSpeedDegPerSec = 90f
    )

    fun configFor(phase: BiometricRingPhase): BiometricLevelConfig = when (phase) {
        BiometricRingPhase.ROUND_0, BiometricRingPhase.LEVEL_1 -> LEVEL_1_CONFIG
        BiometricRingPhase.LEVEL_2 -> LEVEL_2_CONFIG
        BiometricRingPhase.LEVEL_3 -> LEVEL_3_CONFIG
        BiometricRingPhase.LEVEL_4 -> LEVEL_4_CONFIG
        BiometricRingPhase.LEVEL_5, BiometricRingPhase.COMPLETED_ENDLESS_LEVEL_5 -> LEVEL_5_CONFIG
    }

    fun normalizeDeg(deg: Float): Float {
        val m = deg % 360f
        return if (m < 0f) m + 360f else m
    }

    /** Signed shortest delta from `fromDeg` to `toDeg` in (-180, +180]. */
    fun signedAngleDelta(fromDeg: Float, toDeg: Float): Float {
        var d = (toDeg - fromDeg) % 360f
        if (d > 180f) d -= 360f
        if (d <= -180f) d += 360f
        return d
    }

    fun angleDistance(a: Float, b: Float): Float = abs(signedAngleDelta(a, b))

    fun currentDotSpeedDegPerSec(phase: BiometricRingPhase, checkpoints: Int): Float {
        val cfg = configFor(phase)
        return cfg.baseSpeedDegPerSec + cfg.speedStepDegPerCheckpoint * checkpoints.coerceAtLeast(0)
    }

    fun buildScanQueue(phase: BiometricRingPhase, rng: Random = Random.Default): List<PlannedSpawnType> {
        val cfg = configFor(phase)
        val queue = mutableListOf<PlannedSpawnType>()
        if (cfg.doubleRingCountPerScan > 0) {
            // Level 5: 6 guarded single nodes (1 cp) + 7 Double Ring 2FA nodes (2 cp) = 20 checkpoints
            repeat(cfg.shieldedCountPerScan) { queue.add(PlannedSpawnType.SHIELDED) }
            repeat(cfg.doubleRingCountPerScan) { queue.add(PlannedSpawnType.DOUBLE_RING_2FA) }
        } else {
            val normalCount = (cfg.checkpointsPerScan - cfg.shieldedCountPerScan).coerceAtLeast(0)
            repeat(cfg.shieldedCountPerScan) { queue.add(PlannedSpawnType.SHIELDED) }
            repeat(normalCount) { queue.add(PlannedSpawnType.NORMAL) }
        }
        queue.shuffle(rng)
        return queue
    }

    fun initialRuntime(phase: BiometricRingPhase, rng: Random = Random.Default): BiometricRingRuntime {
        val cfg = configFor(phase)
        val queue = buildScanQueue(phase, rng)
        val base = BiometricRingRuntime(
            dotAngleDeg = 0f, // Stationary at 12 o'clock until first tap
            dotDirection = 1,
            checkpoints = 0,
            nodes = emptyList(),
            spawnQueue = queue,
            firewallCenterDeg = if (cfg.firewallSpeedDegPerSec > 0f) 180f else null,
            firewallDirection = -1,
            awaitingFirstTap = true,
            nextNodeId = 1L
        )
        return spawnNextNodes(base, phase, minOffsetDeg = 110f, maxOffsetDeg = 160f, rng = rng)
    }

    private fun spawnNextNodes(
        rt: BiometricRingRuntime,
        phase: BiometricRingPhase,
        minOffsetDeg: Float = 90f,
        maxOffsetDeg: Float = 160f,
        rng: Random
    ): BiometricRingRuntime {
        val cfg = configFor(phase)
        val queue = if (rt.spawnQueue.isEmpty()) buildScanQueue(phase, rng) else rt.spawnQueue
        val nextType = queue.first()
        val remainingQueue = queue.drop(1)
        var nextId = rt.nextNodeId

        val offset = minOffsetDeg + rng.nextFloat() * (maxOffsetDeg - minOffsetDeg)
        // Spawn ahead in dot's current travel direction so facing Spoof Shield sits cleanly on -dotDirection edge
        val primaryCenter = normalizeDeg(rt.dotAngleDeg + rt.dotDirection * offset)
        val facingShieldSide = if (nextType == PlannedSpawnType.SHIELDED) -rt.dotDirection else 0

        val nodes = if (cfg.isTwinNodes) {
            val separation = 140f + rng.nextFloat() * 40f // 140° to 180° apart
            val secondCenter = normalizeDeg(primaryCenter + rt.dotDirection * separation)
            listOf(
                SyncNode(
                    id = nextId++,
                    centerDeg = primaryCenter,
                    widthDeg = cfg.nodeWidthDeg,
                    spoofShieldSide = facingShieldSide,
                    isDoubleRing2FA = false
                ),
                SyncNode(
                    id = nextId++,
                    centerDeg = secondCenter,
                    widthDeg = cfg.nodeWidthDeg,
                    spoofShieldSide = 0,
                    isDoubleRing2FA = false
                )
            )
        } else {
            listOf(
                SyncNode(
                    id = nextId++,
                    centerDeg = primaryCenter,
                    widthDeg = cfg.nodeWidthDeg,
                    spoofShieldSide = facingShieldSide,
                    isDoubleRing2FA = nextType == PlannedSpawnType.DOUBLE_RING_2FA
                )
            )
        }

        return rt.copy(
            nodes = nodes,
            spawnQueue = remainingQueue,
            nextNodeId = nextId
        )
    }

    // ==================== PERSISTED LINEAR TRANSITIONS ====================

    fun tapRound0(state: BiometricRingState): BiometricTransitionResult {
        if (!state.isRound0ButtonActive) {
            return BiometricTransitionResult(state, BiometricTransitionEffect.NONE)
        }
        val nextClicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(
            round0Clicks = nextClicks,
            totalTaps = state.totalTaps + 1L
        )
        if (nextClicks >= ROUND_0_TARGET) {
            return BiometricTransitionResult(
                counted.copy(
                    phase = BiometricRingPhase.LEVEL_1,
                    scansVerified = 0,
                    awaitingAdvance = false
                ),
                BiometricTransitionEffect.ROUND0_COMPLETE
            )
        }
        return BiometricTransitionResult(counted, BiometricTransitionEffect.ROUND0_CLICK)
    }

    fun recordScanCompleted(state: BiometricRingState): BiometricTransitionResult {
        if (!state.areActionButtonsEnabled) {
            return BiometricTransitionResult(state, BiometricTransitionEffect.NONE)
        }
        val nextScans = state.scansVerified + 1
        return when (state.phase) {
            BiometricRingPhase.LEVEL_1,
            BiometricRingPhase.LEVEL_2,
            BiometricRingPhase.LEVEL_3,
            BiometricRingPhase.LEVEL_4 -> {
                if (nextScans >= TARGET_SCANS_PER_LEVEL) {
                    BiometricTransitionResult(
                        state.copy(
                            scansVerified = TARGET_SCANS_PER_LEVEL,
                            awaitingAdvance = true
                        ),
                        BiometricTransitionEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    BiometricTransitionResult(
                        state.copy(scansVerified = nextScans),
                        BiometricTransitionEffect.SCAN_COMPLETED
                    )
                }
            }

            BiometricRingPhase.LEVEL_5 -> {
                if (nextScans >= TARGET_SCANS_PER_LEVEL) {
                    BiometricTransitionResult(
                        state.copy(
                            phase = BiometricRingPhase.COMPLETED_ENDLESS_LEVEL_5,
                            scansVerified = TARGET_SCANS_PER_LEVEL,
                            awaitingAdvance = false,
                            completed = true
                        ),
                        BiometricTransitionEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    BiometricTransitionResult(
                        state.copy(scansVerified = nextScans),
                        BiometricTransitionEffect.SCAN_COMPLETED
                    )
                }
            }

            BiometricRingPhase.COMPLETED_ENDLESS_LEVEL_5 -> {
                BiometricTransitionResult(
                    state.copy(scansVerified = nextScans),
                    BiometricTransitionEffect.SCAN_COMPLETED
                )
            }

            BiometricRingPhase.ROUND_0 -> BiometricTransitionResult(state, BiometricTransitionEffect.NONE)
        }
    }

    fun tapAdvance(state: BiometricRingState): BiometricTransitionResult {
        if (!state.awaitingAdvance) {
            return BiometricTransitionResult(state, BiometricTransitionEffect.NONE)
        }
        val nextPhase = when (state.phase) {
            BiometricRingPhase.LEVEL_1 -> BiometricRingPhase.LEVEL_2
            BiometricRingPhase.LEVEL_2 -> BiometricRingPhase.LEVEL_3
            BiometricRingPhase.LEVEL_3 -> BiometricRingPhase.LEVEL_4
            BiometricRingPhase.LEVEL_4 -> BiometricRingPhase.LEVEL_5
            else -> return BiometricTransitionResult(state, BiometricTransitionEffect.NONE)
        }
        return BiometricTransitionResult(
            state.copy(
                phase = nextPhase,
                scansVerified = 0,
                awaitingAdvance = false,
                totalTaps = state.totalTaps + 1L
            ),
            BiometricTransitionEffect.ADVANCED_LEVEL
        )
    }

    // ==================== LIVE SYNC / FLIP & ORBIT SIMULATION ====================

    fun isDotOverlappingNode(dotDeg: Float, node: SyncNode): Boolean {
        return angleDistance(dotDeg, node.centerDeg) <= (node.widthDeg / 2f + DOT_HIT_HALF_DEG)
    }

    fun spoofShieldCenterDeg(node: SyncNode): Float? {
        if (node.spoofShieldSide == 0) return null
        val offset = node.widthDeg / 2f + SPOOF_SHIELD_WIDTH_DEG / 2f
        return normalizeDeg(node.centerDeg + node.spoofShieldSide * offset)
    }

    private fun resetCurrentScanAfterMistake(
        rt: BiometricRingRuntime,
        phase: BiometricRingPhase,
        rng: Random
    ): BiometricRingRuntime {
        val cfg = configFor(phase)
        val clean = rt.copy(
            checkpoints = 0,
            spawnQueue = buildScanQueue(phase, rng),
            firewallCenterDeg = if (cfg.firewallSpeedDegPerSec > 0f) normalizeDeg(rt.dotAngleDeg + 180f) else null,
            awaitingFirstTap = false
        )
        // Fresh safe Sync Node at least 110° away from dot's current angle
        return spawnNextNodes(clean, phase, minOffsetDeg = 110f, maxOffsetDeg = 160f, rng = rng)
    }

    fun tapFlip(runtime: BiometricRingRuntime): BiometricRuntimeResult {
        if (runtime.awaitingFirstTap) {
            // First tap starts rotation cleanly in reverse direction
            return BiometricRuntimeResult(
                runtime.copy(dotDirection = -runtime.dotDirection, awaitingFirstTap = false),
                listOf(BiometricStepEvent.FLIPPED)
            )
        }
        return BiometricRuntimeResult(
            runtime.copy(dotDirection = -runtime.dotDirection),
            listOf(BiometricStepEvent.FLIPPED)
        )
    }

    fun tapSync(
        runtime: BiometricRingRuntime,
        phase: BiometricRingPhase,
        rng: Random = Random.Default
    ): BiometricRuntimeResult {
        if (runtime.awaitingFirstTap) {
            // First tap starts rotation cleanly from 12 o'clock without penalizing
            return BiometricRuntimeResult(
                runtime.copy(awaitingFirstTap = false),
                emptyList()
            )
        }

        val hitNode = runtime.nodes.firstOrNull { isDotOverlappingNode(runtime.dotAngleDeg, it) }
        if (hitNode == null) {
            // Tapped SYNC outside any active white Sync Node -> Red X!
            return BiometricRuntimeResult(
                resetCurrentScanAfterMistake(runtime, phase, rng),
                listOf(BiometricStepEvent.RED_X_MISTAKE)
            )
        }

        val cfg = configFor(phase)
        val nextCheckpoints = runtime.checkpoints + 1
        val reversedDir = -runtime.dotDirection

        // Level 5 Double Ring 2FA Node (first hit): strip outer arc, award 1 checkpoint, reverse outward without moving node!
        if (hitNode.isDoubleRing2FA && nextCheckpoints < cfg.checkpointsPerScan) {
            val strippedNode = hitNode.copy(isDoubleRing2FA = false)
            val updatedNodes = runtime.nodes.map { if (it.id == hitNode.id) strippedNode else it }
            // Kick dot cleanly just outside the arc in the reversed outward direction to set up FLIP -> SYNC burst
            val outwardAngle = normalizeDeg(hitNode.centerDeg + reversedDir * (hitNode.widthDeg / 2f + 16f))
            return BiometricRuntimeResult(
                runtime.copy(
                    dotAngleDeg = outwardAngle,
                    dotDirection = reversedDir,
                    checkpoints = nextCheckpoints,
                    nodes = updatedNodes
                ),
                listOf(BiometricStepEvent.DOUBLE_RING_STRIPPED)
            )
        }

        // Check if entire scan completed
        if (nextCheckpoints >= cfg.checkpointsPerScan) {
            val nextScanBase = runtime.copy(
                dotDirection = reversedDir,
                checkpoints = 0,
                spawnQueue = buildScanQueue(phase, rng)
            )
            val spawned = spawnNextNodes(nextScanBase, phase, minOffsetDeg = 90f, maxOffsetDeg = 160f, rng = rng)
            return BiometricRuntimeResult(spawned, listOf(BiometricStepEvent.SCAN_COMPLETED))
        }

        // Standard single node capture (or second hit of Double Ring 2FA) -> reverse direction & spawn next node 90°–160° away
        val afterCapture = runtime.copy(
            dotDirection = reversedDir,
            checkpoints = nextCheckpoints
        )
        val spawned = spawnNextNodes(afterCapture, phase, minOffsetDeg = 90f, maxOffsetDeg = 160f, rng = rng)
        return BiometricRuntimeResult(spawned, listOf(BiometricStepEvent.NODE_CAPTURED))
    }

    fun tick(
        runtime: BiometricRingRuntime,
        phase: BiometricRingPhase,
        dtSec: Float,
        rng: Random = Random.Default
    ): BiometricRuntimeResult {
        if (runtime.awaitingFirstTap || phase == BiometricRingPhase.ROUND_0 || dtSec <= 0f) {
            return BiometricRuntimeResult(runtime, emptyList())
        }

        val cfg = configFor(phase)
        val speed = currentDotSpeedDegPerSec(phase, runtime.checkpoints)
        val deltaDeg = runtime.dotDirection * speed * dtSec
        val nextDotDeg = normalizeDeg(runtime.dotAngleDeg + deltaDeg)

        val nextFirewallDeg = runtime.firewallCenterDeg?.let { fw ->
            normalizeDeg(fw + runtime.firewallDirection * cfg.firewallSpeedDegPerSec * dtSec)
        }

        // Sub-step check so fast frame movement never tunnels through a 14° shield or 20° firewall arc
        val steps = maxOf(1, (abs(deltaDeg) / 5f).toInt() + 1)
        for (s in 1..steps) {
            val frac = s.toFloat() / steps.toFloat()
            val sampleDot = normalizeDeg(runtime.dotAngleDeg + deltaDeg * frac)

            // 1. Check collision with any red Spoof Shield from its blocked flank
            for (node in runtime.nodes) {
                val shieldCenter = spoofShieldCenterDeg(node) ?: continue
                // Only triggers if dot enters the shield while approaching from the shielded side
                // (or touching the red shield arc at all)
                val shieldHalf = SPOOF_SHIELD_WIDTH_DEG / 2f + DOT_HIT_HALF_DEG * 0.6f
                if (angleDistance(sampleDot, shieldCenter) <= shieldHalf) {
                    val reset = resetCurrentScanAfterMistake(
                        runtime.copy(dotAngleDeg = sampleDot, firewallCenterDeg = nextFirewallDeg),
                        phase,
                        rng
                    )
                    return BiometricRuntimeResult(reset, listOf(BiometricStepEvent.RED_X_MISTAKE))
                }
            }

            // 2. Check collision with patrolling red Firewall Arc (Levels 4 & 5)
            val fwStart = runtime.firewallCenterDeg
            if (fwStart != null && cfg.firewallSpeedDegPerSec > 0f) {
                val sampleFw = normalizeDeg(fwStart + runtime.firewallDirection * cfg.firewallSpeedDegPerSec * dtSec * frac)
                val fwHalf = FIREWALL_ARC_WIDTH_DEG / 2f + DOT_HIT_HALF_DEG * 0.6f
                if (angleDistance(sampleDot, sampleFw) <= fwHalf) {
                    val reset = resetCurrentScanAfterMistake(
                        runtime.copy(dotAngleDeg = sampleDot, firewallCenterDeg = sampleFw),
                        phase,
                        rng
                    )
                    return BiometricRuntimeResult(reset, listOf(BiometricStepEvent.RED_X_MISTAKE))
                }
            }
        }

        return BiometricRuntimeResult(
            runtime.copy(
                dotAngleDeg = nextDotDeg,
                firewallCenterDeg = nextFirewallDeg
            ),
            emptyList()
        )
    }
}
