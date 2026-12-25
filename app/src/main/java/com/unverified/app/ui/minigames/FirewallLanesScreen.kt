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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.unverified.app.minigames.FirewallLanesEngine
import com.unverified.app.minigames.FirewallLanesPhase
import com.unverified.app.minigames.FirewallLanesState
import com.unverified.app.minigames.FirewallStepEvent
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dedicated one-way linear UI for Mini Game 3 (Firewall Lanes).
 * - Zero top text: replaced by the familiar main-game-style counter.
 * - Zero level switcher tabs or selectors.
 * - Safe start (holds scrolling paused until first UP/DOWN tap) and auto-pause on overlays / background.
 * - Round 0 button matches the Main Game & Mini Games 1–2 exact position (70% safe height).
 * - UP, DOWN, and ADVANCE buttons are stacked vertically at the exact same heights and
 *   coordinates as Mini Game 1 for effortless one-handed thumb access.
 */
@Composable
fun FirewallLanesScreen(
    state: FirewallLanesState,
    isOverlayPaused: Boolean,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onLaneMoveTap: () -> Unit,
    onColumnCleared: () -> Unit,
    onClearanceEarned: () -> Unit,
    onCollisionRedX: () -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val round0ButtonScale = remember { Animatable(1f) }

    // Track app lifecycle for automatic pause when backgrounded
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isAppResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isAppResumed = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Tier key keeps LEVEL_3 -> COMPLETED_ENDLESS_LEVEL_3 continuous with zero halt!
    val levelTierKey = when (state.phase) {
        FirewallLanesPhase.ROUND_0 -> 0
        FirewallLanesPhase.LEVEL_1 -> 1
        FirewallLanesPhase.LEVEL_2 -> 2
        FirewallLanesPhase.LEVEL_3, FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3 -> 3
    }

    var runtime by remember(levelTierKey) {
        mutableStateOf(FirewallLanesEngine.initialRuntime(state.phase))
    }

    // Halt scrolling & clear obstacles cleanly the instant Level 1 or Level 2 hits 100 / 100
    LaunchedEffect(state.awaitingAdvance) {
        if (state.awaitingAdvance) {
            runtime = runtime.copy(obstacles = emptyList(), passProgress = 0, awaitingFirstTap = true)
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestOverlayPaused by rememberUpdatedState(isOverlayPaused)
    val latestOnColumnCleared by rememberUpdatedState(onColumnCleared)
    val latestOnClearanceEarned by rememberUpdatedState(onClearanceEarned)
    val latestOnCollisionRedX by rememberUpdatedState(onCollisionRedX)

    // Brief, non-blocking visual Red X flash (never consumes pointer events!)
    val redXAlpha = rememberRedXFlashAnimatable(redXFlashNonce)

    // Subtle white border pulse whenever a clearance is earned
    var clearancePulseNonce by remember { mutableLongStateOf(0L) }
    val borderPulseAlpha = remember { Animatable(0f) }
    LaunchedEffect(clearancePulseNonce) {
        if (clearancePulseNonce > 0L) {
            borderPulseAlpha.snapTo(1f)
            borderPulseAlpha.animateTo(0f, tween(280))
        }
    }

    // Frame-rate scrolling loop with safe-start & automatic pause on modals/background
    val simulationActive = state.areActionButtonsEnabled &&
        !isOverlayPaused &&
        isAppResumed &&
        !runtime.awaitingFirstTap

    LaunchedEffect(simulationActive, levelTierKey) {
        if (!simulationActive) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = frameNanos
                    return@withFrameNanos
                }
                val dtSec = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNanos = frameNanos

                val curState = latestState
                if (!curState.areActionButtonsEnabled || latestOverlayPaused || !isAppResumed) {
                    return@withFrameNanos
                }

                val tickResult = FirewallLanesEngine.tick(
                    runtime = runtime,
                    phase = curState.phase,
                    dtSec = dtSec
                )
                runtime = tickResult.runtime

                for (ev in tickResult.events) {
                    when (ev) {
                        FirewallStepEvent.COLUMN_CLEARED -> latestOnColumnCleared()
                        FirewallStepEvent.CLEARANCE_EARNED -> {
                            clearancePulseNonce++
                            latestOnClearanceEarned()
                        }
                        FirewallStepEvent.COLLISION_RED_X -> latestOnCollisionRedX()
                        FirewallStepEvent.NONE -> {}
                    }
                }
            }
        }
    }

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
                state.phase == FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance ->
                    UnverifiedPalette.BrassBright
                else -> UnverifiedPalette.Alabaster
            }
            when (state.phase) {
                FirewallLanesPhase.ROUND_0 -> {
                    Text(
                        text = "${state.round0Clicks}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                    Text(
                        text = "${state.clearancesEarned}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                FirewallLanesPhase.LEVEL_1,
                FirewallLanesPhase.LEVEL_2,
                FirewallLanesPhase.LEVEL_3 -> {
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
                                append("${state.clearancesEarned}")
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
            title = "Firewall Lanes",
            topOffset = metrics.titleTop,
            height = metrics.titleHeight,
            highlighted = state.phase == FirewallLanesPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance
        )

        // 3. MIDDLE FIREWALL ARENA
        // Starts at alpha = 0.0 in ROUND_0 and fades in 1% per click (round0Clicks / 100f) to 1.0!
        val pulseStrength = borderPulseAlpha.value
        val frameBorderColor = when {
            pulseStrength > 0.05f -> UnverifiedPalette.Alabaster.copy(alpha = (0.45f + 0.55f * pulseStrength).coerceIn(0f, 1f))
            state.awaitingAdvance -> UnverifiedPalette.BrassBright
            else -> UnverifiedPalette.Hairline
        }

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
                    width = if (pulseStrength > 0.05f || state.awaitingAdvance) 2.2.dp else 1.5.dp,
                    color = frameBorderColor,
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Horizontal Firewall Lanes Canvas (3 lanes L1-L2, expanding cleanly to 4 lanes L3/Endless)
                val laneCount = state.laneCount
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.72f))
                ) {
                    val laneH = size.height / laneCount.toFloat()

                    // Crisp horizontal lane divider guide lines
                    for (i in 1 until laneCount) {
                        val y = i * laneH
                        drawLine(
                            color = UnverifiedPalette.Hairline.copy(alpha = 0.65f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }

                    // Subtle sweeper shift line at 45% width during Level 3 / Endless
                    if (laneCount == 4) {
                        val shiftX = size.width * FirewallLanesEngine.SWEEPER_SHIFT_X
                        drawLine(
                            color = UnverifiedPalette.Hairline.copy(alpha = 0.30f),
                            start = Offset(shiftX, 4.dp.toPx()),
                            end = Offset(shiftX, size.height - 4.dp.toPx()),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Subtle anchor line at Human Signal column (82% width)
                    val playerX = size.width * FirewallLanesEngine.PLAYER_X
                    drawLine(
                        color = UnverifiedPalette.Alabaster.copy(alpha = 0.14f),
                        start = Offset(playerX, 4.dp.toPx()),
                        end = Offset(playerX, size.height - 4.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )

                    // Scrolling Red Obstacle Blocks (single, double-stacked, triple-stacked, and shifting sweepers)
                    val blockHalfW = (size.width * FirewallLanesEngine.OBSTACLE_HALF_W).coerceAtLeast(9.dp.toPx())
                    val blockPadV = (laneH * 0.14f).coerceAtLeast(3.dp.toPx())
                    val blockRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                    for (col in runtime.obstacles) {
                        val cx = col.x * size.width
                        val left = cx - blockHalfW
                        val blockW = blockHalfW * 2f

                        for (lane in col.lanes) {
                            if (lane !in 0 until laneCount) continue
                            val top = lane * laneH + blockPadV
                            val h = (laneH - blockPadV * 2f).coerceAtLeast(8f)

                            drawRoundRect(
                                color = UnverifiedPalette.CrimsonAlert,
                                topLeft = Offset(left, top),
                                size = Size(blockW, h),
                                cornerRadius = blockRadius
                            )

                            if (col.isSweeper) {
                                // Crisp bright rim + bold white ▲ or ▼ chevron stamped inside every sweeper block
                                drawRoundRect(
                                    color = UnverifiedPalette.Alabaster.copy(alpha = if (col.shifted) 0.45f else 0.92f),
                                    topLeft = Offset(left, top),
                                    size = Size(blockW, h),
                                    cornerRadius = blockRadius,
                                    style = Stroke(width = 1.8.dp.toPx())
                                )

                                val cy = top + h / 2f
                                val chevW = minOf(blockW * 0.42f, 9.dp.toPx())
                                val chevH = minOf(h * 0.34f, 7.dp.toPx())
                                val chevPath = Path().apply {
                                    if (col.shiftDelta < 0) {
                                        // Upward ▲ chevron
                                        moveTo(cx, cy - chevH * 0.65f)
                                        lineTo(cx - chevW, cy + chevH * 0.55f)
                                        lineTo(cx + chevW, cy + chevH * 0.55f)
                                        close()
                                    } else {
                                        // Downward ▼ chevron
                                        moveTo(cx, cy + chevH * 0.65f)
                                        lineTo(cx - chevW, cy - chevH * 0.55f)
                                        lineTo(cx + chevW, cy - chevH * 0.55f)
                                        close()
                                    }
                                }
                                drawPath(
                                    path = chevPath,
                                    color = UnverifiedPalette.Alabaster.copy(alpha = if (col.shifted) 0.45f else 1f)
                                )
                            }
                        }
                    }

                    // White Human Signal marker anchored at 82% arena width, snapping cleanly between lane centers
                    if (!state.awaitingAdvance) {
                        val safeLane = runtime.playerLane.coerceIn(0, laneCount - 1)
                        val py = safeLane * laneH + laneH / 2f
                        val markerR = minOf(laneH * 0.31f, 12.dp.toPx())

                        // Subtle ready halo while waiting for first tap so player sees safe-start state clearly
                        if (runtime.awaitingFirstTap && state.phase != FirewallLanesPhase.ROUND_0) {
                            drawCircle(
                                color = UnverifiedPalette.Alabaster.copy(alpha = 0.25f),
                                radius = markerR * 1.55f,
                                center = Offset(playerX, py),
                                style = Stroke(width = 1.8.dp.toPx())
                            )
                        }

                        drawCircle(
                            color = UnverifiedPalette.Alabaster,
                            radius = markerR,
                            center = Offset(playerX, py)
                        )
                        drawCircle(
                            color = UnverifiedPalette.DeepCharcoal,
                            radius = markerR * 0.32f,
                            center = Offset(playerX, py)
                        )
                    }
                }

                // Thin Segmented Pass Progress Bar directly beneath the lanes (0/5, 0/7, or 0/9)
                val passLength = state.passLength
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    for (seg in 0 until passLength) {
                        val filled = seg < runtime.passProgress || state.awaitingAdvance
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    when {
                                        state.awaitingAdvance -> UnverifiedPalette.BrassBright
                                        filled -> UnverifiedPalette.Alabaster
                                        else -> UnverifiedPalette.CanvasCharcoal
                                    }
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = if (filled) Color.Transparent else UnverifiedPalette.Hairline.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(4.dp)
                                )
                        )
                    }
                }
            }

            // Brief, non-blocking Red X Flash Overlay inside the Firewall Arena
            if (redXAlpha.value > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = redXAlpha.value }
                        .background(UnverifiedPalette.CrimsonAlert.copy(alpha = 0.16f)),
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

        // 4. LOWER ERGONOMIC CONTROL ZONE (Exact same heights & vertical stack as Mini Games 1 & 2!)
        // 4A. ROUND 0 BUTTON SLOT — EXACT SAME POSITION, SIZE & FEEL AS MAIN GAME & MINI GAMES 1–2!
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

        // 4B. VERTICAL CONTROL STACK: UP (top) -> DOWN (directly underneath UP), exact Mini Game 1 heights!
        val actionButtonHeight = metrics.actionButtonHeight
        val upTop = metrics.upperRowTop
        val downTop = metrics.lowerRowTop
        val advanceTop = metrics.advanceTop

        // Button 1: UP (top of vertical stack; instant zero-delay pointer-down lane snap!)
        Box(
            modifier = Modifier
                .offset(y = upTop)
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
                        Modifier.pointerInput(levelTierKey, state.areActionButtonsEnabled) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                if (latestState.areActionButtonsEnabled && !latestOverlayPaused) {
                                    runtime = FirewallLanesEngine.stepPlayerLane(runtime, latestState.phase, delta = -1)
                                    onLaneMoveTap()
                                }
                                waitForUpOrCancellation()
                            }
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "▲   UP",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = UnverifiedPalette.Alabaster
            )
        }

        // Button 2: DOWN (directly underneath UP; instant zero-delay pointer-down lane snap!)
        Box(
            modifier = Modifier
                .offset(y = downTop)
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
                        Modifier.pointerInput(levelTierKey, state.areActionButtonsEnabled) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                if (latestState.areActionButtonsEnabled && !latestOverlayPaused) {
                                    runtime = FirewallLanesEngine.stepPlayerLane(runtime, latestState.phase, delta = +1)
                                    onLaneMoveTap()
                                }
                                waitForUpOrCancellation()
                            }
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "▼   DOWN",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = UnverifiedPalette.Alabaster
            )
        }

        // 4C. BUTTON 3 (ADVANCE / NEW LEVEL) FIXED SLOT DIRECTLY BENEATH DOWN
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
