package com.unverified.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.unverified.app.core.ActiveMechanicsEngine
import com.unverified.app.core.EconomyEngine
import com.unverified.app.ui.GameUiState
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * STRICT ZERO-SHIFT LAYOUT ARCHITECTURE (Section 3):
 * Every UI element is mounted in its exact final permanent screen slot at launch with alpha=0f
 * and hit-testing disabled until unlocked. Respects full WindowInsets.safeDrawing so top controls
 * never clash with the status bar or display cutout. The Main Button sits permanently in the lower
 * one-handed thumb zone (61% safe height) with Clive's bold dialogue anchored directly above it.
 */
@Composable
fun MainTappingScreen(
    state: GameUiState,
    onTapMainButton: (normDx: Float, normDy: Float, holdMs: Long, orbitalAngleDeg: Float) -> Unit,
    onPurchaseAmplify: () -> Unit,
    onWithdrawReserve: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onTapDialogueBanner: () -> Unit = {}
) {
    val latestState by rememberUpdatedState(state)
    val scope = rememberCoroutineScope()

    // Orbital Precision continuous gliding highlight arc
    val infiniteTransition = rememberInfiniteTransition(label = "main_button_loops")
    val orbitalAngleDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbital_angle"
    )
    val cadencePulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cadence_pulse"
    )

    // Spring button press scale & hold charge tracker
    val buttonScale = remember { Animatable(1f) }
    var isPressing by remember { mutableStateOf(false) }
    var pressStartMs by remember { mutableLongStateOf(0L) }
    var chargeProgress by remember { mutableFloatStateOf(0f) }

    // Live Echo Strike ring animation timer
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isPressing, state.activeSystems.echoWindowsRemaining) {
        while (isPressing || latestState.activeSystems.echoWindowsRemaining > 0) {
            val t = System.currentTimeMillis()
            nowMs = t
            if (isPressing && latestState.perks.chargedPress) {
                val dur = (t - pressStartMs).coerceAtLeast(0L)
                chargeProgress = (dur.toFloat() / latestState.perks.chargedHoldMs.toFloat()).coerceIn(0f, 1f)
            } else {
                chargeProgress = 0f
            }
            delay(16L)
        }
        chargeProgress = 0f
    }

    // Floating tap payout telemetry fade (ignores stale pop on returning to Main Screen)
    val popAlpha = remember { Animatable(0f) }
    val popOffsetY = remember { Animatable(0f) }
    var lastSeenPopId by remember { mutableLongStateOf(state.latestPop?.id ?: 0L) }
    LaunchedEffect(state.latestPop?.id) {
        val currentPopId = state.latestPop?.id ?: 0L
        if (currentPopId > 0L && currentPopId != lastSeenPopId) {
            lastSeenPopId = currentPopId
            popAlpha.snapTo(1f)
            popOffsetY.snapTo(0f)
            launch { popOffsetY.animateTo(-34f, tween(520)) }
            popAlpha.animateTo(0f, tween(520))
        } else {
            lastSeenPopId = currentPopId
        }
    }

    // Smooth opacity fades for preallocated invisible slots (zero layout shift!)
    val dialogueLogAlpha by animateFloatAsState(if (state.dialogueLogVisible) 1f else 0f, tween(600), label = "log_a")
    val settingsAlpha by animateFloatAsState(if (state.settingsVisible) 1f else 0f, tween(600), label = "set_a")
    val scoreAlpha by animateFloatAsState(if (state.scoreCounterVisible) 1f else 0f, tween(700), label = "score_a")
    val amplifyAlpha by animateFloatAsState(if (state.amplifyVisible) 1f else 0f, tween(700), label = "amp_a")
    val reserveAlpha by animateFloatAsState(if (state.perks.rhythmReserve) 1f else 0f, tween(700), label = "res_a")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(UnverifiedPalette.CanvasCharcoal)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val screenW = maxWidth
        val screenH = maxHeight
        val density = LocalDensity.current
        val mainButtonSize = 196.dp
        val mainButtonRadiusPx = with(density) { (mainButtonSize / 2).toPx() }

        // 1. PREALLOCATED TOP-LEFT DIALOGUE LOG ICON (Safely below status bar & cutout; fades in at Tap 3)
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .zIndex(5f)
                .padding(top = 12.dp, start = 18.dp)
                .size(44.dp)
                .alpha(dialogueLogAlpha)
                .clip(CircleShape)
                .background(UnverifiedPalette.SurfaceElevated.copy(alpha = 0.85f))
                .border(1.dp, UnverifiedPalette.Hairline, CircleShape)
                .then(if (state.dialogueLogVisible) Modifier.clickable(onClick = onOpenDialogueLog) else Modifier),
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

        // 2. PREALLOCATED TOP-RIGHT SETTINGS GEAR ICON (Safely below status bar & cutout; fades in at Tap 5)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(5f)
                .padding(top = 12.dp, end = 18.dp)
                .size(44.dp)
                .alpha(settingsAlpha)
                .clip(CircleShape)
                .background(UnverifiedPalette.SurfaceElevated.copy(alpha = 0.85f))
                .border(1.dp, UnverifiedPalette.Hairline, CircleShape)
                .then(if (state.settingsVisible) Modifier.clickable(onClick = onOpenSettings) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(20.dp)) {
                val c = UnverifiedPalette.Alabaster
                val r = size.minDimension * 0.28f
                val sw = 2.dp.toPx()
                drawCircle(c, r, center, style = Stroke(sw))
                for (i in 0 until 8) {
                    val a = i * PI / 4.0
                    drawLine(
                        c,
                        Offset(center.x + (r * 1.15f * cos(a)).toFloat(), center.y + (r * 1.15f * sin(a)).toFloat()),
                        Offset(center.x + (r * 1.68f * cos(a)).toFloat(), center.y + (r * 1.68f * sin(a)).toFloat()),
                        sw,
                        StrokeCap.Round
                    )
                }
            }
        }

        // 3. IMMOBILE MAIN BUTTON COORDINATES — LOWER ONE-HANDED THUMB ZONE (70% SAFE HEIGHT)
        val buttonCenterY = screenH * 0.70f
        val buttonTop = buttonCenterY - (mainButtonSize / 2)
        val buttonLeft = (screenW - mainButtonSize) / 2

        // 4. PREALLOCATED SCORE COUNTER SLOT (Anchored cleanly above Clive's text; fades in at Tap 10)
        val dialogueHeight = 118.dp
        val dialogueTop = (buttonTop - dialogueHeight - 16.dp).coerceAtLeast(134.dp)
        val scoreTop = (dialogueTop - 88.dp).coerceAtLeast(66.dp)

        Box(
            modifier = Modifier
                .offset(y = scoreTop)
                .fillMaxWidth()
                .height(80.dp)
                .padding(horizontal = 48.dp)
                .alpha(scoreAlpha),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = EconomyEngine.formatNumber(state.points),
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Light,
                    fontFamily = FontFamily.SansSerif,
                    color = UnverifiedPalette.Alabaster,
                    letterSpacing = (-0.5).sp
                )
                Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                    state.latestPop?.let { pop ->
                        Text(
                            text = pop.label,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = if (pop.isSpecial) UnverifiedPalette.BrassBright else UnverifiedPalette.AlabasterMuted,
                            modifier = Modifier
                                .offset { IntOffset(0, popOffsetY.value.roundToInt()) }
                                .alpha(popAlpha.value)
                        )
                    }
                }
            }
        }

        // 5. FIXED CLIVE DIALOGUE ZONE — BOLD, BRIGHT, ANCHORED DIRECTLY ABOVE THE MAIN BUTTON!
        Box(
            modifier = Modifier
                .offset(y = dialogueTop)
                .fillMaxWidth()
                .height(dialogueHeight)
                .padding(start = 28.dp, end = 54.dp, bottom = 4.dp)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onTapDialogueBanner
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedContent(
                targetState = state.currentDialogue,
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) },
                label = "clive_dialogue"
            ) { line ->
                Text(
                    text = line,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = UnverifiedPalette.Alabaster,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .offset(x = buttonLeft, y = buttonTop)
                .size(mainButtonSize)
                .graphicsLayer {
                    scaleX = buttonScale.value
                    scaleY = buttonScale.value
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startTime = System.currentTimeMillis()
                        pressStartMs = startTime
                        isPressing = true
                        scope.launch {
                            buttonScale.animateTo(0.94f, spring(stiffness = Spring.StiffnessHigh))
                        }

                        val up = waitForUpOrCancellation()
                        isPressing = false
                        scope.launch {
                            buttonScale.animateTo(
                                1f,
                                spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium)
                            )
                        }

                        if (up != null) {
                            val holdMs = (System.currentTimeMillis() - startTime).coerceAtLeast(0L)
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val normDx = ((up.position.x - cx) / mainButtonRadiusPx).coerceIn(-1f, 1f)
                            val normDy = ((up.position.y - cy) / mainButtonRadiusPx).coerceIn(-1f, 1f)
                            onTapMainButton(normDx, normDy, holdMs, orbitalAngleDeg)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val perks = state.perks
            val sys = state.activeSystems

            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.minDimension * 0.48f
                val buttonR = size.minDimension * 0.385f

                // A. Cadence Ring outer pulsing halo (Page 3)
                if (perks.cadenceRing) {
                    val cad = sys.cadenceLevel.coerceIn(0f, 1f)
                    val ringR = buttonR + (outerR - buttonR) * (0.55f + 0.12f * cad * cadencePulse)
                    drawCircle(
                        color = UnverifiedPalette.Brass.copy(alpha = 0.14f + 0.45f * cad),
                        radius = ringR,
                        center = Offset(cx, cy),
                        style = Stroke(width = (2.2f + 2.5f * cad).dp.toPx())
                    )
                }

                // B. Echo Strike closing beat window pulse (Page 13)
                if (perks.echoStrike && sys.echoWindowsRemaining > 0 && nowMs <= sys.echoWindowCloseAtMs) {
                    val totalSpan = (sys.echoWindowCloseAtMs - (sys.echoWindowOpenAtMs - 220L)).coerceAtLeast(1L)
                    val frac = ((sys.echoWindowCloseAtMs - nowMs).toFloat() / totalSpan.toFloat()).coerceIn(0f, 1f)
                    val echoR = buttonR + (outerR - buttonR) * (0.25f + 0.95f * frac)
                    val inSweetSpot = nowMs >= sys.echoWindowOpenAtMs
                    drawCircle(
                        color = if (inSweetSpot) UnverifiedPalette.BrassBright else UnverifiedPalette.AmberGlow.copy(alpha = 0.55f),
                        radius = echoR,
                        center = Offset(cx, cy),
                        style = Stroke(width = if (inSweetSpot) 3.5.dp.toPx() else 2.dp.toPx())
                    )
                }

                // C. Cycle Surge perimeter notches (Page 6 + Tighter Surge Page 11)
                if (perks.cycleSurge) {
                    val totalNotches = perks.surgeNotchCount
                    val litCount = sys.surgeNotchProgress
                    val notchInner = buttonR + 5.dp.toPx()
                    val notchOuter = buttonR + 11.dp.toPx()
                    for (i in 0 until totalNotches) {
                        val angleRad = (-90.0 + (i * 360.0 / totalNotches)) * PI / 180.0
                        val isLit = i < litCount
                        val isFinal = i == totalNotches - 1
                        val col = when {
                            isLit -> UnverifiedPalette.BrassBright
                            isFinal -> UnverifiedPalette.AmberGlow.copy(alpha = 0.65f)
                            else -> UnverifiedPalette.Hairline
                        }
                        drawLine(
                            color = col,
                            start = Offset(cx + (notchInner * cos(angleRad)).toFloat(), cy + (notchInner * sin(angleRad)).toFloat()),
                            end = Offset(cx + (notchOuter * cos(angleRad)).toFloat(), cy + (notchOuter * sin(angleRad)).toFloat()),
                            strokeWidth = if (isFinal) 2.5.dp.toPx() else 1.7.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // D. Upgrade Rush warm amber rim glow (Page 2)
                if (perks.upgradeRush && sys.upgradeRushTapsRemaining > 0) {
                    val frac = sys.upgradeRushTapsRemaining.toFloat() / perks.upgradeRushTapLimit.coerceAtLeast(1).toFloat()
                    drawArc(
                        color = UnverifiedPalette.AmberGlow.copy(alpha = 0.78f),
                        startAngle = -90f,
                        sweepAngle = 360f * frac,
                        useCenter = false,
                        topLeft = Offset(cx - buttonR - 3.dp.toPx(), cy - buttonR - 3.dp.toPx()),
                        size = Size((buttonR + 3.dp.toPx()) * 2f, (buttonR + 3.dp.toPx()) * 2f),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // E. Main Tactile Alabaster Circle Button (clean, matte, stark)
                drawCircle(
                    color = UnverifiedPalette.Alabaster,
                    radius = buttonR,
                    center = Offset(cx, cy)
                )

                // F. Charged Press sweeping hold-charge ring (Page 5)
                if (perks.chargedPress && chargeProgress > 0.02f) {
                    val sweepColor = if (chargeProgress >= 0.99f) UnverifiedPalette.Brass else UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.45f)
                    drawArc(
                        color = sweepColor,
                        startAngle = -90f,
                        sweepAngle = 360f * chargeProgress,
                        useCenter = false,
                        topLeft = Offset(cx - buttonR + 5.dp.toPx(), cy - buttonR + 5.dp.toPx()),
                        size = Size((buttonR - 5.dp.toPx()) * 2f, (buttonR - 5.dp.toPx()) * 2f),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // G. Precision Core inner target circle (Page 1)
                if (perks.precisionCore) {
                    val coreR = buttonR * (ActiveMechanicsEngine.PRECISION_CORE_RADIUS_RATIO / 0.78f).coerceAtMost(0.54f)
                    drawCircle(
                        color = UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.24f),
                        radius = coreR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.55f),
                        radius = 3.5.dp.toPx(),
                        center = Offset(cx, cy)
                    )

                    // H. Orbital Precision gliding brass highlight arc along Precision Core (Page 7)
                    if (perks.orbitalPrecision) {
                        val sweep = 68f
                        drawArc(
                            color = UnverifiedPalette.Brass,
                            startAngle = orbitalAngleDeg - sweep / 2f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(cx - coreR, cy - coreR),
                            size = Size(coreR * 2f, coreR * 2f),
                            style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // I. Focus Chain consecutive precision pips (Page 10)
                    if (perks.focusChain && perks.maxFocusStacks > 0) {
                        val pipRingR = coreR * 0.62f
                        val count = perks.maxFocusStacks
                        for (i in 0 until count) {
                            val a = (-90.0 + i * (360.0 / count)) * PI / 180.0
                            val lit = i < sys.focusChainStacks
                            drawCircle(
                                color = if (lit) UnverifiedPalette.BrassDark else UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.14f),
                                radius = if (lit) 2.8.dp.toPx() else 2.dp.toPx(),
                                center = Offset(cx + (pipRingR * cos(a)).toFloat(), cy + (pipRingR * sin(a)).toFloat())
                            )
                        }
                    }
                }
            }
        }

        // 6. PREALLOCATED RHYTHM RESERVE BRASS TOGGLE SWITCH (Page 9, permanently mounted beside button)
        val hasReserve = state.activeSystems.rhythmReserveStored > BigInteger.ZERO
        val fillFrac = state.activeSystems.rhythmReserveFillFraction.coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .offset(x = 18.dp, y = buttonCenterY - 46.dp)
                .width(56.dp)
                .height(92.dp)
                .alpha(reserveAlpha)
                .clip(RoundedCornerShape(14.dp))
                .background(UnverifiedPalette.SurfaceElevated)
                .border(
                    width = if (fillFrac >= 0.99f) 1.6.dp else 1.dp,
                    color = if (hasReserve) UnverifiedPalette.Brass else UnverifiedPalette.Hairline,
                    shape = RoundedCornerShape(14.dp)
                )
                .then(
                    if (state.perks.rhythmReserve && hasReserve) {
                        Modifier.clickable(onClick = onWithdrawReserve)
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
            ) {
                // Vertical brass reserve tank gauge
                Canvas(modifier = Modifier.width(18.dp).height(46.dp)) {
                    drawRoundRect(
                        color = UnverifiedPalette.DeepCharcoal,
                        cornerRadius = CornerRadius(6.dp.toPx())
                    )
                    if (fillFrac > 0.01f) {
                        val h = size.height * fillFrac
                        drawRoundRect(
                            color = if (fillFrac >= 0.99f) UnverifiedPalette.BrassBright else UnverifiedPalette.Brass,
                            topLeft = Offset(0f, size.height - h),
                            size = Size(size.width, h),
                            cornerRadius = CornerRadius(6.dp.toPx())
                        )
                    }
                    // Brass toggle lever indicator
                    val leverY = if (hasReserve) size.height * 0.25f else size.height * 0.78f
                    drawCircle(
                        color = UnverifiedPalette.Alabaster,
                        radius = 4.dp.toPx(),
                        center = Offset(size.width / 2f, leverY)
                    )
                }
                Text(
                    text = if (hasReserve) EconomyEngine.formatNumber(state.activeSystems.rhythmReserveStored) else "—",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (hasReserve) UnverifiedPalette.BrassBright else UnverifiedPalette.AlabasterDim,
                    maxLines = 1
                )
            }
        }

        // 7. PREALLOCATED STARK CLEAN AMPLIFY BUTTON (Fades in at Tap 15; hides level number; zero fill/progress bars!)
        val canAfford = state.canAffordAmplify()
        val deltaText = "+${EconomyEngine.formatNumber(state.nextLevelBaseDelta())}/tap"

        Box(
            modifier = Modifier
                .offset(y = (screenH - 70.dp).coerceAtLeast(buttonTop + mainButtonSize + 14.dp))
                .fillMaxWidth()
                .height(60.dp)
                .padding(start = 36.dp, end = 60.dp)
                .alpha(amplifyAlpha),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (canAfford) UnverifiedPalette.SurfaceElevated else UnverifiedPalette.DeepCharcoal.copy(alpha = 0.72f)
                    )
                    .border(
                        width = 1.dp,
                        color = if (canAfford) UnverifiedPalette.Alabaster.copy(alpha = 0.75f) else UnverifiedPalette.Hairline,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .then(
                        if (state.amplifyVisible) {
                            Modifier.clickable(onClick = onPurchaseAmplify)
                        } else Modifier
                    )
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "AMPLIFY",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.8.sp,
                    textAlign = TextAlign.Center,
                    color = if (canAfford) UnverifiedPalette.Alabaster else UnverifiedPalette.AlabasterDim
                )
                Text(
                    text = deltaText,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    color = if (canAfford) UnverifiedPalette.Brass else UnverifiedPalette.AlabasterDim.copy(alpha = 0.7f)
                )
            }
        }
    }
}
