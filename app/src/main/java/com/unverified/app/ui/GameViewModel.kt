package com.unverified.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.unverified.app.audio.AcousticAudioEngine
import com.unverified.app.audio.HapticCue
import com.unverified.app.audio.HapticEngine
import com.unverified.app.audio.SoundCue
import com.unverified.app.core.ActiveDestination
import com.unverified.app.core.ActiveMechanicsEngine
import com.unverified.app.core.ActiveSystemsState
import com.unverified.app.core.EconomyEngine
import com.unverified.app.core.MiniGameId
import com.unverified.app.core.TapInput
import com.unverified.app.core.UnlockedPerks
import com.unverified.app.data.GamePersistence
import com.unverified.app.data.PersistedGameState
import com.unverified.app.data.PersistedMiniGameProgress
import com.unverified.app.minigames.*
import com.unverified.app.narrative.DialogueDispatchResult
import com.unverified.app.narrative.DialogueId
import com.unverified.app.narrative.DialogueLogEntry
import com.unverified.app.narrative.DialogueQueueManager
import com.unverified.app.narrative.DialogueRegistry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigInteger

enum class FinaleOverlayStage {
    NONE,
    CELEBRATION,
    LOADING_REDIRECT,
    ERROR_401
}

data class TapFloatingPop(
    val id: Long,
    val label: String,
    val isSpecial: Boolean
)

data class GameUiState(
    val points: BigInteger = BigInteger.ZERO,
    val highestSingleTap: BigInteger = BigInteger.ZERO,
    val amplifyLevel: Int = 0,
    val totalTaps: Long = 0L,
    val totalAmplifyBuys: Long = 0L,
    val precisionHits: Long = 0L,
    val precisionAttempts: Long = 0L,
    val bestFocusChain: Int = 0,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val activeSystems: ActiveSystemsState = ActiveSystemsState(),
    val perks: UnlockedPerks = UnlockedPerks(),
    val completedMiniGames: Set<MiniGameId> = emptySet(),
    val baitTheBot: BaitTheBotState = BaitTheBotState(),
    val flipTheScript: FlipTheScriptState = FlipTheScriptState(),
    val firewallLanes: FirewallLanesState = FirewallLanesState(),
    val cursorCrawl: CursorCrawlState = CursorCrawlState(),
    val factorSync: FactorSyncState = FactorSyncState(),
    val botFilter: BotFilterState = BotFilterState(),
    val tileAudit: TileAuditState = TileAuditState(),
    val uprightCheck: UprightCheckState = UprightCheckState(),
    val sliderFit: SliderFitState = SliderFitState(),
    val checkBurst: CheckBurstState = CheckBurstState(),
    val traceVerify: TraceVerifyState = TraceVerifyState(),
    val ddosGuard: DDoSGuardState = DDoSGuardState(),
    val passkeyEcho: PasskeyEchoState = PasskeyEchoState(),
    val biometricRing: BiometricRingState = BiometricRingState(),
    val finalAudit: FinalAuditState = FinalAuditState(),
    val miniGameProgress: Map<MiniGameId, PersistedMiniGameProgress> = emptyMap(),
    val activeDestination: ActiveDestination = ActiveDestination.MAIN,
    val activeMiniGameId: MiniGameId = MiniGameId.BAIT_THE_BOT,
    val redXFlashNonce: Long = 0L,
    val currentDialogue: String = "",
    val dialogueLog: List<DialogueLogEntry> = emptyList(),
    val showSettingsModal: Boolean = false,
    val showDialogueLogModal: Boolean = false,
    val showPlaytestDrawer: Boolean = false,
    val playtestUnlocked: Boolean = false,
    val finaleCompleted: Boolean = false,
    val nameRevealed: Boolean = false,
    val finaleStage: FinaleOverlayStage = FinaleOverlayStage.NONE,
    val postgameTapCount: Long = 0L,
    val latestPop: TapFloatingPop? = null
) {
    val audioUnlocked: Boolean get() = totalTaps >= 5L
    val scoreCounterVisible: Boolean get() = totalTaps >= 10L
    val amplifyVisible: Boolean get() = totalTaps >= 15L
    val dialogueLogVisible: Boolean get() = totalTaps >= 3L
    val settingsVisible: Boolean get() = totalTaps >= 5L

    val unlockedMiniGames: List<MiniGameId>
        get() = MiniGameId.ordered.filter {
            amplifyLevel >= it.unlockLevel || it in completedMiniGames || playtestUnlocked
        }

    fun progressOf(id: MiniGameId): PersistedMiniGameProgress =
        miniGameProgress[id] ?: PersistedMiniGameProgress()

    /** Cumulative point milestone the counter must reach to Amplify from the current level. */
    fun currentUpgradeCost(): BigInteger {
        return EconomyEngine.amplifyMilestone(amplifyLevel)
    }

    fun canAffordAmplify(): Boolean = points >= currentUpgradeCost()

    fun nextLevelBaseDelta(): BigInteger {
        val now = EconomyEngine.basePointsPerTap(amplifyLevel)
        val next = EconomyEngine.basePointsPerTap(amplifyLevel + 1)
        return (next - now).max(BigInteger.ONE)
    }

    val precisionAccuracyPercent: Int
        get() = if (precisionAttempts <= 0L) 0 else ((precisionHits * 100L) / precisionAttempts).toInt()
}

class GameViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val MASH_WINDOW_MS = 2_000L
        private const val MASH_TAP_THRESHOLD = 12
        private const val BACKGROUND_RETURN_THRESHOLD_MS = 5L * 60L * 1000L
    }

    private val persistence = GamePersistence(application)
    private val audio = AcousticAudioEngine()
    private val haptics = HapticEngine(application)

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private val dialogueQueue = DialogueQueueManager()
    private var dialogueTimerJob: Job? = null
    private val recentMainTapTimestamps = ArrayDeque<Long>()
    private var lastBackgroundedAtMs: Long = 0L
    private var popCounter = 0L
    private var redXCounter = 0L

    init {
        loadSavedState()
    }

    private fun GameUiState.withRecomputedPerks(trackNewCompletions: Boolean = true): GameUiState {
        val set = mutableSetOf<MiniGameId>()
        if (baitTheBot.completed) set.add(MiniGameId.BAIT_THE_BOT)
        if (flipTheScript.completed) set.add(MiniGameId.OPPOSITE_STAMP)
        if (firewallLanes.completed) set.add(MiniGameId.FIREWALL_LANES)
        if (cursorCrawl.completed) set.add(MiniGameId.CROSSWALK_FREEZE)
        if (factorSync.completed) set.add(MiniGameId.INBOX_CATCH)
        if (botFilter.completed) set.add(MiniGameId.CONVEYOR_PRESS)
        if (tileAudit.completed) set.add(MiniGameId.SIGNAL_FLIP)
        if (uprightCheck.completed) set.add(MiniGameId.BEAM_BALANCE)
        if (sliderFit.completed) set.add(MiniGameId.PAPER_PEEL)
        if (checkBurst.completed) set.add(MiniGameId.SCANNER_SHAFT)
        if (traceVerify.completed) set.add(MiniGameId.GLITCH_WATCH)
        if (ddosGuard.completed) set.add(MiniGameId.FUSE_TRIM)
        if (passkeyEcho.completed) set.add(MiniGameId.SHAPE_CHUTE)
        if (biometricRing.completed) set.add(MiniGameId.RING_CATCH)
        if (finalAudit.completed) set.add(MiniGameId.THE_FINAL_QUEUE)

        if (trackNewCompletions) {
            val newlyCompleted = set - completedMiniGames
            for (id in newlyCompleted) {
                DialogueRegistry.miniGameReturnLines[id]?.let { returnDialogueId ->
                    dialogueQueue.markPendingForMainReturn(returnDialogueId)
                }
            }
        }

        return copy(
            completedMiniGames = set,
            perks = UnlockedPerks.fromCompletedSet(set)
        )
    }

    private fun loadSavedState() {
        val rawSaved = persistence.load() ?: return
        val (dialogueMigrated, didMigrateDialogue) = rawSaved.migrateDialogueIfNeeded()
        val (saved, didMigrateAmplify) = dialogueMigrated.migrateCumulativeAmplifyIfNeeded()
        val didMigrate = didMigrateDialogue || didMigrateAmplify

        dialogueTimerJob?.cancel()
        dialogueQueue.restore(
            currentText = saved.currentDialogueText,
            savedLog = saved.dialogueLog,
            savedTriggeredIds = saved.triggeredDialogueIds,
            savedPendingIds = saved.pendingDialogueIds
        )

        val mgMap = mutableMapOf<MiniGameId, PersistedMiniGameProgress>()
        for (id in MiniGameId.ordered) {
            saved.miniGames[id.name]?.let { mgMap[id] = it }
        }

        audio.enabled = saved.soundEnabled
        audio.audioUnlocked = saved.totalTaps >= 5L
        audio.updateEraForLevel(saved.amplifyLevel)
        haptics.enabled = saved.hapticsEnabled

        val restoredReserve = runCatching { BigInteger(saved.rhythmReserveStoredStr) }.getOrDefault(BigInteger.ZERO)
        _uiState.value = GameUiState(
            points = runCatching { BigInteger(saved.pointsStr) }.getOrDefault(BigInteger.ZERO),
            highestSingleTap = runCatching { BigInteger(saved.highestSingleTapStr) }.getOrDefault(BigInteger.ZERO),
            amplifyLevel = saved.amplifyLevel,
            totalTaps = saved.totalTaps,
            totalAmplifyBuys = saved.totalAmplifyBuys,
            precisionHits = saved.precisionHits,
            precisionAttempts = saved.precisionAttempts,
            bestFocusChain = saved.bestFocusChain,
            soundEnabled = saved.soundEnabled,
            hapticsEnabled = saved.hapticsEnabled,
            activeSystems = ActiveSystemsState(
                upgradeRushTapsRemaining = saved.upgradeRushTapsRemaining,
                surgeNotchProgress = saved.surgeNotchProgress,
                focusChainStacks = saved.focusChainStacks,
                rhythmReserveStored = restoredReserve
            ),
            baitTheBot = saved.baitTheBot,
            flipTheScript = FlipTheScriptEngine.ensureReady(saved.flipTheScript),
            firewallLanes = saved.firewallLanes,
            cursorCrawl = saved.cursorCrawl,
            factorSync = saved.factorSync,
            botFilter = saved.botFilter,
            tileAudit = TileAuditEngine.ensureReady(saved.tileAudit),
            uprightCheck = UprightCheckEngine.ensureReady(saved.uprightCheck),
            sliderFit = saved.sliderFit,
            checkBurst = CheckBurstEngine.ensureReady(saved.checkBurst),
            traceVerify = TraceVerifyEngine.ensureReady(saved.traceVerify),
            ddosGuard = saved.ddosGuard,
            passkeyEcho = PasskeyEchoEngine.ensureReady(saved.passkeyEcho),
            biometricRing = saved.biometricRing,
            finalAudit = FinalAuditEngine.ensureReady(saved.finalAudit),
            miniGameProgress = mgMap,
            currentDialogue = dialogueQueue.currentText(),
            dialogueLog = dialogueQueue.logSnapshot(),
            finaleCompleted = saved.finaleCompleted,
            nameRevealed = saved.nameRevealed,
            postgameTapCount = saved.postgameTapCount
        ).withRecomputedPerks(trackNewCompletions = false)

        if (didMigrate) {
            persistNow()
        }

        val now = System.currentTimeMillis()
        if (saved.totalTaps >= 5L && saved.lastActiveTimestampMs > 0L) {
            applyDialogueDispatch(dialogueQueue.enqueue(DialogueId.REACT_RETURN_APP, isOnMainScreen = true, nowMs = now))
        }
        applyDialogueDispatch(dialogueQueue.onReturnedToMainScreen(now))
    }

    private fun persistNow() {
        val s = _uiState.value
        val snapshot = PersistedGameState(
            pointsStr = s.points.toString(),
            highestSingleTapStr = s.highestSingleTap.toString(),
            amplifyLevel = s.amplifyLevel,
            totalTaps = s.totalTaps,
            totalAmplifyBuys = s.totalAmplifyBuys,
            precisionHits = s.precisionHits,
            precisionAttempts = s.precisionAttempts,
            bestFocusChain = s.bestFocusChain,
            soundEnabled = s.soundEnabled,
            hapticsEnabled = s.hapticsEnabled,
            upgradeRushTapsRemaining = s.activeSystems.upgradeRushTapsRemaining,
            surgeNotchProgress = s.activeSystems.surgeNotchProgress,
            focusChainStacks = s.activeSystems.focusChainStacks,
            rhythmReserveStoredStr = s.activeSystems.rhythmReserveStored.toString(),
            finaleCompleted = s.finaleCompleted,
            nameRevealed = s.nameRevealed,
            postgameTapCount = s.postgameTapCount,
            currentDialogueText = dialogueQueue.currentText(),
            dialogueLog = dialogueQueue.logSnapshot(),
            triggeredDialogueIds = dialogueQueue.triggeredIdsSnapshot(),
            pendingDialogueIds = dialogueQueue.pendingAwayIdsSnapshot(),
            dialogueVersion = DialogueRegistry.CURRENT_DIALOGUE_VERSION,
            baitTheBot = s.baitTheBot,
            flipTheScript = s.flipTheScript,
            firewallLanes = s.firewallLanes,
            cursorCrawl = s.cursorCrawl,
            factorSync = s.factorSync,
            botFilter = s.botFilter,
            tileAudit = s.tileAudit,
            uprightCheck = s.uprightCheck,
            sliderFit = s.sliderFit,
            checkBurst = s.checkBurst,
            traceVerify = s.traceVerify,
            ddosGuard = s.ddosGuard,
            passkeyEcho = s.passkeyEcho,
            biometricRing = s.biometricRing,
            finalAudit = s.finalAudit,
            miniGames = s.miniGameProgress.mapKeys { it.key.name },
            lastActiveTimestampMs = System.currentTimeMillis(),
            amplifyCumulativeMigrated = true
        )
        persistence.save(snapshot)
    }

    private fun isOnMainScreen(): Boolean = _uiState.value.activeDestination == ActiveDestination.MAIN

    private fun applyDialogueDispatch(res: DialogueDispatchResult) {
        dialogueTimerJob?.cancel()
        if (res.nextAdvanceDelayMs != null && isOnMainScreen()) {
            dialogueTimerJob = viewModelScope.launch {
                delay(res.nextAdvanceDelayMs)
                applyDialogueDispatch(dialogueQueue.onTimerElapsed(isOnMainScreen(), System.currentTimeMillis()))
            }
        }

        _uiState.update { cur ->
            var next = cur.copy(
                currentDialogue = res.currentText,
                dialogueLog = res.logEntries
            )
            when (res.displayedId) {
                DialogueId.FINALE_200_1 -> {
                    next = next.copy(finaleStage = FinaleOverlayStage.CELEBRATION)
                }
                DialogueId.FINALE_200_2 -> {
                    next = next.copy(finaleStage = FinaleOverlayStage.ERROR_401)
                }
                DialogueId.FINALE_200_3 -> {
                    next = next.copy(
                        finaleStage = FinaleOverlayStage.NONE,
                        finaleCompleted = true,
                        postgameTapCount = 0L
                    )
                }
                DialogueId.FINALE_200_4 -> {
                    next = next.copy(
                        finaleStage = FinaleOverlayStage.NONE,
                        finaleCompleted = true,
                        nameRevealed = true
                    )
                }
                else -> {}
            }
            next
        }

        if (res.shouldPersist) {
            persistNow()
        }
    }

    fun onTapDialogueBanner() {
        applyDialogueDispatch(dialogueQueue.advanceImmediately(isOnMainScreen(), System.currentTimeMillis()))
    }

    fun onAppBackgrounded() {
        lastBackgroundedAtMs = System.currentTimeMillis()
        dialogueTimerJob?.cancel()
    }

    fun onAppForegrounded() {
        val now = System.currentTimeMillis()
        val elapsedBg = if (lastBackgroundedAtMs > 0L) now - lastBackgroundedAtMs else 0L
        lastBackgroundedAtMs = 0L
        if (elapsedBg >= BACKGROUND_RETURN_THRESHOLD_MS && _uiState.value.totalTaps >= 5L) {
            applyDialogueDispatch(dialogueQueue.enqueue(DialogueId.REACT_RETURN_APP, isOnMainScreen(), now))
        } else if (isOnMainScreen()) {
            applyDialogueDispatch(dialogueQueue.onTimerElapsed(true, now))
        }
    }

    // ==================== MAIN BUTTON & ACTIVE SYSTEMS ====================

    fun onMainButtonTap(
        normDx: Float,
        normDy: Float,
        holdDurationMs: Long,
        orbitalAngleDeg: Float
    ) {
        val cur = _uiState.value
        if (cur.finaleStage != FinaleOverlayStage.NONE) return
        val now = System.currentTimeMillis()

        val outcome = ActiveMechanicsEngine.evaluateTap(
            level = cur.amplifyLevel,
            perks = cur.perks,
            state = cur.activeSystems,
            input = TapInput(
                nowMs = now,
                normDx = normDx,
                normDy = normDy,
                holdDurationMs = holdDurationMs,
                orbitalAngleDeg = orbitalAngleDeg
            )
        )

        val nextTotalTaps = cur.totalTaps + 1L
        val nextPoints = cur.points.add(outcome.pointsEarned)
        val nextHighest = if (outcome.pointsEarned > cur.highestSingleTap) outcome.pointsEarned else cur.highestSingleTap
        val nextPrecAttempts = if (cur.perks.precisionCore) cur.precisionAttempts + 1L else cur.precisionAttempts
        val nextPrecHits = if (outcome.hitPrecisionCore) cur.precisionHits + 1L else cur.precisionHits
        val nextBestFocus = maxOf(cur.bestFocusChain, outcome.nextState.focusChainStacks)
        val nextPostgameTaps = if (cur.finaleCompleted) cur.postgameTapCount + 1L else cur.postgameTapCount

        audio.audioUnlocked = nextTotalTaps >= 5L

        when {
            outcome.triggeredEchoStrike -> {
                audio.play(SoundCue.ECHO_STRIKE)
                haptics.trigger(HapticCue.ECHO_STRIKE)
            }
            outcome.triggeredCycleSurge -> {
                audio.play(SoundCue.CYCLE_SURGE)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            outcome.triggeredChargedPress -> {
                audio.play(SoundCue.CHARGED_IMPACT)
                haptics.trigger(HapticCue.CHARGED_PRESS)
            }
            outcome.hitOrbitalPrecision -> {
                audio.play(SoundCue.TAP_ORBITAL)
                haptics.trigger(HapticCue.TAP_ORBITAL)
            }
            outcome.hitPrecisionCore -> {
                audio.play(SoundCue.TAP_PRECISION)
                haptics.trigger(HapticCue.TAP_PRECISION)
            }
            else -> {
                audio.play(SoundCue.TAP_BASE)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
        }

        val isSpecialPop = outcome.triggeredCycleSurge || outcome.triggeredEchoStrike ||
            outcome.triggeredChargedPress || outcome.hitOrbitalPrecision
        val popLabel = if (nextTotalTaps >= 10L) "+${EconomyEngine.formatNumber(outcome.pointsEarned)}" else ""

        _uiState.update {
            it.copy(
                points = nextPoints,
                highestSingleTap = nextHighest,
                totalTaps = nextTotalTaps,
                precisionHits = nextPrecHits,
                precisionAttempts = nextPrecAttempts,
                bestFocusChain = nextBestFocus,
                activeSystems = outcome.nextState,
                postgameTapCount = nextPostgameTaps,
                latestPop = if (popLabel.isNotEmpty()) TapFloatingPop(++popCounter, popLabel, isSpecialPop) else it.latestPop
            )
        }

        // Group A: Opening Calibration tap triggers (Main Screen only)
        val toEnqueue = mutableListOf<DialogueId>()
        for ((threshold, id) in DialogueRegistry.calibrationTapThresholds) {
            if (nextTotalTaps >= threshold && !dialogueQueue.hasTriggered(id)) {
                toEnqueue.add(id)
            }
        }

        // Group D: REACT_MASH (>= 12 main taps within rolling 2.0s window, eligible only after totalTaps > 30)
        recentMainTapTimestamps.addLast(now)
        while (recentMainTapTimestamps.isNotEmpty() && now - recentMainTapTimestamps.first() > MASH_WINDOW_MS) {
            recentMainTapTimestamps.removeFirst()
        }
        if (nextTotalTaps > 30L && recentMainTapTimestamps.size >= MASH_TAP_THRESHOLD && !dialogueQueue.hasTriggered(DialogueId.REACT_MASH)) {
            toEnqueue.add(DialogueId.REACT_MASH)
        }

        if (toEnqueue.isNotEmpty()) {
            applyDialogueDispatch(dialogueQueue.enqueueAll(toEnqueue, isOnMainScreen(), now))
        }

        persistNow()
    }

    fun onWithdrawRhythmReserve() {
        val cur = _uiState.value
        if (!cur.perks.rhythmReserve || cur.activeSystems.rhythmReserveStored <= BigInteger.ZERO) return
        val (payout, nextSys) = ActiveMechanicsEngine.withdrawReserve(cur.activeSystems)
        audio.play(SoundCue.BRASS_SWITCH)
        haptics.trigger(HapticCue.BRASS_SWITCH)
        _uiState.update {
            it.copy(
                points = it.points.add(payout),
                activeSystems = nextSys,
                latestPop = TapFloatingPop(++popCounter, "+${EconomyEngine.formatNumber(payout)}", true)
            )
        }
        persistNow()
    }

    fun onPurchaseAmplify() {
        val cur = _uiState.value
        if (cur.finaleStage != FinaleOverlayStage.NONE) return
        val cost = cur.currentUpgradeCost()
        if (cur.points < cost) {
            // Group D: REACT_LOCKED_AMP (tapping Amplify while lacking sufficient points)
            if (cur.amplifyVisible && !dialogueQueue.hasTriggered(DialogueId.REACT_LOCKED_AMP)) {
                applyDialogueDispatch(dialogueQueue.enqueue(DialogueId.REACT_LOCKED_AMP, isOnMainScreen(), System.currentTimeMillis()))
            }
            return
        }

        val nextLevel = cur.amplifyLevel + 1
        val nextSys = ActiveMechanicsEngine.onAmplifyPurchased(cur.perks, cur.activeSystems)
        audio.updateEraForLevel(nextLevel)
        audio.play(SoundCue.AMPLIFY_BUY)
        haptics.trigger(HapticCue.AMPLIFY_CLICK)

        _uiState.update {
            it.copy(
                amplifyLevel = nextLevel,
                totalAmplifyBuys = it.totalAmplifyBuys + 1L,
                activeSystems = nextSys
            )
        }

        if (nextLevel == 200 && !cur.finaleCompleted) {
            triggerLevel200Finale()
            persistNow()
            return
        }

        // Groups A & B: Amplify calibration & progression milestones (Main Screen only)
        val now = System.currentTimeMillis()
        val toEnqueue = mutableListOf<DialogueId>()
        for ((threshold, id) in DialogueRegistry.amplifyMilestoneThresholds) {
            if (nextLevel >= threshold && !dialogueQueue.hasTriggered(id)) {
                toEnqueue.add(id)
            }
        }
        if (toEnqueue.isNotEmpty()) {
            applyDialogueDispatch(dialogueQueue.enqueueAll(toEnqueue, isOnMainScreen(), now))
        }

        persistNow()
    }

    // ==================== MINI GAME 1 (BAIT THE BOT — ZERO-WAITING LINEAR ENGINE) ====================

    private fun applyBaitTheBotResult(res: BaitBotActionResult) {
        if (res.effect == BaitBotTapEffect.NONE) return

        when (res.effect) {
            BaitBotTapEffect.ROUND0_CLICK, BaitBotTapEffect.LURE_STEP -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            BaitBotTapEffect.LURE_ARRIVED_CENTER, BaitBotTapEffect.LOCK_CLAMP -> {
                audio.play(SoundCue.TAP_PRECISION, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_PRECISION)
            }
            BaitBotTapEffect.SHIELD_ACTIVATED -> {
                audio.play(SoundCue.BRASS_SWITCH, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CHARGED_PRESS)
            }
            BaitBotTapEffect.SHIELD_SHATTERED, BaitBotTapEffect.PASS_COMPLETE -> {
                audio.play(SoundCue.TAP_ORBITAL, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_ORBITAL)
            }
            BaitBotTapEffect.BOT_CAPTURED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            BaitBotTapEffect.ROUND0_COMPLETE, BaitBotTapEffect.LEVEL_READY_TO_ADVANCE, BaitBotTapEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            BaitBotTapEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            BaitBotTapEffect.RED_X_MISTAKE -> {
                audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_FAIL)
            }
            BaitBotTapEffect.NONE -> {}
        }

        _uiState.update { cur ->
            cur.copy(
                baitTheBot = res.nextState,
                redXFlashNonce = if (res.effect == BaitBotTapEffect.RED_X_MISTAKE) ++redXCounter else cur.redXFlashNonce
            ).withRecomputedPerks()
        }
        persistNow()
    }

    fun onBaitTheBotRound0Tap() {
        applyBaitTheBotResult(BaitTheBotEngine.tapRound0(_uiState.value.baitTheBot))
    }

    fun onBaitTheBotLureTap() {
        applyBaitTheBotResult(BaitTheBotEngine.tapLure(_uiState.value.baitTheBot))
    }

    fun onBaitTheBotLockTap() {
        applyBaitTheBotResult(BaitTheBotEngine.tapLock(_uiState.value.baitTheBot))
    }

    fun onBaitTheBotAdvanceTap() {
        applyBaitTheBotResult(BaitTheBotEngine.tapAdvance(_uiState.value.baitTheBot))
    }

    // ==================== MINI GAME 2 (FLIP THE SCRIPT — ZERO-WAITING LINEAR ENGINE) ====================

    private fun applyFlipTheScriptResult(res: FlipScriptActionResult) {
        if (res.effect == FlipScriptTapEffect.NONE) return

        when (res.effect) {
            FlipScriptTapEffect.ROUND0_CLICK, FlipScriptTapEffect.STACK_HIT -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            FlipScriptTapEffect.SLICE_STAMPED -> {
                audio.play(SoundCue.TAP_PRECISION, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_PRECISION)
            }
            FlipScriptTapEffect.LAYER_COMPLETE -> {
                audio.play(SoundCue.TAP_ORBITAL, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_ORBITAL)
            }
            FlipScriptTapEffect.ID_COMPLETED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            FlipScriptTapEffect.ROUND0_COMPLETE,
            FlipScriptTapEffect.LEVEL_READY_TO_ADVANCE,
            FlipScriptTapEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            FlipScriptTapEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            FlipScriptTapEffect.RED_X_MISTAKE -> {
                audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_FAIL)
            }
            FlipScriptTapEffect.NONE -> {}
        }

        _uiState.update { cur ->
            cur.copy(
                flipTheScript = res.nextState,
                redXFlashNonce = if (res.effect == FlipScriptTapEffect.RED_X_MISTAKE) ++redXCounter else cur.redXFlashNonce
            ).withRecomputedPerks()
        }
        persistNow()
    }

    fun onFlipTheScriptRound0Tap() {
        applyFlipTheScriptResult(FlipTheScriptEngine.tapRound0(_uiState.value.flipTheScript))
    }

    fun onFlipTheScriptLeftTap() {
        applyFlipTheScriptResult(FlipTheScriptEngine.tapDirection(_uiState.value.flipTheScript, ArrowDirection.LEFT))
    }

    fun onFlipTheScriptRightTap() {
        applyFlipTheScriptResult(FlipTheScriptEngine.tapDirection(_uiState.value.flipTheScript, ArrowDirection.RIGHT))
    }

    fun onFlipTheScriptAdvanceTap() {
        applyFlipTheScriptResult(FlipTheScriptEngine.tapAdvance(_uiState.value.flipTheScript))
    }

    // ==================== MINI GAME 3 (FIREWALL LANES — ZERO DIALOGUE TRIGGERS) ====================

    private fun applyFirewallTransition(res: FirewallTransitionResult) {
        if (res.effect == FirewallTransitionEffect.NONE) return

        when (res.effect) {
            FirewallTransitionEffect.ROUND0_CLICK -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            FirewallTransitionEffect.CLEARANCE_EARNED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            FirewallTransitionEffect.ROUND0_COMPLETE,
            FirewallTransitionEffect.LEVEL_READY_TO_ADVANCE,
            FirewallTransitionEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            FirewallTransitionEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            FirewallTransitionEffect.NONE -> {}
        }

        _uiState.update { cur -> cur.copy(firewallLanes = res.nextState).withRecomputedPerks() }
        persistNow()
    }

    fun onFirewallLanesRound0Tap() {
        applyFirewallTransition(FirewallLanesEngine.tapRound0(_uiState.value.firewallLanes))
    }

    fun onFirewallLanesMoveTap() {
        audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_LIGHT)
        _uiState.update { cur ->
            cur.copy(firewallLanes = cur.firewallLanes.copy(totalTaps = cur.firewallLanes.totalTaps + 1L))
        }
    }

    fun onFirewallLanesColumnCleared() {
        audio.play(SoundCue.TAP_PRECISION, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_LIGHT)
    }

    fun onFirewallLanesClearanceEarned() {
        applyFirewallTransition(FirewallLanesEngine.recordClearance(_uiState.value.firewallLanes))
    }

    fun onFirewallLanesCollision() {
        audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_FAIL)
        _uiState.update { cur ->
            cur.copy(
                firewallLanes = cur.firewallLanes.copy(redXCount = cur.firewallLanes.redXCount + 1),
                redXFlashNonce = ++redXCounter
            )
        }
        persistNow()
    }

    fun onFirewallLanesAdvanceTap() {
        applyFirewallTransition(FirewallLanesEngine.tapAdvance(_uiState.value.firewallLanes))
    }

    // ==================== MINI GAME 4 (CURSOR CRAWL — ZERO DIALOGUE TRIGGERS) ====================

    private fun applyCursorCrawlTransition(res: CursorCrawlTransitionResult) {
        if (res.effect == CursorCrawlTransitionEffect.NONE) return
        when (res.effect) {
            CursorCrawlTransitionEffect.ROUND0_CLICK -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            CursorCrawlTransitionEffect.CHECK_PASSED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            CursorCrawlTransitionEffect.ROUND0_COMPLETE,
            CursorCrawlTransitionEffect.LEVEL_READY_TO_ADVANCE,
            CursorCrawlTransitionEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            CursorCrawlTransitionEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            CursorCrawlTransitionEffect.NONE -> {}
        }
        _uiState.update { cur -> cur.copy(cursorCrawl = res.nextState).withRecomputedPerks() }
        persistNow()
    }

    fun onCursorCrawlRound0Tap() {
        applyCursorCrawlTransition(CursorCrawlEngine.tapRound0(_uiState.value.cursorCrawl))
    }

    fun onCursorCrawlMoveTick() {
        audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_LIGHT)
        _uiState.update { cur ->
            cur.copy(cursorCrawl = cur.cursorCrawl.copy(totalTaps = cur.cursorCrawl.totalTaps + 1L))
        }
    }

    fun onCursorCrawlHoldTap(locked: Boolean) {
        audio.play(if (locked) SoundCue.TAP_ORBITAL else SoundCue.TAP_PRECISION, ignoreUnlockGate = true)
        haptics.trigger(if (locked) HapticCue.TAP_PRECISION else HapticCue.TAP_LIGHT)
        _uiState.update { cur ->
            cur.copy(cursorCrawl = cur.cursorCrawl.copy(totalTaps = cur.cursorCrawl.totalTaps + 1L))
        }
    }

    fun onCursorCrawlCheckPassed() {
        val bumped = _uiState.value.cursorCrawl.copy(totalTaps = _uiState.value.cursorCrawl.totalTaps + 1L)
        applyCursorCrawlTransition(CursorCrawlEngine.recordCheckPassed(bumped))
    }

    fun onCursorCrawlMistake() {
        audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_FAIL)
        _uiState.update { cur ->
            cur.copy(
                cursorCrawl = cur.cursorCrawl.copy(redXCount = cur.cursorCrawl.redXCount + 1),
                redXFlashNonce = ++redXCounter
            )
        }
        persistNow()
    }

    fun onCursorCrawlAdvanceTap() {
        applyCursorCrawlTransition(CursorCrawlEngine.tapAdvance(_uiState.value.cursorCrawl))
    }

    // ==================== MINI GAME 6 (BOT FILTER — ZERO DIALOGUE TRIGGERS) ====================

    private fun applyBotFilterTransition(res: BotFilterTransitionResult) {
        if (res.effect == BotFilterTransitionEffect.NONE) return
        when (res.effect) {
            BotFilterTransitionEffect.ROUND0_CLICK -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            BotFilterTransitionEffect.BATCH_COMPLETED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            BotFilterTransitionEffect.ROUND0_COMPLETE,
            BotFilterTransitionEffect.LEVEL_READY_TO_ADVANCE,
            BotFilterTransitionEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            BotFilterTransitionEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            BotFilterTransitionEffect.NONE -> {}
        }
        _uiState.update { cur -> cur.copy(botFilter = res.nextState).withRecomputedPerks() }
        persistNow()
    }

    fun onBotFilterRound0Tap() {
        applyBotFilterTransition(BotFilterEngine.tapRound0(_uiState.value.botFilter))
    }

    fun onBotFilterCardQueued() {
        audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_LIGHT)
        _uiState.update { cur ->
            cur.copy(botFilter = cur.botFilter.copy(totalTaps = cur.botFilter.totalTaps + 1L))
        }
    }

    fun onBotFilterRingStripped() {
        audio.play(SoundCue.TAP_PRECISION, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_PRECISION)
        _uiState.update { cur ->
            cur.copy(botFilter = cur.botFilter.copy(totalTaps = cur.botFilter.totalTaps + 1L))
        }
    }

    fun onBotFilterHumanVerified() {
        audio.play(SoundCue.TAP_ORBITAL, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_ORBITAL)
        _uiState.update { cur ->
            cur.copy(botFilter = cur.botFilter.copy(totalTaps = cur.botFilter.totalTaps + 1L))
        }
    }

    fun onBotFilterBatchCompleted() {
        val bumped = _uiState.value.botFilter.copy(totalTaps = _uiState.value.botFilter.totalTaps + 1L)
        applyBotFilterTransition(BotFilterEngine.recordBatchCompleted(bumped))
    }

    fun onBotFilterMistake() {
        audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_FAIL)
        _uiState.update { cur ->
            cur.copy(
                botFilter = cur.botFilter.copy(redXCount = cur.botFilter.redXCount + 1),
                redXFlashNonce = ++redXCounter
            )
        }
        persistNow()
    }

    fun onBotFilterAdvanceTap() {
        applyBotFilterTransition(BotFilterEngine.tapAdvance(_uiState.value.botFilter))
    }

    // ==================== MINI GAME 14 (BIOMETRIC RING — ZERO DIALOGUE TRIGGERS) ====================

    private fun applyBiometricTransition(res: BiometricTransitionResult) {
        if (res.effect == BiometricTransitionEffect.NONE) return
        when (res.effect) {
            BiometricTransitionEffect.ROUND0_CLICK -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            BiometricTransitionEffect.SCAN_COMPLETED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            BiometricTransitionEffect.ROUND0_COMPLETE,
            BiometricTransitionEffect.LEVEL_READY_TO_ADVANCE,
            BiometricTransitionEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            BiometricTransitionEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            BiometricTransitionEffect.NONE -> {}
        }
        _uiState.update { cur -> cur.copy(biometricRing = res.nextState).withRecomputedPerks() }
        persistNow()
    }

    fun onBiometricRingRound0Tap() {
        applyBiometricTransition(BiometricRingEngine.tapRound0(_uiState.value.biometricRing))
    }

    fun onBiometricRingFlipTap() {
        audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_LIGHT)
        _uiState.update { cur ->
            cur.copy(biometricRing = cur.biometricRing.copy(totalTaps = cur.biometricRing.totalTaps + 1L))
        }
    }

    fun onBiometricRingDoubleRingStripped() {
        audio.play(SoundCue.TAP_PRECISION, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_PRECISION)
        _uiState.update { cur ->
            cur.copy(biometricRing = cur.biometricRing.copy(totalTaps = cur.biometricRing.totalTaps + 1L))
        }
    }

    fun onBiometricRingNodeCaptured() {
        audio.play(SoundCue.TAP_ORBITAL, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_ORBITAL)
        _uiState.update { cur ->
            cur.copy(biometricRing = cur.biometricRing.copy(totalTaps = cur.biometricRing.totalTaps + 1L))
        }
    }

    fun onBiometricRingScanCompleted() {
        val bumped = _uiState.value.biometricRing.copy(totalTaps = _uiState.value.biometricRing.totalTaps + 1L)
        applyBiometricTransition(BiometricRingEngine.recordScanCompleted(bumped))
    }

    fun onBiometricRingMistake() {
        audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_FAIL)
        _uiState.update { cur ->
            cur.copy(
                biometricRing = cur.biometricRing.copy(redXCount = cur.biometricRing.redXCount + 1),
                redXFlashNonce = ++redXCounter
            )
        }
        persistNow()
    }

    fun onBiometricRingAdvanceTap() {
        applyBiometricTransition(BiometricRingEngine.tapAdvance(_uiState.value.biometricRing))
    }

    // ==================== SHARED AUDIO/HAPTIC HELPER FOR LINEAR 3/5-LEVEL TRANSITIONS ====================

    private fun playLinearTransitionCue(effect: LinearThreeLevelEffect, silent: Boolean = false) {
        when (effect) {
            LinearThreeLevelEffect.ROUND0_CLICK -> {
                if (!silent) audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            LinearThreeLevelEffect.UNIT_COMPLETED -> {
                if (!silent) audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            LinearThreeLevelEffect.ROUND0_COMPLETE,
            LinearThreeLevelEffect.LEVEL_READY_TO_ADVANCE,
            LinearThreeLevelEffect.ADVANCED_LEVEL -> {
                if (!silent) audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            LinearThreeLevelEffect.MINI_GAME_COMPLETED -> {
                if (!silent) audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            LinearThreeLevelEffect.NONE -> {}
        }
    }

    // ==================== MINI GAME 5 (FACTOR SYNC — ZERO DIALOGUE TRIGGERS) ====================

    private fun applyFactorSyncTransition(res: FactorSyncTransitionResult) {
        if (res.effect == LinearThreeLevelEffect.NONE) return
        playLinearTransitionCue(res.effect)
        _uiState.update { cur -> cur.copy(factorSync = res.nextState).withRecomputedPerks() }
        persistNow()
    }

    fun onFactorSyncRound0Tap() = applyFactorSyncTransition(FactorSyncEngine.tapRound0(_uiState.value.factorSync))

    fun onFactorSyncChannelTap(synced: Boolean) {
        audio.play(if (synced) SoundCue.TAP_PRECISION else SoundCue.TAP_BASE, ignoreUnlockGate = true)
        haptics.trigger(if (synced) HapticCue.TAP_PRECISION else HapticCue.TAP_LIGHT)
        _uiState.update { cur -> cur.copy(factorSync = cur.factorSync.copy(totalTaps = cur.factorSync.totalTaps + 1L)) }
    }

    fun onFactorSyncTokenCompleted() {
        val bumped = _uiState.value.factorSync.copy(totalTaps = _uiState.value.factorSync.totalTaps + 1L)
        applyFactorSyncTransition(FactorSyncEngine.recordTokenCompleted(bumped))
    }

    fun onFactorSyncMistake() {
        audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_FAIL)
        _uiState.update { cur ->
            cur.copy(
                factorSync = cur.factorSync.copy(redXCount = cur.factorSync.redXCount + 1),
                redXFlashNonce = ++redXCounter
            )
        }
        persistNow()
    }

    fun onFactorSyncAdvanceTap() = applyFactorSyncTransition(FactorSyncEngine.tapAdvance(_uiState.value.factorSync))

    // ==================== MINI GAME 7 (TILE AUDIT — ZERO WAITING, ZERO DIALOGUE) ====================

    private fun applyTileAuditResult(res: TileAuditActionResult) {
        if (res.effect == TileAuditEffect.NONE) return
        when (res.effect) {
            TileAuditEffect.ROUND0_CLICK, TileAuditEffect.TILE_CHECKED -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            TileAuditEffect.ROW_CLEARED -> {
                audio.play(SoundCue.TAP_PRECISION, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_PRECISION)
            }
            TileAuditEffect.SHEET_COMPLETED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            TileAuditEffect.ROUND0_COMPLETE, TileAuditEffect.LEVEL_READY_TO_ADVANCE, TileAuditEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            TileAuditEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            TileAuditEffect.RED_X_MISTAKE -> {
                audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_FAIL)
            }
            TileAuditEffect.NONE -> {}
        }
        _uiState.update { cur ->
            cur.copy(
                tileAudit = res.nextState,
                redXFlashNonce = if (res.effect == TileAuditEffect.RED_X_MISTAKE) ++redXCounter else cur.redXFlashNonce
            ).withRecomputedPerks()
        }
        if (res.effect in setOf(
                TileAuditEffect.ROUND0_CLICK, TileAuditEffect.ROUND0_COMPLETE, TileAuditEffect.SHEET_COMPLETED,
                TileAuditEffect.LEVEL_READY_TO_ADVANCE, TileAuditEffect.ADVANCED_LEVEL,
                TileAuditEffect.MINI_GAME_COMPLETED, TileAuditEffect.RED_X_MISTAKE
            )
        ) {
            persistNow()
        }
    }

    fun onTileAuditRound0Tap() = applyTileAuditResult(TileAuditEngine.tapRound0(_uiState.value.tileAudit))
    fun onTileAuditColumnTap(col: Int) = applyTileAuditResult(TileAuditEngine.tapColumn(_uiState.value.tileAudit, col))
    fun onTileAuditAdvanceTap() = applyTileAuditResult(TileAuditEngine.tapAdvance(_uiState.value.tileAudit))

    // ==================== MINI GAME 8 (UPRIGHT CHECK — ZERO WAITING, ZERO DIALOGUE) ====================

    private fun applyUprightCheckResult(res: UprightCheckActionResult) {
        if (res.effect == UprightCheckEffect.NONE) return
        when (res.effect) {
            UprightCheckEffect.ROUND0_CLICK, UprightCheckEffect.ROTATED -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            UprightCheckEffect.RING_LOCKED, UprightCheckEffect.PORTRAIT_COMPLETE -> {
                audio.play(SoundCue.TAP_ORBITAL, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_PRECISION)
            }
            UprightCheckEffect.AUDIT_COMPLETED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            UprightCheckEffect.ROUND0_COMPLETE, UprightCheckEffect.LEVEL_READY_TO_ADVANCE, UprightCheckEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            UprightCheckEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            UprightCheckEffect.RED_X_MISTAKE -> {
                audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_FAIL)
            }
            UprightCheckEffect.NONE -> {}
        }
        _uiState.update { cur ->
            cur.copy(
                uprightCheck = res.nextState,
                redXFlashNonce = if (res.effect == UprightCheckEffect.RED_X_MISTAKE) ++redXCounter else cur.redXFlashNonce
            ).withRecomputedPerks()
        }
        if (res.effect != UprightCheckEffect.ROTATED) persistNow()
    }

    fun onUprightCheckRound0Tap() = applyUprightCheckResult(UprightCheckEngine.tapRound0(_uiState.value.uprightCheck))
    fun onUprightCheckRotateLeftTap() = applyUprightCheckResult(UprightCheckEngine.tapRotate(_uiState.value.uprightCheck, -1))
    fun onUprightCheckRotateRightTap() = applyUprightCheckResult(UprightCheckEngine.tapRotate(_uiState.value.uprightCheck, +1))
    fun onUprightCheckLockTap() = applyUprightCheckResult(UprightCheckEngine.tapLock(_uiState.value.uprightCheck))
    fun onUprightCheckAdvanceTap() = applyUprightCheckResult(UprightCheckEngine.tapAdvance(_uiState.value.uprightCheck))

    // ==================== MINI GAME 9 (SLIDER FIT — ZERO WAITING, ZERO DIALOGUE) ====================

    private fun applySliderFitResult(res: SliderFitActionResult) {
        if (res.effect == SliderFitEffect.NONE) return
        when (res.effect) {
            SliderFitEffect.ROUND0_CLICK, SliderFitEffect.MOVED -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            SliderFitEffect.SLIDER_FITTED -> {
                audio.play(SoundCue.TAP_ORBITAL, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_PRECISION)
            }
            SliderFitEffect.CARD_COMPLETED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            SliderFitEffect.ROUND0_COMPLETE, SliderFitEffect.LEVEL_READY_TO_ADVANCE, SliderFitEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            SliderFitEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            SliderFitEffect.RED_X_MISTAKE -> {
                audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_FAIL)
            }
            SliderFitEffect.NONE -> {}
        }
        _uiState.update { cur ->
            cur.copy(
                sliderFit = res.nextState,
                redXFlashNonce = if (res.effect == SliderFitEffect.RED_X_MISTAKE) ++redXCounter else cur.redXFlashNonce
            ).withRecomputedPerks()
        }
        if (res.effect != SliderFitEffect.MOVED) persistNow()
    }

    fun onSliderFitRound0Tap() = applySliderFitResult(SliderFitEngine.tapRound0(_uiState.value.sliderFit))
    fun onSliderFitStepTap() = applySliderFitResult(SliderFitEngine.tapMove(_uiState.value.sliderFit, +1))
    fun onSliderFitJumpTap() = applySliderFitResult(SliderFitEngine.tapMove(_uiState.value.sliderFit, +3))
    fun onSliderFitFitTap() = applySliderFitResult(SliderFitEngine.tapFit(_uiState.value.sliderFit))
    fun onSliderFitAdvanceTap() = applySliderFitResult(SliderFitEngine.tapAdvance(_uiState.value.sliderFit))

    // ==================== MINI GAME 10 (CHECK BURST — ZERO WAITING, ZERO DIALOGUE) ====================

    private fun applyCheckBurstResult(res: CheckBurstActionResult) {
        if (res.effect == CheckBurstEffect.NONE) return
        when (res.effect) {
            CheckBurstEffect.ROUND0_CLICK, CheckBurstEffect.BURST_HIT -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            CheckBurstEffect.BOX_CHECKED, CheckBurstEffect.WAVE_CLEARED -> {
                audio.play(SoundCue.TAP_PRECISION, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_PRECISION)
            }
            CheckBurstEffect.PANEL_COMPLETED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            CheckBurstEffect.ROUND0_COMPLETE, CheckBurstEffect.LEVEL_READY_TO_ADVANCE, CheckBurstEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            CheckBurstEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            CheckBurstEffect.RED_X_MISTAKE -> {
                audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_FAIL)
            }
            CheckBurstEffect.NONE -> {}
        }
        _uiState.update { cur ->
            cur.copy(
                checkBurst = res.nextState,
                redXFlashNonce = if (res.effect == CheckBurstEffect.RED_X_MISTAKE) ++redXCounter else cur.redXFlashNonce
            ).withRecomputedPerks()
        }
        if (res.effect != CheckBurstEffect.BURST_HIT && res.effect != CheckBurstEffect.BOX_CHECKED) persistNow()
    }

    fun onCheckBurstRound0Tap() = applyCheckBurstResult(CheckBurstEngine.tapRound0(_uiState.value.checkBurst))
    fun onCheckBurstBoxTap(slot: Int) = applyCheckBurstResult(CheckBurstEngine.tapBox(_uiState.value.checkBurst, slot))
    fun onCheckBurstAdvanceTap() = applyCheckBurstResult(CheckBurstEngine.tapAdvance(_uiState.value.checkBurst))

    // ==================== MINI GAME 11 (TRACE VERIFY — ZERO WAITING, ZERO DIALOGUE) ====================

    private fun applyTraceVerifyResult(res: TraceVerifyActionResult) {
        if (res.effect == TraceVerifyEffect.NONE) return
        when (res.effect) {
            TraceVerifyEffect.ROUND0_CLICK, TraceVerifyEffect.STEPPED -> {
                audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.TAP_LIGHT)
            }
            TraceVerifyEffect.TRACE_COMPLETED -> {
                audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.AMPLIFY_CLICK)
            }
            TraceVerifyEffect.ROUND0_COMPLETE, TraceVerifyEffect.LEVEL_READY_TO_ADVANCE, TraceVerifyEffect.ADVANCED_LEVEL -> {
                audio.play(SoundCue.CYCLE_SURGE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.CYCLE_SURGE)
            }
            TraceVerifyEffect.MINI_GAME_COMPLETED -> {
                audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_SOLVE)
            }
            TraceVerifyEffect.RED_X_MISTAKE -> {
                audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
                haptics.trigger(HapticCue.PUZZLE_FAIL)
            }
            TraceVerifyEffect.NONE -> {}
        }
        _uiState.update { cur ->
            cur.copy(
                traceVerify = res.nextState,
                redXFlashNonce = if (res.effect == TraceVerifyEffect.RED_X_MISTAKE) ++redXCounter else cur.redXFlashNonce
            ).withRecomputedPerks()
        }
        if (res.effect != TraceVerifyEffect.STEPPED) persistNow()
    }

    fun onTraceVerifyRound0Tap() = applyTraceVerifyResult(TraceVerifyEngine.tapRound0(_uiState.value.traceVerify))
    fun onTraceVerifyDirectionTap(dir: TraceDir) = applyTraceVerifyResult(TraceVerifyEngine.tapDirection(_uiState.value.traceVerify, dir))
    fun onTraceVerifyAdvanceTap() = applyTraceVerifyResult(TraceVerifyEngine.tapAdvance(_uiState.value.traceVerify))

    // ==================== MINI GAME 12 (DDOS GUARD — ZERO DIALOGUE) ====================

    private fun applyDDoSGuardTransition(res: DDoSGuardTransitionResult) {
        if (res.effect == LinearThreeLevelEffect.NONE) return
        playLinearTransitionCue(res.effect)
        _uiState.update { cur -> cur.copy(ddosGuard = res.nextState).withRecomputedPerks() }
        persistNow()
    }

    fun onDDoSGuardRound0Tap() = applyDDoSGuardTransition(DDoSGuardEngine.tapRound0(_uiState.value.ddosGuard))

    fun onDDoSGuardDryTap() {
        haptics.trigger(HapticCue.TAP_LIGHT)
        _uiState.update { cur -> cur.copy(ddosGuard = cur.ddosGuard.copy(totalTaps = cur.ddosGuard.totalTaps + 1L)) }
    }

    fun onDDoSGuardBotHit(shattered: Boolean) {
        audio.play(if (shattered) SoundCue.TAP_ORBITAL else SoundCue.TAP_PRECISION, ignoreUnlockGate = true)
        haptics.trigger(if (shattered) HapticCue.TAP_PRECISION else HapticCue.TAP_LIGHT)
        _uiState.update { cur -> cur.copy(ddosGuard = cur.ddosGuard.copy(totalTaps = cur.ddosGuard.totalTaps + 1L)) }
    }

    fun onDDoSGuardWaveDefended() {
        val bumped = _uiState.value.ddosGuard.copy(totalTaps = _uiState.value.ddosGuard.totalTaps + 1L)
        applyDDoSGuardTransition(DDoSGuardEngine.recordWaveDefended(bumped))
    }

    fun onDDoSGuardMistake() {
        audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_FAIL)
        _uiState.update { cur ->
            cur.copy(
                ddosGuard = cur.ddosGuard.copy(redXCount = cur.ddosGuard.redXCount + 1),
                redXFlashNonce = ++redXCounter
            )
        }
        persistNow()
    }

    fun onDDoSGuardAdvanceTap() = applyDDoSGuardTransition(DDoSGuardEngine.tapAdvance(_uiState.value.ddosGuard))

    // ==================== MINI GAME 13 (PASSKEY ECHO — STRICTLY ZERO AUDIO, ZERO DIALOGUE) ====================

    private fun applyPasskeyEchoResult(res: PasskeyEchoActionResult) {
        if (res.effect == PasskeyEchoEffect.NONE) return
        // Strictly ZERO audio cues per spec (visual + optional haptics only!)
        when (res.effect) {
            PasskeyEchoEffect.ROUND0_CLICK, PasskeyEchoEffect.SLOT_LOCKED -> haptics.trigger(HapticCue.TAP_LIGHT)
            PasskeyEchoEffect.PASS_FLIPPED_BLIND, PasskeyEchoEffect.PASSKEY_COMPLETE -> haptics.trigger(HapticCue.TAP_PRECISION)
            PasskeyEchoEffect.AUDIT_COMPLETED -> haptics.trigger(HapticCue.AMPLIFY_CLICK)
            PasskeyEchoEffect.ROUND0_COMPLETE, PasskeyEchoEffect.LEVEL_READY_TO_ADVANCE, PasskeyEchoEffect.ADVANCED_LEVEL -> haptics.trigger(HapticCue.CYCLE_SURGE)
            PasskeyEchoEffect.MINI_GAME_COMPLETED -> haptics.trigger(HapticCue.PUZZLE_SOLVE)
            PasskeyEchoEffect.RED_X_MISTAKE -> haptics.trigger(HapticCue.PUZZLE_FAIL)
            PasskeyEchoEffect.NONE -> {}
        }
        _uiState.update { cur ->
            cur.copy(
                passkeyEcho = res.nextState,
                redXFlashNonce = if (res.effect == PasskeyEchoEffect.RED_X_MISTAKE) ++redXCounter else cur.redXFlashNonce
            ).withRecomputedPerks()
        }
        if (res.effect != PasskeyEchoEffect.SLOT_LOCKED) persistNow()
    }

    fun onPasskeyEchoRound0Tap() = applyPasskeyEchoResult(PasskeyEchoEngine.tapRound0(_uiState.value.passkeyEcho))
    fun onPasskeyEchoGlyphTap(glyph: Int) = applyPasskeyEchoResult(PasskeyEchoEngine.tapGlyph(_uiState.value.passkeyEcho, glyph))
    fun onPasskeyEchoAdvanceTap() = applyPasskeyEchoResult(PasskeyEchoEngine.tapAdvance(_uiState.value.passkeyEcho))

    // ==================== MINI GAME 15 (FINAL AUDIT — STRICTLY ZERO AUDIO, ZERO DIALOGUE) ====================

    private fun applyFinalAuditResult(res: FinalAuditActionResult) {
        if (res.effect == FinalAuditEffect.NONE) return
        // Strictly ZERO audio cues per spec (visual + optional haptics only!)
        when (res.effect) {
            FinalAuditEffect.ROUND0_CLICK, FinalAuditEffect.POD_STEP -> haptics.trigger(HapticCue.TAP_LIGHT)
            FinalAuditEffect.GATE_CLEARED -> haptics.trigger(HapticCue.TAP_PRECISION)
            FinalAuditEffect.CERTIFICATE_COMPLETED -> haptics.trigger(HapticCue.AMPLIFY_CLICK)
            FinalAuditEffect.ROUND0_COMPLETE, FinalAuditEffect.LEVEL_READY_TO_ADVANCE, FinalAuditEffect.ADVANCED_LEVEL -> haptics.trigger(HapticCue.CYCLE_SURGE)
            FinalAuditEffect.MINI_GAME_COMPLETED -> haptics.trigger(HapticCue.PUZZLE_SOLVE)
            FinalAuditEffect.RED_X_MISTAKE -> haptics.trigger(HapticCue.PUZZLE_FAIL)
            FinalAuditEffect.NONE -> {}
        }
        _uiState.update { cur ->
            cur.copy(
                finalAudit = res.nextState,
                redXFlashNonce = if (res.effect == FinalAuditEffect.RED_X_MISTAKE) ++redXCounter else cur.redXFlashNonce
            ).withRecomputedPerks()
        }
        if (res.effect != FinalAuditEffect.POD_STEP && res.effect != FinalAuditEffect.GATE_CLEARED) persistNow()
    }

    fun onFinalAuditRound0Tap() = applyFinalAuditResult(FinalAuditEngine.tapRound0(_uiState.value.finalAudit))
    fun onFinalAuditPodTap(pod: Int) = applyFinalAuditResult(FinalAuditEngine.tapPod(_uiState.value.finalAudit, pod))
    fun onFinalAuditAdvanceTap() = applyFinalAuditResult(FinalAuditEngine.tapAdvance(_uiState.value.finalAudit))

    // ==================== LEGACY MINI-GAME HELPERS (RETAINED FOR BACKWARD COMPATIBILITY) ====================

    private fun updateMiniGame(id: MiniGameId, transform: (PersistedMiniGameProgress) -> PersistedMiniGameProgress) {
        _uiState.update { cur ->
            val currentProg = cur.progressOf(id)
            val updated = transform(currentProg)
            val nextMap = cur.miniGameProgress + (id to updated)
            cur.copy(miniGameProgress = nextMap).withRecomputedPerks()
        }
        persistNow()
    }

    fun onMiniGameSelectTab(tab: Int) {
        val id = _uiState.value.activeMiniGameId
        audio.play(SoundCue.PUZZLE_TAP, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_TICK)
        updateMiniGame(id) { prog ->
            val safeTab = tab.coerceIn(0, prog.unlockedLevel.coerceAtMost(id.totalLevels))
            prog.copy(activeTab = safeTab)
        }
    }

    fun onMiniGameTapMiniButton() {
        val id = _uiState.value.activeMiniGameId
        audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_LIGHT)
        updateMiniGame(id) { prog ->
            val farmed = if (id == MiniGameId.THE_FINAL_QUEUE) prog.poolFarmed.sum() else prog.farmedTokens
            val gain = 1 + farmed
            prog.copy(
                miniButtonScore = prog.miniButtonScore + gain,
                totalInternalTaps = prog.totalInternalTaps + 1L
            )
        }
    }

    fun onMiniGameUnlockNextLevel() {
        val id = _uiState.value.activeMiniGameId
        val prog = _uiState.value.progressOf(id)
        val nextLevel = prog.unlockedLevel + 1
        if (nextLevel > id.totalLevels) return

        val reqScore = id.miniButtonThresholds[nextLevel - 1]
        val reqTokens = id.levelFarmTargets[nextLevel - 1]
        val totalFarmed = if (id == MiniGameId.THE_FINAL_QUEUE) prog.poolFarmed.sum() else prog.farmedTokens
        if (prog.miniButtonScore < reqScore || totalFarmed < reqTokens) return

        audio.play(SoundCue.AMPLIFY_BUY, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.AMPLIFY_CLICK)
        updateMiniGame(id) { p ->
            p.copy(
                unlockedLevel = nextLevel,
                activeTab = nextLevel
            )
        }
    }

    fun onMiniGameInternalTap() {
        val id = _uiState.value.activeMiniGameId
        audio.play(SoundCue.PUZZLE_TAP, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_TICK)
        updateMiniGame(id) { p -> p.copy(totalInternalTaps = p.totalInternalTaps + 1L) }
    }

    fun onMiniGameFarmToken(amount: Int, poolIndex: Int) {
        val id = _uiState.value.activeMiniGameId
        audio.play(SoundCue.TAP_ORBITAL, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.TAP_PRECISION)
        updateMiniGame(id) { p ->
            if (poolIndex in 0..3) {
                val nextFarmed = p.poolFarmed.toMutableList()
                val nextAvail = p.poolAvailable.toMutableList()
                nextFarmed[poolIndex] = nextFarmed[poolIndex] + amount
                nextAvail[poolIndex] = nextAvail[poolIndex] + amount
                p.copy(
                    poolFarmed = nextFarmed,
                    poolAvailable = nextAvail,
                    farmedTokens = nextFarmed.sum(),
                    availableTokens = nextAvail.sum()
                )
            } else {
                p.copy(
                    farmedTokens = p.farmedTokens + amount,
                    availableTokens = p.availableTokens + amount
                )
            }
        }
    }

    fun onMiniGameConsumeToken(amount: Int, poolIndex: Int): Boolean {
        val id = _uiState.value.activeMiniGameId
        val p = _uiState.value.progressOf(id)
        if (poolIndex in 0..3) {
            if (p.poolAvailable.getOrElse(poolIndex) { 0 } < amount) return false
            updateMiniGame(id) { cur ->
                val nextAvail = cur.poolAvailable.toMutableList()
                nextAvail[poolIndex] = (nextAvail[poolIndex] - amount).coerceAtLeast(0)
                cur.copy(poolAvailable = nextAvail, availableTokens = nextAvail.sum())
            }
            return true
        } else {
            if (p.availableTokens < amount) return false
            updateMiniGame(id) { cur ->
                cur.copy(availableTokens = (cur.availableTokens - amount).coerceAtLeast(0))
            }
            return true
        }
    }

    fun onMiniGameUpdateFeederBars(bars: List<Int>) {
        val id = _uiState.value.activeMiniGameId
        updateMiniGame(id) { cur -> cur.copy(feederBars = bars) }
    }

    fun onMiniGameRedXMistake() {
        val id = _uiState.value.activeMiniGameId
        audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_FAIL)
        _uiState.update { it.copy(redXFlashNonce = ++redXCounter) }
        updateMiniGame(id) { cur -> cur.copy(redXCount = cur.redXCount + 1) }
    }

    fun onMiniGameComplete() {
        val id = _uiState.value.activeMiniGameId
        val wasDone = id in _uiState.value.completedMiniGames
        audio.play(SoundCue.PUZZLE_SOLVE, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_SOLVE)
        updateMiniGame(id) { cur ->
            cur.copy(
                unlockedLevel = id.totalLevels,
                completed = true
            )
        }
        if (!wasDone) {
            DialogueRegistry.miniGameReturnLines[id]?.let { returnId ->
                dialogueQueue.markPendingForMainReturn(returnId)
                persistNow()
            }
        }
    }

    // ==================== LEVEL 200 FINALE SEQUENCE ====================

    fun triggerLevel200Finale() {
        audio.play(SoundCue.FINALE_CHIME, ignoreUnlockGate = true)
        haptics.trigger(HapticCue.PUZZLE_SOLVE)
        _uiState.update {
            it.copy(
                activeDestination = ActiveDestination.MAIN,
                showPlaytestDrawer = false,
                showSettingsModal = false,
                showDialogueLogModal = false
            )
        }
        applyDialogueDispatch(
            dialogueQueue.enqueueAll(
                ids = DialogueRegistry.finaleSequence,
                isOnMainScreen = true,
                nowMs = System.currentTimeMillis(),
                forceFirstImmediate = true
            )
        )
    }

    fun onLaunchActualAppFromFinale() {
        // Advance immediately from Beat 1 (Audit Passed) to Beat 2 (Error 401)
        if (dialogueQueue.activeDialogueId() == DialogueId.FINALE_200_1) {
            audio.play(SoundCue.ERROR_BUZZ, ignoreUnlockGate = true)
            haptics.trigger(HapticCue.PUZZLE_FAIL)
            applyDialogueDispatch(dialogueQueue.advanceImmediately(isOnMainScreen(), System.currentTimeMillis()))
        } else {
            _uiState.update { it.copy(finaleStage = FinaleOverlayStage.ERROR_401) }
        }
    }

    fun onDismissError401Dialog() {
        // Advance immediately from Beat 2 (Error 401) to Beat 3 (Blank Button Reset)
        if (dialogueQueue.activeDialogueId() == DialogueId.FINALE_200_2) {
            applyDialogueDispatch(dialogueQueue.advanceImmediately(isOnMainScreen(), System.currentTimeMillis()))
        } else {
            _uiState.update {
                it.copy(
                    finaleStage = FinaleOverlayStage.NONE,
                    finaleCompleted = true,
                    postgameTapCount = 0L
                )
            }
            persistNow()
        }
    }

    // ==================== NAVIGATION & MODALS ====================

    fun navigateToMain() {
        _uiState.update { it.copy(activeDestination = ActiveDestination.MAIN) }
        applyDialogueDispatch(dialogueQueue.onReturnedToMainScreen(System.currentTimeMillis()))
        persistNow()
    }

    fun navigateToStatsLedger() {
        if (!_uiState.value.finaleCompleted && !_uiState.value.playtestUnlocked) return
        dialogueTimerJob?.cancel()
        _uiState.update { it.copy(activeDestination = ActiveDestination.STATS_LEDGER) }
    }

    fun navigateToMiniGame(id: MiniGameId, jumpTab: Int? = null) {
        dialogueTimerJob?.cancel()
        if (jumpTab != null) {
            updateMiniGame(id) { p ->
                p.copy(
                    unlockedLevel = maxOf(p.unlockedLevel, jumpTab.coerceIn(0, id.totalLevels)),
                    activeTab = jumpTab.coerceIn(0, id.totalLevels)
                )
            }
        }
        _uiState.update {
            it.copy(
                activeDestination = ActiveDestination.MINI_GAME,
                activeMiniGameId = id
            )
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettingsModal = true, showDialogueLogModal = false) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettingsModal = false) }
    }

    fun openDialogueLog() {
        _uiState.update { it.copy(showDialogueLogModal = true, showSettingsModal = false) }
        if (!dialogueQueue.hasTriggered(DialogueId.REACT_OPEN_LOG)) {
            applyDialogueDispatch(
                dialogueQueue.enqueue(
                    id = DialogueId.REACT_OPEN_LOG,
                    isOnMainScreen = isOnMainScreen(),
                    nowMs = System.currentTimeMillis()
                )
            )
        }
        persistNow()
    }

    fun closeDialogueLog() {
        _uiState.update { it.copy(showDialogueLogModal = false) }
    }

    fun toggleSound() {
        val next = !_uiState.value.soundEnabled
        audio.enabled = next
        _uiState.update { it.copy(soundEnabled = next) }
        if (next) audio.play(SoundCue.TAP_BASE, ignoreUnlockGate = true)
        persistNow()
    }

    fun toggleHaptics() {
        val next = !_uiState.value.hapticsEnabled
        haptics.enabled = next
        _uiState.update { it.copy(hapticsEnabled = next) }
        if (next) haptics.trigger(HapticCue.TAP_PRECISION)
        persistNow()
    }

    fun exportSaveJson(): String {
        persistNow()
        val saved = persistence.load() ?: PersistedGameState()
        return persistence.exportToJson(saved)
    }

    fun importSaveJson(rawJson: String): Boolean {
        val parsed = persistence.importFromJson(rawJson).getOrNull() ?: return false
        persistence.save(parsed)
        loadSavedState()
        return true
    }

    // ==================== HIDDEN DEVELOPER / PLAYTEST DRAWER ====================

    fun unlockPlaytestDrawer() {
        haptics.trigger(HapticCue.PUZZLE_SOLVE)
        _uiState.update { it.copy(playtestUnlocked = true, showPlaytestDrawer = true, showSettingsModal = false) }
    }

    fun openPlaytestDrawer() {
        _uiState.update { it.copy(showPlaytestDrawer = true, showSettingsModal = false) }
    }

    fun closePlaytestDrawer() {
        _uiState.update { it.copy(showPlaytestDrawer = false) }
    }

    fun devSetAmplifyLevel(targetLevel: Int) {
        val safe = targetLevel.coerceAtLeast(0)
        val needed = EconomyEngine.amplifyMilestone(safe)
        audio.audioUnlocked = true
        audio.updateEraForLevel(safe)
        _uiState.update {
            it.copy(
                amplifyLevel = safe,
                totalTaps = maxOf(it.totalTaps, 25L),
                points = maxOf(it.points, needed.multiply(BigInteger.valueOf(3L)))
            )
        }
        persistNow()
    }

    fun devGrantTokensCurrent() {
        val id = _uiState.value.activeMiniGameId
        updateMiniGame(id) { p ->
            if (id == MiniGameId.THE_FINAL_QUEUE) {
                val nf = p.poolFarmed.map { it + 15 }
                val na = p.poolAvailable.map { it + 15 }
                p.copy(
                    miniButtonScore = p.miniButtonScore + 500,
                    poolFarmed = nf,
                    poolAvailable = na,
                    farmedTokens = nf.sum(),
                    availableTokens = na.sum()
                )
            } else {
                p.copy(
                    miniButtonScore = p.miniButtonScore + 500,
                    farmedTokens = p.farmedTokens + 25,
                    availableTokens = p.availableTokens + 25
                )
            }
        }
    }

    fun devJumpLinearStage(id: MiniGameId, level: Int, count: Int = 0) {
        _uiState.update { cur ->
            val updated = when (id) {
                MiniGameId.BAIT_THE_BOT -> {
                    val phase = when (level) {
                        0 -> BaitTheBotPhase.ROUND_0
                        1 -> BaitTheBotPhase.LEVEL_1
                        2 -> BaitTheBotPhase.LEVEL_2
                        else -> BaitTheBotPhase.LEVEL_3
                    }
                    val base = BaitTheBotState(
                        phase = phase,
                        round0Clicks = if (phase == BaitTheBotPhase.ROUND_0) 0 else id.round0Target,
                        botsTrapped = count,
                        completed = false
                    )
                    cur.copy(
                        baitTheBot = if (phase == BaitTheBotPhase.ROUND_0) base else BaitTheBotEngine.spawnPass(base, phase, passIndex = 0)
                    )
                }
                MiniGameId.OPPOSITE_STAMP -> {
                    val phase = when (level) {
                        0 -> FlipTheScriptPhase.ROUND_0
                        1 -> FlipTheScriptPhase.LEVEL_1
                        2 -> FlipTheScriptPhase.LEVEL_2
                        else -> FlipTheScriptPhase.LEVEL_3
                    }
                    val base = FlipTheScriptState(
                        phase = phase,
                        round0Clicks = if (phase == FlipTheScriptPhase.ROUND_0) 0 else id.round0Target,
                        idsStamped = count,
                        completed = false
                    )
                    cur.copy(
                        flipTheScript = if (phase == FlipTheScriptPhase.ROUND_0) base else FlipTheScriptEngine.spawnLayer(base, phase, layerIndex = 0)
                    )
                }
                MiniGameId.FIREWALL_LANES -> {
                    val phase = when (level) {
                        0 -> FirewallLanesPhase.ROUND_0
                        1 -> FirewallLanesPhase.LEVEL_1
                        2 -> FirewallLanesPhase.LEVEL_2
                        else -> FirewallLanesPhase.LEVEL_3
                    }
                    cur.copy(
                        firewallLanes = FirewallLanesState(
                            phase = phase,
                            round0Clicks = if (phase == FirewallLanesPhase.ROUND_0) 0 else id.round0Target,
                            clearancesEarned = count,
                            awaitingAdvance = false,
                            completed = false
                        )
                    )
                }
                MiniGameId.CROSSWALK_FREEZE -> {
                    val phase = when (level) {
                        0 -> CursorCrawlPhase.ROUND_0
                        1 -> CursorCrawlPhase.LEVEL_1
                        2 -> CursorCrawlPhase.LEVEL_2
                        else -> CursorCrawlPhase.LEVEL_3
                    }
                    cur.copy(
                        cursorCrawl = CursorCrawlState(
                            phase = phase,
                            round0Clicks = if (phase == CursorCrawlPhase.ROUND_0) 0 else id.round0Target,
                            checksPassed = count,
                            awaitingAdvance = false,
                            completed = false
                        )
                    )
                }
                MiniGameId.INBOX_CATCH -> {
                    val phase = when (level) {
                        0 -> FactorSyncPhase.ROUND_0
                        1 -> FactorSyncPhase.LEVEL_1
                        2 -> FactorSyncPhase.LEVEL_2
                        else -> FactorSyncPhase.LEVEL_3
                    }
                    cur.copy(
                        factorSync = FactorSyncState(
                            phase = phase,
                            round0Clicks = if (phase == FactorSyncPhase.ROUND_0) 0 else id.round0Target,
                            tokensSynced = count,
                            awaitingAdvance = false,
                            completed = false
                        )
                    )
                }
                MiniGameId.CONVEYOR_PRESS -> {
                    val phase = when (level) {
                        0 -> BotFilterPhase.ROUND_0
                        1 -> BotFilterPhase.LEVEL_1
                        2 -> BotFilterPhase.LEVEL_2
                        else -> BotFilterPhase.LEVEL_3
                    }
                    cur.copy(
                        botFilter = BotFilterState(
                            phase = phase,
                            round0Clicks = if (phase == BotFilterPhase.ROUND_0) 0 else id.round0Target,
                            batchesAudited = count,
                            awaitingAdvance = false,
                            completed = false
                        )
                    )
                }
                MiniGameId.SIGNAL_FLIP -> {
                    val phase = when (level) {
                        0 -> TileAuditPhase.ROUND_0
                        1 -> TileAuditPhase.LEVEL_1
                        2 -> TileAuditPhase.LEVEL_2
                        else -> TileAuditPhase.LEVEL_3
                    }
                    val base = TileAuditState(
                        phase = phase,
                        round0Clicks = if (phase == TileAuditPhase.ROUND_0) 0 else id.round0Target,
                        sheetsVerified = count,
                        awaitingAdvance = false,
                        completed = false
                    )
                    cur.copy(
                        tileAudit = if (phase == TileAuditPhase.ROUND_0) base else TileAuditEngine.spawnSheet(base, phase)
                    )
                }
                MiniGameId.BEAM_BALANCE -> {
                    val phase = when (level) {
                        0 -> UprightCheckPhase.ROUND_0
                        1 -> UprightCheckPhase.LEVEL_1
                        2 -> UprightCheckPhase.LEVEL_2
                        else -> UprightCheckPhase.LEVEL_3
                    }
                    val base = UprightCheckState(
                        phase = phase,
                        round0Clicks = if (phase == UprightCheckPhase.ROUND_0) 0 else id.round0Target,
                        auditsVerified = count,
                        awaitingAdvance = false,
                        completed = false
                    )
                    cur.copy(
                        uprightCheck = if (phase == UprightCheckPhase.ROUND_0) base else UprightCheckEngine.spawnAudit(base, phase)
                    )
                }
                MiniGameId.PAPER_PEEL -> {
                    val phase = when (level) {
                        0 -> SliderFitPhase.ROUND_0
                        1 -> SliderFitPhase.LEVEL_1
                        2 -> SliderFitPhase.LEVEL_2
                        else -> SliderFitPhase.LEVEL_3
                    }
                    val base = SliderFitState(
                        phase = phase,
                        round0Clicks = if (phase == SliderFitPhase.ROUND_0) 0 else id.round0Target,
                        cardsVerified = count,
                        awaitingAdvance = false,
                        completed = false
                    )
                    cur.copy(
                        sliderFit = if (phase == SliderFitPhase.ROUND_0) base else SliderFitEngine.spawnSlider(base, phase, slidersCompleted = 0)
                    )
                }
                MiniGameId.SCANNER_SHAFT -> {
                    val phase = when (level) {
                        0 -> CheckBurstPhase.ROUND_0
                        1 -> CheckBurstPhase.LEVEL_1
                        2 -> CheckBurstPhase.LEVEL_2
                        else -> CheckBurstPhase.LEVEL_3
                    }
                    val base = CheckBurstState(
                        phase = phase,
                        round0Clicks = if (phase == CheckBurstPhase.ROUND_0) 0 else id.round0Target,
                        panelsVerified = count,
                        awaitingAdvance = false,
                        completed = false
                    )
                    cur.copy(
                        checkBurst = if (phase == CheckBurstPhase.ROUND_0) base else CheckBurstEngine.spawnPanel(base, phase)
                    )
                }
                MiniGameId.GLITCH_WATCH -> {
                    val phase = when (level) {
                        0 -> TraceVerifyPhase.ROUND_0
                        1 -> TraceVerifyPhase.LEVEL_1
                        2 -> TraceVerifyPhase.LEVEL_2
                        3 -> TraceVerifyPhase.LEVEL_3
                        4 -> TraceVerifyPhase.LEVEL_4
                        else -> TraceVerifyPhase.LEVEL_5
                    }
                    val base = TraceVerifyState(
                        phase = phase,
                        round0Clicks = if (phase == TraceVerifyPhase.ROUND_0) 0 else id.round0Target,
                        tracesVerified = count,
                        awaitingAdvance = false,
                        completed = false
                    )
                    cur.copy(
                        traceVerify = if (phase == TraceVerifyPhase.ROUND_0) base else TraceVerifyEngine.generateTrace(base, phase)
                    )
                }
                MiniGameId.FUSE_TRIM -> {
                    val phase = when (level) {
                        0 -> DDoSGuardPhase.ROUND_0
                        1 -> DDoSGuardPhase.LEVEL_1
                        2 -> DDoSGuardPhase.LEVEL_2
                        3 -> DDoSGuardPhase.LEVEL_3
                        4 -> DDoSGuardPhase.LEVEL_4
                        else -> DDoSGuardPhase.LEVEL_5
                    }
                    cur.copy(
                        ddosGuard = DDoSGuardState(
                            phase = phase,
                            round0Clicks = if (phase == DDoSGuardPhase.ROUND_0) 0 else id.round0Target,
                            wavesDefended = count,
                            awaitingAdvance = false,
                            completed = false
                        )
                    )
                }
                MiniGameId.SHAPE_CHUTE -> {
                    val phase = when (level) {
                        0 -> PasskeyEchoPhase.ROUND_0
                        1 -> PasskeyEchoPhase.LEVEL_1
                        2 -> PasskeyEchoPhase.LEVEL_2
                        3 -> PasskeyEchoPhase.LEVEL_3
                        4 -> PasskeyEchoPhase.LEVEL_4
                        else -> PasskeyEchoPhase.LEVEL_5
                    }
                    val base = PasskeyEchoState(
                        phase = phase,
                        round0Clicks = if (phase == PasskeyEchoPhase.ROUND_0) 0 else id.round0Target,
                        auditsVerified = count,
                        awaitingAdvance = false,
                        completed = false
                    )
                    cur.copy(
                        passkeyEcho = if (phase == PasskeyEchoPhase.ROUND_0) base else PasskeyEchoEngine.spawnPasskey(base, phase, passkeyIndex = 0)
                    )
                }
                MiniGameId.RING_CATCH -> {
                    val phase = when (level) {
                        0 -> BiometricRingPhase.ROUND_0
                        1 -> BiometricRingPhase.LEVEL_1
                        2 -> BiometricRingPhase.LEVEL_2
                        3 -> BiometricRingPhase.LEVEL_3
                        4 -> BiometricRingPhase.LEVEL_4
                        else -> BiometricRingPhase.LEVEL_5
                    }
                    cur.copy(
                        biometricRing = BiometricRingState(
                            phase = phase,
                            round0Clicks = if (phase == BiometricRingPhase.ROUND_0) 0 else id.round0Target,
                            scansVerified = count,
                            awaitingAdvance = false,
                            completed = false
                        )
                    )
                }
                MiniGameId.THE_FINAL_QUEUE -> {
                    val phase = when (level) {
                        0 -> FinalAuditPhase.ROUND_0
                        1 -> FinalAuditPhase.LEVEL_1
                        2 -> FinalAuditPhase.LEVEL_2
                        3 -> FinalAuditPhase.LEVEL_3
                        4 -> FinalAuditPhase.LEVEL_4
                        else -> FinalAuditPhase.LEVEL_5
                    }
                    val base = FinalAuditState(
                        phase = phase,
                        round0Clicks = if (phase == FinalAuditPhase.ROUND_0) 0 else id.round0Target,
                        certificatesVerified = count,
                        awaitingAdvance = false,
                        completed = false
                    )
                    cur.copy(
                        finalAudit = if (phase == FinalAuditPhase.ROUND_0) base else FinalAuditEngine.spawnCertificate(base, phase)
                    )
                }
            }
            updated.copy(
                activeDestination = ActiveDestination.MINI_GAME,
                activeMiniGameId = id
            ).withRecomputedPerks()
        }
        persistNow()
    }

    fun devCompleteMiniGame(id: MiniGameId) {
        _uiState.update { cur ->
            val next = when (id) {
                MiniGameId.BAIT_THE_BOT -> cur.copy(
                    baitTheBot = BaitTheBotEngine.spawnPass(
                        cur.baitTheBot.copy(
                            phase = BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3,
                            round0Clicks = id.round0Target,
                            botsTrapped = maxOf(100, cur.baitTheBot.botsTrapped),
                            completed = true
                        ),
                        BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3,
                        passIndex = 0
                    )
                )
                MiniGameId.OPPOSITE_STAMP -> cur.copy(
                    flipTheScript = FlipTheScriptEngine.spawnLayer(
                        cur.flipTheScript.copy(
                            phase = FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3,
                            round0Clicks = id.round0Target,
                            idsStamped = maxOf(100, cur.flipTheScript.idsStamped),
                            completed = true
                        ),
                        FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3,
                        layerIndex = 0
                    )
                )
                MiniGameId.FIREWALL_LANES -> cur.copy(
                    firewallLanes = cur.firewallLanes.copy(
                        phase = FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3,
                        round0Clicks = id.round0Target,
                        clearancesEarned = maxOf(100, cur.firewallLanes.clearancesEarned),
                        awaitingAdvance = false,
                        completed = true
                    )
                )
                MiniGameId.CROSSWALK_FREEZE -> cur.copy(
                    cursorCrawl = cur.cursorCrawl.copy(
                        phase = CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3,
                        round0Clicks = id.round0Target,
                        checksPassed = maxOf(100, cur.cursorCrawl.checksPassed),
                        awaitingAdvance = false,
                        completed = true
                    )
                )
                MiniGameId.INBOX_CATCH -> cur.copy(
                    factorSync = cur.factorSync.copy(
                        phase = FactorSyncPhase.COMPLETED_ENDLESS_LEVEL_3,
                        round0Clicks = id.round0Target,
                        tokensSynced = maxOf(100, cur.factorSync.tokensSynced),
                        awaitingAdvance = false,
                        completed = true
                    )
                )
                MiniGameId.CONVEYOR_PRESS -> cur.copy(
                    botFilter = cur.botFilter.copy(
                        phase = BotFilterPhase.COMPLETED_ENDLESS_LEVEL_3,
                        round0Clicks = id.round0Target,
                        batchesAudited = maxOf(100, cur.botFilter.batchesAudited),
                        awaitingAdvance = false,
                        completed = true
                    )
                )
                MiniGameId.SIGNAL_FLIP -> cur.copy(
                    tileAudit = TileAuditEngine.spawnSheet(
                        cur.tileAudit.copy(
                            phase = TileAuditPhase.COMPLETED_ENDLESS_LEVEL_3,
                            round0Clicks = id.round0Target,
                            sheetsVerified = maxOf(100, cur.tileAudit.sheetsVerified),
                            awaitingAdvance = false,
                            completed = true
                        ),
                        TileAuditPhase.COMPLETED_ENDLESS_LEVEL_3
                    )
                )
                MiniGameId.BEAM_BALANCE -> cur.copy(
                    uprightCheck = UprightCheckEngine.spawnAudit(
                        cur.uprightCheck.copy(
                            phase = UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3,
                            round0Clicks = id.round0Target,
                            auditsVerified = maxOf(100, cur.uprightCheck.auditsVerified),
                            awaitingAdvance = false,
                            completed = true
                        ),
                        UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3
                    )
                )
                MiniGameId.PAPER_PEEL -> cur.copy(
                    sliderFit = SliderFitEngine.spawnSlider(
                        cur.sliderFit.copy(
                            phase = SliderFitPhase.COMPLETED_ENDLESS_LEVEL_3,
                            round0Clicks = id.round0Target,
                            cardsVerified = maxOf(100, cur.sliderFit.cardsVerified),
                            awaitingAdvance = false,
                            completed = true
                        ),
                        SliderFitPhase.COMPLETED_ENDLESS_LEVEL_3,
                        slidersCompleted = 0
                    )
                )
                MiniGameId.SCANNER_SHAFT -> cur.copy(
                    checkBurst = CheckBurstEngine.spawnPanel(
                        cur.checkBurst.copy(
                            phase = CheckBurstPhase.COMPLETED_ENDLESS_LEVEL_3,
                            round0Clicks = id.round0Target,
                            panelsVerified = maxOf(100, cur.checkBurst.panelsVerified),
                            awaitingAdvance = false,
                            completed = true
                        ),
                        CheckBurstPhase.COMPLETED_ENDLESS_LEVEL_3
                    )
                )
                MiniGameId.GLITCH_WATCH -> cur.copy(
                    traceVerify = TraceVerifyEngine.generateTrace(
                        cur.traceVerify.copy(
                            phase = TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5,
                            round0Clicks = id.round0Target,
                            tracesVerified = maxOf(100, cur.traceVerify.tracesVerified),
                            awaitingAdvance = false,
                            completed = true
                        ),
                        TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5
                    )
                )
                MiniGameId.FUSE_TRIM -> cur.copy(
                    ddosGuard = cur.ddosGuard.copy(
                        phase = DDoSGuardPhase.COMPLETED_ENDLESS_LEVEL_5,
                        round0Clicks = id.round0Target,
                        wavesDefended = maxOf(100, cur.ddosGuard.wavesDefended),
                        awaitingAdvance = false,
                        completed = true
                    )
                )
                MiniGameId.SHAPE_CHUTE -> cur.copy(
                    passkeyEcho = PasskeyEchoEngine.spawnPasskey(
                        cur.passkeyEcho.copy(
                            phase = PasskeyEchoPhase.COMPLETED_ENDLESS_LEVEL_5,
                            round0Clicks = id.round0Target,
                            auditsVerified = maxOf(100, cur.passkeyEcho.auditsVerified),
                            awaitingAdvance = false,
                            completed = true
                        ),
                        PasskeyEchoPhase.COMPLETED_ENDLESS_LEVEL_5,
                        passkeyIndex = 0
                    )
                )
                MiniGameId.RING_CATCH -> cur.copy(
                    biometricRing = cur.biometricRing.copy(
                        phase = BiometricRingPhase.COMPLETED_ENDLESS_LEVEL_5,
                        round0Clicks = id.round0Target,
                        scansVerified = maxOf(100, cur.biometricRing.scansVerified),
                        awaitingAdvance = false,
                        completed = true
                    )
                )
                MiniGameId.THE_FINAL_QUEUE -> cur.copy(
                    finalAudit = FinalAuditEngine.spawnCertificate(
                        cur.finalAudit.copy(
                            phase = FinalAuditPhase.COMPLETED_ENDLESS_LEVEL_5,
                            round0Clicks = id.round0Target,
                            certificatesVerified = maxOf(100, cur.finalAudit.certificatesVerified),
                            awaitingAdvance = false,
                            completed = true
                        ),
                        FinalAuditPhase.COMPLETED_ENDLESS_LEVEL_5
                    )
                )
            }
            next.withRecomputedPerks()
        }
        persistNow()
    }

    fun devCompleteAllMiniGames() {
        for (id in MiniGameId.ordered) devCompleteMiniGame(id)
    }

    fun devResetAllSaveData() {
        persistence.clear()
        dialogueTimerJob?.cancel()
        dialogueQueue.reset()
        recentMainTapTimestamps.clear()
        lastBackgroundedAtMs = 0L
        audio.audioUnlocked = false
        audio.updateEraForLevel(0)
        _uiState.value = GameUiState(playtestUnlocked = true)
    }
}
