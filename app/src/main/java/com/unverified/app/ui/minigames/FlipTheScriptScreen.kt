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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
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
import com.unverified.app.minigames.ArrowDirection
import com.unverified.app.minigames.FlipTheScriptPhase
import com.unverified.app.minigames.FlipTheScriptState
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dedicated zero-waiting, one-way linear UI for Mini Game 2 (Flip the Script).
 * - Zero top text: replaced by the familiar main-game-style counter.
 * - Zero level switcher tabs, zero timers, zero blocking animations.
 * - Round 0 button matches the Main Game & Mini Game 1 exact position (70% safe height).
 * - LEFT, RIGHT, and ADVANCE buttons are stacked vertically at the exact same heights
 *   and coordinates as Mini Game 1 for effortless one-handed thumb access.
 */
@Composable
fun FlipTheScriptScreen(
    state: FlipTheScriptState,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onTapLeft: () -> Unit,
    onTapRight: () -> Unit,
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
        val idCardWidth = (arenaHeight * 0.82f).coerceIn(176.dp, 232.dp)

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

        // 2. FAMILIAR MAIN-GAME-STYLE COUNTER (Replaces top text; zero prose!)
        Box(
            modifier = Modifier
                .offset(y = counterTop)
                .fillMaxWidth()
                .height(counterHeight)
                .padding(horizontal = 68.dp),
            contentAlignment = Alignment.Center
        ) {
            val counterColor = when {
                state.phase == FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance ->
                    UnverifiedPalette.BrassBright
                else -> UnverifiedPalette.Alabaster
            }
            when (state.phase) {
                FlipTheScriptPhase.ROUND_0 -> {
                    Text(
                        text = "${state.round0Clicks}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                    Text(
                        text = "${state.idsStamped}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                FlipTheScriptPhase.LEVEL_1,
                FlipTheScriptPhase.LEVEL_2,
                FlipTheScriptPhase.LEVEL_3 -> {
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
                                append("${state.idsStamped}")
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
            title = "Flip the Script",
            topOffset = metrics.titleTop,
            height = metrics.titleHeight,
            highlighted = state.phase == FlipTheScriptPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance
        )

        // 3. MIDDLE VERIFICATION PRESS ARENA (Vertical Human ID Card Frame)
        // Starts at alpha = 0.0 in ROUND_0 and fades in 1% per click (round0Clicks / 100f) to 1.0!
        Box(
            modifier = Modifier
                .offset(y = arenaTop)
                .fillMaxWidth()
                .height(arenaHeight)
                .padding(start = 18.dp, end = 56.dp)
                .alpha(state.arenaAlpha),
            contentAlignment = Alignment.Center
        ) {
            val activeSlice = state.currentSlice
            val cardBorderColor = when {
                state.awaitingAdvance -> UnverifiedPalette.BrassBright
                activeSlice?.isGold == true -> UnverifiedPalette.Brass
                else -> UnverifiedPalette.Hairline
            }

            // Dark Vertical Human ID Card Frame
            Box(
                modifier = Modifier
                    .width(idCardWidth)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(
                        width = if (state.awaitingAdvance || activeSlice?.isGold == true) 2.dp else 1.5.dp,
                        color = cardBorderColor,
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Compact Layer Progress Dots at top of ID card (1 dot L1, 2 dots L2, 3 dots L3/Endless)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (layer in 0 until state.layersPerId) {
                            val done = layer < state.layerIndex || state.awaitingAdvance
                            val active = layer == state.layerIndex && !state.awaitingAdvance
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

                    // Stacked Horizontal Slice Segments (bottom-to-top illumination) + Bold Central Cue Display
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        val totalSlices = if (state.slices.isNotEmpty()) state.slices.size else 8

                        // Stacked horizontal slice bars illuminating cleanly from bottom to top
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val gapPx = 4.dp.toPx()
                            val segH = ((size.height - gapPx * (totalSlices - 1)) / totalSlices).coerceAtLeast(4f)
                            val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())

                            for (i in 0 until totalSlices) {
                                // Index 0 sits at the bottom, illuminating upward to totalSlices - 1 at top
                                val topY = size.height - ((i + 1) * segH) - (i * gapPx)
                                val stamped = i < state.activeSliceIndex || state.awaitingAdvance
                                val isActive = i == state.activeSliceIndex && !state.awaitingAdvance
                                val sliceGold = state.slices.getOrNull(i)?.isGold == true

                                val fillColor = when {
                                    stamped -> UnverifiedPalette.Brass.copy(alpha = 0.78f)
                                    isActive && sliceGold -> UnverifiedPalette.Brass.copy(alpha = 0.24f)
                                    isActive -> UnverifiedPalette.SurfaceElevated
                                    else -> UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.85f)
                                }
                                drawRoundRect(
                                    color = fillColor,
                                    topLeft = Offset(0f, topY),
                                    size = Size(size.width, segH),
                                    cornerRadius = radius
                                )
                                val strokeColor = when {
                                    stamped -> UnverifiedPalette.BrassBright.copy(alpha = 0.55f)
                                    isActive && sliceGold -> UnverifiedPalette.BrassBright
                                    isActive -> UnverifiedPalette.Alabaster.copy(alpha = 0.65f)
                                    else -> UnverifiedPalette.Hairline.copy(alpha = 0.45f)
                                }
                                drawRoundRect(
                                    color = strokeColor,
                                    topLeft = Offset(0f, topY),
                                    size = Size(size.width, segH),
                                    cornerRadius = radius,
                                    style = Stroke(width = if (isActive) 1.5.dp.toPx() else 1.dp.toPx())
                                )
                            }
                        }

                        // Bold Central Cue Display:
                        // - White arrow(s): stark white (tap OPPOSITE)
                        // - Gold-bordered arrow(s) with centered dot: gold border + dot (tap MATCHING)
                        if (!state.awaitingAdvance && activeSlice != null && activeSlice.remainingClicks > 0) {
                            val isGold = activeSlice.isGold
                            val count = activeSlice.remainingClicks.coerceIn(1, 3)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(UnverifiedPalette.DeepCharcoal.copy(alpha = 0.94f))
                                    .border(
                                        width = if (isGold) 2.2.dp else 1.5.dp,
                                        color = if (isGold) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    val arrowW = when (count) {
                                        1 -> minOf(size.width * 0.46f, 52.dp.toPx())
                                        2 -> minOf(size.width * 0.36f, 44.dp.toPx())
                                        else -> minOf(size.width * 0.27f, 36.dp.toPx())
                                    }
                                    val arrowH = minOf(size.height * 0.72f, arrowW * 0.86f)
                                    val spacing = if (count == 3) 8.dp.toPx() else 12.dp.toPx()
                                    val totalW = count * arrowW + (count - 1) * spacing
                                    val startX = (size.width - totalW) / 2f
                                    val cy = size.height / 2f

                                    for (idx in 0 until count) {
                                        val cx = startX + idx * (arrowW + spacing) + arrowW / 2f
                                        drawCueArrow(
                                            center = Offset(cx, cy),
                                            width = arrowW,
                                            height = arrowH,
                                            direction = activeSlice.direction,
                                            isGold = isGold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Brief, non-blocking Red X Flash Overlay inside the Human ID card arena
                if (redXAlpha.value > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = redXAlpha.value }
                            .background(UnverifiedPalette.CrimsonAlert.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(92.dp)) {
                            val pad = 10.dp.toPx()
                            val sw = 12.dp.toPx()
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(pad, pad), Offset(size.width - pad, size.height - pad), sw, StrokeCap.Round)
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(size.width - pad, pad), Offset(pad, size.height - pad), sw, StrokeCap.Round)
                        }
                    }
                }
            }
        }

        // 4. LOWER ERGONOMIC CONTROL ZONE (Exact same heights & vertical stack as Mini Game 1!)
        // 4A. ROUND 0 BUTTON SLOT — EXACT SAME POSITION, SIZE & FEEL AS MAIN GAME & MINI GAME 1!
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

        // 4B. VERTICAL CONTROL STACK: LEFT (top) -> RIGHT (directly underneath LEFT), exact Mini Game 1 heights!
        val actionButtonHeight = metrics.actionButtonHeight
        val leftTop = metrics.upperRowTop
        val rightTop = metrics.lowerRowTop
        val advanceTop = metrics.advanceTop

        // Button 1: LEFT (top of vertical stack)
        Box(
            modifier = Modifier
                .offset(y = leftTop)
                .fillMaxWidth()
                .height(actionButtonHeight)
                .padding(start = 36.dp, end = 60.dp)
                .alpha(state.actionButtonsAlpha)
                .clip(RoundedCornerShape(14.dp))
                .background(UnverifiedPalette.SurfaceElevated)
                .border(
                    width = 1.5.dp,
                    color = if (state.areActionButtonsEnabled) UnverifiedPalette.Alabaster.copy(alpha = 0.8f) else UnverifiedPalette.Hairline,
                    shape = RoundedCornerShape(14.dp)
                )
                .then(
                    if (state.areActionButtonsEnabled) {
                        Modifier.clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = onTapLeft
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "←   LEFT",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = UnverifiedPalette.Alabaster
            )
        }

        // Button 2: RIGHT (directly underneath LEFT)
        Box(
            modifier = Modifier
                .offset(y = rightTop)
                .fillMaxWidth()
                .height(actionButtonHeight)
                .padding(start = 36.dp, end = 60.dp)
                .alpha(state.actionButtonsAlpha)
                .clip(RoundedCornerShape(14.dp))
                .background(UnverifiedPalette.SurfaceElevated)
                .border(
                    width = 1.5.dp,
                    color = if (state.areActionButtonsEnabled) UnverifiedPalette.Alabaster.copy(alpha = 0.8f) else UnverifiedPalette.Hairline,
                    shape = RoundedCornerShape(14.dp)
                )
                .then(
                    if (state.areActionButtonsEnabled) {
                        Modifier.clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = onTapRight
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "RIGHT   →",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = UnverifiedPalette.Alabaster
            )
        }

        // 4C. BUTTON 3 (ADVANCE / NEW LEVEL) FIXED SLOT DIRECTLY BENEATH RIGHT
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

/**
 * Draws a crisp directional cue arrow:
 * - White (`isGold = false`): solid stark alabaster block arrow (tap OPPOSITE).
 * - Gold (`isGold = true`): gold-bordered arrow with warm inner tint and a centered bright gold dot (tap MATCHING).
 */
private fun DrawScope.drawCueArrow(
    center: Offset,
    width: Float,
    height: Float,
    direction: ArrowDirection,
    isGold: Boolean
) {
    val halfW = width / 2f
    val halfH = height / 2f
    val shaftHalfH = height * 0.22f
    val sign = if (direction == ArrowDirection.RIGHT) 1f else -1f

    val tipX = center.x + sign * halfW
    val headBackX = center.x + sign * (width * 0.04f)
    val tailX = center.x - sign * halfW

    val arrowPath = Path().apply {
        moveTo(tipX, center.y)
        lineTo(headBackX, center.y - halfH)
        lineTo(headBackX, center.y - shaftHalfH)
        lineTo(tailX, center.y - shaftHalfH)
        lineTo(tailX, center.y + shaftHalfH)
        lineTo(headBackX, center.y + shaftHalfH)
        lineTo(headBackX, center.y + halfH)
        close()
    }

    if (isGold) {
        drawPath(
            path = arrowPath,
            color = UnverifiedPalette.Brass.copy(alpha = 0.22f),
            style = Fill
        )
        drawPath(
            path = arrowPath,
            color = UnverifiedPalette.BrassBright,
            style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
        )
        // Distinct centered dot inside the gold-bordered arrow so shape + color both signal matching tap
        val dotCenterX = center.x + sign * (width * 0.04f)
        drawCircle(
            color = UnverifiedPalette.BrassBright,
            radius = (minOf(width, height) * 0.13f).coerceAtLeast(3.2.dp.toPx()),
            center = Offset(dotCenterX, center.y)
        )
    } else {
        drawPath(
            path = arrowPath,
            color = UnverifiedPalette.Alabaster,
            style = Fill
        )
    }
}
