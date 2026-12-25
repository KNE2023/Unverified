package com.unverified.app.minigames

import kotlinx.serialization.Serializable
import kotlin.random.Random

// =================================================================================================
// MINI GAME 12 (PAGE 12): DDOS GUARD -> UNLOCKS TAP BOOST II (+25% PERMANENT TAP OUTPUT, 5 LEVELS)
// =================================================================================================

@Serializable
enum class DDoSGuardPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    LEVEL_4,
    LEVEL_5,
    COMPLETED_ENDLESS_LEVEL_5
}

@Serializable
data class DDoSGuardState(
    val phase: DDoSGuardPhase = DDoSGuardPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val wavesDefended: Int = 0,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float get() = if (phase == DDoSGuardPhase.ROUND_0) round0Clicks.coerceIn(0, DDoSGuardEngine.ROUND_0_TARGET) / DDoSGuardEngine.ROUND_0_TARGET.toFloat() else 1f
    val isRound0ButtonActive: Boolean get() = phase == DDoSGuardPhase.ROUND_0
    val areActionButtonsEnabled: Boolean get() = phase != DDoSGuardPhase.ROUND_0 && !awaitingAdvance
    val actionButtonsAlpha: Float get() = when {
        phase == DDoSGuardPhase.ROUND_0 -> 0f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val advanceButtonLabel: String? get() = when {
        awaitingAdvance && phase == DDoSGuardPhase.LEVEL_1 -> "LEVEL 2"
        awaitingAdvance && phase == DDoSGuardPhase.LEVEL_2 -> "LEVEL 3"
        awaitingAdvance && phase == DDoSGuardPhase.LEVEL_3 -> "LEVEL 4"
        awaitingAdvance && phase == DDoSGuardPhase.LEVEL_4 -> "LEVEL 5"
        else -> null
    }
    val botTapsPerWave: Int get() = DDoSGuardEngine.botTapsPerWaveFor(phase)
}

enum class DDoSPacketKind {
    RED_BOT,
    FAST_PING,
    SPOOF_BOT,
    WHITE_HUMAN
}

data class DDoSPacketSpec(
    val kind: DDoSPacketKind,
    val armor: Int, // 0 for human, 1..4 for bots
    val travelTimeSec: Float,
    val startsEncrypted: Boolean = false
)

data class ActiveDDoSPacket(
    val id: Long,
    val lane: Int, // 0, 1, 2
    val y: Float, // 0.0 (top) -> 0.92 (firewall line)
    val kind: DDoSPacketKind,
    val totalArmor: Int,
    val remainingArmor: Int,
    val speedPerSec: Float,
    val encrypted: Boolean = false, // revealed at y >= 0.38
    val spoofDelta: Int = 0, // -1 (◄) or +1 (►) for Spoof Bot; 0 once hopped
    val spoofHopped: Boolean = false
)

data class DDoSGuardRuntime(
    val deck: List<DDoSPacketSpec> = emptyList(),
    val packets: List<ActiveDDoSPacket> = emptyList(),
    val waveTapsDone: Int = 0,
    val spawnTimerSec: Float = 0f,
    val timeSinceSpawnSec: Float = 1f,
    val recoveryPauseSec: Float = 0f,
    val awaitingFirstTap: Boolean = true,
    val nextPacketId: Long = 1L
)

enum class DDoSGuardStepEvent {
    NONE,
    DRY_TAP,
    ENCRYPTED_DEFLECT,
    BOT_HIT,
    BOT_SHATTERED,
    HUMAN_CLEARED,
    WAVE_DEFENDED,
    RED_X_MISTAKE
}

data class DDoSGuardRuntimeResult(
    val runtime: DDoSGuardRuntime,
    val events: List<DDoSGuardStepEvent>
)

data class DDoSGuardTransitionResult(
    val nextState: DDoSGuardState,
    val effect: LinearThreeLevelEffect
)

object DDoSGuardEngine {
    const val ROUND_0_TARGET = 650
    const val TARGET_WAVES = 100
    const val FIREWALL_Y = 0.92f
    const val DECRYPT_Y = 0.38f
    const val KNOCKBACK_STEP = 0.06f
    const val MIN_DEPTH_AFTER_KNOCKBACK = 0.05f
    const val DEAD_AIR_MIN_GAP_SEC = 0.12f
    const val RECOVERY_PAUSE_SEC = 0.50f

    fun spawnIntervalFor(phase: DDoSGuardPhase): Float = when (phase) {
        DDoSGuardPhase.ROUND_0, DDoSGuardPhase.LEVEL_1 -> 0.48f
        DDoSGuardPhase.LEVEL_2 -> 0.44f
        DDoSGuardPhase.LEVEL_3 -> 0.40f
        DDoSGuardPhase.LEVEL_4 -> 0.38f
        DDoSGuardPhase.LEVEL_5, DDoSGuardPhase.COMPLETED_ENDLESS_LEVEL_5 -> 0.35f
    }

    fun botTapsPerWaveFor(phase: DDoSGuardPhase): Int = when (phase) {
        DDoSGuardPhase.ROUND_0, DDoSGuardPhase.LEVEL_1 -> 14
        DDoSGuardPhase.LEVEL_2 -> 18
        DDoSGuardPhase.LEVEL_3 -> 22
        DDoSGuardPhase.LEVEL_4 -> 24
        DDoSGuardPhase.LEVEL_5, DDoSGuardPhase.COMPLETED_ENDLESS_LEVEL_5 -> 28
    }

    fun buildWaveDeck(phase: DDoSGuardPhase, rng: Random = Random.Default): List<DDoSPacketSpec> {
        val list = mutableListOf<DDoSPacketSpec>()
        when (phase) {
            DDoSGuardPhase.ROUND_0, DDoSGuardPhase.LEVEL_1 -> {
                repeat(4) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 1, 3.2f)) }
                repeat(5) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 2, 3.6f)) }
            }
            DDoSGuardPhase.LEVEL_2 -> {
                repeat(3) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 1, 3.0f)) }
                repeat(6) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 2, 3.4f)) }
                repeat(1) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 3, 4.0f)) }
                repeat(2) { list.add(DDoSPacketSpec(DDoSPacketKind.WHITE_HUMAN, 0, 2.6f)) }
            }
            DDoSGuardPhase.LEVEL_3 -> {
                repeat(4) { list.add(DDoSPacketSpec(DDoSPacketKind.FAST_PING, 1, 2.1f)) }
                repeat(3) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 2, 3.2f)) }
                repeat(4) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 3, 3.8f)) }
                repeat(2) { list.add(DDoSPacketSpec(DDoSPacketKind.WHITE_HUMAN, 0, 2.5f)) }
            }
            DDoSGuardPhase.LEVEL_4 -> {
                repeat(3) { list.add(DDoSPacketSpec(DDoSPacketKind.FAST_PING, 1, 2.0f)) }
                repeat(3) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 2, 3.1f)) }
                repeat(3) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 3, 3.6f)) }
                repeat(3) { list.add(DDoSPacketSpec(DDoSPacketKind.SPOOF_BOT, 2, 3.3f)) }
                repeat(2) { list.add(DDoSPacketSpec(DDoSPacketKind.WHITE_HUMAN, 0, 2.4f)) }
            }
            DDoSGuardPhase.LEVEL_5, DDoSGuardPhase.COMPLETED_ENDLESS_LEVEL_5 -> {
                repeat(2) { list.add(DDoSPacketSpec(DDoSPacketKind.FAST_PING, 1, 1.9f)) }
                repeat(2) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 4, 4.2f)) }
                repeat(2) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 3, 3.5f)) }
                repeat(3) { list.add(DDoSPacketSpec(DDoSPacketKind.SPOOF_BOT, 2, 3.2f)) }
                repeat(3) { list.add(DDoSPacketSpec(DDoSPacketKind.RED_BOT, 2, 3.1f, startsEncrypted = true)) }
                repeat(2) { list.add(DDoSPacketSpec(DDoSPacketKind.WHITE_HUMAN, 0, 2.6f, startsEncrypted = true)) }
                repeat(1) { list.add(DDoSPacketSpec(DDoSPacketKind.WHITE_HUMAN, 0, 2.4f)) }
            }
        }
        list.shuffle(rng)
        return list
    }

    fun initialRuntime(phase: DDoSGuardPhase, rng: Random = Random.Default): DDoSGuardRuntime {
        return DDoSGuardRuntime(
            deck = buildWaveDeck(phase, rng),
            packets = emptyList(),
            waveTapsDone = 0,
            spawnTimerSec = 0f,
            timeSinceSpawnSec = 1f,
            recoveryPauseSec = 0f,
            awaitingFirstTap = true,
            nextPacketId = 1L
        )
    }

    fun tapRound0(state: DDoSGuardState): DDoSGuardTransitionResult {
        if (!state.isRound0ButtonActive) return DDoSGuardTransitionResult(state, LinearThreeLevelEffect.NONE)
        val clicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(round0Clicks = clicks, totalTaps = state.totalTaps + 1L)
        if (clicks >= ROUND_0_TARGET) {
            return DDoSGuardTransitionResult(
                counted.copy(phase = DDoSGuardPhase.LEVEL_1, wavesDefended = 0, awaitingAdvance = false),
                LinearThreeLevelEffect.ROUND0_COMPLETE
            )
        }
        return DDoSGuardTransitionResult(counted, LinearThreeLevelEffect.ROUND0_CLICK)
    }

    fun recordWaveDefended(state: DDoSGuardState): DDoSGuardTransitionResult {
        if (!state.areActionButtonsEnabled) return DDoSGuardTransitionResult(state, LinearThreeLevelEffect.NONE)
        val next = state.wavesDefended + 1
        return when (state.phase) {
            DDoSGuardPhase.LEVEL_1,
            DDoSGuardPhase.LEVEL_2,
            DDoSGuardPhase.LEVEL_3,
            DDoSGuardPhase.LEVEL_4 -> {
                if (next >= TARGET_WAVES) {
                    DDoSGuardTransitionResult(
                        state.copy(wavesDefended = TARGET_WAVES, awaitingAdvance = true),
                        LinearThreeLevelEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    DDoSGuardTransitionResult(state.copy(wavesDefended = next), LinearThreeLevelEffect.UNIT_COMPLETED)
                }
            }
            DDoSGuardPhase.LEVEL_5 -> {
                if (next >= TARGET_WAVES) {
                    DDoSGuardTransitionResult(
                        state.copy(
                            phase = DDoSGuardPhase.COMPLETED_ENDLESS_LEVEL_5,
                            wavesDefended = TARGET_WAVES,
                            awaitingAdvance = false,
                            completed = true
                        ),
                        LinearThreeLevelEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    DDoSGuardTransitionResult(state.copy(wavesDefended = next), LinearThreeLevelEffect.UNIT_COMPLETED)
                }
            }
            DDoSGuardPhase.COMPLETED_ENDLESS_LEVEL_5 -> {
                DDoSGuardTransitionResult(state.copy(wavesDefended = next), LinearThreeLevelEffect.UNIT_COMPLETED)
            }
            DDoSGuardPhase.ROUND_0 -> DDoSGuardTransitionResult(state, LinearThreeLevelEffect.NONE)
        }
    }

    fun tapAdvance(state: DDoSGuardState): DDoSGuardTransitionResult {
        if (!state.awaitingAdvance) return DDoSGuardTransitionResult(state, LinearThreeLevelEffect.NONE)
        val nextPhase = when (state.phase) {
            DDoSGuardPhase.LEVEL_1 -> DDoSGuardPhase.LEVEL_2
            DDoSGuardPhase.LEVEL_2 -> DDoSGuardPhase.LEVEL_3
            DDoSGuardPhase.LEVEL_3 -> DDoSGuardPhase.LEVEL_4
            DDoSGuardPhase.LEVEL_4 -> DDoSGuardPhase.LEVEL_5
            else -> return DDoSGuardTransitionResult(state, LinearThreeLevelEffect.NONE)
        }
        return DDoSGuardTransitionResult(
            state.copy(phase = nextPhase, wavesDefended = 0, awaitingAdvance = false, totalTaps = state.totalTaps + 1L),
            LinearThreeLevelEffect.ADVANCED_LEVEL
        )
    }

    private fun trySpawnFromDeck(
        rt: DDoSGuardRuntime,
        phase: DDoSGuardPhase,
        rng: Random
    ): DDoSGuardRuntime {
        if (rt.deck.isEmpty()) return rt
        val spec = rt.deck.first()
        val isHumanSpec = spec.kind == DDoSPacketKind.WHITE_HUMAN && !spec.startsEncrypted
        val candidateLanes = listOf(0, 1, 2).filter { lane ->
            val inLane = rt.packets.filter { it.lane == lane }
            if (isHumanSpec) {
                // Never spawn a White Human Packet in a lane holding a Red Bot above 45% depth
                inLane.none { it.kind != DDoSPacketKind.WHITE_HUMAN && it.y < 0.45f }
            } else {
                // Never spawn a Red Bot or Encrypted Packet in a lane holding an active White Human Packet
                inLane.none { it.kind == DDoSPacketKind.WHITE_HUMAN }
            }
        }
        if (candidateLanes.isEmpty()) return rt
        val chosenLane = candidateLanes[rng.nextInt(candidateLanes.size)]

        val spoofDelta = if (spec.kind == DDoSPacketKind.SPOOF_BOT) {
            val adj = listOf(-1, +1).filter { d ->
                val targetLane = chosenLane + d
                targetLane in 0..2 && rt.packets.none { it.lane == targetLane && it.kind == DDoSPacketKind.WHITE_HUMAN }
            }
            if (adj.isNotEmpty()) adj[rng.nextInt(adj.size)]
            else if (chosenLane == 0) +1 else -1
        } else {
            0
        }

        val packet = ActiveDDoSPacket(
            id = rt.nextPacketId,
            lane = chosenLane,
            y = 0f,
            kind = spec.kind,
            totalArmor = spec.armor,
            remainingArmor = spec.armor,
            speedPerSec = FIREWALL_Y / spec.travelTimeSec,
            encrypted = spec.startsEncrypted,
            spoofDelta = spoofDelta
        )
        return rt.copy(
            deck = rt.deck.drop(1),
            packets = rt.packets + packet,
            spawnTimerSec = 0f,
            timeSinceSpawnSec = 0f,
            nextPacketId = rt.nextPacketId + 1L
        )
    }

    fun tapLane(
        runtime: DDoSGuardRuntime,
        phase: DDoSGuardPhase,
        lane: Int,
        rng: Random = Random.Default
    ): DDoSGuardRuntimeResult {
        if (runtime.awaitingFirstTap) {
            val started = trySpawnFromDeck(runtime.copy(awaitingFirstTap = false), phase, rng)
            return DDoSGuardRuntimeResult(started, listOf(DDoSGuardStepEvent.DRY_TAP))
        }
        if (runtime.recoveryPauseSec > 0f) {
            return DDoSGuardRuntimeResult(runtime, listOf(DDoSGuardStepEvent.DRY_TAP))
        }

        val deepest = runtime.packets
            .filter { it.lane == lane }
            .maxByOrNull { it.y }

        if (deepest == null) {
            return DDoSGuardRuntimeResult(runtime, listOf(DDoSGuardStepEvent.DRY_TAP))
        }
        if (deepest.encrypted) {
            return DDoSGuardRuntimeResult(runtime, listOf(DDoSGuardStepEvent.ENCRYPTED_DEFLECT))
        }
        if (deepest.kind == DDoSPacketKind.WHITE_HUMAN) {
            val reset = initialRuntime(phase, rng).copy(
                awaitingFirstTap = false,
                recoveryPauseSec = RECOVERY_PAUSE_SEC,
                nextPacketId = runtime.nextPacketId
            )
            return DDoSGuardRuntimeResult(reset, listOf(DDoSGuardStepEvent.RED_X_MISTAKE))
        }

        // Red Bot / Fast Ping / Spoof Bot hit!
        val nextArmor = deepest.remainingArmor - 1
        val nextWaveTaps = runtime.waveTapsDone + 1
        val targetTaps = botTapsPerWaveFor(phase)
        val shattered = nextArmor <= 0

        val updatedPackets = if (shattered) {
            runtime.packets.filter { it.id != deepest.id }
        } else {
            val hoppedLane = if (deepest.kind == DDoSPacketKind.SPOOF_BOT && !deepest.spoofHopped) {
                (deepest.lane + deepest.spoofDelta).coerceIn(0, 2)
            } else {
                deepest.lane
            }
            val knockedY = (deepest.y - KNOCKBACK_STEP).coerceAtLeast(MIN_DEPTH_AFTER_KNOCKBACK)
            runtime.packets.map { p ->
                if (p.id == deepest.id) {
                    p.copy(
                        lane = hoppedLane,
                        y = knockedY,
                        remainingArmor = nextArmor,
                        spoofHopped = p.spoofHopped || p.kind == DDoSPacketKind.SPOOF_BOT
                    )
                } else {
                    p
                }
            }
        }

        if (nextWaveTaps >= targetTaps) {
            // Wave defended! Refill fresh deck immediately and keep momentum continuous
            val nextWaveRt = runtime.copy(
                deck = buildWaveDeck(phase, rng),
                packets = updatedPackets.filter { it.kind == DDoSPacketKind.WHITE_HUMAN },
                waveTapsDone = 0,
                spawnTimerSec = 0f,
                timeSinceSpawnSec = DEAD_AIR_MIN_GAP_SEC
            )
            return DDoSGuardRuntimeResult(nextWaveRt, listOf(DDoSGuardStepEvent.WAVE_DEFENDED))
        }

        return DDoSGuardRuntimeResult(
            runtime.copy(packets = updatedPackets, waveTapsDone = nextWaveTaps),
            listOf(if (shattered) DDoSGuardStepEvent.BOT_SHATTERED else DDoSGuardStepEvent.BOT_HIT)
        )
    }

    fun tick(
        runtime: DDoSGuardRuntime,
        phase: DDoSGuardPhase,
        dtSec: Float,
        rng: Random = Random.Default
    ): DDoSGuardRuntimeResult {
        if (runtime.awaitingFirstTap || phase == DDoSGuardPhase.ROUND_0 || dtSec <= 0f) {
            return DDoSGuardRuntimeResult(runtime, emptyList())
        }
        if (runtime.recoveryPauseSec > 0f) {
            val nextPause = (runtime.recoveryPauseSec - dtSec).coerceAtLeast(0f)
            return DDoSGuardRuntimeResult(runtime.copy(recoveryPauseSec = nextPause), emptyList())
        }

        val events = mutableListOf<DDoSGuardStepEvent>()
        val moved = runtime.packets.map { p ->
            val ny = p.y + p.speedPerSec * dtSec
            val stillEncrypted = p.encrypted && ny < DECRYPT_Y
            p.copy(y = ny, encrypted = stillEncrypted)
        }

        // Check firewall crossings at y >= 0.92f
        val breachedByBot = moved.any { it.y >= FIREWALL_Y && it.kind != DDoSPacketKind.WHITE_HUMAN }
        if (breachedByBot) {
            val reset = initialRuntime(phase, rng).copy(
                awaitingFirstTap = false,
                recoveryPauseSec = RECOVERY_PAUSE_SEC,
                nextPacketId = runtime.nextPacketId
            )
            return DDoSGuardRuntimeResult(reset, listOf(DDoSGuardStepEvent.RED_X_MISTAKE))
        }

        val surviving = mutableListOf<ActiveDDoSPacket>()
        for (p in moved) {
            if (p.y >= FIREWALL_Y) {
                events.add(DDoSGuardStepEvent.HUMAN_CLEARED)
            } else {
                surviving.add(p)
            }
        }

        var nextRt = runtime.copy(
            packets = surviving,
            spawnTimerSec = runtime.spawnTimerSec + dtSec,
            timeSinceSpawnSec = runtime.timeSinceSpawnSec + dtSec
        )

        val interval = spawnIntervalFor(phase)
        val needsDeadAirSpawn = nextRt.packets.size < 2 && nextRt.timeSinceSpawnSec >= DEAD_AIR_MIN_GAP_SEC
        if (nextRt.deck.isNotEmpty() && (nextRt.spawnTimerSec >= interval || needsDeadAirSpawn)) {
            nextRt = trySpawnFromDeck(nextRt, phase, rng)
        }

        return DDoSGuardRuntimeResult(nextRt, events)
    }
}

// =================================================================================================
// MINI GAME 13 (PAGE 13): PASSKEY ECHO -> UNLOCKS ECHO STRIKE (5 LEVELS, ZERO WAITING, ZERO AUDIO)
// =================================================================================================

@Serializable
enum class PasskeyEchoPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    LEVEL_4,
    LEVEL_5,
    COMPLETED_ENDLESS_LEVEL_5
}

@Serializable
data class PasskeyEchoState(
    val phase: PasskeyEchoPhase = PasskeyEchoPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val auditsVerified: Int = 0,
    val passkeyIndex: Int = 0, // 0..passkeysPerAudit-1
    val passIndex: Int = 0, // 0 = Entry (visible), 1..confirmPasses = Blind Confirm (masked *)
    val slotIndex: Int = 0, // 0..sequence.size-1
    val sequence: List<Int> = emptyList(), // 0 = ○, 1 = △, 2 = □
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float get() = if (phase == PasskeyEchoPhase.ROUND_0) round0Clicks.coerceIn(0, PasskeyEchoEngine.ROUND_0_TARGET) / PasskeyEchoEngine.ROUND_0_TARGET.toFloat() else 1f
    val isRound0ButtonActive: Boolean get() = phase == PasskeyEchoPhase.ROUND_0
    val areActionButtonsEnabled: Boolean get() = phase != PasskeyEchoPhase.ROUND_0 && !awaitingAdvance
    val actionButtonsAlpha: Float get() = when {
        phase == PasskeyEchoPhase.ROUND_0 -> 0f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val triangleEnabled: Boolean get() = areActionButtonsEnabled && phase !in setOf(PasskeyEchoPhase.ROUND_0, PasskeyEchoPhase.LEVEL_1, PasskeyEchoPhase.LEVEL_2)
    val triangleAlpha: Float get() = when {
        phase == PasskeyEchoPhase.ROUND_0 -> 0f
        phase == PasskeyEchoPhase.LEVEL_1 || phase == PasskeyEchoPhase.LEVEL_2 -> 0.15f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val advanceButtonLabel: String? get() = when {
        awaitingAdvance && phase == PasskeyEchoPhase.LEVEL_1 -> "LEVEL 2"
        awaitingAdvance && phase == PasskeyEchoPhase.LEVEL_2 -> "LEVEL 3"
        awaitingAdvance && phase == PasskeyEchoPhase.LEVEL_3 -> "LEVEL 4"
        awaitingAdvance && phase == PasskeyEchoPhase.LEVEL_4 -> "LEVEL 5"
        else -> null
    }
    val passkeysPerAudit: Int get() = PasskeyEchoEngine.passkeysPerAuditFor(phase)
    val confirmPasses: Int get() = PasskeyEchoEngine.confirmPassesFor(phase)
}

enum class PasskeyEchoEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    SLOT_LOCKED,
    PASS_FLIPPED_BLIND,
    PASSKEY_COMPLETE,
    AUDIT_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED,
    RED_X_MISTAKE
}

data class PasskeyEchoActionResult(
    val nextState: PasskeyEchoState,
    val effect: PasskeyEchoEffect
)

object PasskeyEchoEngine {
    const val ROUND_0_TARGET = 700
    const val TARGET_AUDITS = 100

    fun slotCountFor(phase: PasskeyEchoPhase): Int = when (phase) {
        PasskeyEchoPhase.ROUND_0, PasskeyEchoPhase.LEVEL_1 -> 3
        PasskeyEchoPhase.LEVEL_2, PasskeyEchoPhase.LEVEL_3, PasskeyEchoPhase.LEVEL_4 -> 4
        PasskeyEchoPhase.LEVEL_5, PasskeyEchoPhase.COMPLETED_ENDLESS_LEVEL_5 -> 5
    }

    fun passkeysPerAuditFor(phase: PasskeyEchoPhase): Int = when (phase) {
        PasskeyEchoPhase.LEVEL_3 -> 3
        else -> 2
    }

    fun confirmPassesFor(phase: PasskeyEchoPhase): Int = when (phase) {
        PasskeyEchoPhase.LEVEL_4, PasskeyEchoPhase.LEVEL_5, PasskeyEchoPhase.COMPLETED_ENDLESS_LEVEL_5 -> 2
        else -> 1
    }

    fun generateSequence(phase: PasskeyEchoPhase, rng: Random = Random.Default): List<Int> {
        val len = slotCountFor(phase)
        val keys = when (phase) {
            PasskeyEchoPhase.ROUND_0, PasskeyEchoPhase.LEVEL_1, PasskeyEchoPhase.LEVEL_2 -> listOf(0, 2) // ○, □
            else -> listOf(0, 1, 2) // ○, △, □
        }
        val requireAllThree = phase == PasskeyEchoPhase.LEVEL_5 || phase == PasskeyEchoPhase.COMPLETED_ENDLESS_LEVEL_5
        while (true) {
            val seq = List(len) { keys[rng.nextInt(keys.size)] }
            val distinct = seq.toSet()
            if (distinct.size < 2) continue
            if (requireAllThree && distinct.size < 3) continue
            return seq
        }
    }

    fun spawnPasskey(
        base: PasskeyEchoState,
        phase: PasskeyEchoPhase,
        passkeyIndex: Int,
        rng: Random = Random.Default
    ): PasskeyEchoState {
        return base.copy(
            phase = phase,
            passkeyIndex = passkeyIndex,
            passIndex = 0,
            slotIndex = 0,
            sequence = generateSequence(phase, rng),
            awaitingAdvance = false
        )
    }

    fun ensureReady(state: PasskeyEchoState, rng: Random = Random.Default): PasskeyEchoState {
        if (state.phase == PasskeyEchoPhase.ROUND_0 || state.awaitingAdvance) return state
        return if (state.sequence.isEmpty()) spawnPasskey(state, state.phase, state.passkeyIndex, rng) else state
    }

    fun tapRound0(state: PasskeyEchoState, rng: Random = Random.Default): PasskeyEchoActionResult {
        if (!state.isRound0ButtonActive) return PasskeyEchoActionResult(state, PasskeyEchoEffect.NONE)
        val clicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(round0Clicks = clicks, totalTaps = state.totalTaps + 1L)
        if (clicks >= ROUND_0_TARGET) {
            return PasskeyEchoActionResult(
                spawnPasskey(counted.copy(auditsVerified = 0), PasskeyEchoPhase.LEVEL_1, 0, rng),
                PasskeyEchoEffect.ROUND0_COMPLETE
            )
        }
        return PasskeyEchoActionResult(counted, PasskeyEchoEffect.ROUND0_CLICK)
    }

    /** `glyph`: 0 = ○, 1 = △, 2 = □. */
    fun tapGlyph(state: PasskeyEchoState, glyph: Int, rng: Random = Random.Default): PasskeyEchoActionResult {
        if (!state.areActionButtonsEnabled) return PasskeyEchoActionResult(state, PasskeyEchoEffect.NONE)
        if (glyph == 1 && !state.triangleEnabled) return PasskeyEchoActionResult(state, PasskeyEchoEffect.NONE)
        val ready = ensureReady(state, rng)
        val expected = ready.sequence.getOrNull(ready.slotIndex)
            ?: return PasskeyEchoActionResult(ready, PasskeyEchoEffect.NONE)
        val counted = ready.copy(totalTaps = ready.totalTaps + 1L)

        if (glyph != expected) {
            // Wrong tap -> Red X, reset ONLY current unfinished passkey to passIndex=0 with fresh sequence
            val reset = spawnPasskey(
                counted.copy(redXCount = counted.redXCount + 1),
                counted.phase,
                counted.passkeyIndex,
                rng
            )
            return PasskeyEchoActionResult(reset, PasskeyEchoEffect.RED_X_MISTAKE)
        }

        val nextSlot = counted.slotIndex + 1
        if (nextSlot < counted.sequence.size) {
            return PasskeyEchoActionResult(counted.copy(slotIndex = nextSlot), PasskeyEchoEffect.SLOT_LOCKED)
        }

        // Completed current pass (Entry or Confirm 1)
        val totalPasses = 1 + confirmPassesFor(counted.phase)
        val nextPass = counted.passIndex + 1
        if (nextPass < totalPasses) {
            return PasskeyEchoActionResult(
                counted.copy(passIndex = nextPass, slotIndex = 0),
                PasskeyEchoEffect.PASS_FLIPPED_BLIND
            )
        }

        // Completed current passkey!
        val nextPasskey = counted.passkeyIndex + 1
        val neededPasskeys = passkeysPerAuditFor(counted.phase)
        if (nextPasskey < neededPasskeys) {
            return PasskeyEchoActionResult(
                spawnPasskey(counted, counted.phase, nextPasskey, rng),
                PasskeyEchoEffect.PASSKEY_COMPLETE
            )
        }

        // Audit completed!
        val nextAudits = counted.auditsVerified + 1
        return when (counted.phase) {
            PasskeyEchoPhase.LEVEL_1,
            PasskeyEchoPhase.LEVEL_2,
            PasskeyEchoPhase.LEVEL_3,
            PasskeyEchoPhase.LEVEL_4 -> {
                if (nextAudits >= TARGET_AUDITS) {
                    PasskeyEchoActionResult(
                        counted.copy(
                            auditsVerified = TARGET_AUDITS,
                            slotIndex = counted.sequence.size,
                            awaitingAdvance = true
                        ),
                        PasskeyEchoEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    PasskeyEchoActionResult(
                        spawnPasskey(counted.copy(auditsVerified = nextAudits), counted.phase, 0, rng),
                        PasskeyEchoEffect.AUDIT_COMPLETED
                    )
                }
            }
            PasskeyEchoPhase.LEVEL_5 -> {
                if (nextAudits >= TARGET_AUDITS) {
                    PasskeyEchoActionResult(
                        spawnPasskey(
                            counted.copy(auditsVerified = TARGET_AUDITS, completed = true),
                            PasskeyEchoPhase.COMPLETED_ENDLESS_LEVEL_5,
                            0,
                            rng
                        ),
                        PasskeyEchoEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    PasskeyEchoActionResult(
                        spawnPasskey(counted.copy(auditsVerified = nextAudits), PasskeyEchoPhase.LEVEL_5, 0, rng),
                        PasskeyEchoEffect.AUDIT_COMPLETED
                    )
                }
            }
            PasskeyEchoPhase.COMPLETED_ENDLESS_LEVEL_5 -> {
                PasskeyEchoActionResult(
                    spawnPasskey(counted.copy(auditsVerified = nextAudits), PasskeyEchoPhase.COMPLETED_ENDLESS_LEVEL_5, 0, rng),
                    PasskeyEchoEffect.AUDIT_COMPLETED
                )
            }
            PasskeyEchoPhase.ROUND_0 -> PasskeyEchoActionResult(state, PasskeyEchoEffect.NONE)
        }
    }

    fun tapAdvance(state: PasskeyEchoState, rng: Random = Random.Default): PasskeyEchoActionResult {
        if (!state.awaitingAdvance) return PasskeyEchoActionResult(state, PasskeyEchoEffect.NONE)
        val nextPhase = when (state.phase) {
            PasskeyEchoPhase.LEVEL_1 -> PasskeyEchoPhase.LEVEL_2
            PasskeyEchoPhase.LEVEL_2 -> PasskeyEchoPhase.LEVEL_3
            PasskeyEchoPhase.LEVEL_3 -> PasskeyEchoPhase.LEVEL_4
            PasskeyEchoPhase.LEVEL_4 -> PasskeyEchoPhase.LEVEL_5
            else -> return PasskeyEchoActionResult(state, PasskeyEchoEffect.NONE)
        }
        return PasskeyEchoActionResult(
            spawnPasskey(state.copy(auditsVerified = 0, totalTaps = state.totalTaps + 1L), nextPhase, 0, rng),
            PasskeyEchoEffect.ADVANCED_LEVEL
        )
    }
}

// =================================================================================================
// MINI GAME 15 (PAGE 15): FINAL AUDIT -> UNLOCKS PAGE RESONANCE (5 LEVELS, ZERO WAITING, ZERO AUDIO)
// =================================================================================================

@Serializable
enum class FinalAuditPhase {
    ROUND_0,
    LEVEL_1,
    LEVEL_2,
    LEVEL_3,
    LEVEL_4,
    LEVEL_5,
    COMPLETED_ENDLESS_LEVEL_5
}

@Serializable
enum class AuditGateKind {
    WHITE_HUMAN_MATCH,
    RED_BOT_AMBUSH,
    RED_OPPOSITE_ARROW,
    GOLD_BURST_LOCK,
    DUAL_HUMAN_SWEEP,
    TRIPLE_HUMAN_SWEEP
}

@Serializable
data class FinalAuditGate(
    val kind: AuditGateKind,
    val targetPods: Set<Int>, // valid pod indices (0=LEFT, 1=CENTER, 2=RIGHT)
    val checkedPods: Set<Int> = emptySet(),
    val arrowLeft: Boolean = true, // for RED_OPPOSITE_ARROW: true = ← (tap RIGHT/2), false = → (tap LEFT/0)
    val goldTotal: Int = 0,
    val goldRemaining: Int = 0
)

@Serializable
data class FinalAuditState(
    val phase: FinalAuditPhase = FinalAuditPhase.ROUND_0,
    val round0Clicks: Int = 0,
    val certificatesVerified: Int = 0,
    val gates: List<FinalAuditGate> = emptyList(),
    val gateIndex: Int = 0,
    val awaitingAdvance: Boolean = false,
    val completed: Boolean = false,
    val totalTaps: Long = 0L,
    val redXCount: Int = 0
) {
    val arenaAlpha: Float get() = if (phase == FinalAuditPhase.ROUND_0) round0Clicks.coerceIn(0, FinalAuditEngine.ROUND_0_TARGET) / FinalAuditEngine.ROUND_0_TARGET.toFloat() else 1f
    val isRound0ButtonActive: Boolean get() = phase == FinalAuditPhase.ROUND_0
    val areActionButtonsEnabled: Boolean get() = phase != FinalAuditPhase.ROUND_0 && !awaitingAdvance
    val actionButtonsAlpha: Float get() = when {
        phase == FinalAuditPhase.ROUND_0 -> 0f
        awaitingAdvance -> 0.2f
        else -> 1f
    }
    val advanceButtonLabel: String? get() = when {
        awaitingAdvance && phase == FinalAuditPhase.LEVEL_1 -> "LEVEL 2"
        awaitingAdvance && phase == FinalAuditPhase.LEVEL_2 -> "LEVEL 3"
        awaitingAdvance && phase == FinalAuditPhase.LEVEL_3 -> "LEVEL 4"
        awaitingAdvance && phase == FinalAuditPhase.LEVEL_4 -> "LEVEL 5"
        else -> null
    }
    val gatesPerCertificate: Int get() = FinalAuditEngine.gatesPerCertFor(phase)
    val currentGate: FinalAuditGate? get() = gates.getOrNull(gateIndex)
}

enum class FinalAuditEffect {
    NONE,
    ROUND0_CLICK,
    ROUND0_COMPLETE,
    POD_STEP,
    GATE_CLEARED,
    CERTIFICATE_COMPLETED,
    LEVEL_READY_TO_ADVANCE,
    ADVANCED_LEVEL,
    MINI_GAME_COMPLETED,
    RED_X_MISTAKE
}

data class FinalAuditActionResult(
    val nextState: FinalAuditState,
    val effect: FinalAuditEffect
)

object FinalAuditEngine {
    const val ROUND_0_TARGET = 800
    const val TARGET_CERTIFICATES = 100

    fun gatesPerCertFor(phase: FinalAuditPhase): Int = when (phase) {
        FinalAuditPhase.ROUND_0, FinalAuditPhase.LEVEL_1 -> 12
        FinalAuditPhase.LEVEL_2, FinalAuditPhase.LEVEL_4 -> 16
        FinalAuditPhase.LEVEL_3, FinalAuditPhase.LEVEL_5, FinalAuditPhase.COMPLETED_ENDLESS_LEVEL_5 -> 18
    }

    fun generateCertificateGates(phase: FinalAuditPhase, rng: Random = Random.Default): List<FinalAuditGate> {
        val list = mutableListOf<FinalAuditGate>()
        when (phase) {
            FinalAuditPhase.ROUND_0, FinalAuditPhase.LEVEL_1 -> {
                // 12 White Human Match gates; never same pod > 2 times in a row
                var prev1 = -1
                var prev2 = -1
                repeat(12) {
                    val cands = listOf(0, 1, 2).filter { !(it == prev1 && it == prev2) }
                    val pod = cands[rng.nextInt(cands.size)]
                    prev2 = prev1
                    prev1 = pod
                    list.add(FinalAuditGate(AuditGateKind.WHITE_HUMAN_MATCH, setOf(pod)))
                }
            }
            FinalAuditPhase.LEVEL_2 -> {
                repeat(8) { list.add(FinalAuditGate(AuditGateKind.WHITE_HUMAN_MATCH, setOf(rng.nextInt(3)))) }
                repeat(8) { list.add(FinalAuditGate(AuditGateKind.RED_BOT_AMBUSH, setOf(rng.nextInt(3)))) }
                list.shuffle(rng)
            }
            FinalAuditPhase.LEVEL_3 -> {
                repeat(6) { list.add(FinalAuditGate(AuditGateKind.WHITE_HUMAN_MATCH, setOf(rng.nextInt(3)))) }
                repeat(6) { list.add(FinalAuditGate(AuditGateKind.RED_BOT_AMBUSH, setOf(rng.nextInt(3)))) }
                repeat(3) { list.add(FinalAuditGate(AuditGateKind.RED_OPPOSITE_ARROW, setOf(2), arrowLeft = true)) }
                repeat(3) { list.add(FinalAuditGate(AuditGateKind.RED_OPPOSITE_ARROW, setOf(0), arrowLeft = false)) }
                list.shuffle(rng)
            }
            FinalAuditPhase.LEVEL_4 -> {
                repeat(4) { list.add(FinalAuditGate(AuditGateKind.WHITE_HUMAN_MATCH, setOf(rng.nextInt(3)))) }
                repeat(4) { list.add(FinalAuditGate(AuditGateKind.RED_BOT_AMBUSH, setOf(rng.nextInt(3)))) }
                repeat(2) { list.add(FinalAuditGate(AuditGateKind.RED_OPPOSITE_ARROW, setOf(2), arrowLeft = true)) }
                repeat(2) { list.add(FinalAuditGate(AuditGateKind.RED_OPPOSITE_ARROW, setOf(0), arrowLeft = false)) }
                for (gCount in listOf(2, 3, 3, 4)) {
                    list.add(FinalAuditGate(AuditGateKind.GOLD_BURST_LOCK, setOf(rng.nextInt(3)), goldTotal = gCount, goldRemaining = gCount))
                }
                list.shuffle(rng)
            }
            FinalAuditPhase.LEVEL_5, FinalAuditPhase.COMPLETED_ENDLESS_LEVEL_5 -> {
                repeat(3) { list.add(FinalAuditGate(AuditGateKind.WHITE_HUMAN_MATCH, setOf(rng.nextInt(3)))) }
                repeat(3) { list.add(FinalAuditGate(AuditGateKind.RED_BOT_AMBUSH, setOf(rng.nextInt(3)))) }
                val arrowDirs = listOf(true, false, rng.nextBoolean())
                for (left in arrowDirs) {
                    list.add(FinalAuditGate(AuditGateKind.RED_OPPOSITE_ARROW, setOf(if (left) 2 else 0), arrowLeft = left))
                }
                for (gCount in listOf(2, 3, 4, 4)) {
                    list.add(FinalAuditGate(AuditGateKind.GOLD_BURST_LOCK, setOf(rng.nextInt(3)), goldTotal = gCount, goldRemaining = gCount))
                }
                repeat(4) {
                    val pair = listOf(0, 1, 2).shuffled(rng).take(2).toSet()
                    list.add(FinalAuditGate(AuditGateKind.DUAL_HUMAN_SWEEP, pair))
                }
                list.add(FinalAuditGate(AuditGateKind.TRIPLE_HUMAN_SWEEP, setOf(0, 1, 2)))
                list.shuffle(rng)
            }
        }
        return list
    }

    fun spawnCertificate(
        base: FinalAuditState,
        phase: FinalAuditPhase,
        rng: Random = Random.Default
    ): FinalAuditState {
        return base.copy(
            phase = phase,
            gates = generateCertificateGates(phase, rng),
            gateIndex = 0,
            awaitingAdvance = false
        )
    }

    fun ensureReady(state: FinalAuditState, rng: Random = Random.Default): FinalAuditState {
        if (state.phase == FinalAuditPhase.ROUND_0 || state.awaitingAdvance) return state
        return if (state.gates.isEmpty()) spawnCertificate(state, state.phase, rng) else state
    }

    fun tapRound0(state: FinalAuditState, rng: Random = Random.Default): FinalAuditActionResult {
        if (!state.isRound0ButtonActive) return FinalAuditActionResult(state, FinalAuditEffect.NONE)
        val clicks = (state.round0Clicks + 1).coerceAtMost(ROUND_0_TARGET)
        val counted = state.copy(round0Clicks = clicks, totalTaps = state.totalTaps + 1L)
        if (clicks >= ROUND_0_TARGET) {
            return FinalAuditActionResult(
                spawnCertificate(counted.copy(certificatesVerified = 0), FinalAuditPhase.LEVEL_1, rng),
                FinalAuditEffect.ROUND0_COMPLETE
            )
        }
        return FinalAuditActionResult(counted, FinalAuditEffect.ROUND0_CLICK)
    }

    /** `pod`: 0 = LEFT, 1 = CENTER, 2 = RIGHT. */
    fun tapPod(state: FinalAuditState, pod: Int, rng: Random = Random.Default): FinalAuditActionResult {
        if (!state.areActionButtonsEnabled) return FinalAuditActionResult(state, FinalAuditEffect.NONE)
        val ready = ensureReady(state, rng)
        val gate = ready.currentGate ?: return FinalAuditActionResult(ready, FinalAuditEffect.NONE)
        val counted = ready.copy(totalTaps = ready.totalTaps + 1L)

        val isValid = when (gate.kind) {
            AuditGateKind.WHITE_HUMAN_MATCH,
            AuditGateKind.RED_BOT_AMBUSH,
            AuditGateKind.RED_OPPOSITE_ARROW -> pod in gate.targetPods
            AuditGateKind.GOLD_BURST_LOCK -> pod in gate.targetPods && gate.goldRemaining > 0
            AuditGateKind.DUAL_HUMAN_SWEEP,
            AuditGateKind.TRIPLE_HUMAN_SWEEP -> pod in gate.targetPods && pod !in gate.checkedPods
        }

        if (!isValid) {
            val reset = spawnCertificate(counted.copy(redXCount = counted.redXCount + 1), counted.phase, rng)
            return FinalAuditActionResult(reset, FinalAuditEffect.RED_X_MISTAKE)
        }

        // Check multi-tap gate progress
        when (gate.kind) {
            AuditGateKind.GOLD_BURST_LOCK -> {
                val rem = gate.goldRemaining - 1
                if (rem > 0) {
                    val updatedGates = counted.gates.toMutableList().apply {
                        this[counted.gateIndex] = gate.copy(goldRemaining = rem)
                    }
                    return FinalAuditActionResult(counted.copy(gates = updatedGates), FinalAuditEffect.POD_STEP)
                }
            }
            AuditGateKind.DUAL_HUMAN_SWEEP, AuditGateKind.TRIPLE_HUMAN_SWEEP -> {
                val nextChecked = gate.checkedPods + pod
                if (nextChecked.size < gate.targetPods.size) {
                    val updatedGates = counted.gates.toMutableList().apply {
                        this[counted.gateIndex] = gate.copy(checkedPods = nextChecked)
                    }
                    return FinalAuditActionResult(counted.copy(gates = updatedGates), FinalAuditEffect.POD_STEP)
                }
            }
            else -> {}
        }

        // Gate cleared!
        val nextGateIdx = counted.gateIndex + 1
        if (nextGateIdx < counted.gates.size) {
            return FinalAuditActionResult(counted.copy(gateIndex = nextGateIdx), FinalAuditEffect.GATE_CLEARED)
        }

        // Certificate completed!
        val nextCerts = counted.certificatesVerified + 1
        return when (counted.phase) {
            FinalAuditPhase.LEVEL_1,
            FinalAuditPhase.LEVEL_2,
            FinalAuditPhase.LEVEL_3,
            FinalAuditPhase.LEVEL_4 -> {
                if (nextCerts >= TARGET_CERTIFICATES) {
                    FinalAuditActionResult(
                        counted.copy(
                            certificatesVerified = TARGET_CERTIFICATES,
                            gateIndex = counted.gates.size,
                            awaitingAdvance = true
                        ),
                        FinalAuditEffect.LEVEL_READY_TO_ADVANCE
                    )
                } else {
                    FinalAuditActionResult(
                        spawnCertificate(counted.copy(certificatesVerified = nextCerts), counted.phase, rng),
                        FinalAuditEffect.CERTIFICATE_COMPLETED
                    )
                }
            }
            FinalAuditPhase.LEVEL_5 -> {
                if (nextCerts >= TARGET_CERTIFICATES) {
                    FinalAuditActionResult(
                        spawnCertificate(
                            counted.copy(certificatesVerified = TARGET_CERTIFICATES, completed = true),
                            FinalAuditPhase.COMPLETED_ENDLESS_LEVEL_5,
                            rng
                        ),
                        FinalAuditEffect.MINI_GAME_COMPLETED
                    )
                } else {
                    FinalAuditActionResult(
                        spawnCertificate(counted.copy(certificatesVerified = nextCerts), FinalAuditPhase.LEVEL_5, rng),
                        FinalAuditEffect.CERTIFICATE_COMPLETED
                    )
                }
            }
            FinalAuditPhase.COMPLETED_ENDLESS_LEVEL_5 -> {
                FinalAuditActionResult(
                    spawnCertificate(counted.copy(certificatesVerified = nextCerts), FinalAuditPhase.COMPLETED_ENDLESS_LEVEL_5, rng),
                    FinalAuditEffect.CERTIFICATE_COMPLETED
                )
            }
            FinalAuditPhase.ROUND_0 -> FinalAuditActionResult(state, FinalAuditEffect.NONE)
        }
    }

    fun tapAdvance(state: FinalAuditState, rng: Random = Random.Default): FinalAuditActionResult {
        if (!state.awaitingAdvance) return FinalAuditActionResult(state, FinalAuditEffect.NONE)
        val nextPhase = when (state.phase) {
            FinalAuditPhase.LEVEL_1 -> FinalAuditPhase.LEVEL_2
            FinalAuditPhase.LEVEL_2 -> FinalAuditPhase.LEVEL_3
            FinalAuditPhase.LEVEL_3 -> FinalAuditPhase.LEVEL_4
            FinalAuditPhase.LEVEL_4 -> FinalAuditPhase.LEVEL_5
            else -> return FinalAuditActionResult(state, FinalAuditEffect.NONE)
        }
        return FinalAuditActionResult(
            spawnCertificate(state.copy(certificatesVerified = 0, totalTaps = state.totalTaps + 1L), nextPhase, rng),
            FinalAuditEffect.ADVANCED_LEVEL
        )
    }
}
