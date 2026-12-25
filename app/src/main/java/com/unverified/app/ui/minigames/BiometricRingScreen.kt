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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.unverified.app.minigames.BiometricRingEngine
import com.unverified.app.minigames.BiometricRingPhase
import com.unverified.app.minigames.BiometricRingState
import com.unverified.app.minigames.BiometricStepEvent
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dedicated one-way 5-level linear UI for Mini Game 14 (Biometric Ring).
 * - Zero top text: replaced by the familiar main-game-style counter.
 * - Zero level switcher tabs, safe start (dot stationary at 12 o'clock until first tap), auto-pause on overlays/background.
 * - FLIP (top), SYNC (bottom), and ADVANCE stacked vertically at Mini Game 1's exact button heights.
 */
@Composable
fun BiometricRingScreen(
    state: BiometricRingState,
    isOverlayPaused: Boolean,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onFlipTap: () -> Unit,
    onDoubleRingStripped: () -> Unit,
    onNodeCaptured: () -> Unit,
    onScanCompleted: () -> Unit,
    onMistakeRedX: () -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val round0ButtonScale = remember { Animatable(1f) }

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

    // Tier key keeps LEVEL_5 -> COMPLETED_ENDLESS_LEVEL_5 continuous with zero halt!
    val levelTierKey = when (state.phase) {
        BiometricRingPhase.ROUND_0 -> 0
        BiometricRingPhase.LEVEL_1 -> 1
        BiometricRingPhase.LEVEL_2 -> 2
        BiometricRingPhase.LEVEL_3 -> 3
        BiometricRingPhase.LEVEL_4 -> 4
        BiometricRingPhase.LEVEL_5, BiometricRingPhase.COMPLETED_ENDLESS_LEVEL_5 -> 5
    }

    var runtime by remember(levelTierKey) {
        mutableStateOf(BiometricRingEngine.initialRuntime(state.phase))
    }

    LaunchedEffect(state.awaitingAdvance) {
        if (state.awaitingAdvance) {
            runtime = BiometricRingEngine.initialRuntime(state.phase)
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestOverlayPaused by rememberUpdatedState(isOverlayPaused)
    val latestOnMistakeRedX by rememberUpdatedState(onMistakeRedX)

    val redXAlpha = rememberRedXFlashAnimatable(redXFlashNonce)

    var irisPulseNonce by remember { mutableLongStateOf(0L) }
    val irisPulseAlpha = remember { Animatable(0f) }
    LaunchedEffect(irisPulseNonce) {
        if (irisPulseNonce > 0L) {
            irisPulseAlpha.snapTo(1f)
            irisPulseAlpha.animateTo(0f, tween(300))
        }
    }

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

                val res = BiometricRingEngine.tick(runtime, curState.phase, dtSec)
                runtime = res.runtime
                for (ev in res.events) {
                    if (ev == BiometricStepEvent.RED_X_MISTAKE) {
                        latestOnMistakeRedX()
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

        // 1. UPPER-LEFT FIXED STACK: Dialogue Log + Back button directly underneath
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
                state.phase == BiometricRingPhase.COMPLETED_ENDLESS_LEVEL_5 || state.awaitingAdvance ->
                    UnverifiedPalette.BrassBright
                else -> UnverifiedPalette.Alabaster
            }
            when (state.phase) {
                BiometricRingPhase.ROUND_0 -> {
                    Text(
                        text = "${state.round0Clicks}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                BiometricRingPhase.COMPLETED_ENDLESS_LEVEL_5 -> {
                    Text(
                        text = "${state.scansVerified}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                BiometricRingPhase.LEVEL_1,
                BiometricRingPhase.LEVEL_2,
                BiometricRingPhase.LEVEL_3,
                BiometricRingPhase.LEVEL_4,
                BiometricRingPhase.LEVEL_5 -> {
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
                                append("${state.scansVerified}")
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
            title = "Biometric Ring",
            topOffset = metrics.titleTop,
            height = metrics.titleHeight,
            highlighted = state.phase == BiometricRingPhase.COMPLETED_ENDLESS_LEVEL_5 || state.awaitingAdvance
        )

        // 3. MIDDLE BIOMETRIC SCANNER FRAME (Circular Calibration Track + Iris Progress + Nodes + Firewall Arc)
        val pulseStrength = irisPulseAlpha.value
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
                ),
            contentAlignment = Alignment.Center
        ) {
            val totalCheckpoints = state.checkpointsPerScan.coerceAtLeast(1)

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val ringR = (minOf(size.width, size.height) * 0.42f).coerceAtLeast(48.dp.toPx())
                val ringTopLeft = Offset(cx - ringR, cy - ringR)
                val ringSize = Size(ringR * 2f, ringR * 2f)

                // A. Minimalist Concentric Iris Progress Indicator inside center of ring
                val irisR = ringR * 0.54f
                val irisTopLeft = Offset(cx - irisR, cy - irisR)
                val irisSize = Size(irisR * 2f, irisR * 2f)
                val cpFrac = if (state.awaitingAdvance) 1f else (runtime.checkpoints.toFloat() / totalCheckpoints.toFloat()).coerceIn(0f, 1f)

                drawCircle(
                    color = UnverifiedPalette.Alabaster.copy(alpha = 0.06f + 0.35f * pulseStrength),
                    radius = irisR,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = UnverifiedPalette.Hairline.copy(alpha = 0.55f),
                    radius = irisR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 4.dp.toPx())
                )
                if (cpFrac > 0.001f) {
                    drawArc(
                        color = if (state.awaitingAdvance) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster,
                        startAngle = -90f,
                        sweepAngle = 360f * cpFrac,
                        useCenter = false,
                        topLeft = irisTopLeft,
                        size = irisSize,
                        style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // B. Main Circular Calibration Track
                drawCircle(
                    color = UnverifiedPalette.Hairline.copy(alpha = 0.72f),
                    radius = ringR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.dp.toPx())
                )

                // C. Active White Sync Node Arcs + Attached Red 14° Spoof Shields
                if (!state.awaitingAdvance) {
                    for (node in runtime.nodes) {
                        // Canvas 0° is 3 o'clock; engine 0° is 12 o'clock (-90° shift)
                        val startCanvasDeg = (node.centerDeg - node.widthDeg / 2f) - 90f
                        drawArc(
                            color = UnverifiedPalette.Alabaster,
                            startAngle = startCanvasDeg,
                            sweepAngle = node.widthDeg,
                            useCenter = false,
                            topLeft = ringTopLeft,
                            size = ringSize,
                            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Butt)
                        )

                        // Level 5 Double Ring 2FA Node -> concentric outer white arc
                        if (node.isDoubleRing2FA) {
                            val outerR = ringR + 10.dp.toPx()
                            drawArc(
                                color = UnverifiedPalette.Alabaster.copy(alpha = 0.92f),
                                startAngle = startCanvasDeg,
                                sweepAngle = node.widthDeg,
                                useCenter = false,
                                topLeft = Offset(cx - outerR, cy - outerR),
                                size = Size(outerR * 2f, outerR * 2f),
                                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }

                        // Attached 14° Red Spoof Shield wedge directly on the guarded flank
                        val shieldCenter = BiometricRingEngine.spoofShieldCenterDeg(node)
                        if (shieldCenter != null) {
                            val shieldStartCanvas = (shieldCenter - BiometricRingEngine.SPOOF_SHIELD_WIDTH_DEG / 2f) - 90f
                            drawArc(
                                color = UnverifiedPalette.CrimsonAlert,
                                startAngle = shieldStartCanvas,
                                sweepAngle = BiometricRingEngine.SPOOF_SHIELD_WIDTH_DEG,
                                useCenter = false,
                                topLeft = ringTopLeft,
                                size = ringSize,
                                style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Butt)
                            )
                        }
                    }

                    // D. Patrolling 20° Red Firewall Arc (Levels 4 & 5)
                    val fwCenter = runtime.firewallCenterDeg
                    if (fwCenter != null) {
                        val fwStartCanvas = (fwCenter - BiometricRingEngine.FIREWALL_ARC_WIDTH_DEG / 2f) - 90f
                        drawArc(
                            color = UnverifiedPalette.CrimsonAlert,
                            startAngle = fwStartCanvas,
                            sweepAngle = BiometricRingEngine.FIREWALL_ARC_WIDTH_DEG,
                            useCenter = false,
                            topLeft = ringTopLeft,
                            size = ringSize,
                            style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // E. Glowing White Human Pulse Dot
                    val dotRad = (runtime.dotAngleDeg - 90f) * PI / 180.0
                    val dotPos = Offset(
                        x = cx + (ringR * cos(dotRad)).toFloat(),
                        y = cy + (ringR * sin(dotRad)).toFloat()
                    )
                    drawCircle(
                        color = UnverifiedPalette.Alabaster.copy(alpha = if (runtime.awaitingFirstTap) 0.32f else 0.22f),
                        radius = 12.dp.toPx(),
                        center = dotPos
                    )
                    drawCircle(
                        color = UnverifiedPalette.Alabaster,
                        radius = 6.5.dp.toPx(),
                        center = dotPos
                    )
                    drawCircle(
                        color = UnverifiedPalette.DeepCharcoal,
                        radius = 2.2.dp.toPx(),
                        center = dotPos
                    )
                }
            }

            // Compact checkpoint readout centered cleanly inside the minimalist iris ring
            if (!state.awaitingAdvance && state.phase != BiometricRingPhase.ROUND_0) {
                Text(
                    text = "${runtime.checkpoints} / $totalCheckpoints",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = UnverifiedPalette.AlabasterMuted
                )
            }

            // Brief non-blocking Red X Flash Overlay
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

        // 4. LOWER ERGONOMIC CONTROL ZONE (Exact Mini Game 1 heights & vertical stack!)
        // 4A. ROUND 0 BUTTON SLOT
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
                                if (up != null) onTapRound0()
                            }
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val buttonR = size.minDimension * 0.385f
                drawCircle(color = UnverifiedPalette.Alabaster, radius = buttonR, center = center)
            }
        }

        // 4B. VERTICAL CONTROL STACK: FLIP (top) -> SYNC (bottom, thumb sweet spot), exact Mini Game 1 heights!
        val actionButtonHeight = metrics.actionButtonHeight
        val flipTop = metrics.upperRowTop
        val syncTop = metrics.lowerRowTop
        val advanceTop = metrics.advanceTop

        // Button 2: FLIP (top of vertical stack)
        Box(
            modifier = Modifier
                .offset(y = flipTop)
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
                                    val res = BiometricRingEngine.tapFlip(runtime)
                                    runtime = res.runtime
                                    onFlipTap()
                                }
                                waitForUpOrCancellation()
                            }
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "FLIP",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = UnverifiedPalette.Alabaster
            )
        }

        // Button 1: SYNC (directly underneath FLIP — primary thumb slot)
        Box(
            modifier = Modifier
                .offset(y = syncTop)
                .fillMaxWidth()
                .height(actionButtonHeight)
                .padding(start = 36.dp, end = 60.dp)
                .alpha(state.actionButtonsAlpha)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (state.areActionButtonsEnabled) UnverifiedPalette.Brass.copy(alpha = 0.18f)
                    else UnverifiedPalette.SurfaceElevated
                )
                .border(
                    width = 1.5.dp,
                    color = if (state.areActionButtonsEnabled) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline,
                    shape = RoundedCornerShape(14.dp)
                )
                .then(
                    if (state.areActionButtonsEnabled) {
                        Modifier.pointerInput(levelTierKey, state.areActionButtonsEnabled) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                if (latestState.areActionButtonsEnabled && !latestOverlayPaused) {
                                    val res = BiometricRingEngine.tapSync(runtime, latestState.phase)
                                    runtime = res.runtime
                                    for (ev in res.events) {
                                        when (ev) {
                                            BiometricStepEvent.DOUBLE_RING_STRIPPED -> onDoubleRingStripped()
                                            BiometricStepEvent.NODE_CAPTURED -> onNodeCaptured()
                                            BiometricStepEvent.SCAN_COMPLETED -> {
                                                irisPulseNonce++
                                                onScanCompleted()
                                            }
                                            BiometricStepEvent.RED_X_MISTAKE -> latestOnMistakeRedX()
                                            else -> {}
                                        }
                                    }
                                }
                                waitForUpOrCancellation()
                            }
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "SYNC",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = if (state.areActionButtonsEnabled) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster
            )
        }

        // 4C. BUTTON 3 (ADVANCE: LEVEL 2 / LEVEL 3 / LEVEL 4 / LEVEL 5) DIRECTLY BENEATH SYNC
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
