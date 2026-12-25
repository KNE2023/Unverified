package com.unverified.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unverified.app.core.ActiveDestination
import com.unverified.app.core.MiniGameId
import com.unverified.app.ui.components.EdgeNavigationRail
import com.unverified.app.ui.minigames.*
import com.unverified.app.ui.screens.*

@Composable
fun UnverifiedApp(viewModel: GameViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Intercept system back gesture/hardware back inside mini-games, Stats Ledger, or any open modal.
    // Only allow exiting the app when on MAIN with no modal open!
    val interceptBack = state.showSettingsModal ||
        state.showDialogueLogModal ||
        state.showPlaytestDrawer ||
        state.activeDestination != ActiveDestination.MAIN

    BackHandler(enabled = interceptBack) {
        when {
            state.showPlaytestDrawer -> viewModel.closePlaytestDrawer()
            state.showSettingsModal -> viewModel.closeSettings()
            state.showDialogueLogModal -> viewModel.closeDialogueLog()
            state.activeDestination != ActiveDestination.MAIN -> viewModel.navigateToMain()
        }
    }

    val isOverlayPaused = state.showSettingsModal || state.showDialogueLogModal || state.showPlaytestDrawer

    Box(modifier = Modifier.fillMaxSize()) {
        when (state.activeDestination) {
            ActiveDestination.MAIN -> {
                MainTappingScreen(
                    state = state,
                    onTapMainButton = viewModel::onMainButtonTap,
                    onPurchaseAmplify = viewModel::onPurchaseAmplify,
                    onWithdrawReserve = viewModel::onWithdrawRhythmReserve,
                    onOpenSettings = viewModel::openSettings,
                    onOpenDialogueLog = viewModel::openDialogueLog,
                    onTapDialogueBanner = viewModel::onTapDialogueBanner
                )
            }

            ActiveDestination.STATS_LEDGER -> {
                LifetimeStatsLedgerScreen(
                    state = state,
                    onOpenDialogueLog = viewModel::openDialogueLog,
                    onBackToMain = viewModel::navigateToMain
                )
            }

            ActiveDestination.MINI_GAME -> {
                when (state.activeMiniGameId) {
                    MiniGameId.BAIT_THE_BOT -> BaitTheBotScreen(
                        state = state.baitTheBot,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onBaitTheBotRound0Tap,
                        onTapLure = viewModel::onBaitTheBotLureTap,
                        onTapLock = viewModel::onBaitTheBotLockTap,
                        onTapAdvance = viewModel::onBaitTheBotAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.OPPOSITE_STAMP -> FlipTheScriptScreen(
                        state = state.flipTheScript,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onFlipTheScriptRound0Tap,
                        onTapLeft = viewModel::onFlipTheScriptLeftTap,
                        onTapRight = viewModel::onFlipTheScriptRightTap,
                        onTapAdvance = viewModel::onFlipTheScriptAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.FIREWALL_LANES -> FirewallLanesScreen(
                        state = state.firewallLanes,
                        isOverlayPaused = isOverlayPaused,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onFirewallLanesRound0Tap,
                        onLaneMoveTap = viewModel::onFirewallLanesMoveTap,
                        onColumnCleared = viewModel::onFirewallLanesColumnCleared,
                        onClearanceEarned = viewModel::onFirewallLanesClearanceEarned,
                        onCollisionRedX = viewModel::onFirewallLanesCollision,
                        onTapAdvance = viewModel::onFirewallLanesAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.CROSSWALK_FREEZE -> CursorCrawlScreen(
                        state = state.cursorCrawl,
                        isOverlayPaused = isOverlayPaused,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onCursorCrawlRound0Tap,
                        onMoveTick = viewModel::onCursorCrawlMoveTick,
                        onHoldTap = viewModel::onCursorCrawlHoldTap,
                        onCheckPassed = viewModel::onCursorCrawlCheckPassed,
                        onMistakeRedX = viewModel::onCursorCrawlMistake,
                        onTapAdvance = viewModel::onCursorCrawlAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.INBOX_CATCH -> FactorSyncScreen(
                        state = state.factorSync,
                        isOverlayPaused = isOverlayPaused,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onFactorSyncRound0Tap,
                        onChannelTap = viewModel::onFactorSyncChannelTap,
                        onTokenCompleted = viewModel::onFactorSyncTokenCompleted,
                        onOverloadRedX = viewModel::onFactorSyncMistake,
                        onTapAdvance = viewModel::onFactorSyncAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.CONVEYOR_PRESS -> BotFilterScreen(
                        state = state.botFilter,
                        isOverlayPaused = isOverlayPaused,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onBotFilterRound0Tap,
                        onCardQueued = viewModel::onBotFilterCardQueued,
                        onRingStripped = viewModel::onBotFilterRingStripped,
                        onHumanVerified = viewModel::onBotFilterHumanVerified,
                        onBatchCompleted = viewModel::onBotFilterBatchCompleted,
                        onMistakeRedX = viewModel::onBotFilterMistake,
                        onTapAdvance = viewModel::onBotFilterAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.SIGNAL_FLIP -> TileAuditScreen(
                        state = state.tileAudit,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onTileAuditRound0Tap,
                        onTapColumn = viewModel::onTileAuditColumnTap,
                        onTapAdvance = viewModel::onTileAuditAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.BEAM_BALANCE -> UprightCheckScreen(
                        state = state.uprightCheck,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onUprightCheckRound0Tap,
                        onTapRotateLeft = viewModel::onUprightCheckRotateLeftTap,
                        onTapLock = viewModel::onUprightCheckLockTap,
                        onTapRotateRight = viewModel::onUprightCheckRotateRightTap,
                        onTapAdvance = viewModel::onUprightCheckAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.PAPER_PEEL -> SliderFitScreen(
                        state = state.sliderFit,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onSliderFitRound0Tap,
                        onTapStep = viewModel::onSliderFitStepTap,
                        onTapJump = viewModel::onSliderFitJumpTap,
                        onTapFit = viewModel::onSliderFitFitTap,
                        onTapAdvance = viewModel::onSliderFitAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.SCANNER_SHAFT -> CheckBurstScreen(
                        state = state.checkBurst,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onCheckBurstRound0Tap,
                        onTapBox = viewModel::onCheckBurstBoxTap,
                        onTapAdvance = viewModel::onCheckBurstAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.GLITCH_WATCH -> TraceVerifyScreen(
                        state = state.traceVerify,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onTraceVerifyRound0Tap,
                        onTapDirection = viewModel::onTraceVerifyDirectionTap,
                        onTapAdvance = viewModel::onTraceVerifyAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.FUSE_TRIM -> DDoSGuardScreen(
                        state = state.ddosGuard,
                        isOverlayPaused = isOverlayPaused,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onDDoSGuardRound0Tap,
                        onDryOrDeflectTap = viewModel::onDDoSGuardDryTap,
                        onBotHit = viewModel::onDDoSGuardBotHit,
                        onWaveDefended = viewModel::onDDoSGuardWaveDefended,
                        onMistakeRedX = viewModel::onDDoSGuardMistake,
                        onTapAdvance = viewModel::onDDoSGuardAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.SHAPE_CHUTE -> PasskeyEchoScreen(
                        state = state.passkeyEcho,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onPasskeyEchoRound0Tap,
                        onTapGlyph = viewModel::onPasskeyEchoGlyphTap,
                        onTapAdvance = viewModel::onPasskeyEchoAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.RING_CATCH -> BiometricRingScreen(
                        state = state.biometricRing,
                        isOverlayPaused = isOverlayPaused,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onBiometricRingRound0Tap,
                        onFlipTap = viewModel::onBiometricRingFlipTap,
                        onDoubleRingStripped = viewModel::onBiometricRingDoubleRingStripped,
                        onNodeCaptured = viewModel::onBiometricRingNodeCaptured,
                        onScanCompleted = viewModel::onBiometricRingScanCompleted,
                        onMistakeRedX = viewModel::onBiometricRingMistake,
                        onTapAdvance = viewModel::onBiometricRingAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )

                    MiniGameId.THE_FINAL_QUEUE -> FinalAuditScreen(
                        state = state.finalAudit,
                        redXFlashNonce = state.redXFlashNonce,
                        onTapRound0 = viewModel::onFinalAuditRound0Tap,
                        onTapPod = viewModel::onFinalAuditPodTap,
                        onTapAdvance = viewModel::onFinalAuditAdvanceTap,
                        onOpenDialogueLog = viewModel::openDialogueLog,
                        onBackToMain = viewModel::navigateToMain
                    )
                }
            }
        }

        EdgeNavigationRail(
            state = state,
            onSelectMain = viewModel::navigateToMain,
            onSelectMiniGame = { viewModel.navigateToMiniGame(it) },
            onSelectStats = viewModel::navigateToStatsLedger,
            modifier = Modifier.align(Alignment.CenterEnd)
        )

        if (state.showSettingsModal) {
            SettingsOverlayModal(
                state = state,
                onToggleSound = viewModel::toggleSound,
                onToggleHaptics = viewModel::toggleHaptics,
                onExportJson = viewModel::exportSaveJson,
                onImportJson = viewModel::importSaveJson,
                onUnlockPlaytest = viewModel::unlockPlaytestDrawer,
                onOpenPlaytest = viewModel::openPlaytestDrawer,
                onClose = viewModel::closeSettings
            )
        }

        if (state.showDialogueLogModal) {
            DialogueLogModal(
                state = state,
                onClose = viewModel::closeDialogueLog
            )
        }

        if (state.showPlaytestDrawer) {
            PlaytestDrawerModal(
                state = state,
                onSetLevel = viewModel::devSetAmplifyLevel,
                onCompleteAllMiniGames = viewModel::devCompleteAllMiniGames,
                onJumpLinearStage = viewModel::devJumpLinearStage,
                onCompleteCurrent = { viewModel.devCompleteMiniGame(state.activeMiniGameId) },
                onTriggerFinale = viewModel::triggerLevel200Finale,
                onResetSave = viewModel::devResetAllSaveData,
                onClose = viewModel::closePlaytestDrawer
            )
        }

        FinaleOverlay(
            stage = state.finaleStage,
            onLaunchActualApp = viewModel::onLaunchActualAppFromFinale,
            onDismissError401 = viewModel::onDismissError401Dialog
        )
    }
}
