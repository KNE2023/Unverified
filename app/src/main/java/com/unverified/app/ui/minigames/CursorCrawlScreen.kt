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
import com.unverified.app.minigames.CursorCrawlEngine
import com.unverified.app.minigames.CursorCrawlPhase
import com.unverified.app.minigames.CursorCrawlState
import com.unverified.app.minigames.CursorCrawlStepEvent
import com.unverified.app.minigames.CursorHoldMode
import com.unverified.app.minigames.EyeApertureState
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DormantGreen = Color(0xFF4CAF6A)
private val WarningYellow = Color(0xFFE5BE4B)

/**
 * Dedicated one-way linear UI for Mini Game 4 (Cursor Crawl).
 * - Zero top text: replaced by the familiar main-game-style counter.
 * - Zero level switcher tabs, safe start on entry, auto-pause on overlays/background.
 * - HOLD (top), MOVE (bottom), and ADVANCE stacked vertically at Mini Game 1's exact button heights.
 */
@Composable
fun CursorCrawlScreen(
    state: CursorCrawlState,
    isOverlayPaused: Boolean,
    redXFlashNonce: Long,
    onTapRound0: () -> Unit,
    onMoveTick: () -> Unit,
    onHoldTap: (locked: Boolean) -> Unit,
    onCheckPassed: () -> Unit,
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
        CursorCrawlPhase.ROUND_0 -> 0
        CursorCrawlPhase.LEVEL_1 -> 1
        CursorCrawlPhase.LEVEL_2 -> 2
        CursorCrawlPhase.LEVEL_3, CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3 -> 3
    }

    var runtime by remember(levelTierKey) {
        mutableStateOf(CursorCrawlEngine.initialRuntime(state.phase))
    }

    LaunchedEffect(state.awaitingAdvance) {
        if (state.awaitingAdvance) {
            runtime = CursorCrawlEngine.initialRuntime(state.phase)
        }
    }

    val latestState by rememberUpdatedState(state)
    val latestOverlayPaused by rememberUpdatedState(isOverlayPaused)
    val latestOnCheckPassed by rememberUpdatedState(onCheckPassed)
    val latestOnMistakeRedX by rememberUpdatedState(onMistakeRedX)

    val redXAlpha = rememberRedXFlashAnimatable(redXFlashNonce)

    // Brief white checkmark pulse when a checkbox completes
    var checkStampNonce by remember { mutableLongStateOf(0L) }
    val checkStampAlpha = remember { Animatable(0f) }
    LaunchedEffect(checkStampNonce) {
        if (checkStampNonce > 0L) {
            checkStampAlpha.snapTo(1f)
            delay(120L)
            checkStampAlpha.animateTo(0f, tween(220))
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

                val res = CursorCrawlEngine.tick(runtime, curState.phase, dtSec)
                runtime = res.runtime
                for (ev in res.events) {
                    if (ev == CursorCrawlStepEvent.RED_X_MISTAKE) {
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
                state.phase == CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance ->
                    UnverifiedPalette.BrassBright
                else -> UnverifiedPalette.Alabaster
            }
            when (state.phase) {
                CursorCrawlPhase.ROUND_0 -> {
                    Text(
                        text = "${state.round0Clicks}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3 -> {
                    Text(
                        text = "${state.checksPassed}",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                CursorCrawlPhase.LEVEL_1,
                CursorCrawlPhase.LEVEL_2,
                CursorCrawlPhase.LEVEL_3 -> {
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
                                append("${state.checksPassed}")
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
            title = "Cursor Crawl",
            topOffset = metrics.titleTop,
            height = metrics.titleHeight,
            highlighted = state.phase == CursorCrawlPhase.COMPLETED_ENDLESS_LEVEL_3 || state.awaitingAdvance
        )

        // 3. MIDDLE SECURITY CONSOLE ARENA (Overhead Anti-Bot Eye + Verification Track + [ ] Checkbox)
        val eyeRedActive = runtime.eyeState == EyeApertureState.RED && !state.awaitingAdvance
        val frameBorderColor = when {
            checkStampAlpha.value > 0.1f -> UnverifiedPalette.Alabaster
            eyeRedActive && runtime.cursorMode == CursorHoldMode.ACTIVE -> UnverifiedPalette.CrimsonAlert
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
                    width = if (eyeRedActive || state.awaitingAdvance || checkStampAlpha.value > 0.1f) 2.dp else 1.5.dp,
                    color = frameBorderColor,
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                // A. Overhead Minimalist Anti-Bot Eye Aperture
                val eyeCenter = Offset(size.width * 0.5f, size.height * 0.31f)
                val eyeBaseR = minOf(size.width * 0.12f, size.height * 0.17f).coerceIn(18.dp.toPx(), 28.dp.toPx())
                val eyeColor = when (runtime.eyeState) {
                    EyeApertureState.GREEN -> DormantGreen
                    EyeApertureState.YELLOW -> WarningYellow
                    EyeApertureState.RED -> UnverifiedPalette.CrimsonAlert
                }

                // Concentric red scanner rings (1, 2, or 3) when Eye is Red
                if (runtime.eyeState == EyeApertureState.RED && !state.awaitingAdvance) {
                    val totalRings = runtime.redRingsRequired.coerceIn(1, 3)
                    for (rIdx in 1..totalRings) {
                        val ringR = eyeBaseR + rIdx * 9.dp.toPx()
                        val satisfied = runtime.cursorMode == CursorHoldMode.HELD || rIdx <= runtime.redHoldsDone
                        drawCircle(
                            color = if (satisfied) UnverifiedPalette.Alabaster.copy(alpha = 0.7f) else UnverifiedPalette.CrimsonAlert,
                            radius = ringR,
                            center = eyeCenter,
                            style = Stroke(width = if (satisfied) 2.dp.toPx() else 3.2.dp.toPx())
                        )
                    }

                    // Draining reaction window arc around outermost ring whenever cursor is still ACTIVE
                    val reactFrac = runtime.reactionFraction
                    if (reactFrac > 0.01f) {
                        val reactR = eyeBaseR + (totalRings + 1) * 9.dp.toPx()
                        drawArc(
                            color = UnverifiedPalette.Alabaster,
                            startAngle = -90f,
                            sweepAngle = 360f * reactFrac,
                            useCenter = false,
                            topLeft = Offset(eyeCenter.x - reactR, eyeCenter.y - reactR),
                            size = Size(reactR * 2f, reactR * 2f),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Eye almond/aperture silhouette (narrows vertically during Yellow!)
                val eyeHalfW = eyeBaseR * 1.45f
                val eyeHalfH = when (runtime.eyeState) {
                    EyeApertureState.GREEN -> eyeBaseR * 0.85f
                    EyeApertureState.YELLOW -> eyeBaseR * 0.44f
                    EyeApertureState.RED -> eyeBaseR * 0.92f
                }
                val eyePath = Path().apply {
                    moveTo(eyeCenter.x - eyeHalfW, eyeCenter.y)
                    quadraticTo(eyeCenter.x, eyeCenter.y - eyeHalfH * 1.6f, eyeCenter.x + eyeHalfW, eyeCenter.y)
                    quadraticTo(eyeCenter.x, eyeCenter.y + eyeHalfH * 1.6f, eyeCenter.x - eyeHalfW, eyeCenter.y)
                    close()
                }
                drawPath(eyePath, color = eyeColor.copy(alpha = 0.18f))
                drawPath(eyePath, color = eyeColor, style = Stroke(width = 2.4.dp.toPx(), join = StrokeJoin.Round))

                // Pupil
                val pupilR = when (runtime.eyeState) {
                    EyeApertureState.GREEN -> eyeBaseR * 0.34f
                    EyeApertureState.YELLOW -> eyeBaseR * 0.28f
                    EyeApertureState.RED -> eyeBaseR * 0.42f
                }
                drawCircle(color = eyeColor, radius = pupilR, center = eyeCenter)
                drawCircle(color = UnverifiedPalette.DeepCharcoal, radius = pupilR * 0.42f, center = eyeCenter)

                // B. Horizontal Verification Progress Track -> [ ] Checkbox on the right
                val trackY = size.height * 0.76f
                val startX = size.width * 0.08f
                val boxSize = 28.dp.toPx()
                val boxCenterX = size.width * 0.88f
                val trackEndX = boxCenterX - boxSize * 0.72f
                val totalTicks = state.totalTicks.coerceAtLeast(1)
                val progressFrac = if (state.awaitingAdvance) 1f else (runtime.currentTick.toFloat() / totalTicks.toFloat()).coerceIn(0f, 1f)
                val cursorX = startX + (trackEndX - startX) * progressFrac

                // Base rail & filled progress segment
                drawLine(
                    color = UnverifiedPalette.Hairline,
                    start = Offset(startX, trackY),
                    end = Offset(trackEndX, trackY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                if (progressFrac > 0.001f) {
                    drawLine(
                        color = if (state.awaitingAdvance) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster,
                        start = Offset(startX, trackY),
                        end = Offset(cursorX, trackY),
                        strokeWidth = 3.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Start node
                drawCircle(
                    color = UnverifiedPalette.AlabasterMuted,
                    radius = 4.dp.toPx(),
                    center = Offset(startX, trackY)
                )

                // Minimalist [ ] Checkbox on the right
                val boxTopLeft = Offset(boxCenterX - boxSize / 2f, trackY - boxSize / 2f)
                drawRoundRect(
                    color = if (state.awaitingAdvance || checkStampAlpha.value > 0.1f) {
                        UnverifiedPalette.Alabaster.copy(alpha = 0.18f)
                    } else {
                        UnverifiedPalette.CanvasCharcoal
                    },
                    topLeft = boxTopLeft,
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
                drawRoundRect(
                    color = if (state.awaitingAdvance || checkStampAlpha.value > 0.1f) {
                        UnverifiedPalette.BrassBright
                    } else {
                        UnverifiedPalette.Alabaster
                    },
                    topLeft = boxTopLeft,
                    size = Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )

                // Crisp white checkmark stamped inside [ ] when a check passes or level finishes
                if (state.awaitingAdvance || checkStampAlpha.value > 0.05f) {
                    val alpha = if (state.awaitingAdvance) 1f else checkStampAlpha.value
                    val checkPath = Path().apply {
                        moveTo(boxCenterX - boxSize * 0.26f, trackY + boxSize * 0.02f)
                        lineTo(boxCenterX - boxSize * 0.05f, trackY + boxSize * 0.24f)
                        lineTo(boxCenterX + boxSize * 0.30f, trackY - boxSize * 0.22f)
                    }
                    drawPath(
                        path = checkPath,
                        color = UnverifiedPalette.Alabaster.copy(alpha = alpha),
                        style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // C. Bright White Mouse Cursor gliding along the track (framed by white lock brackets when HELD)
                if (!state.awaitingAdvance) {
                    val pointerY = trackY - 12.dp.toPx()
                    val cursorPath = Path().apply {
                        moveTo(cursorX, pointerY - 10.dp.toPx())
                        lineTo(cursorX, pointerY + 8.dp.toPx())
                        lineTo(cursorX + 4.5.dp.toPx(), pointerY + 3.5.dp.toPx())
                        lineTo(cursorX + 10.5.dp.toPx(), pointerY + 4.5.dp.toPx())
                        close()
                    }
                    drawPath(cursorPath, color = UnverifiedPalette.Alabaster)
                    drawPath(
                        cursorPath,
                        color = UnverifiedPalette.DeepCharcoal,
                        style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
                    )

                    // Crisp white lock brackets [ ] around cursor while HELD still
                    if (runtime.cursorMode == CursorHoldMode.HELD) {
                        val bHalfW = 14.dp.toPx()
                        val bTop = pointerY - 14.dp.toPx()
                        val bBot = pointerY + 12.dp.toPx()
                        val tick = 5.dp.toPx()
                        val bSw = 2.dp.toPx()
                        val bc = UnverifiedPalette.Alabaster
                        // Left bracket [
                        drawLine(bc, Offset(cursorX - bHalfW + tick, bTop), Offset(cursorX - bHalfW, bTop), bSw, StrokeCap.Round)
                        drawLine(bc, Offset(cursorX - bHalfW, bTop), Offset(cursorX - bHalfW, bBot), bSw, StrokeCap.Round)
                        drawLine(bc, Offset(cursorX - bHalfW, bBot), Offset(cursorX - bHalfW + tick, bBot), bSw, StrokeCap.Round)
                        // Right bracket ]
                        drawLine(bc, Offset(cursorX + bHalfW - tick, bTop), Offset(cursorX + bHalfW, bTop), bSw, StrokeCap.Round)
                        drawLine(bc, Offset(cursorX + bHalfW, bTop), Offset(cursorX + bHalfW, bBot), bSw, StrokeCap.Round)
                        drawLine(bc, Offset(cursorX + bHalfW, bBot), Offset(cursorX + bHalfW - tick, bBot), bSw, StrokeCap.Round)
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

        // 4B. VERTICAL CONTROL STACK: HOLD (top) -> MOVE (bottom, thumb sweet spot), exact Mini Game 1 heights!
        val actionButtonHeight = metrics.actionButtonHeight
        val holdTop = metrics.upperRowTop
        val moveTop = metrics.lowerRowTop
        val advanceTop = metrics.advanceTop

        val urgentHold = runtime.eyeState == EyeApertureState.RED && runtime.cursorMode == CursorHoldMode.ACTIVE && state.areActionButtonsEnabled

        // Button 2: HOLD (top of vertical stack)
        Box(
            modifier = Modifier
                .offset(y = holdTop)
                .fillMaxWidth()
                .height(actionButtonHeight)
                .padding(start = 36.dp, end = 60.dp)
                .alpha(state.actionButtonsAlpha)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    when {
                        urgentHold -> UnverifiedPalette.CrimsonAlert.copy(alpha = 0.24f)
                        runtime.cursorMode == CursorHoldMode.HELD && state.areActionButtonsEnabled -> UnverifiedPalette.Brass.copy(alpha = 0.20f)
                        else -> UnverifiedPalette.SurfaceElevated
                    }
                )
                .border(
                    width = if (urgentHold) 2.dp else 1.5.dp,
                    color = when {
                        urgentHold -> UnverifiedPalette.CrimsonAlert
                        runtime.cursorMode == CursorHoldMode.HELD && state.areActionButtonsEnabled -> UnverifiedPalette.BrassBright
                        state.areActionButtonsEnabled -> UnverifiedPalette.Alabaster.copy(alpha = 0.8f)
                        else -> UnverifiedPalette.Hairline
                    },
                    shape = RoundedCornerShape(14.dp)
                )
                .then(
                    if (state.areActionButtonsEnabled) {
                        Modifier.pointerInput(levelTierKey, state.areActionButtonsEnabled) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                if (latestState.areActionButtonsEnabled && !latestOverlayPaused) {
                                    val res = CursorCrawlEngine.tapHold(runtime, latestState.phase)
                                    runtime = res.runtime
                                    val locked = res.events.any { it == CursorCrawlStepEvent.HOLD_LOCKED }
                                    onHoldTap(locked)
                                }
                                waitForUpOrCancellation()
                            }
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "HOLD",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = if (urgentHold) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.Alabaster
            )
        }

        // Button 1: MOVE (directly underneath HOLD — primary thumb zone)
        Box(
            modifier = Modifier
                .offset(y = moveTop)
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
                                    val res = CursorCrawlEngine.tapMove(runtime, latestState.phase)
                                    runtime = res.runtime
                                    for (ev in res.events) {
                                        when (ev) {
                                            CursorCrawlStepEvent.MOVED_TICK -> onMoveTick()
                                            CursorCrawlStepEvent.CHECK_PASSED -> {
                                                checkStampNonce++
                                                latestOnCheckPassed()
                                            }
                                            CursorCrawlStepEvent.RED_X_MISTAKE -> latestOnMistakeRedX()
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
                text = "MOVE",
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = UnverifiedPalette.Alabaster
            )
        }

        // 4C. BUTTON 3 (ADVANCE / NEW LEVEL) DIRECTLY BENEATH MOVE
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
