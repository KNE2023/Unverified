package com.unverified.app.ui.minigames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unverified.app.minigames.FactorSyncEngine
import com.unverified.app.minigames.FactorSyncEvent
import com.unverified.app.minigames.FactorSyncPhase
import com.unverified.app.minigames.FactorSyncState
import com.unverified.app.minigames.TileAuditPhase
import com.unverified.app.minigames.TileAuditState
import com.unverified.app.minigames.UprightCheckPhase
import com.unverified.app.minigames.UprightCheckState
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// =================================================================================================
// MINI GAME 5 (PAGE 5): FACTOR SYNC SCREEN
// =================================================================================================

@Composable
fun FactorSyncScreen(
    state: FactorSyncState,
    isOverlayPaused: Boolean,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onChannelTap: (synced: Boolean) -> Unit,
    onTokenCompleted: () -> Unit,
    onOverloadRedX: () -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val isAppResumed = rememberIsAppResumed()
    val tierKey = when (state.phase) {
        FactorSyncPhase.ROUND_0 -> 0
        FactorSyncPhase.LEVEL_1 -> 1
        FactorSyncPhase.LEVEL_2 -> 2
        FactorSyncPhase.LEVEL_3, FactorSyncPhase.COMPLETED_ENDLESS_LEVEL_3 -> 3
    }

    var runtime by remember(tierKey) { mutableStateOf(FactorSyncEngine.initialRuntime(state.phase)) }
    LaunchedEffect(state.awaitingAdvance) {
        if (state.awaitingAdvance) {
            runtime = FactorSyncEngine.initialRuntime(state.phase)
        }
    }

    var bridgePulseNonce by remember { mutableLongStateOf(0L) }
    val bridgePulseAlpha = remember { Animatable(0f) }
    LaunchedEffect(bridgePulseNonce) {
        if (bridgePulseNonce > 0L) {
            bridgePulseAlpha.snapTo(1f)
            bridgePulseAlpha.animateTo(0f, tween(280))
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestPaused by rememberUpdatedState(isOverlayPaused)
    val simActive = state.areActionButtonsEnabled && !isOverlayPaused && isAppResumed && !runtime.awaitingFirstTap

    LaunchedEffect(simActive, tierKey) {
        if (!simActive) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos == 0L) {
                    lastNanos = nanos
                    return@withFrameNanos
                }
                val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = nanos
                if (!latestState.areActionButtonsEnabled || latestPaused || !isAppResumed) return@withFrameNanos
                runtime = FactorSyncEngine.tick(runtime, latestState.phase, dt)
            }
        }
    }

    val counterMode = when (state.phase) {
        FactorSyncPhase.ROUND_0 -> CounterDisplayMode.ROUND_0
        FactorSyncPhase.COMPLETED_ENDLESS_LEVEL_3 -> CounterDisplayMode.ENDLESS
        else -> CounterDisplayMode.LEVEL_PROGRESS
    }
    val counterVal = if (state.phase == FactorSyncPhase.ROUND_0) state.round0Clicks else state.tokensSynced
    val pulse = bridgePulseAlpha.value

    LinearMiniGameShell(
        title = "Factor Sync",
        counterValue = counterVal,
        counterMode = counterMode,
        arenaAlpha = state.arenaAlpha,
        isRound0Active = state.isRound0ButtonActive,
        awaitingAdvance = state.awaitingAdvance,
        advanceLabel = state.advanceButtonLabel,
        redXFlashNonce = redXFlashNonce,
        arenaBorderColor = when {
            pulse > 0.05f -> UnverifiedPalette.Alabaster
            runtime.swapGraceRemainingSec > 0f -> UnverifiedPalette.AmberGlow
            runtime.bothInSync && state.areActionButtonsEnabled -> UnverifiedPalette.Alabaster.copy(alpha = 0.7f)
            else -> UnverifiedPalette.Hairline
        },
        arenaBorderWidth = if (pulse > 0.05f || runtime.swapGraceRemainingSec > 0f) 2.2.dp else 1.5.dp,
        onTapRound0 = onTapRound0,
        onTapAdvance = onTapAdvance,
        onOpenDialogueLog = onOpenDialogueLog,
        onBackToMain = onBackToMain,
        arenaContent = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Two side-by-side glass channels (Channel A left, Channel B right) + horizontal Sync Bridge light
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val showFastDrain = state.phase != FactorSyncPhase.ROUND_0 && state.phase != FactorSyncPhase.LEVEL_1
                    val aFaster = showFastDrain && runtime.drainA > runtime.drainB
                    val bFaster = showFastDrain && runtime.drainB > runtime.drainA
                    val inGrace = runtime.swapGraceRemainingSec > 0f

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val chanW = minOf(size.width * 0.28f, 76.dp.toPx())
                        val gapW = size.width * 0.18f
                        val totalW = chanW * 2f + gapW
                        val leftX = (size.width - totalW) / 2f
                        val rightX = leftX + chanW + gapW
                        val topPad = 16.dp.toPx()
                        val trackH = (size.height - topPad - 4.dp.toPx()).coerceAtLeast(40f)
                        val r = CornerRadius(8.dp.toPx(), 8.dp.toPx())

                        fun yForPct(pct: Float): Float = topPad + trackH * (1f - (pct / 100f).coerceIn(0f, 1f))

                        fun drawChannel(
                            x: Float,
                            fillPct: Float,
                            lowPct: Float,
                            highPct: Float,
                            isGraceLowered: Boolean
                        ) {
                            // Glass tube background
                            drawRoundRect(
                                color = UnverifiedPalette.CanvasCharcoal,
                                topLeft = Offset(x, topPad),
                                size = Size(chanW, trackH),
                                cornerRadius = r
                            )
                            // Shaded Red Overload Zone strictly above Sync Band up to 100% (Amber during L3 grace!)
                            val overloadBottomY = yForPct(highPct)
                            val overloadColor = if (isGraceLowered) {
                                UnverifiedPalette.AmberGlow.copy(alpha = 0.28f)
                            } else {
                                UnverifiedPalette.CrimsonAlert.copy(alpha = 0.26f)
                            }
                            drawRoundRect(
                                color = overloadColor,
                                topLeft = Offset(x, topPad),
                                size = Size(chanW, (overloadBottomY - topPad).coerceAtLeast(0f)),
                                cornerRadius = r
                            )

                            // Solid crisp white fill bar rising from bottom
                            val fillTopY = yForPct(fillPct)
                            val fillH = (topPad + trackH - fillTopY).coerceAtLeast(0f)
                            if (fillH > 1f) {
                                val inBand = fillPct in lowPct..highPct
                                drawRoundRect(
                                    color = if (inBand) UnverifiedPalette.Alabaster else UnverifiedPalette.Alabaster.copy(alpha = 0.65f),
                                    topLeft = Offset(x + 3.dp.toPx(), fillTopY),
                                    size = Size(chanW - 6.dp.toPx(), fillH),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                            }

                            // Highlighted white Sync Band bracket
                            val bandTopY = yForPct(highPct)
                            val bandBotY = yForPct(lowPct)
                            drawRect(
                                color = UnverifiedPalette.Alabaster.copy(alpha = 0.10f),
                                topLeft = Offset(x, bandTopY),
                                size = Size(chanW, (bandBotY - bandTopY).coerceAtLeast(2f))
                            )
                            drawRect(
                                color = UnverifiedPalette.Alabaster,
                                topLeft = Offset(x, bandTopY),
                                size = Size(chanW, (bandBotY - bandTopY).coerceAtLeast(2f)),
                                style = Stroke(width = 2.dp.toPx())
                            )

                            // Outer glass frame
                            drawRoundRect(
                                color = UnverifiedPalette.Hairline,
                                topLeft = Offset(x, topPad),
                                size = Size(chanW, trackH),
                                cornerRadius = r,
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                        }

                        val aLoweredGrace = inGrace && runtime.bandAHigh < runtime.bandBHigh
                        val bLoweredGrace = inGrace && runtime.bandBHigh < runtime.bandAHigh
                        drawChannel(leftX, runtime.barA, runtime.bandALow, runtime.bandAHigh, aLoweredGrace)
                        drawChannel(rightX, runtime.barB, runtime.bandBLow, runtime.bandBHigh, bLoweredGrace)

                        // Horizontal Sync Bridge light connecting both channels (illuminates only when BOTH sit in-band!)
                        val bridgeY = (yForPct((runtime.bandALow + runtime.bandAHigh) / 2f) + yForPct((runtime.bandBLow + runtime.bandBHigh) / 2f)) / 2f
                        val bridgeLit = (runtime.bothInSync && state.areActionButtonsEnabled) || pulse > 0.05f
                        drawLine(
                            color = if (bridgeLit) UnverifiedPalette.Alabaster else UnverifiedPalette.Hairline.copy(alpha = 0.5f),
                            start = Offset(leftX + chanW, bridgeY),
                            end = Offset(rightX, bridgeY),
                            strokeWidth = if (bridgeLit) 4.dp.toPx() else 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = if (bridgeLit) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline,
                            radius = if (bridgeLit) 6.dp.toPx() else 4.dp.toPx(),
                            center = Offset((leftX + chanW + rightX) / 2f, bridgeY)
                        )
                    }

                    // Fast drain markers (▼▼) above Channel A / B on Levels 2–3
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Text(
                            text = if (aFaster) "A  ▼▼" else "A",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (aFaster) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.AlabasterDim
                        )
                        Text(
                            text = if (bFaster) "B  ▼▼" else "B",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (bFaster) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.AlabasterDim
                        )
                    }
                }

                SegmentedMiniProgressBar(
                    filledCount = runtime.currentTokenTaps,
                    totalCount = state.targetTapsPerToken,
                    completed = state.awaitingAdvance
                )
            }
        },
        controlsContent = { geom ->
            // Confirmed Layout: Side-by-side FACTOR A and FACTOR B centered at 70% height beneath Channels A & B
            Row(
                modifier = Modifier
                    .offset(y = geom.lowerRowTop)
                    .fillMaxWidth()
                    .height(geom.actionButtonHeight)
                    .padding(start = 18.dp, end = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InstantActionButton(
                    label = "FACTOR A",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    accent = if (runtime.inSyncA && state.areActionButtonsEnabled) UnverifiedPalette.BrassBright else null,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = {
                        if (!latestPaused && latestState.areActionButtonsEnabled) {
                            val res = FactorSyncEngine.tapChannel(runtime, latestState.phase, isChannelA = true)
                            runtime = res.runtime
                            for (ev in res.events) {
                                when (ev) {
                                    FactorSyncEvent.PUMP_ONLY -> onChannelTap(false)
                                    FactorSyncEvent.SYNCED_TAP -> onChannelTap(true)
                                    FactorSyncEvent.TOKEN_COMPLETED -> {
                                        bridgePulseNonce++
                                        onTokenCompleted()
                                    }
                                    FactorSyncEvent.OVERLOAD_RED_X -> onOverloadRedX()
                                    else -> {}
                                }
                            }
                        }
                    }
                )
                InstantActionButton(
                    label = "FACTOR B",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    accent = if (runtime.inSyncB && state.areActionButtonsEnabled) UnverifiedPalette.BrassBright else null,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = {
                        if (!latestPaused && latestState.areActionButtonsEnabled) {
                            val res = FactorSyncEngine.tapChannel(runtime, latestState.phase, isChannelA = false)
                            runtime = res.runtime
                            for (ev in res.events) {
                                when (ev) {
                                    FactorSyncEvent.PUMP_ONLY -> onChannelTap(false)
                                    FactorSyncEvent.SYNCED_TAP -> onChannelTap(true)
                                    FactorSyncEvent.TOKEN_COMPLETED -> {
                                        bridgePulseNonce++
                                        onTokenCompleted()
                                    }
                                    FactorSyncEvent.OVERLOAD_RED_X -> onOverloadRedX()
                                    else -> {}
                                }
                            }
                        }
                    }
                )
            }
        }
    )
}

// =================================================================================================
// MINI GAME 7 (PAGE 7): TILE AUDIT SCREEN (ZERO WAITING)
// =================================================================================================

@Composable
fun TileAuditScreen(
    state: TileAuditState,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onTapColumn: (Int) -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val counterMode = when (state.phase) {
        TileAuditPhase.ROUND_0 -> CounterDisplayMode.ROUND_0
        TileAuditPhase.COMPLETED_ENDLESS_LEVEL_3 -> CounterDisplayMode.ENDLESS
        else -> CounterDisplayMode.LEVEL_PROGRESS
    }
    val counterVal = if (state.phase == TileAuditPhase.ROUND_0) state.round0Clicks else state.sheetsVerified

    LinearMiniGameShell(
        title = "Tile Audit",
        counterValue = counterVal,
        counterMode = counterMode,
        arenaAlpha = state.arenaAlpha,
        isRound0Active = state.isRound0ButtonActive,
        awaitingAdvance = state.awaitingAdvance,
        advanceLabel = state.advanceButtonLabel,
        redXFlashNonce = redXFlashNonce,
        onTapRound0 = onTapRound0,
        onTapAdvance = onTapAdvance,
        onOpenDialogueLog = onOpenDialogueLog,
        onBackToMain = onBackToMain,
        arenaContent = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 3-column by 5-row vertical CAPTCHA grid (Row 4 top lookahead -> Row 0 bottom Active Row)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (visualRow in 4 downTo 0) {
                        val rowData = state.queue.getOrNull(visualRow)
                        val isActiveRow = visualRow == 0 && !state.awaitingAdvance
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = if (isActiveRow) 1.8.dp else 0.dp,
                                    color = if (isActiveRow) UnverifiedPalette.Alabaster else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(if (isActiveRow) 3.dp else 1.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (col in 0 until 3) {
                                val isHuman = rowData != null && col in rowData.humanCols
                                val isChecked = rowData != null && col in rowData.checkedCols
                                val isRedBot = rowData != null && !isHuman && rowData.fillNoiseWithRedBots
                                val rowDim = if (visualRow == 0) 1f else (0.72f - (visualRow - 1) * 0.12f).coerceAtLeast(0.32f)

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            when {
                                                isHuman && !isChecked -> UnverifiedPalette.Alabaster.copy(alpha = 0.16f * rowDim)
                                                isRedBot -> UnverifiedPalette.CrimsonAlert.copy(alpha = 0.18f * rowDim)
                                                else -> UnverifiedPalette.CanvasCharcoal
                                            }
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = when {
                                                isHuman && !isChecked -> UnverifiedPalette.Alabaster.copy(alpha = 0.85f * rowDim)
                                                isChecked -> UnverifiedPalette.BrassBright.copy(alpha = 0.55f)
                                                isRedBot -> UnverifiedPalette.CrimsonAlert.copy(alpha = 0.72f * rowDim)
                                                else -> UnverifiedPalette.Hairline.copy(alpha = 0.35f)
                                            },
                                            shape = RoundedCornerShape(6.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.size(20.dp)) {
                                        val cx = size.width / 2f
                                        val cy = size.height / 2f
                                        when {
                                            isChecked -> {
                                                val p = Path().apply {
                                                    moveTo(cx - 5.dp.toPx(), cy)
                                                    lineTo(cx - 1.dp.toPx(), cy + 4.dp.toPx())
                                                    lineTo(cx + 6.dp.toPx(), cy - 4.dp.toPx())
                                                }
                                                drawPath(p, UnverifiedPalette.BrassBright, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                            }
                                            isHuman -> {
                                                val colWhite = UnverifiedPalette.Alabaster.copy(alpha = rowDim)
                                                drawCircle(colWhite, 3.6.dp.toPx(), Offset(cx, cy - 3.dp.toPx()))
                                                val sh = Path().apply {
                                                    moveTo(cx - 6.dp.toPx(), cy + 6.dp.toPx())
                                                    quadraticTo(cx, cy + 0.5.dp.toPx(), cx + 6.dp.toPx(), cy + 6.dp.toPx())
                                                }
                                                drawPath(sh, colWhite, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                                            }
                                            isRedBot -> {
                                                val colRed = UnverifiedPalette.CrimsonAlert.copy(alpha = rowDim)
                                                val r = 6.dp.toPx()
                                                drawRect(colRed, Offset(cx - r, cy - r * 0.75f), Size(r * 2f, r * 1.5f), style = Stroke(1.8.dp.toPx()))
                                                drawLine(colRed, Offset(cx - 3.dp.toPx(), cy - 2.dp.toPx()), Offset(cx + 3.dp.toPx(), cy + 2.dp.toPx()), 1.8.dp.toPx())
                                                drawLine(colRed, Offset(cx + 3.dp.toPx(), cy - 2.dp.toPx()), Offset(cx - 3.dp.toPx(), cy + 2.dp.toPx()), 1.8.dp.toPx())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SegmentedMiniProgressBar(
                    filledCount = state.sheetRowsCleared,
                    totalCount = state.rowsPerSheet,
                    completed = state.awaitingAdvance
                )
            }
        },
        controlsContent = { geom ->
            // Confirmed Layout: Single low 3-across row (COL 1, COL 2, COL 3) centered at 70% height
            Row(
                modifier = Modifier
                    .offset(y = geom.lowerRowTop)
                    .fillMaxWidth()
                    .height(geom.actionButtonHeight)
                    .padding(start = 18.dp, end = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (c in 0 until 3) {
                    InstantActionButton(
                        label = "COL ${c + 1}",
                        enabled = state.areActionButtonsEnabled,
                        alpha = state.actionButtonsAlpha,
                        fontSizeSp = 13f,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onPressDown = { onTapColumn(c) }
                    )
                }
            }
        }
    )
}

// =================================================================================================
// MINI GAME 8 (PAGE 8): UPRIGHT CHECK SCREEN (ZERO WAITING, 1-OVER-2 D-PAD CLUSTER)
// =================================================================================================

@Composable
fun UprightCheckScreen(
    state: UprightCheckState,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onTapRotateLeft: () -> Unit,
    onTapLock: () -> Unit,
    onTapRotateRight: () -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val counterMode = when (state.phase) {
        UprightCheckPhase.ROUND_0 -> CounterDisplayMode.ROUND_0
        UprightCheckPhase.COMPLETED_ENDLESS_LEVEL_3 -> CounterDisplayMode.ENDLESS
        else -> CounterDisplayMode.LEVEL_PROGRESS
    }
    val counterVal = if (state.phase == UprightCheckPhase.ROUND_0) state.round0Clicks else state.auditsVerified

    LinearMiniGameShell(
        title = "Upright Check",
        counterValue = counterVal,
        counterMode = counterMode,
        arenaAlpha = state.arenaAlpha,
        isRound0Active = state.isRound0ButtonActive,
        awaitingAdvance = state.awaitingAdvance,
        advanceLabel = state.advanceButtonLabel,
        redXFlashNonce = redXFlashNonce,
        arenaBorderColor = if (state.isAligned && state.areActionButtonsEnabled) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline,
        onTapRound0 = onTapRound0,
        onTapAdvance = onTapAdvance,
        onOpenDialogueLog = onOpenDialogueLog,
        onBackToMain = onBackToMain,
        arenaContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                // 3 Portrait progress dots (top-left inside dial arena)
                Row(
                    modifier = Modifier.align(Alignment.TopStart),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (p in 0 until 3) {
                        val done = p < state.portraitIndex || state.awaitingAdvance
                        val active = p == state.portraitIndex && !state.awaitingAdvance
                        Box(
                            modifier = Modifier
                                .size(if (active) 10.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        done -> UnverifiedPalette.BrassBright
                                        active -> UnverifiedPalette.Alabaster
                                        else -> UnverifiedPalette.Hairline
                                    }
                                )
                        )
                    }
                }

                // 16-Notch Circular CAPTCHA Dial + Concentric Emblem Rings
                Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val outerR = minOf(size.width, size.height) * 0.44f

                    // 16 perimeter tick marks (0..15 clockwise starting at 12 o'clock)
                    for (i in 0 until 16) {
                        val rad = (-90.0 + i * 22.5) * PI / 180.0
                        val isTarget = i == state.targetIndex
                        val inner = outerR - if (isTarget) 10.dp.toPx() else 5.dp.toPx()
                        val outer = outerR + if (isTarget) 6.dp.toPx() else 2.dp.toPx()
                        val col = when {
                            isTarget && state.isAligned -> UnverifiedPalette.BrassBright
                            isTarget -> UnverifiedPalette.Alabaster
                            i % 4 == 0 -> UnverifiedPalette.AlabasterMuted
                            else -> UnverifiedPalette.Hairline
                        }
                        drawLine(
                            color = col,
                            start = Offset(cx + (inner * cos(rad)).toFloat(), cy + (inner * sin(rad)).toFloat()),
                            end = Offset(cx + (outer * cos(rad)).toFloat(), cy + (outer * sin(rad)).toFloat()),
                            strokeWidth = if (isTarget) 3.5.dp.toPx() else 1.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Glowing Target Alignment Bracket at targetIndex
                    val targetCanvasDeg = -90f + state.targetIndex * 22.5f
                    val bracketR = outerR + 3.dp.toPx()
                    drawArc(
                        color = if (state.isAligned) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster.copy(alpha = 0.78f),
                        startAngle = targetCanvasDeg - 13f,
                        sweepAngle = 26f,
                        useCenter = false,
                        topLeft = Offset(cx - bracketR, cy - bracketR),
                        size = Size(bracketR * 2f, bracketR * 2f),
                        style = Stroke(width = if (state.isAligned) 4.5.dp.toPx() else 3.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Concentric rotatable emblem rings (index 0 = outermost)
                    val totalRings = state.rings.size.coerceAtLeast(1)
                    state.rings.forEachIndexed { idx, ring ->
                        val frac = 0.80f - idx * 0.24f
                        val r = (outerR * frac).coerceAtLeast(14.dp.toPx())
                        val isActive = idx == state.activeRingIndex && !state.awaitingAdvance
                        val ringColor = when {
                            ring.locked -> UnverifiedPalette.Alabaster.copy(alpha = 0.35f)
                            isActive && ring.inverted -> UnverifiedPalette.CrimsonAlert
                            isActive -> UnverifiedPalette.Alabaster
                            else -> UnverifiedPalette.Hairline
                        }
                        drawCircle(
                            color = ringColor,
                            radius = r,
                            center = Offset(cx, cy),
                            style = Stroke(width = if (isActive) 4.dp.toPx() else 2.2.dp.toPx())
                        )

                        // Bold directional crown pointer tip
                        val angRad = (-90.0 + ring.currentIndex * 22.5) * PI / 180.0
                        val tipR = r + 7.dp.toPx()
                        val leftRad = angRad - 0.22
                        val rightRad = angRad + 0.22
                        val tipPath = Path().apply {
                            moveTo(cx + (tipR * cos(angRad)).toFloat(), cy + (tipR * sin(angRad)).toFloat())
                            lineTo(cx + ((r - 3.dp.toPx()) * cos(leftRad)).toFloat(), cy + ((r - 3.dp.toPx()) * sin(leftRad)).toFloat())
                            lineTo(cx + ((r - 3.dp.toPx()) * cos(rightRad)).toFloat(), cy + ((r - 3.dp.toPx()) * sin(rightRad)).toFloat())
                            close()
                        }
                        drawPath(tipPath, color = ringColor)

                        // Twin reversal chevrons on Red Inverted active ring
                        if (isActive && ring.inverted) {
                            val sideR = r * 0.62f
                            drawCircle(UnverifiedPalette.CrimsonAlert.copy(alpha = 0.20f), sideR, Offset(cx, cy))
                            val oppRad = angRad + PI
                            drawCircle(
                                UnverifiedPalette.CrimsonAlert,
                                3.5.dp.toPx(),
                                Offset(cx + ((r - 5.dp.toPx()) * cos(oppRad)).toFloat(), cy + ((r - 5.dp.toPx()) * sin(oppRad)).toFloat())
                            )
                        }
                    }
                    if (totalRings > 0) {
                        drawCircle(UnverifiedPalette.AlabasterDim, 3.dp.toPx(), Offset(cx, cy))
                    }
                }
            }
        },
        controlsContent = { geom ->
            // Confirmed Layout: Natural 1-over-2 D-pad cluster centered at 70% height: LOCK over ↺ LEFT / RIGHT ↻
            val btnH = geom.actionButtonHeight
            val topY = geom.upperRowTop
            val botY = geom.lowerRowTop

            InstantActionButton(
                label = "LOCK",
                enabled = state.areActionButtonsEnabled,
                alpha = state.actionButtonsAlpha,
                accent = if (state.isAligned && state.areActionButtonsEnabled) UnverifiedPalette.BrassBright else null,
                modifier = Modifier
                    .offset(y = topY)
                    .fillMaxWidth()
                    .height(btnH)
                    .padding(start = 52.dp, end = 76.dp),
                onPressDown = onTapLock
            )

            Row(
                modifier = Modifier
                    .offset(y = botY)
                    .fillMaxWidth()
                    .height(btnH)
                    .padding(start = 18.dp, end = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InstantActionButton(
                    label = "↺  LEFT",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = onTapRotateLeft
                )
                InstantActionButton(
                    label = "RIGHT  ↻",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = onTapRotateRight
                )
            }
        }
    )
}
