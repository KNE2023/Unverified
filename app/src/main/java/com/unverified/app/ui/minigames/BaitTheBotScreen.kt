package com.unverified.app.ui.minigames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.unverified.app.minigames.BaitTheBotPhase
import com.unverified.app.minigames.BaitTheBotState
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dedicated zero-waiting, one-way linear UI for Mini Game 1 (Bait the Bot).
 * Zero level switcher tabs, zero prose text at the top (replaced by a familiar
 * main-game-style counter), zero timers, zero animations blocking input, and
 * the Round 0 button anchored at the exact same screen coordinates & size as
 * the Main Game button (70% safe height, horizontally centered).
 */
@Composable
fun BaitTheBotScreen(
    state: BaitTheBotState,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onTapLure: () -> Unit,
    onTapLock: () -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val round0ButtonScale = remember { Animatable(1f) }

    // Brief, strictly non-blocking visual Red X flash (ignores stale nonce on screen entry/return)
    val redXAlpha = rememberRedXFlashAnimatable(redXFlashNonce)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(UnverifiedPalette.CanvasCharcoal)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val screenW = maxWidth
        val safeH = maxHeight

        val metrics = computeMiniGameLayoutMetrics(safeH)
        val mainButtonSize = metrics.mainButtonSize
        val buttonTop = metrics.round0Top
        val buttonLeft = (screenW - mainButtonSize) / 2
        val counterTop = metrics.counterTop
        val counterHeight = metrics.counterHeight
        val arenaHeight = metrics.arenaHeight
        val arenaTop = metrics.arenaTop

        // 1. UPPER-LEFT FIXED STACK: Dialogue Log button + Dedicated Back button directly underneath
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .zIndex(5f)
                .padding(top = 12.dp, start = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(UnverifiedPalette.SurfaceElevated.copy(alpha = 0.85f))
                    .border(1.dp, UnverifiedPalette.Hairline, CircleShape)
                    .clickable(onClick = onOpenDialogueLog),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(19.dp)) {
                    val c = UnverifiedPalette.Alabaster
                    val sw = 2.1.dp.toPx()
                    drawLine(c, Offset(2f, size.height * 0.25f), Offset(size.width - 2f, size.height * 0.25f), sw, StrokeCap.Round)
                    drawLine(c, Offset(2f, size.height * 0.52f), Offset(size.width - 2f, size.height * 0.52f), sw, StrokeCap.Round)
                    drawLine(c, Offset(2f, size.height * 0.79f), Offset(size.width * 0.68f, size.height * 0.79f), sw, StrokeCap.Round)
                }
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(UnverifiedPalette.SurfaceElevated.copy(alpha = 0.85f))
                    .border(1.dp, UnverifiedPalette.Brass.copy(alpha = 0.65f), CircleShape)
                    .clickable(onClick = onBackToMain),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(19.dp)) {
                    val c = UnverifiedPalette.Alabaster
                    val sw = 2.2.dp.toPx()
                    drawLine(c, Offset(size.width * 0.82f, center.y), Offset(size.width * 0.22f, center.y), sw, StrokeCap.Round)
                    val chevron = Path().apply {
                        moveTo(size.width * 0.48f, size.height * 0.22f)
                        lineTo(size.width * 0.18f, center.y)
                        lineTo(size.width * 0.48f, size.height * 0.78f)
                    }
                    drawPath(chevron, c, style = Stroke(sw, cap = StrokeCap.Round))
                }
            }
        }

        // 2. FAMILIAR MAIN-GAME-STYLE COUNTER (Replaces top dialogue text; zero prose!)
        Box(
            modifier = Modifier
                .offset(y = counterTop)
                .fillMaxWidth()
                .height(counterHeight)
                .padding(horizontal = 68.dp),
            contentAlignment = Alignment.Center
        ) {
            val counterColor = when {
                state.phase == BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance ->
                    UnverifiedPalette.BrassBright
                else -> UnverifiedPalette.Alabaster
            }
            when (state.phase) {
                BaitTheBotPhase.ROUND_0 -> {
                    Text(
                        text = "${state.round0Clicks}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                    Text(
                        text = "${state.botsTrapped}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                BaitTheBotPhase.LEVEL_1,
                BaitTheBotPhase.LEVEL_2,
                BaitTheBotPhase.LEVEL_3 -> {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontSize = 42.sp,
                                    fontWeight = FontWeight.Light,
                                    fontFamily = FontFamily.SansSerif,
                                    color = counterColor,
                                    letterSpacing = (-0.5).sp
                                )
                            ) {
                                append("${state.botsTrapped}")
                            }
                            withStyle(
                                SpanStyle(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Normal,
                                    fontFamily = FontFamily.SansSerif,
                                    color = UnverifiedPalette.AlabasterDim
                                )
                            ) {
                                append(" / 100")
                            }
                        }
                    )
                }
            }
        }

        MiniGameTitleHeader(
            title = "Bait the Bot",
            topOffset = metrics.titleTop,
            height = metrics.titleHeight,
            highlighted = state.phase == BaitTheBotPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance
        )

        // 3. MIDDLE CAPTURE ARENA
        // Starts at alpha = 0.0 in ROUND_0 and fades in 1% per click (round0Clicks / 100f) to 1.0!
        Box(
            modifier = Modifier
                .offset(y = arenaTop)
                .fillMaxWidth()
                .height(arenaHeight)
                .padding(start = 18.dp, end = 56.dp)
                .alpha(state.arenaAlpha)
                .clip(RoundedCornerShape(18.dp))
                .background(UnverifiedPalette.DeepCharcoal)
                .border(
                    width = if (state.redShieldActive) 2.dp else 1.5.dp,
                    color = when {
                        state.redShieldActive -> UnverifiedPalette.CrimsonAlert
                        state.awaitingAdvance -> UnverifiedPalette.BrassBright
                        else -> UnverifiedPalette.Hairline
                    },
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            // Multi-pass pip indicator (top-left inside arena: 2 pips on L2, 3 pips on L3/Endless; zero prose!)
            if (state.passesPerBot > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 16.dp, start = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (p in 0 until state.passesPerBot) {
                        val done = p < state.passIndex || state.awaitingAdvance
                        val active = p == state.passIndex && !state.awaitingAdvance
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
            }

            // Stepped horizontal notch track + central target ring + segmented clamp arcs + bot icon
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 22.dp)) {
                val trackY = size.height * 0.56f
                val maxNotches = state.startNotches.coerceAtLeast(4)
                val ringX = size.width * 0.78f
                val leftEdgeX = size.width * 0.08f
                val trackSpan = (ringX - leftEdgeX).coerceAtLeast(40f)
                val ringRadius = (minOf(size.width, size.height) * 0.21f).coerceIn(26.dp.toPx(), 42.dp.toPx())

                // Horizontal guide line from left notch to target ring
                drawLine(
                    color = UnverifiedPalette.Hairline.copy(alpha = 0.6f),
                    start = Offset(leftEdgeX, trackY),
                    end = Offset(ringX - ringRadius, trackY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Stepped crisp notch dots (1..startNotches from right-to-left leading into center ring)
                fun notchX(notchDist: Int): Float {
                    if (notchDist <= 0) return ringX
                    val frac = notchDist.toFloat() / maxNotches.toFloat()
                    return ringX - frac * trackSpan
                }

                for (n in 1..maxNotches) {
                    val nx = notchX(n)
                    val passed = n > state.currentNotch
                    drawCircle(
                        color = if (passed) UnverifiedPalette.Hairline.copy(alpha = 0.35f) else UnverifiedPalette.AlabasterMuted,
                        radius = 3.6.dp.toPx(),
                        center = Offset(nx, trackY)
                    )
                }

                // Subtle overshoot warning tick beyond ring on L2/L3
                if (state.phase != BaitTheBotPhase.LEVEL_1 && state.phase != BaitTheBotPhase.ROUND_0) {
                    val overX = (ringX + ringRadius + 14.dp.toPx()).coerceAtMost(size.width - 6.dp.toPx())
                    drawLine(
                        color = UnverifiedPalette.CrimsonAlert.copy(alpha = 0.45f),
                        start = Offset(overX, trackY - 7.dp.toPx()),
                        end = Offset(overX, trackY + 7.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Central target ring
                val inCenter = state.currentNotch == 0
                val baseRingColor = when {
                    state.redShieldActive -> UnverifiedPalette.CrimsonAlert
                    inCenter -> UnverifiedPalette.BrassBright
                    else -> UnverifiedPalette.AlabasterDim
                }
                drawCircle(
                    color = baseRingColor.copy(alpha = 0.28f),
                    radius = ringRadius,
                    center = Offset(ringX, trackY),
                    style = Stroke(width = 2.dp.toPx())
                )

                // Segmented Clamp Arcs around the target ring whenever bot is in center (or awaitingAdvance)
                if (inCenter || state.awaitingAdvance) {
                    val totalSegs = state.lockTapsRequired.coerceAtLeast(1)
                    val gapDeg = 10f
                    val segSweep = (360f / totalSegs) - gapDeg
                    val arcR = ringRadius + 8.dp.toPx()
                    val topLeft = Offset(ringX - arcR, trackY - arcR)
                    val arcSize = Size(arcR * 2f, arcR * 2f)

                    for (s in 0 until totalSegs) {
                        val startDeg = -90f + s * (360f / totalSegs) + gapDeg / 2f
                        val filled = s < state.lockTapsDone
                        val segColor = when {
                            state.redShieldActive && filled -> UnverifiedPalette.CrimsonAlert
                            filled -> UnverifiedPalette.BrassBright
                            else -> UnverifiedPalette.Hairline
                        }
                        drawArc(
                            color = segColor,
                            startAngle = startDeg,
                            sweepAngle = segSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Bot Icon cleanly positioned on its current notch
                if (!state.awaitingAdvance) {
                    val bx = notchX(state.currentNotch)
                    val br = 13.dp.toPx()
                    val botColor = when {
                        state.redShieldActive -> UnverifiedPalette.CrimsonAlert
                        inCenter -> UnverifiedPalette.BrassBright
                        else -> UnverifiedPalette.Alabaster
                    }

                    // Static Red Shield aura (Level 3 click-triggered shield — remains bright red until LURE shatters it!)
                    if (state.redShieldActive) {
                        drawCircle(
                            color = UnverifiedPalette.CrimsonAlert.copy(alpha = 0.28f),
                            radius = br * 1.75f,
                            center = Offset(bx, trackY)
                        )
                        drawCircle(
                            color = UnverifiedPalette.CrimsonAlert,
                            radius = br * 1.45f,
                            center = Offset(bx, trackY),
                            style = Stroke(width = 2.6.dp.toPx())
                        )
                    }

                    // Crisp flat geometric bot silhouette
                    drawRoundRect(
                        color = botColor,
                        topLeft = Offset(bx - br, trackY - br * 0.85f),
                        size = Size(br * 2f, br * 1.7f),
                        cornerRadius = CornerRadius(5.dp.toPx())
                    )
                    drawLine(botColor, Offset(bx, trackY - br * 0.85f), Offset(bx, trackY - br * 1.45f), 2.dp.toPx(), StrokeCap.Round)
                    drawCircle(botColor, 2.8.dp.toPx(), Offset(bx, trackY - br * 1.52f))
                    // Eyes
                    drawCircle(UnverifiedPalette.DeepCharcoal, 2.6.dp.toPx(), Offset(bx - br * 0.4f, trackY - br * 0.08f))
                    drawCircle(UnverifiedPalette.DeepCharcoal, 2.6.dp.toPx(), Offset(bx + br * 0.4f, trackY - br * 0.08f))
                }
            }

            // Brief, non-blocking Red X Flash Overlay inside the Capture Arena
            if (redXAlpha.value > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = redXAlpha.value }
                        .background(UnverifiedPalette.CrimsonAlert.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(96.dp)) {
                        val pad = 10.dp.toPx()
                        val sw = 12.dp.toPx()
                        drawLine(UnverifiedPalette.CrimsonAlert, Offset(pad, pad), Offset(size.width - pad, size.height - pad), sw, StrokeCap.Round)
                        drawLine(UnverifiedPalette.CrimsonAlert, Offset(size.width - pad, pad), Offset(pad, size.height - pad), sw, StrokeCap.Round)
                    }
                }
            }
        }

        // 4. LOWER ERGONOMIC CONTROL ZONE (Anchored to Main Game's exact 70% buttonCenterY)
        // All 3 slots (Round 0 button, Side-by-side LURE/LOCK, Centered ADVANCE button)
        // are permanently preallocated at fixed coordinates for strict zero-shift stability!

        // 4A. ROUND 0 BUTTON SLOT — EXACT SAME POSITION, SIZE & FEEL AS MAIN GAME BUTTON!
        // Active ONLY in ROUND_0, then permanently alpha=0 & detached from pointer input.
        val round0Alpha = if (state.isRound0ButtonActive) 1f else 0f
        Box(
            modifier = Modifier
                .offset(x = buttonLeft, y = buttonTop)
                .size(mainButtonSize)
                .alpha(round0Alpha)
                .graphicsLayer {
                    scaleX = round0ButtonScale.value
                    scaleY = round0ButtonScale.value
                }
                .then(
                    if (state.isRound0ButtonActive) {
                        Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                scope.launch {
                                    round0ButtonScale.animateTo(0.94f, spring(stiffness = Spring.StiffnessHigh))
                                }
                                val up = waitForUpOrCancellation()
                                scope.launch {
                                    round0ButtonScale.animateTo(
                                        1f,
                                        spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium)
                                    )
                                }
                                if (up != null) {
                                    onTapRound0()
                                }
                            }
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val buttonR = size.minDimension * 0.385f
                drawCircle(
                    color = UnverifiedPalette.Alabaster,
                    radius = buttonR,
                    center = center
                )
            }
        }

        // 4B. VERTICAL CONTROL STACK: LOCK (top) -> LURE (directly underneath LOCK), centered on buttonCenterY
        val actionButtonHeight = metrics.actionButtonHeight
        val lockTop = metrics.upperRowTop
        val lureTop = metrics.lowerRowTop
        val advanceTop = metrics.advanceTop

        // Button 2: LOCK (top of vertical stack)
        Box(
            modifier = Modifier
                .offset(y = lockTop)
                .fillMaxWidth()
                .height(actionButtonHeight)
                .padding(start = 36.dp, end = 60.dp)
                .alpha(state.lockAlpha)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (state.isLockEnabled && !state.redShieldActive) UnverifiedPalette.Brass.copy(alpha = 0.22f)
                    else UnverifiedPalette.SurfaceElevated
                )
                .border(
                    width = 1.5.dp,
                    color = if (state.isLockEnabled && !state.redShieldActive) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline,
                    shape = RoundedCornerShape(14.dp)
                )
                .then(
                    if (state.isLockEnabled) {
                        Modifier.clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = onTapLock
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "LOCK",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = if (state.isLockEnabled && !state.redShieldActive) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster
            )
        }

        // Button 1: LURE (directly underneath LOCK)
        val lureHighlight = state.redShieldActive && state.isLureEnabled
        Box(
            modifier = Modifier
                .offset(y = lureTop)
                .fillMaxWidth()
                .height(actionButtonHeight)
                .padding(start = 36.dp, end = 60.dp)
                .alpha(state.lureAlpha)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (lureHighlight) UnverifiedPalette.CrimsonAlert.copy(alpha = 0.22f)
                    else UnverifiedPalette.SurfaceElevated
                )
                .border(
                    width = if (lureHighlight) 2.dp else 1.5.dp,
                    color = when {
                        lureHighlight -> UnverifiedPalette.CrimsonAlert
                        state.isLureEnabled -> UnverifiedPalette.Alabaster.copy(alpha = 0.8f)
                        else -> UnverifiedPalette.Hairline
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                .then(
                    if (state.isLureEnabled) {
                        Modifier.clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = onTapLure
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "LURE",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = if (lureHighlight) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.Alabaster
            )
        }

        // 4C. BUTTON 3 (ADVANCE / NEW LEVEL) FIXED SLOT DIRECTLY BENEATH LURE
        val advanceLabel = state.advanceButtonLabel
        val advanceAlpha = if (advanceLabel != null) 1f else 0f
        Box(
            modifier = Modifier
                .offset(y = advanceTop)
                .fillMaxWidth()
                .height(metrics.advanceHeight)
                .padding(start = 36.dp, end = 60.dp)
                .alpha(advanceAlpha)
                .clip(RoundedCornerShape(14.dp))
                .background(UnverifiedPalette.Brass)
                .border(1.5.dp, UnverifiedPalette.BrassBright, RoundedCornerShape(14.dp))
                .then(
                    if (advanceLabel != null) {
                        Modifier.clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = onTapAdvance
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = advanceLabel ?: "",
                fontSize = 15.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = UnverifiedPalette.DeepCharcoal
            )
        }
    }
}
