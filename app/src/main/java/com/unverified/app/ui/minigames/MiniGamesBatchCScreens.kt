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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unverified.app.minigames.AuditGateKind
import com.unverified.app.minigames.DDoSGuardEngine
import com.unverified.app.minigames.DDoSGuardPhase
import com.unverified.app.minigames.DDoSGuardState
import com.unverified.app.minigames.DDoSGuardStepEvent
import com.unverified.app.minigames.DDoSPacketKind
import com.unverified.app.minigames.FinalAuditPhase
import com.unverified.app.minigames.FinalAuditState
import com.unverified.app.minigames.PasskeyEchoPhase
import com.unverified.app.minigames.PasskeyEchoState
import com.unverified.app.ui.theme.UnverifiedPalette

// =================================================================================================
// MINI GAME 12 (PAGE 12): DDOS GUARD SCREEN (5 LEVELS, 3-ACROSS ROW)
// =================================================================================================

@Composable
fun DDoSGuardScreen(
    state: DDoSGuardState,
    isOverlayPaused: Boolean,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onDryOrDeflectTap: () -> Unit,
    onBotHit: (shattered: Boolean) -> Unit,
    onWaveDefended: () -> Unit,
    onMistakeRedX: () -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val isAppResumed = rememberIsAppResumed()
    val tierKey = when (state.phase) {
        DDoSGuardPhase.ROUND_0 -> 0
        DDoSGuardPhase.LEVEL_1 -> 1
        DDoSGuardPhase.LEVEL_2 -> 2
        DDoSGuardPhase.LEVEL_3 -> 3
        DDoSGuardPhase.LEVEL_4 -> 4
        DDoSGuardPhase.LEVEL_5, DDoSGuardPhase.COMPLETED_ENDLESS_LEVEL_5 -> 5
    }

    var runtime by remember(tierKey) { mutableStateOf(DDoSGuardEngine.initialRuntime(state.phase)) }
    LaunchedEffect(state.awaitingAdvance) {
        if (state.awaitingAdvance) {
            runtime = DDoSGuardEngine.initialRuntime(state.phase)
        }
    }

    // Instant vertical white pulse beam flash per lane
    var flashLane by remember { mutableIntStateOf(-1) }
    var flashNonce by remember { mutableLongStateOf(0L) }
    val beamAlpha = remember { Animatable(0f) }
    LaunchedEffect(flashNonce) {
        if (flashNonce > 0L) {
            beamAlpha.snapTo(0.85f)
            beamAlpha.animateTo(0f, tween(130))
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestPaused by rememberUpdatedState(isOverlayPaused)
    val latestOnMistake by rememberUpdatedState(onMistakeRedX)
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
                val res = DDoSGuardEngine.tick(runtime, latestState.phase, dt)
                runtime = res.runtime
                for (ev in res.events) {
                    if (ev == DDoSGuardStepEvent.RED_X_MISTAKE) latestOnMistake()
                }
            }
        }
    }

    val counterMode = when (state.phase) {
        DDoSGuardPhase.ROUND_0 -> CounterDisplayMode.ROUND_0
        DDoSGuardPhase.COMPLETED_ENDLESS_LEVEL_5 -> CounterDisplayMode.ENDLESS
        else -> CounterDisplayMode.LEVEL_PROGRESS
    }
    val counterVal = if (state.phase == DDoSGuardPhase.ROUND_0) state.round0Clicks else state.wavesDefended

    LinearMiniGameShell(
        title = "DDoS Guard",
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
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.78f))
                ) {
                    val laneW = size.width / 3f
                    val firewallY = size.height * DDoSGuardEngine.FIREWALL_Y

                    // 3 vertical channel divider lines
                    for (i in 1..2) {
                        drawLine(UnverifiedPalette.Hairline.copy(alpha = 0.55f), Offset(i * laneW, 0f), Offset(i * laneW, size.height), 1.2.dp.toPx())
                    }

                    // Level 5 / Endless horizontal dashed Decrypt Scan Line at 38% depth
                    if (state.phase == DDoSGuardPhase.LEVEL_5 || state.phase == DDoSGuardPhase.COMPLETED_ENDLESS_LEVEL_5) {
                        val decryptY = size.height * DDoSGuardEngine.DECRYPT_Y
                        drawLine(
                            color = UnverifiedPalette.BrassBright.copy(alpha = 0.55f),
                            start = Offset(0f, decryptY),
                            end = Offset(size.width, decryptY),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        )
                    }

                    // Instant vertical white pulse beam flash on tap
                    if (flashLane in 0..2 && beamAlpha.value > 0.01f) {
                        val bx = flashLane * laneW + laneW / 2f
                        drawLine(
                            color = UnverifiedPalette.Alabaster.copy(alpha = beamAlpha.value * 0.55f),
                            start = Offset(bx, 0f),
                            end = Offset(bx, firewallY),
                            strokeWidth = 10.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Glowing horizontal Firewall Line at 92% depth
                    drawLine(
                        color = UnverifiedPalette.Alabaster,
                        start = Offset(4.dp.toPx(), firewallY),
                        end = Offset(size.width - 4.dp.toPx(), firewallY),
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    // Incoming Packets
                    for (p in runtime.packets) {
                        val cx = p.lane * laneW + laneW / 2f
                        val cy = p.y * size.height

                        if (p.encrypted) {
                            // Encrypted [ ? ] packet above 38%
                            val bs = 22.dp.toPx()
                            drawRoundRect(
                                UnverifiedPalette.SurfaceElevated,
                                Offset(cx - bs / 2f, cy - bs / 2f),
                                Size(bs, bs),
                                CornerRadius(5.dp.toPx(), 5.dp.toPx())
                            )
                            drawRoundRect(
                                UnverifiedPalette.BrassBright,
                                Offset(cx - bs / 2f, cy - bs / 2f),
                                Size(bs, bs),
                                CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                style = Stroke(1.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f))
                            )
                            drawCircle(UnverifiedPalette.BrassBright, 2.5.dp.toPx(), Offset(cx, cy))
                        } else if (p.kind == DDoSPacketKind.WHITE_HUMAN) {
                            // Smooth White Human Packet
                            drawCircle(UnverifiedPalette.Alabaster.copy(alpha = 0.18f), 13.dp.toPx(), Offset(cx, cy))
                            drawCircle(UnverifiedPalette.Alabaster, 13.dp.toPx(), Offset(cx, cy), style = Stroke(2.dp.toPx()))
                            drawCircle(UnverifiedPalette.Alabaster, 3.8.dp.toPx(), Offset(cx, cy - 3.dp.toPx()))
                            val sh = Path().apply {
                                moveTo(cx - 6.dp.toPx(), cy + 6.dp.toPx())
                                quadraticTo(cx, cy + 0.5.dp.toPx(), cx + 6.dp.toPx(), cy + 6.dp.toPx())
                            }
                            drawPath(sh, UnverifiedPalette.Alabaster, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                        } else if (p.kind == DDoSPacketKind.FAST_PING) {
                            // Sharp Red Arrowhead Fast Ping
                            val r = 12.dp.toPx()
                            val arrow = Path().apply {
                                moveTo(cx, cy + r)
                                lineTo(cx - r * 0.85f, cy - r * 0.7f)
                                lineTo(cx, cy - r * 0.25f)
                                lineTo(cx + r * 0.85f, cy - r * 0.7f)
                                close()
                            }
                            drawPath(arrow, UnverifiedPalette.CrimsonAlert)
                        } else {
                            // Red Bot / Armored Tank / Spoof Bot (1..4 concentric armor rings)
                            val armor = p.remainingArmor.coerceIn(1, 4)
                            val coreR = 8.dp.toPx()
                            drawCircle(UnverifiedPalette.CrimsonAlert, coreR, Offset(cx, cy))
                            for (ring in 1 until armor) {
                                drawCircle(
                                    UnverifiedPalette.CrimsonAlert.copy(alpha = 0.9f),
                                    coreR + ring * 4.2.dp.toPx(),
                                    Offset(cx, cy),
                                    style = Stroke(2.dp.toPx())
                                )
                            }
                            // Spoof Bot white ◄ / ► chevron
                            if (p.kind == DDoSPacketKind.SPOOF_BOT && !p.spoofHopped && p.spoofDelta != 0) {
                                val s = if (p.spoofDelta > 0) 1f else -1f
                                val chev = Path().apply {
                                    moveTo(cx + s * 4.dp.toPx(), cy)
                                    lineTo(cx - s * 3.dp.toPx(), cy - 4.dp.toPx())
                                    lineTo(cx - s * 3.dp.toPx(), cy + 4.dp.toPx())
                                    close()
                                }
                                drawPath(chev, UnverifiedPalette.Alabaster)
                            }
                        }
                    }
                }

                SegmentedMiniProgressBar(
                    filledCount = runtime.waveTapsDone,
                    totalCount = state.botTapsPerWave,
                    completed = state.awaitingAdvance
                )
            }
        },
        controlsContent = { geom ->
            // Confirmed Layout: Single low 3-across row (LANE 1, LANE 2, LANE 3) centered at 70% height
            Row(
                modifier = Modifier
                    .offset(y = geom.lowerRowTop)
                    .fillMaxWidth()
                    .height(geom.actionButtonHeight)
                    .padding(start = 18.dp, end = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (lane in 0 until 3) {
                    InstantActionButton(
                        label = "LANE ${lane + 1}",
                        enabled = state.areActionButtonsEnabled,
                        alpha = state.actionButtonsAlpha,
                        fontSizeSp = 12.5f,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onPressDown = {
                            if (!latestPaused && latestState.areActionButtonsEnabled) {
                                flashLane = lane
                                flashNonce++
                                val res = DDoSGuardEngine.tapLane(runtime, latestState.phase, lane)
                                runtime = res.runtime
                                for (ev in res.events) {
                                    when (ev) {
                                        DDoSGuardStepEvent.DRY_TAP, DDoSGuardStepEvent.ENCRYPTED_DEFLECT -> onDryOrDeflectTap()
                                        DDoSGuardStepEvent.BOT_HIT -> onBotHit(false)
                                        DDoSGuardStepEvent.BOT_SHATTERED -> onBotHit(true)
                                        DDoSGuardStepEvent.WAVE_DEFENDED -> onWaveDefended()
                                        DDoSGuardStepEvent.RED_X_MISTAKE -> latestOnMistake()
                                        else -> {}
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    )
}

// =================================================================================================
// MINI GAME 13 (PAGE 13): PASSKEY ECHO SCREEN (5 LEVELS, ZERO WAITING, ZERO AUDIO, 3-ACROSS ROW)
// =================================================================================================

@Composable
fun PasskeyEchoScreen(
    state: PasskeyEchoState,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onTapGlyph: (Int) -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val counterMode = when (state.phase) {
        PasskeyEchoPhase.ROUND_0 -> CounterDisplayMode.ROUND_0
        PasskeyEchoPhase.COMPLETED_ENDLESS_LEVEL_5 -> CounterDisplayMode.ENDLESS
        else -> CounterDisplayMode.LEVEL_PROGRESS
    }
    val counterVal = if (state.phase == PasskeyEchoPhase.ROUND_0) state.round0Clicks else state.auditsVerified
    val isBlindConfirm = state.passIndex >= 1

    LinearMiniGameShell(
        title = "Passkey Echo",
        counterValue = counterVal,
        counterMode = counterMode,
        arenaAlpha = state.arenaAlpha,
        isRound0Active = state.isRound0ButtonActive,
        awaitingAdvance = state.awaitingAdvance,
        advanceLabel = state.advanceButtonLabel,
        redXFlashNonce = redXFlashNonce,
        arenaBorderColor = if (isBlindConfirm && state.areActionButtonsEnabled) UnverifiedPalette.Brass else UnverifiedPalette.Hairline,
        onTapRound0 = onTapRound0,
        onTapAdvance = onTapAdvance,
        onOpenDialogueLog = onOpenDialogueLog,
        onBackToMain = onBackToMain,
        arenaContent = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Pass Indicator Dots: 1 white Entry Dot + 1 or 2 gold Confirm Dots
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val totalPasses = 1 + state.confirmPasses
                    for (p in 0 until totalPasses) {
                        val isEntry = p == 0
                        val done = p < state.passIndex || state.awaitingAdvance
                        val active = p == state.passIndex && !state.awaitingAdvance
                        val dotColor = when {
                            done -> UnverifiedPalette.BrassBright
                            active && isEntry -> UnverifiedPalette.Alabaster
                            active -> UnverifiedPalette.BrassBright
                            isEntry -> UnverifiedPalette.AlabasterDim
                            else -> UnverifiedPalette.Brass.copy(alpha = 0.35f)
                        }
                        Box(
                            modifier = Modifier
                                .size(if (active) 12.dp else 9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                // Horizontal Row of Square Passkey Slots (3, 4, or 5)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val slotCount = state.sequence.size.coerceAtLeast(3)
                    for (i in 0 until slotCount) {
                        val glyph = state.sequence.getOrElse(i) { 0 }
                        val locked = i < state.slotIndex || state.awaitingAdvance
                        val active = i == state.slotIndex && !state.awaitingAdvance
                        val masked = isBlindConfirm && !locked

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        locked -> UnverifiedPalette.Alabaster.copy(alpha = 0.16f)
                                        masked -> UnverifiedPalette.Brass.copy(alpha = 0.12f)
                                        else -> UnverifiedPalette.CanvasCharcoal
                                    }
                                )
                                .border(
                                    width = if (active) 2.2.dp else 1.4.dp,
                                    color = when {
                                        locked -> UnverifiedPalette.Alabaster
                                        masked && active -> UnverifiedPalette.BrassBright
                                        masked -> UnverifiedPalette.Brass.copy(alpha = 0.7f)
                                        active -> UnverifiedPalette.Alabaster
                                        else -> UnverifiedPalette.Hairline
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (masked) {
                                Text(
                                    text = "*",
                                    fontSize = 26.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = UnverifiedPalette.BrassBright
                                )
                            } else {
                                Canvas(modifier = Modifier.size(28.dp)) {
                                    drawPasskeyGlyph(
                                        glyph = glyph,
                                        color = if (locked) UnverifiedPalette.Alabaster else UnverifiedPalette.Alabaster.copy(alpha = 0.9f),
                                        filled = locked
                                    )
                                }
                            }
                            if (active) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 5.dp)
                                        .fillMaxWidth(0.55f)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (masked) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster)
                                )
                            }
                        }
                    }
                }

                // Bottom Segmented Passkey Progress Dots (0/2 or 0/3)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (k in 0 until state.passkeysPerAudit) {
                        val done = k < state.passkeyIndex || state.awaitingAdvance
                        val active = k == state.passkeyIndex && !state.awaitingAdvance
                        Box(
                            modifier = Modifier
                                .size(width = 28.dp, height = 7.dp)
                                .clip(RoundedCornerShape(4.dp))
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
            }
        },
        controlsContent = { geom ->
            // Confirmed Layout: Low 3-across glyph row (○, △, □) centered at 70% height; △ dimmed 0.15 on L1–L2
            Row(
                modifier = Modifier
                    .offset(y = geom.lowerRowTop)
                    .fillMaxWidth()
                    .height(geom.actionButtonHeight)
                    .padding(start = 18.dp, end = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InstantActionButton(
                    label = "○",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    fontSizeSp = 24f,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = { onTapGlyph(0) }
                )
                InstantActionButton(
                    label = "△",
                    enabled = state.triangleEnabled,
                    alpha = state.triangleAlpha,
                    fontSizeSp = 22f,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = { onTapGlyph(1) }
                )
                InstantActionButton(
                    label = "□",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    fontSizeSp = 22f,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = { onTapGlyph(2) }
                )
            }
        }
    )
}

private fun DrawScope.drawPasskeyGlyph(glyph: Int, color: Color, filled: Boolean) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = size.minDimension * 0.38f
    val style = if (filled) Fill else Stroke(width = 2.8.dp.toPx(), join = StrokeJoin.Round)
    when (glyph) {
        0 -> drawCircle(color = color, radius = r, center = Offset(cx, cy), style = style)
        1 -> {
            val tri = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy + r * 0.85f)
                lineTo(cx - r, cy + r * 0.85f)
                close()
            }
            drawPath(tri, color = color, style = style)
        }
        else -> {
            drawRect(
                color = color,
                topLeft = Offset(cx - r * 0.88f, cy - r * 0.88f),
                size = Size(r * 1.76f, r * 1.76f),
                style = style
            )
        }
    }
}

// =================================================================================================
// MINI GAME 15 (PAGE 15): FINAL AUDIT SCREEN (5 LEVELS, ZERO WAITING, ZERO AUDIO, 3-ACROSS ROW)
// =================================================================================================

@Composable
fun FinalAuditScreen(
    state: FinalAuditState,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onTapPod: (Int) -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val counterMode = when (state.phase) {
        FinalAuditPhase.ROUND_0 -> CounterDisplayMode.ROUND_0
        FinalAuditPhase.COMPLETED_ENDLESS_LEVEL_5 -> CounterDisplayMode.ENDLESS
        else -> CounterDisplayMode.LEVEL_PROGRESS
    }
    val counterVal = if (state.phase == FinalAuditPhase.ROUND_0) state.round0Clicks else state.certificatesVerified
    val gate = state.currentGate
    val isArrowGate = gate?.kind == AuditGateKind.RED_OPPOSITE_ARROW && !state.awaitingAdvance

    LinearMiniGameShell(
        title = "Final Audit",
        counterValue = counterVal,
        counterMode = counterMode,
        arenaAlpha = state.arenaAlpha,
        isRound0Active = state.isRound0ButtonActive,
        awaitingAdvance = state.awaitingAdvance,
        advanceLabel = state.advanceButtonLabel,
        redXFlashNonce = redXFlashNonce,
        arenaBorderColor = when {
            isArrowGate -> UnverifiedPalette.CrimsonAlert
            gate?.kind == AuditGateKind.GOLD_BURST_LOCK && !state.awaitingAdvance -> UnverifiedPalette.BrassBright
            else -> UnverifiedPalette.Hairline
        },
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    // Three Terminal Pod Slots (dimmed to alpha=0.15 during Red Opposite Arrow gates)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isArrowGate) 0.15f else 1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (pod in 0 until 3) {
                            val isTarget = gate != null && pod in gate.targetPods
                            val isChecked = gate != null && pod in gate.checkedPods
                            val kind = gate?.kind

                            val bgCol = when {
                                state.awaitingAdvance -> UnverifiedPalette.CanvasCharcoal
                                kind == AuditGateKind.GOLD_BURST_LOCK && isTarget -> UnverifiedPalette.Brass.copy(alpha = 0.24f)
                                kind == AuditGateKind.RED_BOT_AMBUSH && !isTarget -> UnverifiedPalette.CrimsonAlert.copy(alpha = 0.22f)
                                (kind == AuditGateKind.WHITE_HUMAN_MATCH || kind == AuditGateKind.DUAL_HUMAN_SWEEP || kind == AuditGateKind.TRIPLE_HUMAN_SWEEP) && isTarget && !isChecked ->
                                    UnverifiedPalette.Alabaster.copy(alpha = 0.14f)
                                else -> UnverifiedPalette.CanvasCharcoal
                            }
                            val borderCol = when {
                                state.awaitingAdvance -> UnverifiedPalette.BrassBright.copy(alpha = 0.6f)
                                kind == AuditGateKind.GOLD_BURST_LOCK && isTarget -> UnverifiedPalette.BrassBright
                                kind == AuditGateKind.RED_BOT_AMBUSH && !isTarget -> UnverifiedPalette.CrimsonAlert
                                kind == AuditGateKind.RED_BOT_AMBUSH && isTarget -> UnverifiedPalette.Alabaster.copy(alpha = 0.85f)
                                (kind == AuditGateKind.WHITE_HUMAN_MATCH || kind == AuditGateKind.DUAL_HUMAN_SWEEP || kind == AuditGateKind.TRIPLE_HUMAN_SWEEP) && isTarget && !isChecked ->
                                    UnverifiedPalette.Alabaster
                                isChecked -> UnverifiedPalette.AlabasterDim.copy(alpha = 0.55f)
                                else -> UnverifiedPalette.Hairline.copy(alpha = 0.45f)
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(106.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(bgCol)
                                    .border(
                                        width = if (isTarget || (kind == AuditGateKind.RED_BOT_AMBUSH && !isTarget)) 2.dp else 1.dp,
                                        color = borderCol,
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    state.awaitingAdvance || isChecked -> {
                                        Canvas(modifier = Modifier.size(28.dp)) {
                                            val ch = Path().apply {
                                                moveTo(size.width * 0.2f, size.height * 0.52f)
                                                lineTo(size.width * 0.44f, size.height * 0.76f)
                                                lineTo(size.width * 0.82f, size.height * 0.28f)
                                            }
                                            drawPath(ch, UnverifiedPalette.AlabasterDim, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                        }
                                    }
                                    kind == AuditGateKind.GOLD_BURST_LOCK && isTarget -> {
                                        val rem = gate.goldRemaining
                                        val tot = gate.goldTotal.coerceAtLeast(1)
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                text = "$rem",
                                                fontSize = 30.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                color = UnverifiedPalette.BrassBright
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(0.72f).height(4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                for (s in 0 until tot) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxHeight()
                                                            .clip(RoundedCornerShape(2.dp))
                                                            .background(if (s < rem) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline.copy(alpha = 0.35f))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    kind == AuditGateKind.RED_BOT_AMBUSH && !isTarget -> {
                                        Canvas(modifier = Modifier.size(30.dp)) {
                                            val p = 4.dp.toPx()
                                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(p, p), Offset(size.width - p, size.height - p), 4.dp.toPx(), StrokeCap.Round)
                                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(size.width - p, p), Offset(p, size.height - p), 4.dp.toPx(), StrokeCap.Round)
                                        }
                                    }
                                    kind == AuditGateKind.RED_BOT_AMBUSH && isTarget -> {
                                        // Safe Open Bracket [   ]
                                        Text(
                                            text = "[   ]",
                                            fontSize = 20.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            color = UnverifiedPalette.Alabaster
                                        )
                                    }
                                    (kind == AuditGateKind.WHITE_HUMAN_MATCH || kind == AuditGateKind.DUAL_HUMAN_SWEEP || kind == AuditGateKind.TRIPLE_HUMAN_SWEEP) && isTarget -> {
                                        Canvas(modifier = Modifier.size(34.dp)) {
                                            val cx = size.width / 2f
                                            val cy = size.height / 2f
                                            drawCircle(UnverifiedPalette.Alabaster, 6.dp.toPx(), Offset(cx, cy - 5.dp.toPx()))
                                            val sh = Path().apply {
                                                moveTo(cx - 10.dp.toPx(), cy + 10.dp.toPx())
                                                quadraticTo(cx, cy + 1.dp.toPx(), cx + 10.dp.toPx(), cy + 10.dp.toPx())
                                            }
                                            drawPath(sh, UnverifiedPalette.Alabaster, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Preallocated Center Arrow Overlay Layer (visible ONLY during Red Opposite Arrow gates!)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (isArrowGate) 1f else 0f),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(width = 128.dp, height = 74.dp)) {
                            val sign = if (gate?.arrowLeft == true) -1f else 1f
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val halfW = size.width * 0.42f
                            val halfH = size.height * 0.44f
                            val shaftH = size.height * 0.18f
                            val tipX = cx + sign * halfW
                            val headBackX = cx + sign * (size.width * 0.04f)
                            val tailX = cx - sign * halfW
                            val arrow = Path().apply {
                                moveTo(tipX, cy)
                                lineTo(headBackX, cy - halfH)
                                lineTo(headBackX, cy - shaftH)
                                lineTo(tailX, cy - shaftH)
                                lineTo(tailX, cy + shaftH)
                                lineTo(headBackX, cy + shaftH)
                                lineTo(headBackX, cy + halfH)
                                close()
                            }
                            drawPath(arrow, UnverifiedPalette.CrimsonAlert)
                        }
                    }
                }

                SegmentedMiniProgressBar(
                    filledCount = state.gateIndex,
                    totalCount = state.gatesPerCertificate,
                    completed = state.awaitingAdvance
                )
            }
        },
        controlsContent = { geom ->
            // Confirmed Layout: Single low 3-across row (LEFT, CENTER, RIGHT) centered at 70% height
            Row(
                modifier = Modifier
                    .offset(y = geom.lowerRowTop)
                    .fillMaxWidth()
                    .height(geom.actionButtonHeight)
                    .padding(start = 18.dp, end = 56.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InstantActionButton(
                    label = "LEFT",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    fontSizeSp = 13f,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = { onTapPod(0) }
                )
                InstantActionButton(
                    label = "CENTER",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    fontSizeSp = 12.5f,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = { onTapPod(1) }
                )
                InstantActionButton(
                    label = "RIGHT",
                    enabled = state.areActionButtonsEnabled,
                    alpha = state.actionButtonsAlpha,
                    fontSizeSp = 13f,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPressDown = { onTapPod(2) }
                )
            }
        }
    )
}
