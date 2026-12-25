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
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tracks whether the host Activity/Fragment is currently resumed so time-driven mini games
 * pause automatically when the app moves to the background.
 */
@Composable
fun rememberIsAppResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> resumed = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return resumed
}

enum class CounterDisplayMode {
    ROUND_0,
    LEVEL_PROGRESS,
    ENDLESS
}

data class LinearControlGeometry(
    val buttonCenterY: Dp,
    val upperRowTop: Dp,
    val lowerRowTop: Dp,
    val actionButtonHeight: Dp,
    val actionGap: Dp,
    val advanceTop: Dp,
    val advanceHeight: Dp,
    val safeH: Dp
)

data class MiniGameLayoutMetrics(
    val mainButtonSize: Dp,
    val round0CenterY: Dp,
    val round0Top: Dp,
    val counterTop: Dp,
    val counterHeight: Dp,
    val titleTop: Dp,
    val titleHeight: Dp,
    val arenaTop: Dp,
    val arenaHeight: Dp,
    val actionButtonHeight: Dp,
    val actionGap: Dp,
    val upperRowTop: Dp,
    val lowerRowTop: Dp,
    val advanceHeight: Dp,
    val advanceTop: Dp
)

/**
 * Computes consistent ergonomic lower-thumb coordinates across all 15 mini games:
 * - Upper button row sits where the old lower button sat (safeH * 0.70f + 6.dp),
 *   clamped safely so two stacked rows + the advance button never clip on compact screens.
 * - Lower button row sits directly beneath the upper row (also used as the single-row Y
 *   for one-row mini games).
 * - Counter sits at the top, with the mini-game title directly underneath it and above the arena.
 */
fun computeMiniGameLayoutMetrics(safeH: Dp): MiniGameLayoutMetrics {
    val mainButtonSize = 196.dp
    val actionButtonHeight = 60.dp
    val actionGap = 12.dp
    val advanceHeight = 50.dp
    val advanceGap = 10.dp

    val baseAnchorY = safeH * 0.70f
    val maxUpperRowTop = (safeH - actionButtonHeight * 2 - actionGap - advanceHeight - advanceGap - 8.dp)
        .coerceAtLeast(safeH * 0.56f)
    val upperRowTop = (baseAnchorY + 6.dp).coerceAtMost(maxUpperRowTop)
    val lowerRowTop = upperRowTop + actionButtonHeight + actionGap
    val advanceTop = (lowerRowTop + actionButtonHeight + advanceGap).coerceAtMost(safeH - advanceHeight - 6.dp)

    // Center Round 0 button on the same comfortable lower-thumb zone as the stacked controls
    val stackCenterY = upperRowTop + actionButtonHeight + (actionGap / 2)
    val round0CenterY = stackCenterY.coerceAtMost(safeH - (mainButtonSize / 2) - 4.dp)
    val round0Top = round0CenterY - (mainButtonSize / 2)

    val counterTop = (safeH * 0.06f).coerceAtLeast(18.dp)
    val counterHeight = 56.dp
    val titleTop = counterTop + counterHeight + 2.dp
    val titleHeight = 24.dp

    val gapTop = titleTop + titleHeight + 12.dp
    val gapBottom = (upperRowTop - 20.dp).coerceAtLeast(gapTop + 150.dp)
    val availableGap = (gapBottom - gapTop).coerceAtLeast(150.dp)
    val arenaHeight = availableGap.coerceAtMost(290.dp)
    val arenaTop = gapTop + (availableGap - arenaHeight) / 2

    return MiniGameLayoutMetrics(
        mainButtonSize = mainButtonSize,
        round0CenterY = round0CenterY,
        round0Top = round0Top,
        counterTop = counterTop,
        counterHeight = counterHeight,
        titleTop = titleTop,
        titleHeight = titleHeight,
        arenaTop = arenaTop,
        arenaHeight = arenaHeight,
        actionButtonHeight = actionButtonHeight,
        actionGap = actionGap,
        upperRowTop = upperRowTop,
        lowerRowTop = lowerRowTop,
        advanceHeight = advanceHeight,
        advanceTop = advanceTop
    )
}

@Composable
fun MiniGameTitleHeader(
    title: String,
    topOffset: Dp,
    height: Dp,
    highlighted: Boolean = false
) {
    Box(
        modifier = Modifier
            .offset(y = topOffset)
            .fillMaxWidth()
            .height(height)
            .padding(horizontal = 68.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title.uppercase(),
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.2.sp,
            color = if (highlighted) UnverifiedPalette.BrassBright else UnverifiedPalette.AlabasterDim,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

/**
 * Tracks Red X flash animations strictly for NEW mistakes occurring while the mini game is open.
 * Ignores any pre-existing non-zero nonce when entering or returning to a mini-game screen.
 */
@Composable
fun rememberRedXFlashAnimatable(
    redXFlashNonce: Long,
    screenKey: Any = Unit
): Animatable<Float, *> {
    val redXAlpha = remember(screenKey) { Animatable(0f) }
    var lastSeenNonce by remember(screenKey) { mutableLongStateOf(redXFlashNonce) }
    LaunchedEffect(screenKey, redXFlashNonce) {
        if (redXFlashNonce > 0L && redXFlashNonce != lastSeenNonce) {
            lastSeenNonce = redXFlashNonce
            redXAlpha.snapTo(0.95f)
            delay(130L)
            redXAlpha.animateTo(0f, tween(180))
        } else {
            lastSeenNonce = redXFlashNonce
        }
    }
    return redXAlpha
}

/**
 * Shared strictly zero-shift shell for linear mini games (Pages 5, 7–13, and 15):
 * - Top-left fixed stack: Dialogue Log + Dedicated Back button directly underneath
 * - Top familiar Main-Game-style counter with mini-game title directly underneath & above arena
 * - Fixed Middle Arena slot fading linearly from alpha 0.0 -> 1.0 during Round 0, with Red X overlay
 * - Lower-thumb Round 0 button and ergonomic control slots (stacked upper/lower or single lower row)
 */
@Composable
fun LinearMiniGameShell(
    title: String,
    counterValue: Int,
    counterMode: CounterDisplayMode,
    arenaAlpha: Float,
    isRound0Active: Boolean,
    awaitingAdvance: Boolean,
    advanceLabel: String?,
    redXFlashNonce: Long,
    arenaBorderColor: Color = UnverifiedPalette.Hairline,
    arenaBorderWidth: Dp = 1.5.dp,
    onTapRound0: () -> Unit,
    onTapAdvance: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit,
    arenaContent: @Composable BoxScope.() -> Unit,
    controlsContent: @Composable BoxScope.(LinearControlGeometry) -> Unit
) {
    val scope = rememberCoroutineScope()
    val round0ButtonScale = remember { Animatable(1f) }
    val redXAlpha = rememberRedXFlashAnimatable(redXFlashNonce, screenKey = title)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(UnverifiedPalette.CanvasCharcoal)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val screenW = maxWidth
        val safeH = maxHeight
        val metrics = computeMiniGameLayoutMetrics(safeH)
        val buttonLeft = (screenW - metrics.mainButtonSize) / 2

        // 1. TOP-LEFT FIXED STACK: Dialogue Log + Dedicated Back button directly underneath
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

        // 2. FAMILIAR MAIN-GAME-STYLE COUNTER + MINI-GAME NAME DIRECTLY UNDERNEATH
        Box(
            modifier = Modifier
                .offset(y = metrics.counterTop)
                .fillMaxWidth()
                .height(metrics.counterHeight)
                .padding(horizontal = 68.dp),
            contentAlignment = Alignment.Center
        ) {
            val counterColor = when {
                counterMode == CounterDisplayMode.ENDLESS || awaitingAdvance -> UnverifiedPalette.BrassBright
                else -> UnverifiedPalette.Alabaster
            }
            when (counterMode) {
                CounterDisplayMode.ROUND_0, CounterDisplayMode.ENDLESS -> {
                    Text(
                        text = "$counterValue",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = FontFamily.SansSerif,
                        color = counterColor,
                        letterSpacing = (-0.5).sp
                    )
                }

                CounterDisplayMode.LEVEL_PROGRESS -> {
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
                                append("$counterValue")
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
            title = title,
            topOffset = metrics.titleTop,
            height = metrics.titleHeight,
            highlighted = counterMode == CounterDisplayMode.ENDLESS || awaitingAdvance
        )

        // 3. MIDDLE ARENA SLOT (Fades in 0.0 -> 1.0 during Round 0, plus non-blocking Red X overlay)
        Box(
            modifier = Modifier
                .offset(y = metrics.arenaTop)
                .fillMaxWidth()
                .height(metrics.arenaHeight)
                .padding(start = 18.dp, end = 56.dp)
                .alpha(arenaAlpha)
                .clip(RoundedCornerShape(18.dp))
                .background(UnverifiedPalette.DeepCharcoal)
                .border(
                    width = if (awaitingAdvance) 2.2.dp else arenaBorderWidth,
                    color = if (awaitingAdvance) UnverifiedPalette.BrassBright else arenaBorderColor,
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            arenaContent()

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

        // 4A. ROUND 0 BUTTON SLOT — LOWER-THUMB POSITION
        Box(
            modifier = Modifier
                .offset(x = buttonLeft, y = metrics.round0Top)
                .size(metrics.mainButtonSize)
                .alpha(if (isRound0Active) 1f else 0f)
                .graphicsLayer {
                    scaleX = round0ButtonScale.value
                    scaleY = round0ButtonScale.value
                }
                .then(
                    if (isRound0Active) {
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

        // 4B. GAMEPLAY ACTION CONTROLS SLOT
        controlsContent(
            LinearControlGeometry(
                buttonCenterY = metrics.round0CenterY,
                upperRowTop = metrics.upperRowTop,
                lowerRowTop = metrics.lowerRowTop,
                actionButtonHeight = metrics.actionButtonHeight,
                actionGap = metrics.actionGap,
                advanceTop = metrics.advanceTop,
                advanceHeight = metrics.advanceHeight,
                safeH = safeH
            )
        )

        // 4C. ADVANCE LEVEL BUTTON SLOT (Preallocated directly beneath lower action row)
        Box(
            modifier = Modifier
                .offset(y = metrics.advanceTop)
                .fillMaxWidth()
                .height(metrics.advanceHeight)
                .padding(start = 36.dp, end = 60.dp)
                .alpha(if (advanceLabel != null) 1f else 0f)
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
 * Reusable instant-response tactile button (fires immediately on pointer-down with zero tap-up lag).
 */
@Composable
fun InstantActionButton(
    label: String,
    enabled: Boolean,
    alpha: Float,
    accent: Color? = null,
    fontSizeSp: Float = 14f,
    modifier: Modifier = Modifier,
    onPressDown: () -> Unit
) {
    val borderCol = when {
        !enabled -> UnverifiedPalette.Hairline
        accent != null -> accent
        else -> UnverifiedPalette.Alabaster.copy(alpha = 0.8f)
    }
    val bgCol = when {
        !enabled -> UnverifiedPalette.SurfaceElevated
        accent != null -> accent.copy(alpha = 0.20f)
        else -> UnverifiedPalette.SurfaceElevated
    }
    val textCol = when {
        !enabled -> UnverifiedPalette.AlabasterDim
        accent != null -> accent
        else -> UnverifiedPalette.Alabaster
    }
    Box(
        modifier = modifier
            .alpha(alpha)
            .clip(RoundedCornerShape(14.dp))
            .background(bgCol)
            .border(1.5.dp, borderCol, RoundedCornerShape(14.dp))
            .then(
                if (enabled) {
                    Modifier.pointerInput(enabled, label) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            onPressDown()
                            waitForUpOrCancellation()
                        }
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = fontSizeSp.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            color = textCol,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Thin segmented progress bar shared inside mini-game arenas.
 */
@Composable
fun SegmentedMiniProgressBar(
    filledCount: Int,
    totalCount: Int,
    completed: Boolean,
    activeColor: Color = UnverifiedPalette.Alabaster,
    modifier: Modifier = Modifier
) {
    val safeTotal = totalCount.coerceAtLeast(1)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp),
        horizontalArrangement = Arrangement.spacedBy(if (safeTotal > 18) 2.dp else 4.dp)
    ) {
        for (i in 0 until safeTotal) {
            val lit = completed || i < filledCount
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        when {
                            completed -> UnverifiedPalette.BrassBright
                            lit -> activeColor
                            else -> UnverifiedPalette.CanvasCharcoal
                        }
                    )
                    .border(
                        width = 0.6.dp,
                        color = if (lit) Color.Transparent else UnverifiedPalette.Hairline.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(3.dp)
                    )
            )
        }
    }
}
