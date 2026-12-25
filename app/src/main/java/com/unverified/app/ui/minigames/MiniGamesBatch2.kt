package com.unverified.app.ui.minigames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// ==================== PAGE 6: CONVEYOR PRESS (3 LEVELS) ====================

private data class BeltSheet(
    val x: Float, // 0f -> 1f
    val isDecoy: Boolean,
    val stamped: Boolean = false
)

@Composable
fun ConveyorPressGame(
    level: Int,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(606 + level * 23) }

    val streakTarget = when (level) {
        1 -> 1
        2 -> 3
        else -> 15
    }
    var streak by remember(level) { mutableIntStateOf(0) }
    var pressAnim by remember(level) { mutableFloatStateOf(0f) }
    var beltSpeed by remember(level) { mutableFloatStateOf(if (level == 1) 0.42f else 0.48f) }
    val sheets = remember(level) { mutableStateListOf<BeltSheet>() }

    LaunchedEffect(level) {
        var lastNs = System.nanoTime()
        var decoyTimer = 2.6f
        var speedShiftTimer = 3.2f
        while (true) {
            delay(16L)
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = now

            if (pressAnim > 0f) pressAnim = (pressAnim - dt * 5f).coerceAtLeast(0f)

            if (level >= 2) {
                decoyTimer -= dt
                if (decoyTimer <= 0f) {
                    decoyTimer = rng.nextFloat() * 1.6f + 2.0f
                    if (sheets.none { it.x < 0.22f }) {
                        sheets.add(BeltSheet(x = 0.04f, isDecoy = true))
                    }
                }
            }
            if (level == 3) {
                speedShiftTimer -= dt
                if (speedShiftTimer <= 0f) {
                    speedShiftTimer = rng.nextFloat() * 1.8f + 1.8f
                    beltSpeed = rng.nextFloat() * 0.34f + 0.42f
                }
            }

            var missedClean = false
            for (i in sheets.indices.reversed()) {
                val s = sheets[i]
                val nx = s.x + beltSpeed * dt
                if (nx > 0.96f) {
                    sheets.removeAt(i)
                    if (!s.isDecoy && !s.stamped) missedClean = true
                } else {
                    sheets[i] = s.copy(x = nx)
                }
            }

            if (missedClean) {
                streak = 0
                beltSpeed = if (level == 1) 0.42f else 0.48f
                sheets.clear()
                cb.onRedXMistake()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val beltY = size.height * 0.68f
                    val cx = size.width * 0.5f

                    // Conveyor belt track
                    drawRoundRect(
                        color = UnverifiedPalette.SurfaceElevated,
                        topLeft = Offset(14.dp.toPx(), beltY),
                        size = Size(size.width - 28.dp.toPx(), 16.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )

                    // Center stamp target zone
                    val zoneW = size.width * 0.22f
                    drawRect(
                        color = UnverifiedPalette.Brass.copy(alpha = 0.16f),
                        topLeft = Offset(cx - zoneW / 2f, beltY - 46.dp.toPx()),
                        size = Size(zoneW, 46.dp.toPx())
                    )
                    drawLine(UnverifiedPalette.BrassBright, Offset(cx, beltY - 52.dp.toPx()), Offset(cx, beltY), 1.5.dp.toPx())

                    // Press piston above center
                    val pistonDrop = pressAnim * 34.dp.toPx()
                    drawRect(
                        color = UnverifiedPalette.AlabasterMuted,
                        topLeft = Offset(cx - 8.dp.toPx(), 20.dp.toPx()),
                        size = Size(16.dp.toPx(), (beltY - 72.dp.toPx()) + pistonDrop)
                    )
                    drawRoundRect(
                        color = UnverifiedPalette.BrassBright,
                        topLeft = Offset(cx - 28.dp.toPx(), (beltY - 58.dp.toPx()) + pistonDrop),
                        size = Size(56.dp.toPx(), 14.dp.toPx()),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )

                    // Moving sheets on belt
                    for (s in sheets) {
                        val sx = s.x * size.width
                        val col = when {
                            s.isDecoy -> UnverifiedPalette.CrimsonAlert
                            s.stamped -> UnverifiedPalette.EmeraldGlow
                            else -> UnverifiedPalette.Alabaster
                        }
                        drawRoundRect(
                            color = col,
                            topLeft = Offset(sx - 20.dp.toPx(), beltY - 12.dp.toPx()),
                            size = Size(40.dp.toPx(), 10.dp.toPx()),
                            cornerRadius = CornerRadius(3.dp.toPx())
                        )
                    }
                }

                if (streakTarget > 1) {
                    Text(
                        text = "$streak / $streakTarget",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = UnverifiedPalette.BrassBright,
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    )
                }
            }

            if (streakTarget > 1) {
                MinimalProgressBar(fraction = streak.toFloat() / streakTarget.toFloat())
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Feed", "Stamp"),
            onPress = { idx ->
                cb.onInternalTap()
                if (idx == 0) {
                    if (sheets.none { it.x < 0.22f }) {
                        sheets.add(BeltSheet(x = 0.05f, isDecoy = false))
                    }
                } else {
                    pressAnim = 1f
                    val underIdx = sheets.indexOfFirst { !it.stamped && abs(it.x - 0.5f) <= 0.125f }
                    if (underIdx < 0 || sheets[underIdx].isDecoy) {
                        streak = 0
                        beltSpeed = if (level == 1) 0.42f else 0.48f
                        sheets.clear()
                        cb.onRedXMistake()
                    } else {
                        sheets[underIdx] = sheets[underIdx].copy(stamped = true)
                        streak++
                        if (level == 2) beltSpeed = (beltSpeed + 0.045f).coerceAtMost(0.76f)
                        if (streak >= streakTarget) {
                            streak = 0
                            beltSpeed = if (level == 1) 0.42f else 0.48f
                            if (level == 3) {
                                sheets.clear()
                                cb.onCompleteMiniGame()
                            } else {
                                cb.onFarmToken(1, -1)
                            }
                        }
                    }
                }
            }
        )
    }
}

// ==================== PAGE 7: SIGNAL FLIP (3 LEVELS) ====================

@Composable
fun SignalFlipGame(
    level: Int,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(707 + level * 19) }

    val targetStreak = when (level) {
        1 -> 10
        2 -> 14
        else -> 25
    }
    var count by remember(level) { mutableIntStateOf(0) }
    var arrowDir by remember(level) { mutableIntStateOf(if (rng.nextBoolean()) 0 else 1) } // 0=Left, 1=Right
    var isRed by remember(level) { mutableStateOf(false) }
    var timerFrac by remember(level) { mutableFloatStateOf(1f) }
    val polarityInverted = level == 3 && count in 10..17

    fun nextArrow() {
        arrowDir = if (rng.nextBoolean()) 0 else 1
        isRed = rng.nextInt(100) < (if (level == 1) 42 else 50)
        timerFrac = 1f
    }

    // Level 2 & 3 rapid arrow expiry timer
    LaunchedEffect(level, count) {
        if (level >= 2) {
            val windowSec = if (level == 2) 1.55f else 1.25f
            var lastNs = System.nanoTime()
            while (true) {
                delay(16L)
                val now = System.nanoTime()
                val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                lastNs = now
                timerFrac -= dt / windowSec
                if (timerFrac <= 0f) {
                    count = 0
                    nextArrow()
                    cb.onRedXMistake()
                    break
                }
            }
        }
    }

    val canvasBg = if (polarityInverted) UnverifiedPalette.Alabaster else UnverifiedPalette.DeepCharcoal
    val matchArrowColor = if (polarityInverted) UnverifiedPalette.DeepCharcoal else UnverifiedPalette.Alabaster

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(canvasBg)
                    .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height * 0.45f
                    val col = if (isRed) UnverifiedPalette.CrimsonAlert else matchArrowColor
                    val r = 46.dp.toPx()
                    val sw = 7.dp.toPx()

                    if (arrowDir == 0) {
                        // Left Arrow
                        drawLine(col, Offset(cx + r, cy), Offset(cx - r * 0.85f, cy), sw, StrokeCap.Round)
                        val head = Path().apply {
                            moveTo(cx - r * 0.25f, cy - r * 0.6f)
                            lineTo(cx - r * 0.95f, cy)
                            lineTo(cx - r * 0.25f, cy + r * 0.6f)
                        }
                        drawPath(head, col, style = Stroke(sw, cap = StrokeCap.Round))
                    } else {
                        // Right Arrow
                        drawLine(col, Offset(cx - r, cy), Offset(cx + r * 0.85f, cy), sw, StrokeCap.Round)
                        val head = Path().apply {
                            moveTo(cx + r * 0.25f, cy - r * 0.6f)
                            lineTo(cx + r * 0.95f, cy)
                            lineTo(cx + r * 0.25f, cy + r * 0.6f)
                        }
                        drawPath(head, col, style = Stroke(sw, cap = StrokeCap.Round))
                    }

                    // Notch bar at bottom of canvas
                    val notchY = size.height * 0.86f
                    val spacing = (size.width - 24.dp.toPx()) / targetStreak
                    for (i in 0 until targetStreak) {
                        val nx = 12.dp.toPx() + i * spacing + spacing * 0.2f
                        drawRoundRect(
                            color = if (i < count) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline,
                            topLeft = Offset(nx, notchY),
                            size = Size((spacing * 0.65f).coerceAtLeast(3f), 10.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx())
                        )
                    }
                }
            }

            if (level >= 2) {
                MinimalProgressBar(
                    fraction = timerFrac,
                    barColor = if (timerFrac < 0.35f) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.CyanGlow
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Left Arrow", "Right Arrow"),
            onPress = { pressed ->
                cb.onInternalTap()
                val expected = if (isRed) (1 - arrowDir) else arrowDir
                if (pressed == expected) {
                    val next = count + 1
                    if (next >= targetStreak) {
                        count = 0
                        nextArrow()
                        if (level == 3) cb.onCompleteMiniGame() else cb.onFarmToken(1, -1)
                    } else {
                        count = next
                        nextArrow()
                    }
                } else {
                    count = 0
                    nextArrow()
                    cb.onRedXMistake()
                }
            }
        )
    }
}

// ==================== PAGE 8: BEAM BALANCE (3 LEVELS) ====================

@Composable
fun BeamBalanceGame(
    level: Int,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(808 + level * 43) }

    var dotX by remember(level) { mutableFloatStateOf(0f) }     // -1f..1f
    var dotVel by remember(level) { mutableFloatStateOf(0f) }
    var gust by remember(level) { mutableFloatStateOf(0.25f) }
    var bandCenter by remember(level) { mutableFloatStateOf(0f) }
    var holdProgress by remember(level) { mutableFloatStateOf(0f) }

    val bandHalfWidth = when (level) {
        1 -> 0.34f
        2 -> 0.22f
        else -> 0.25f
    }
    val holdNeededSec = when (level) {
        1 -> 5.5f
        2 -> 7.0f
        else -> 10.5f
    }

    LaunchedEffect(level) {
        var lastNs = System.nanoTime()
        var gustTimer = 0.8f
        var elapsed = 0f
        while (true) {
            delay(16L)
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = now
            elapsed += dt

            gustTimer -= dt
            if (gustTimer <= 0f) {
                gustTimer = rng.nextFloat() * 0.9f + (if (level == 1) 0.7f else 0.45f)
                val strength = if (level == 1) 0.65f else 1.05f
                gust = (rng.nextFloat() * 2f - 1f) * strength
            }

            if (level == 3) {
                bandCenter = sin(elapsed * 0.95f) * 0.48f
            }

            dotVel += gust * dt
            dotVel *= (1f - 1.15f * dt) // Subtle air damping
            dotX += dotVel * dt

            if (abs(dotX) >= 0.96f) {
                dotX = 0f
                dotVel = 0f
                holdProgress = 0f
                cb.onRedXMistake()
            } else if (abs(dotX - bandCenter) <= bandHalfWidth) {
                holdProgress = (holdProgress + dt / holdNeededSec).coerceAtMost(1f)
                if (holdProgress >= 1f) {
                    holdProgress = 0f
                    dotX = 0f
                    dotVel = 0f
                    if (level == 3) cb.onCompleteMiniGame() else cb.onFarmToken(1, -1)
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val padX = 24.dp.toPx()
                    val barW = size.width - padX * 2f
                    val barY = size.height * 0.56f
                    fun toPx(v: Float) = padX + ((v + 1f) * 0.5f) * barW

                    // Subtle gust direction indicator above beam
                    val gustLen = (gust * 46.dp.toPx()).coerceIn(-56.dp.toPx(), 56.dp.toPx())
                    drawLine(
                        color = UnverifiedPalette.CyanGlow.copy(alpha = 0.65f),
                        start = Offset(size.width / 2f, size.height * 0.24f),
                        end = Offset(size.width / 2f + gustLen, size.height * 0.24f),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    // Target band
                    val bLeft = toPx((bandCenter - bandHalfWidth).coerceAtLeast(-1f))
                    val bRight = toPx((bandCenter + bandHalfWidth).coerceAtMost(1f))
                    val inside = abs(dotX - bandCenter) <= bandHalfWidth
                    drawRoundRect(
                        color = if (inside) UnverifiedPalette.EmeraldGlow.copy(alpha = 0.25f) else UnverifiedPalette.Brass.copy(alpha = 0.15f),
                        topLeft = Offset(bLeft, barY - 26.dp.toPx()),
                        size = Size((bRight - bLeft).coerceAtLeast(8f), 52.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx())
                    )

                    // Flat balance bar
                    drawLine(UnverifiedPalette.AlabasterMuted, Offset(padX, barY), Offset(padX + barW, barY), 4.dp.toPx(), StrokeCap.Round)
                    // Danger edge caps
                    drawCircle(UnverifiedPalette.CrimsonAlert, 4.dp.toPx(), Offset(padX, barY))
                    drawCircle(UnverifiedPalette.CrimsonAlert, 4.dp.toPx(), Offset(padX + barW, barY))

                    // Rolling white dot
                    val px = toPx(dotX)
                    drawCircle(
                        color = if (inside) UnverifiedPalette.Alabaster else UnverifiedPalette.AmberGlow,
                        radius = 12.dp.toPx(),
                        center = Offset(px, barY - 14.dp.toPx())
                    )
                }
            }

            MinimalProgressBar(fraction = holdProgress)
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Tilt Left", "Tilt Right"),
            onPress = { idx ->
                cb.onInternalTap()
                val impulse = if (level == 1) 0.42f else 0.52f
                dotVel += if (idx == 0) -impulse else impulse
            }
        )
    }
}

// ==================== PAGE 9: PAPER PEEL (3 LEVELS) ====================

private data class PaperSheet(val kind: Int, val hp: Int) // 0=White (Peel x1), 1=Red (Shred), 2=Yellow Heavy (Peel x3)

@Composable
fun PaperPeelGame(
    level: Int,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(909 + level * 53) }
    val totalSheets = when (level) {
        1 -> 10
        2 -> 15
        else -> 30
    }

    fun generateStack(): List<PaperSheet> {
        val list = mutableListOf<PaperSheet>()
        var i = 0
        while (i < totalSheets) {
            val roll = rng.nextInt(100)
            when {
                level == 3 && roll < 24 -> {
                    list.add(PaperSheet(kind = 2, hp = 3))
                    i++
                }
                roll < (if (level == 1) 30 else 44) -> {
                    list.add(PaperSheet(kind = 1, hp = 1))
                    i++
                    if (level >= 2 && i < totalSheets && rng.nextInt(100) < 48) {
                        list.add(PaperSheet(kind = 1, hp = 1)) // Back-to-back red!
                        i++
                    }
                }
                else -> {
                    list.add(PaperSheet(kind = 0, hp = 1))
                    i++
                }
            }
        }
        return list
    }

    var stack by remember(level) { mutableStateOf(generateStack()) }
    var topIdx by remember(level) { mutableIntStateOf(0) }
    var topHp by remember(level) { mutableIntStateOf(stack.first().hp) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val cardW = size.width * 0.54f
                    val cardH = size.height * 0.56f

                    // Render upcoming 3 sheets underneath for tactile stack depth
                    val visibleCount = (stack.size - topIdx).coerceAtMost(4)
                    for (depth in (visibleCount - 1) downTo 0) {
                        val sheet = stack[topIdx + depth]
                        val offset = depth * 6.dp.toPx()
                        val col = when (sheet.kind) {
                            1 -> UnverifiedPalette.CrimsonAlert
                            2 -> UnverifiedPalette.AmberGlow
                            else -> UnverifiedPalette.Alabaster
                        }
                        drawRoundRect(
                            color = col.copy(alpha = if (depth == 0) 1f else 0.35f),
                            topLeft = Offset(cx - cardW / 2f + offset, cy - cardH / 2f + offset),
                            size = Size(cardW, cardH),
                            cornerRadius = CornerRadius(12.dp.toPx())
                        )
                        if (depth == 0) {
                            // Subtle lines on sheet + 3-pip HP indicator on Yellow heavy sheets
                            val ink = UnverifiedPalette.DeepCharcoal.copy(alpha = 0.35f)
                            drawLine(ink, Offset(cx - cardW * 0.3f, cy - cardH * 0.2f), Offset(cx + cardW * 0.3f, cy - cardH * 0.2f), 3.dp.toPx(), StrokeCap.Round)
                            drawLine(ink, Offset(cx - cardW * 0.3f, cy), Offset(cx + cardW * 0.15f, cy), 3.dp.toPx(), StrokeCap.Round)
                            if (sheet.kind == 2) {
                                for (p in 0 until 3) {
                                    val px = cx + (p - 1) * 18.dp.toPx()
                                    drawCircle(
                                        color = if (p < topHp) UnverifiedPalette.DeepCharcoal else UnverifiedPalette.DeepCharcoal.copy(alpha = 0.2f),
                                        radius = 5.dp.toPx(),
                                        center = Offset(px, cy + cardH * 0.26f)
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "$topIdx / $totalSheets",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = UnverifiedPalette.AlabasterMuted,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                )
            }

            MinimalProgressBar(fraction = topIdx.toFloat() / totalSheets.toFloat())
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Peel", "Shred"),
            accentColors = listOf(UnverifiedPalette.Alabaster, UnverifiedPalette.CrimsonAlert),
            onPress = { idx ->
                cb.onInternalTap()
                val cur = stack.getOrNull(topIdx) ?: return@MiniGameButtonRow
                val isPeel = idx == 0
                val correct = (cur.kind == 1 && !isPeel) || (cur.kind != 1 && isPeel)
                if (correct) {
                    if (topHp > 1) {
                        topHp -= 1
                    } else {
                        val next = topIdx + 1
                        if (next >= stack.size) {
                            stack = generateStack()
                            topIdx = 0
                            topHp = stack.first().hp
                            if (level == 3) cb.onCompleteMiniGame() else cb.onFarmToken(1, -1)
                        } else {
                            topIdx = next
                            topHp = stack[next].hp
                        }
                    }
                } else {
                    stack = generateStack()
                    topIdx = 0
                    topHp = stack.first().hp
                    cb.onRedXMistake()
                }
            }
        )
    }
}

// ==================== PAGE 10: SCANNER SHAFT (3 LEVELS) ====================

private data class LaserBeam(val y: Float, val vel: Float)

@Composable
fun ScannerShaftGame(
    level: Int,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(1010 + level * 59) }

    val shaftHeightUnits = if (level == 3) 2.0f else 1.0f // Double-height shaft on L3
    var playerY by remember(level) { mutableFloatStateOf(0.05f) } // 0f bottom -> shaftHeightUnits top
    var brakeHoldTimer by remember(level) { mutableFloatStateOf(0f) }
    val beams = remember(level) {
        mutableStateListOf<LaserBeam>().apply {
            add(LaserBeam(y = 0.62f, vel = -0.38f))
            if (level >= 2) add(LaserBeam(y = 0.28f, vel = 0.34f))
        }
    }

    LaunchedEffect(level) {
        var lastNs = System.nanoTime()
        var reverseTimer = 2.0f
        val gravity = if (level == 3) 0.24f else 0.14f
        while (true) {
            delay(16L)
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = now

            if (brakeHoldTimer > 0f) {
                brakeHoldTimer = (brakeHoldTimer - dt).coerceAtLeast(0f)
            } else {
                playerY = (playerY - gravity * dt).coerceAtLeast(0.04f)
            }

            if (level == 3) {
                reverseTimer -= dt
                if (reverseTimer <= 0f) {
                    reverseTimer = rng.nextFloat() * 1.4f + 1.4f
                    val idx = rng.nextInt(beams.size)
                    beams[idx] = beams[idx].copy(vel = -beams[idx].vel)
                }
            }

            val normPlayerY = (playerY / shaftHeightUnits).coerceIn(0f, 1f)
            var hit = false
            for (i in beams.indices) {
                val b = beams[i]
                var ny = b.y + b.vel * dt
                var nv = b.vel
                if (ny < 0.14f) { ny = 0.14f; nv = abs(nv) }
                if (ny > 0.90f) { ny = 0.90f; nv = -abs(nv) }
                beams[i] = LaserBeam(ny, nv)

                // Sweeping beam collides ONLY if player is NOT braked/shielded or hits while moving through beam!
                // Spec: "tap Brake to freeze in place whenever a horizontal red scanner beam sweeps across.
                // Touching a beam flashes a red X and drops you to the bottom."
                if (abs(ny - normPlayerY) < 0.045f && brakeHoldTimer <= 0f) {
                    hit = true
                }
            }

            if (hit) {
                playerY = 0.05f
                brakeHoldTimer = 0f
                cb.onRedXMistake()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val shaftLeft = size.width * 0.25f
                    val shaftRight = size.width * 0.75f
                    val topY = 20.dp.toPx()
                    val botY = size.height - 20.dp.toPx()
                    fun toScreenY(normY: Float) = botY - normY * (botY - topY)

                    // Shaft walls & exit goal line
                    drawLine(UnverifiedPalette.Hairline, Offset(shaftLeft, topY), Offset(shaftLeft, botY), 2.dp.toPx())
                    drawLine(UnverifiedPalette.Hairline, Offset(shaftRight, topY), Offset(shaftRight, botY), 2.dp.toPx())
                    drawLine(UnverifiedPalette.BrassBright, Offset(shaftLeft, topY), Offset(shaftRight, topY), 3.dp.toPx())

                    // Sweeping horizontal red scanner beams
                    for (b in beams) {
                        val by = toScreenY(b.y)
                        drawLine(UnverifiedPalette.CrimsonAlert.copy(alpha = 0.3f), Offset(shaftLeft, by), Offset(shaftRight, by), 10.dp.toPx())
                        drawLine(UnverifiedPalette.CrimsonAlert, Offset(shaftLeft, by), Offset(shaftRight, by), 3.dp.toPx())
                    }

                    // Climbing marker (cyan brake shield ring when braked!)
                    val normY = (playerY / shaftHeightUnits).coerceIn(0f, 1f)
                    val py = toScreenY(normY)
                    val cx = size.width / 2f
                    if (brakeHoldTimer > 0f) {
                        drawCircle(UnverifiedPalette.CyanGlow.copy(alpha = 0.35f), 20.dp.toPx(), Offset(cx, py))
                        drawCircle(UnverifiedPalette.CyanGlow, 17.dp.toPx(), Offset(cx, py), style = Stroke(2.dp.toPx()))
                    }
                    drawCircle(UnverifiedPalette.Alabaster, 11.dp.toPx(), Offset(cx, py))
                }
            }
            MinimalProgressBar(fraction = (playerY / shaftHeightUnits).coerceIn(0f, 1f))
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Climb", "Brake"),
            accentColors = listOf(UnverifiedPalette.Alabaster, if (brakeHoldTimer > 0f) UnverifiedPalette.CyanGlow else UnverifiedPalette.AlabasterMuted),
            onPress = { idx ->
                cb.onInternalTap()
                if (idx == 0) {
                    brakeHoldTimer = 0f
                    val step = if (level == 3) 0.11f else 0.095f
                    playerY += step
                    if (playerY >= shaftHeightUnits) {
                        playerY = 0.05f
                        if (level == 3) cb.onCompleteMiniGame() else cb.onFarmToken(1, -1)
                    }
                } else {
                    // Brake freezes marker & activates scanner immunity window (~0.65s per tap!)
                    brakeHoldTimer = 0.65f
                }
            }
        )
    }
}
