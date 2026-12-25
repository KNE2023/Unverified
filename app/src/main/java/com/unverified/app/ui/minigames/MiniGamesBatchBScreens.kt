package com.unverified.app.ui.minigames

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unverified.app.minigames.BurstSlotKind
import com.unverified.app.minigames.CheckBurstPhase
import com.unverified.app.minigames.CheckBurstState
import com.unverified.app.minigames.GridPos
import com.unverified.app.minigames.SliderFitEngine
import com.unverified.app.minigames.SliderFitPhase
import com.unverified.app.minigames.SliderFitState
import com.unverified.app.minigames.TraceDir
import com.unverified.app.minigames.TraceVerifyPhase
import com.unverified.app.minigames.TraceVerifyState
import com.unverified.app.ui.theme.UnverifiedPalette

// =================================================================================================
// MINI GAME 9 (PAGE 9): SLIDER FIT SCREEN (ZERO WAITING, 3-ACROSS ROW)
// =================================================================================================

@Composable
fun SliderFitScreen(
    state: SliderFitState,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onTapStep: () -> Unit,
    onTapJump: () -> Unit,
    onTapFit: () -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val counterMode = when (state.phase) {
        SliderFitPhase.ROUND_0 -> CounterDisplayMode.ROUND_0
        SliderFitPhase.COMPLETED_ENDLESS_LEVEL_3 -> CounterDisplayMode.ENDLESS
        else -> CounterDisplayMode.LEVEL_PROGRESS
    }
    val counterVal = if (state.phase == SliderFitPhase.ROUND_0) state.round0Clicks else state.cardsVerified
    val readyToFit = state.currentIndex == state.targetIndex && state.areActionButtonsEnabled

    LinearMiniGameShell(
        title = "Slider Fit",
        counterValue = counterVal,
        counterMode = counterMode,
        arenaAlpha = state.arenaAlpha,
        isRound0Active = state.isRound0ButtonActive,
        awaitingAdvance = state.awaitingAdvance,
        advanceLabel = state.advanceButtonLabel,
        redXFlashNonce = redXFlashNonce,
        arenaBorderColor = if (readyToFit) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline,
        onTapRound0 = onTapRound0,
        onTapAdvance = onTapAdvance,
        onOpenDialogueLog = onOpenDialogueLog,
        onBackToMain = onBackToMain,
        arenaContent = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Horizontal 15-Slot CAPTCHA Track (0..14)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val slotCount = SliderFitEngine.TRACK_SLOTS
                    val gap = 3.dp.toPx()
                    val slotW = ((size.width - gap * (slotCount - 1)) / slotCount).coerceAtLeast(8f)
                    val slotH = minOf(size.height * 0.44f, 44.dp.toPx())
                    val topY = (size.height - slotH) / 2f
                    val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    val previewSlot = if (state.showLandingPreviewPip) state.currentIndex + 3 else -1

                    for (i in 0 until slotCount) {
                        val x = i * (slotW + gap)
                        val isTarget = i == state.targetIndex
                        val isHazard = i in state.hazardSlots
                        val isKey = i == state.currentIndex && !state.awaitingAdvance
                        val isPreview = i == previewSlot && i < slotCount && !state.awaitingAdvance

                        val fillColor = when {
                            isHazard -> UnverifiedPalette.CrimsonAlert.copy(alpha = 0.28f)
                            isTarget -> UnverifiedPalette.Alabaster.copy(alpha = 0.16f)
                            else -> UnverifiedPalette.CanvasCharcoal
                        }
                        drawRoundRect(fillColor, Offset(x, topY), Size(slotW, slotH), radius)

                        val borderColor = when {
                            isHazard -> UnverifiedPalette.CrimsonAlert
                            isTarget && isKey -> UnverifiedPalette.BrassBright
                            isTarget -> UnverifiedPalette.Alabaster
                            else -> UnverifiedPalette.Hairline.copy(alpha = 0.55f)
                        }
                        drawRoundRect(
                            borderColor,
                            Offset(x, topY),
                            Size(slotW, slotH),
                            radius,
                            style = Stroke(width = if (isTarget || isHazard) 2.dp.toPx() else 1.dp.toPx())
                        )

                        // Red Bot Hazard X icon
                        if (isHazard) {
                            val cx = x + slotW / 2f
                            val cy = topY + slotH / 2f
                            val xr = minOf(slotW * 0.28f, 5.dp.toPx())
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(cx - xr, cy - xr), Offset(cx + xr, cy + xr), 2.dp.toPx(), StrokeCap.Round)
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(cx + xr, cy - xr), Offset(cx - xr, cy + xr), 2.dp.toPx(), StrokeCap.Round)
                        }

                        // Translucent (30%) Landing Preview Pip at currentIndex + 3 on L1-L2 ONLY
                        if (isPreview) {
                            val cx = x + slotW / 2f
                            val cy = topY + slotH / 2f
                            drawCircle(
                                color = UnverifiedPalette.Alabaster.copy(alpha = 0.30f),
                                radius = minOf(slotW * 0.30f, 5.dp.toPx()),
                                center = Offset(cx, cy)
                            )
                        }

                        // Bright white Jigsaw Key at currentIndex
                        if (isKey) {
                            val pad = 2.dp.toPx()
                            drawRoundRect(
                                color = if (isTarget) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster,
                                topLeft = Offset(x + pad, topY + pad),
                                size = Size((slotW - pad * 2f).coerceAtLeast(4f), (slotH - pad * 2f).coerceAtLeast(8f)),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                            )
                            // Subtle jigsaw tab bump at top
                            drawCircle(
                                color = if (isTarget) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster,
                                radius = minOf(slotW * 0.24f, 4.dp.toPx()),
                                center = Offset(x + slotW / 2f, topY - 1.dp.toPx())
                            )
                        }
                    }
                }

                SegmentedMiniProgressBar(
                    filledCount = state.slidersCompletedInCard,
                    totalCount = state.slidersPerCard,
                    completed = state.awaitingAdvance
                )
            }
        },
        controlsContent = { geom ->
            // Confirmed Layout: Low 3-across row (STEP +1, JUMP +3, FIT) centered at 70% height
            Row(
                modifier = Modifier
                    .offset(y = geom.lowerRowTop)
                    .fillMaxWidth()
                    .height(geom.actionButtonHeight)
                    .padding(start = 18.dp, end = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InstantActionButton(
                    label = "STEP\n+1",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    fontSizeSp = 12.5f,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = onTapStep
                )
                InstantActionButton(
                    label = "JUMP\n+3",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    fontSizeSp = 12.5f,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = onTapJump
                )
                InstantActionButton(
                    label = "FIT",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    accent = if (readyToFit) UnverifiedPalette.BrassBright else null,
                    fontSizeSp = 14f,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = onTapFit
                )
            }
        }
    )
}

// =================================================================================================
// MINI GAME 10 (PAGE 10): CHECK BURST SCREEN (ZERO WAITING, 3-ACROSS ROW)
// =================================================================================================

@Composable
fun CheckBurstScreen(
    state: CheckBurstState,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onTapBox: (Int) -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val counterMode = when (state.phase) {
        CheckBurstPhase.ROUND_0 -> CounterDisplayMode.ROUND_0
        CheckBurstPhase.COMPLETED_ENDLESS_LEVEL_3 -> CounterDisplayMode.ENDLESS
        else -> CounterDisplayMode.LEVEL_PROGRESS
    }
    val counterVal = if (state.phase == CheckBurstPhase.ROUND_0) state.round0Clicks else state.panelsVerified
    val wave = state.currentWave

    LinearMiniGameShell(
        title = "Check Burst",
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
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Three equal-sized square Verification Checkboxes side by side
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until 3) {
                        val slot = wave?.slots?.getOrNull(i)
                        val kind = if (state.awaitingAdvance) BurstSlotKind.CHECKED else (slot?.kind ?: BurstSlotKind.INACTIVE)
                        val rem = slot?.remainingCount ?: 0
                        val total = (slot?.totalCount ?: 1).coerceAtLeast(1)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(104.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    when (kind) {
                                        BurstSlotKind.GOLD -> UnverifiedPalette.Brass.copy(alpha = 0.22f)
                                        BurstSlotKind.WHITE -> UnverifiedPalette.Alabaster.copy(alpha = 0.12f)
                                        BurstSlotKind.RED_TRAP -> UnverifiedPalette.CrimsonAlert.copy(alpha = 0.20f)
                                        else -> UnverifiedPalette.CanvasCharcoal
                                    }
                                )
                                .border(
                                    width = when (kind) {
                                        BurstSlotKind.GOLD -> 2.4.dp
                                        BurstSlotKind.WHITE, BurstSlotKind.RED_TRAP -> 1.8.dp
                                        else -> 1.dp
                                    },
                                    color = when (kind) {
                                        BurstSlotKind.GOLD -> UnverifiedPalette.BrassBright
                                        BurstSlotKind.WHITE -> UnverifiedPalette.Alabaster
                                        BurstSlotKind.RED_TRAP -> UnverifiedPalette.CrimsonAlert
                                        BurstSlotKind.CHECKED -> UnverifiedPalette.AlabasterDim.copy(alpha = 0.55f)
                                        BurstSlotKind.INACTIVE -> UnverifiedPalette.Hairline.copy(alpha = 0.4f)
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            when (kind) {
                                BurstSlotKind.GOLD, BurstSlotKind.WHITE -> {
                                    // Segmented remaining pips along bottom + top gold star pip if GOLD
                                    val accent = if (kind == BurstSlotKind.GOLD) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (kind == BurstSlotKind.GOLD) {
                                            Text("★", fontSize = 14.sp, color = UnverifiedPalette.BrassBright)
                                        }
                                        Text(
                                            text = "$rem",
                                            fontSize = 30.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = accent
                                        )
                                        // Mini segmented bar inside box showing remaining clicks out of total
                                        Row(
                                            modifier = Modifier.fillMaxWidth(0.76f).height(4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            for (seg in 0 until total) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(if (seg < rem) accent else UnverifiedPalette.Hairline.copy(alpha = 0.35f))
                                                )
                                            }
                                        }
                                    }
                                }
                                BurstSlotKind.RED_TRAP -> {
                                    Canvas(modifier = Modifier.size(32.dp)) {
                                        val p = 4.dp.toPx()
                                        drawLine(UnverifiedPalette.CrimsonAlert, Offset(p, p), Offset(size.width - p, size.height - p), 4.dp.toPx(), StrokeCap.Round)
                                        drawLine(UnverifiedPalette.CrimsonAlert, Offset(size.width - p, p), Offset(p, size.height - p), 4.dp.toPx(), StrokeCap.Round)
                                    }
                                }
                                BurstSlotKind.CHECKED -> {
                                    Canvas(modifier = Modifier.size(30.dp)) {
                                        val check = Path().apply {
                                            moveTo(size.width * 0.2f, size.height * 0.52f)
                                            lineTo(size.width * 0.44f, size.height * 0.76f)
                                            lineTo(size.width * 0.82f, size.height * 0.28f)
                                        }
                                        drawPath(check, UnverifiedPalette.AlabasterDim, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                }
                                BurstSlotKind.INACTIVE -> {}
                            }
                        }
                    }
                }

                SegmentedMiniProgressBar(
                    filledCount = state.panelClicksDone,
                    totalCount = state.clicksPerPanel,
                    completed = state.awaitingAdvance
                )
            }
        },
        controlsContent = { geom ->
            // Confirmed Layout: Single low 3-across row (BOX 1, BOX 2, BOX 3) centered at 70% height
            Row(
                modifier = Modifier
                    .offset(y = geom.lowerRowTop)
                    .fillMaxWidth()
                    .height(geom.actionButtonHeight)
                    .padding(start = 18.dp, end = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (b in 0 until 3) {
                    InstantActionButton(
                        label = "BOX ${b + 1}",
                        enabled = state.areActionButtonsEnabled,
                        alpha = state.actionButtonsAlpha,
                        fontSizeSp = 13f,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onPressDown = { onTapBox(b) }
                    )
                }
            }
        }
    )
}

// =================================================================================================
// MINI GAME 11 (PAGE 11): TRACE VERIFY SCREEN (5 LEVELS, ZERO WAITING, 1-OVER-2 D-PAD CLUSTER)
// =================================================================================================

@Composable
fun TraceVerifyScreen(
    state: TraceVerifyState,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onTapDirection: (TraceDir) -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val counterMode = when (state.phase) {
        TraceVerifyPhase.ROUND_0 -> CounterDisplayMode.ROUND_0
        TraceVerifyPhase.COMPLETED_ENDLESS_LEVEL_5 -> CounterDisplayMode.ENDLESS
        else -> CounterDisplayMode.LEVEL_PROGRESS
    }
    val counterVal = if (state.phase == TraceVerifyPhase.ROUND_0) state.round0Clicks else state.tracesVerified

    LinearMiniGameShell(
        title = "Trace Verify",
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
                // 6 visible rows (Row 0 dimmed trail, Row 1 fixed cursor row, Rows 2..5 lookahead)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.78f))
                ) {
                    val cols = state.columns.coerceAtLeast(5)
                    val visibleRows = 6
                    val cellW = size.width / cols.toFloat()
                    val cellH = size.height / visibleRows.toFloat()
                    val cursorWorld = state.cursorPos
                    // Keep cursor on visual Row 1 (world row `baseWorldRow + 1 == cursorWorld.row`)
                    val baseWorldRow = cursorWorld.row - 1

                    fun cellCenter(pos: GridPos): Offset? {
                        val vRow = pos.row - baseWorldRow
                        if (vRow !in -1..6) return null
                        val cx = (pos.col + 0.5f) * cellW
                        val cy = size.height - (vRow + 0.5f) * cellH
                        return Offset(cx, cy)
                    }

                    // Subtle grid lines + highlighted Row 1 cursor band
                    val row1Top = size.height - 2f * cellH
                    drawRect(
                        color = UnverifiedPalette.Alabaster.copy(alpha = 0.05f),
                        topLeft = Offset(0f, row1Top),
                        size = Size(size.width, cellH)
                    )
                    for (c in 1 until cols) {
                        drawLine(UnverifiedPalette.Hairline.copy(alpha = 0.25f), Offset(c * cellW, 0f), Offset(c * cellW, size.height), 1.dp.toPx())
                    }
                    for (r in 1 until visibleRows) {
                        drawLine(UnverifiedPalette.Hairline.copy(alpha = 0.25f), Offset(0f, r * cellH), Offset(size.width, r * cellH), 1.dp.toPx())
                    }

                    // Secondary perpendicular Red Bot Wire crossings (Levels 4–5)
                    for (crossWorldRow in state.redWireCrossRows) {
                        val vRow = crossWorldRow - baseWorldRow
                        if (vRow in 0 until visibleRows) {
                            val cy = size.height - (vRow + 0.5f) * cellH
                            drawLine(
                                color = UnverifiedPalette.CrimsonAlert.copy(alpha = 0.85f),
                                start = Offset(6.dp.toPx(), cy),
                                end = Offset(size.width - 6.dp.toPx(), cy),
                                strokeWidth = 3.2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    val encryptedSet = state.encryptedGapNodes.toSet()

                    // Dead-end Fork spurs & Red Bot Walls (×)
                    val forkSet = state.forkSpurNodes.toSet()
                    val wallSet = state.forkWallNodes.toSet()
                    val allBranchNodes = state.forkSpurNodes + state.forkWallNodes
                    val nodeSet = state.nodes.toSet()
                    for (bn in allBranchNodes) {
                        val bc = cellCenter(bn) ?: continue
                        // Connect horizontally to adjacent main node or spur node on same row
                        for (dx in listOf(-1, 1)) {
                            val neighbor = GridPos(bn.col + dx, bn.row)
                            if (neighbor in nodeSet || neighbor in forkSet) {
                                val nc = cellCenter(neighbor)
                                if (nc != null) {
                                    drawLine(
                                        color = UnverifiedPalette.Alabaster.copy(alpha = 0.72f),
                                        start = nc,
                                        end = bc,
                                        strokeWidth = 3.5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                        if (bn in wallSet) {
                            val xr = minOf(cellW, cellH) * 0.26f
                            drawCircle(UnverifiedPalette.CrimsonAlert.copy(alpha = 0.25f), xr * 1.45f, bc)
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(bc.x - xr, bc.y - xr), Offset(bc.x + xr, bc.y + xr), 2.8.dp.toPx(), StrokeCap.Round)
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(bc.x + xr, bc.y - xr), Offset(bc.x - xr, bc.y + xr), 2.8.dp.toPx(), StrokeCap.Round)
                        }
                    }

                    // Connected White Human Wire segments
                    val nodes = state.nodes
                    for (i in 0 until nodes.size - 1) {
                        val a = nodes[i]
                        val b = nodes[i + 1]
                        val ca = cellCenter(a) ?: continue
                        val cb = cellCenter(b) ?: continue
                        val past = i < state.currentStepIndex
                        val hiddenByGap = (!past && (a in encryptedSet || b in encryptedSet))
                        if (hiddenByGap) continue
                        drawLine(
                            color = if (past) UnverifiedPalette.BrassBright.copy(alpha = 0.45f) else UnverifiedPalette.Alabaster,
                            start = ca,
                            end = cb,
                            strokeWidth = if (past) 3.dp.toPx() else 4.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Encrypted 1-Tile Gaps ([ ? ]) drawn as dark dashed boxes until traversed
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                    for (gapPos in state.encryptedGapNodes) {
                        val visited = nodes.indexOf(gapPos).let { it in 0..state.currentStepIndex }
                        if (visited) continue
                        val gc = cellCenter(gapPos) ?: continue
                        val boxS = minOf(cellW, cellH) * 0.62f
                        drawRoundRect(
                            color = UnverifiedPalette.DeepCharcoal,
                            topLeft = Offset(gc.x - boxS / 2f, gc.y - boxS / 2f),
                            size = Size(boxS, boxS),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                        drawRoundRect(
                            color = UnverifiedPalette.AlabasterDim,
                            topLeft = Offset(gc.x - boxS / 2f, gc.y - boxS / 2f),
                            size = Size(boxS, boxS),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            style = Stroke(width = 1.6.dp.toPx(), pathEffect = dash)
                        )
                    }

                    // Glowing Horizontal Verify Gate on the final node
                    nodes.lastOrNull()?.let { finalPos ->
                        cellCenter(finalPos)?.let { fc ->
                            drawLine(
                                color = UnverifiedPalette.BrassBright,
                                start = Offset(fc.x - cellW * 0.36f, fc.y),
                                end = Offset(fc.x + cellW * 0.36f, fc.y),
                                strokeWidth = 5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Glowing White Cursor Node on Row 1
                    if (!state.awaitingAdvance) {
                        cellCenter(cursorWorld)?.let { cc ->
                            drawCircle(UnverifiedPalette.Alabaster.copy(alpha = 0.25f), minOf(cellW, cellH) * 0.38f, cc)
                            drawCircle(UnverifiedPalette.Alabaster, minOf(cellW, cellH) * 0.22f, cc)
                            drawCircle(UnverifiedPalette.DeepCharcoal, minOf(cellW, cellH) * 0.08f, cc)
                        }
                    }
                }

                SegmentedMiniProgressBar(
                    filledCount = state.currentStepIndex,
                    totalCount = state.totalSteps,
                    completed = state.awaitingAdvance
                )
            }
        },
        controlsContent = { geom ->
            // Confirmed Layout: Natural 1-over-2 D-pad cluster centered at 70% height: ↑ UP over ← LEFT / RIGHT →
            val btnH = geom.actionButtonHeight
            val topY = geom.upperRowTop
            val botY = geom.lowerRowTop

            InstantActionButton(
                label = "↑  UP",
                enabled = state.areActionButtonsEnabled,
                alpha = state.actionButtonsAlpha,
                modifier = Modifier
                    .offset(y = topY)
                    .fillMaxWidth()
                    .height(btnH)
                    .padding(start = 52.dp, end = 76.dp),
                onPressDown = { onTapDirection(TraceDir.UP) }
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
                    label = "←  LEFT",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = { onTapDirection(TraceDir.LEFT) }
                )
                InstantActionButton(
                    label = "RIGHT  →",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = { onTapDirection(TraceDir.RIGHT) }
                )
            }
        }
    )
}
