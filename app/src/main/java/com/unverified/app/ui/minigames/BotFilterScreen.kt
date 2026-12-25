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
import com.unverified.app.minigames.BotFilterEngine
import com.unverified.app.minigames.BotFilterPhase
import com.unverified.app.minigames.BotFilterState
import com.unverified.app.minigames.BotFilterStepEvent
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val VerifiedGreen = Color(0xFF4CAF6A)

/**
 * Dedicated one-way linear UI for Mini Game 6 (Bot Filter).
 * - Zero top text: replaced by the familiar main-game-style counter.
 * - Zero level switcher tabs, safe start on first QUEUE tap, auto-pause on overlays/background.
 * - QUEUE (top), VERIFY (bottom), and ADVANCE stacked vertically at Mini Game 1's exact button heights.
 */
@Composable
fun BotFilterScreen(
    state: BotFilterState,
    isOverlayPaused: Boolean,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onCardQueued: () -> Unit,
    onRingStripped: () -> Unit,
    onHumanVerified: () -> Unit,
    onBatchCompleted: () -> Unit,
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

    val levelTierKey = when (state.phase) {
        BotFilterPhase.ROUND_0 -> 0
        BotFilterPhase.LEVEL_1 -> 1
        BotFilterPhase.LEVEL_2 -> 2
        BotFilterPhase.LEVEL_3, BotFilterPhase.COMPLETED_ENDLESS_LEVEL_3 -> 3
    }

    var runtime by remember(levelTierKey) {
        mutableStateOf(BotFilterEngine.initialRuntime(state.phase))
    }

    LaunchedEffect(state.awaitingAdvance) {
        if (state.awaitingAdvance) {
            runtime = BotFilterEngine.initialRuntime(state.phase)
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestOverlayPaused by rememberUpdatedState(isOverlayPaused)
    val latestOnMistakeRedX by rememberUpdatedState(onMistakeRedX)

    val redXAlpha = rememberRedXFlashAnimatable(redXFlashNonce)

    var batchPulseNonce by remember { mutableLongStateOf(0L) }
    val borderPulseAlpha = remember { Animatable(0f) }
    LaunchedEffect(batchPulseNonce) {
        if (batchPulseNonce > 0L) {
            borderPulseAlpha.snapTo(1f)
            borderPulseAlpha.animateTo(0f, tween(280))
        }
    }

    var gateFlashNonce by remember { mutableLongStateOf(0L) }
    val gateFlashAlpha = remember { Animatable(0f) }
    LaunchedEffect(gateFlashNonce) {
        if (gateFlashNonce > 0L) {
            gateFlashAlpha.snapTo(1f)
            gateFlashAlpha.animateTo(0f, tween(150))
        }
    }

    val simulationActive = state.areActionButtonsEnabled &&
        !isOverlayPaused &&
        isAppResumed &&
        runtime.streamStarted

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

                val res = BotFilterEngine.tick(runtime, curState.phase, dtSec)
                runtime = res.runtime
                for (ev in res.events) {
                    if (ev == BotFilterStepEvent.RED_X_MISTAKE) {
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
                state.phase == BotFilterPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance ->
                    UnverifiedPalette.BrassBright
                else -> UnverifiedPalette.Alabaster
            }
            when (state.phase) {
                BotFilterPhase.ROUND_0 -> {
                    Text(
                        text = "${state.round0Clicks}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                BotFilterPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                    Text(
                        text = "${state.batchesAudited}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                BotFilterPhase.LEVEL_1,
                BotFilterPhase.LEVEL_2,
                BotFilterPhase.LEVEL_3 -> {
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
                                append("${state.batchesAudited}")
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
            title = "Bot Filter",
            topOffset = metrics.titleTop,
            height = metrics.titleHeight,
            highlighted = state.phase == BotFilterPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance
        )

        // 3. MIDDLE NETWORK TERMINAL ARENA (Profile Queue Track + Verify Gate + Segmented Batch Bar)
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
                val cfg = BotFilterEngine.configFor(state.phase)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.72f))
                ) {
                    val trackY = size.height * 0.50f
                    val gateCenterX = size.width * BotFilterEngine.GATE_CENTER_X
                    val gateW = size.width * cfg.gateWidthFraction
                    val gateLeft = gateCenterX - gateW / 2f

                    // Conveyor track horizontal rail
                    drawLine(
                        color = UnverifiedPalette.Hairline.copy(alpha = 0.65f),
                        start = Offset(0f, trackY),
                        end = Offset(size.width, trackY),
                        strokeWidth = 2.dp.toPx()
                    )

                    // Highlighted Vertical Verify Gate Reticle centered at 65% track width
                    val flash = gateFlashAlpha.value
                    drawRoundRect(
                        color = UnverifiedPalette.Alabaster.copy(alpha = 0.08f + 0.22f * flash),
                        topLeft = Offset(gateLeft, 8.dp.toPx()),
                        size = Size(gateW, size.height - 16.dp.toPx()),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )
                    drawRoundRect(
                        color = if (flash > 0.1f) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster.copy(alpha = 0.72f),
                        topLeft = Offset(gateLeft, 8.dp.toPx()),
                        size = Size(gateW, size.height - 16.dp.toPx()),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                        style = Stroke(width = if (flash > 0.1f) 2.5.dp.toPx() else 1.8.dp.toPx())
                    )

                    // Sliding Profile Cards
                    for (card in runtime.activeCards) {
                        val cx = card.x * size.width
                        val baseR = 14.dp.toPx()
                        if (card.isBot) {
                            // Angular Red Bot Profile marked with bold X
                            val hex = Path().apply {
                                moveTo(cx, trackY - baseR * 1.15f)
                                lineTo(cx + baseR * 1.05f, trackY - baseR * 0.45f)
                                lineTo(cx + baseR * 1.05f, trackY + baseR * 0.45f)
                                lineTo(cx, trackY + baseR * 1.15f)
                                lineTo(cx - baseR * 1.05f, trackY + baseR * 0.45f)
                                lineTo(cx - baseR * 1.05f, trackY - baseR * 0.45f)
                                close()
                            }
                            drawPath(hex, color = UnverifiedPalette.CrimsonAlert.copy(alpha = 0.26f))
                            drawPath(hex, color = UnverifiedPalette.CrimsonAlert, style = Stroke(width = 2.2.dp.toPx(), join = StrokeJoin.Miter))
                            val xr = baseR * 0.42f
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(cx - xr, trackY - xr), Offset(cx + xr, trackY + xr), 2.5.dp.toPx(), StrokeCap.Round)
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(cx + xr, trackY - xr), Offset(cx - xr, trackY + xr), 2.5.dp.toPx(), StrokeCap.Round)
                        } else {
                            // White Minimalist Human Profile Badge encircled by 1, 2, or 3 verification rings
                            val accent = if (card.verified) VerifiedGreen else UnverifiedPalette.Alabaster
                            val ringsToDraw = if (card.verified) 1 else card.remainingRings.coerceIn(1, 3)

                            for (rIdx in 1..ringsToDraw) {
                                val ringR = baseR + (rIdx - 1) * 6.5.dp.toPx()
                                drawCircle(
                                    color = accent.copy(alpha = if (rIdx == 1) 0.92f else 0.72f),
                                    radius = ringR,
                                    center = Offset(cx, trackY),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }

                            // Inner human head + shoulders icon
                            drawCircle(
                                color = accent.copy(alpha = 0.14f),
                                radius = baseR - 2.dp.toPx(),
                                center = Offset(cx, trackY)
                            )
                            drawCircle(
                                color = accent,
                                radius = 4.2.dp.toPx(),
                                center = Offset(cx, trackY - 3.6.dp.toPx())
                            )
                            val shoulders = Path().apply {
                                moveTo(cx - 7.dp.toPx(), trackY + 7.2.dp.toPx())
                                quadraticTo(cx, trackY + 0.5.dp.toPx(), cx + 7.dp.toPx(), trackY + 7.2.dp.toPx())
                            }
                            drawPath(
                                shoulders,
                                color = accent,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                // Thin Segmented Batch Progress Bar directly beneath track (10, 12, or 15 notches)
                val requiredHumans = state.requiredHumansPerBatch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    for (seg in 0 until requiredHumans) {
                        val filled = seg < runtime.batchProgress || state.awaitingAdvance
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when {
                                        state.awaitingAdvance -> UnverifiedPalette.BrassBright
                                        filled -> VerifiedGreen
                                        else -> UnverifiedPalette.CanvasCharcoal
                                    }
                                )
                                .border(
                                    width = 0.7.dp,
                                    color = if (filled) Color.Transparent else UnverifiedPalette.Hairline.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(3.dp)
                                )
                        )
                    }
                }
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

        // 4B. VERTICAL CONTROL STACK: QUEUE (top) -> VERIFY (bottom, thumb sweet spot), exact Mini Game 1 heights!
        val actionButtonHeight = metrics.actionButtonHeight
        val queueTop = metrics.upperRowTop
        val verifyTop = metrics.lowerRowTop
        val advanceTop = metrics.advanceTop

        // Button 1: QUEUE (top of vertical stack)
        Box(
            modifier = Modifier
                .offset(y = queueTop)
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
                                    val res = BotFilterEngine.tapQueue(runtime, latestState.phase)
                                    runtime = res.runtime
                                    if (res.events.contains(BotFilterStepEvent.CARD_QUEUED)) {
                                        onCardQueued()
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
                text = "QUEUE",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = UnverifiedPalette.Alabaster
            )
        }

        // Button 2: VERIFY (directly underneath QUEUE — primary thumb slot for rapid double/triple hits!)
        Box(
            modifier = Modifier
                .offset(y = verifyTop)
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
                                    gateFlashNonce++
                                    val res = BotFilterEngine.tapVerify(runtime, latestState.phase)
                                    runtime = res.runtime
                                    for (ev in res.events) {
                                        when (ev) {
                                            BotFilterStepEvent.RING_STRIPPED -> onRingStripped()
                                            BotFilterStepEvent.HUMAN_VERIFIED -> onHumanVerified()
                                            BotFilterStepEvent.BATCH_COMPLETED -> {
                                                batchPulseNonce++
                                                onBatchCompleted()
                                            }
                                            BotFilterStepEvent.RED_X_MISTAKE -> latestOnMistakeRedX()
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
                text = "VERIFY",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = if (state.areActionButtonsEnabled) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster
            )
        }

        // 4C. BUTTON 3 (ADVANCE / NEW LEVEL) DIRECTLY BENEATH VERIFY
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
