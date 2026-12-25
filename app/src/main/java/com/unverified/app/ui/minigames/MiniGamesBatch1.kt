package com.unverified.app.ui.minigames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableLongStateOf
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
import com.unverified.app.data.PersistedMiniGameProgress
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// ==================== PAGE 15 LEVEL 1 HELPER: PING TRAP ====================

private data class BotCrumb(val x: Float, val y: Float, val ageSec: Float)

@Composable
fun PingTrapGame(
    callbacks: MiniGameCallbacks,
    poolIndex: Int = 0
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(poolIndex) { Random(101 + poolIndex * 17) }
    val level = 2

    // Level 1 & Level 2 (plus Page 15 Level 1 Ping Trap!)
    var botX by remember(level) { mutableFloatStateOf(0.22f) }
    var botY by remember(level) { mutableFloatStateOf(0.24f) }
    var vx by remember(level) { mutableFloatStateOf(0.28f) }
    var vy by remember(level) { mutableFloatStateOf(0.21f) }
    var catchFlash by remember(level) { mutableFloatStateOf(0f) }
    val crumbs = remember(level) { mutableStateListOf<BotCrumb>() }
    val isFast = level >= 2 || poolIndex >= 0

    LaunchedEffect(level, poolIndex) {
        var lastNs = System.nanoTime()
        while (true) {
            delay(16L)
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = now

            if (catchFlash > 0f) catchFlash = (catchFlash - dt * 3f).coerceAtLeast(0f)

            // Age crumbs; stale crumbs (>2.4s) in fast mode repel the bot!
            for (i in crumbs.indices.reversed()) {
                val aged = crumbs[i].ageSec + dt
                if (aged > 5.0f) crumbs.removeAt(i)
                else crumbs[i] = crumbs[i].copy(ageSec = aged)
            }

            // Jittery bot drift + attraction/recoil from crumbs
            val jitter = if (isFast) 1.35f else 0.78f
            vx += (rng.nextFloat() - 0.5f) * jitter * dt
            vy += (rng.nextFloat() - 0.5f) * jitter * dt

            for (c in crumbs) {
                val dx = c.x - botX
                val dy = c.y - botY
                val dist = hypot(dx, dy).coerceAtLeast(0.03f)
                val stale = isFast && c.ageSec > 2.4f
                val force = if (stale) -0.95f else (if (isFast) 1.35f else 1.05f)
                vx += (dx / dist) * force * dt
                vy += (dy / dist) * force * dt
            }

            // Clamp speed
            val maxSpeed = if (isFast) 0.58f else 0.36f
            val spd = hypot(vx, vy)
            if (spd > maxSpeed) {
                vx = (vx / spd) * maxSpeed
                vy = (vy / spd) * maxSpeed
            }

            botX += vx * dt
            botY += vy * dt
            if (botX < 0.08f) { botX = 0.08f; vx = abs(vx) }
            if (botX > 0.92f) { botX = 0.92f; vx = -abs(vx) }
            if (botY < 0.08f) { botY = 0.08f; vy = abs(vy) }
            if (botY > 0.92f) { botY = 0.92f; vy = -abs(vy) }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(UnverifiedPalette.DeepCharcoal)
                .border(1.5.dp, if (catchFlash > 0f) UnverifiedPalette.EmeraldGlow else UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val targetR = size.minDimension * 0.145f

                // Fixed center crosshair
                val inZone = hypot(botX - 0.5f, botY - 0.5f) <= 0.155f
                val crossCol = if (inZone) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline
                drawCircle(crossCol, targetR, Offset(cx, cy), style = Stroke(2.dp.toPx()))
                drawLine(crossCol, Offset(cx - targetR * 1.45f, cy), Offset(cx + targetR * 1.45f, cy), 1.5.dp.toPx())
                drawLine(crossCol, Offset(cx, cy - targetR * 1.45f), Offset(cx, cy + targetR * 1.45f), 1.5.dp.toPx())

                // Active crumbs (fresh = bright brass, stale = dim crimson-amber in L2)
                for (c in crumbs) {
                    val stale = isFast && c.ageSec > 2.4f
                    drawCircle(
                        color = if (stale) UnverifiedPalette.CrimsonAlert.copy(alpha = 0.55f) else UnverifiedPalette.BrassBright,
                        radius = 4.5.dp.toPx(),
                        center = Offset(c.x * size.width, c.y * size.height)
                    )
                }

                // Jittery Bot icon (minimalist geometric square-head bot with antenna)
                val bx = botX * size.width
                val by = botY * size.height
                val br = 14.dp.toPx()
                val botCol = if (inZone) UnverifiedPalette.EmeraldGlow else UnverifiedPalette.Alabaster
                drawRoundRect(
                    color = botCol,
                    topLeft = Offset(bx - br, by - br * 0.85f),
                    size = Size(br * 2f, br * 1.7f),
                    cornerRadius = CornerRadius(5.dp.toPx())
                )
                drawLine(botCol, Offset(bx, by - br * 0.85f), Offset(bx, by - br * 1.45f), 2.dp.toPx())
                drawCircle(botCol, 3.dp.toPx(), Offset(bx, by - br * 1.5f))
                drawCircle(UnverifiedPalette.DeepCharcoal, 2.6.dp.toPx(), Offset(bx - br * 0.42f, by - br * 0.1f))
                drawCircle(UnverifiedPalette.DeepCharcoal, 2.6.dp.toPx(), Offset(bx + br * 0.42f, by - br * 0.1f))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Crumb", "Trap"),
            onPress = { idx ->
                cb.onInternalTap()
                if (idx == 0) {
                    // Drop crumb near center (max 5 active crumbs)
                    if (crumbs.size >= 5) crumbs.removeAt(0)
                    val cx = 0.5f + (rng.nextFloat() - 0.5f) * 0.14f
                    val cy = 0.5f + (rng.nextFloat() - 0.5f) * 0.14f
                    crumbs.add(BotCrumb(cx, cy, 0f))
                } else {
                    // Tap Trap!
                    val dist = hypot(botX - 0.5f, botY - 0.5f)
                    if (dist <= 0.165f) {
                        catchFlash = 1f
                        crumbs.clear()
                        // Respawn bot away from center
                        val angle = rng.nextFloat() * 2f * PI.toFloat()
                        botX = (0.5f + cos(angle) * 0.36f).coerceIn(0.12f, 0.88f)
                        botY = (0.5f + sin(angle) * 0.36f).coerceIn(0.12f, 0.88f)
                        cb.onFarmToken(1, poolIndex)
                    } else {
                        crumbs.clear()
                        cb.onRedXMistake()
                    }
                }
            }
        )
    }
}

// ==================== PAGE 2: OPPOSITE STAMP (3 LEVELS) ====================

@Composable
fun OppositeStampGame(
    level: Int,
    callbacks: MiniGameCallbacks,
    poolIndex: Int = -1 // -1 for Page 2, 1 for Page 15 Inverse Seal reuse!
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(202 + level * 29) }
    val targetSlices = when {
        poolIndex >= 0 -> 12
        level == 1 -> 8
        level == 2 -> 12
        else -> 20
    }
    val allowGold = (level == 3 && poolIndex < 0)

    var stacked by remember(level) { mutableIntStateOf(0) }
    var cueSide by remember(level) { mutableIntStateOf(if (rng.nextBoolean()) 0 else 1) } // 0=Left, 1=Right
    var isGold by remember(level) { mutableStateOf(false) }
    var flashTick by remember(level) { mutableLongStateOf(0L) }

    fun spawnNextCue() {
        // Level 2+ favors frequent consecutive same-side cues
        cueSide = if (level >= 2 && rng.nextInt(100) < 62) cueSide else (if (rng.nextBoolean()) 0 else 1)
        isGold = allowGold && rng.nextInt(100) < 34
        flashTick++
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(UnverifiedPalette.DeepCharcoal)
                .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Left / Right side cue flash indicator (White = Opposite, Gold = Same!)
                val cueColor = if (isGold) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster
                val cueX = if (cueSide == 0) w * 0.16f else w * 0.84f
                drawCircle(cueColor.copy(alpha = 0.22f), 34.dp.toPx(), Offset(cueX, h * 0.48f))
                drawCircle(cueColor, 18.dp.toPx(), Offset(cueX, h * 0.48f))
                if (isGold) {
                    drawCircle(UnverifiedPalette.DeepCharcoal, 7.dp.toPx(), Offset(cueX, h * 0.48f))
                }

                // Center stacking verification seal slices
                val stackW = w * 0.34f
                val maxH = h * 0.78f
                val sliceH = (maxH / targetSlices).coerceAtMost(20.dp.toPx())
                val baseY = h * 0.88f
                for (i in 0 until targetSlices) {
                    val y = baseY - (i + 1) * (sliceH + 2.dp.toPx())
                    val filled = i < stacked
                    drawRoundRect(
                        color = if (filled) UnverifiedPalette.BrassBright else UnverifiedPalette.SurfaceElevated,
                        topLeft = Offset((w - stackW) / 2f, y),
                        size = Size(stackW, sliceH),
                        cornerRadius = CornerRadius(4.dp.toPx())
                    )
                }
            }

            Text(
                text = "$stacked / $targetSlices",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = UnverifiedPalette.AlabasterMuted,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Left Stamp", "Right Stamp"),
            onPress = { pressedSide ->
                cb.onInternalTap()
                val expectedSide = if (isGold) cueSide else (1 - cueSide)
                if (pressedSide == expectedSide) {
                    val next = stacked + 1
                    if (next >= targetSlices) {
                        stacked = 0
                        if (level == 3 && poolIndex < 0) {
                            cb.onCompleteMiniGame()
                        } else {
                            cb.onFarmToken(1, poolIndex)
                        }
                    } else {
                        stacked = next
                    }
                    spawnNextCue()
                } else {
                    stacked = 0
                    cb.onRedXMistake()
                    spawnNextCue()
                }
            }
        )
    }
}

// ==================== PAGE 3: FIREWALL LANES (3 LEVELS) ====================

private data class SpamObstacle(
    val x: Float,          // 0f (left) -> 1f (right player line)
    val lane: Float,       // 0f, 1f, 2f (can bob smoothly in L3)
    val isSweeper: Boolean = false,
    val phase: Float = 0f
)

@Composable
fun FirewallLanesGame(
    level: Int,
    callbacks: MiniGameCallbacks,
    poolIndex: Int = -1 // -1 for Page 3, 2 for Page 15 Packet Sprint reuse!
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(303 + level * 31) }

    var playerLane by remember(level) { mutableIntStateOf(1) } // 0=Top, 1=Mid, 2=Bottom
    var barProgress by remember(level) { mutableFloatStateOf(0f) }
    val obstacles = remember(level) { mutableStateListOf<SpamObstacle>() }

    val durationSec = when {
        poolIndex >= 0 -> 10.5f
        level == 1 -> 9.0f
        level == 2 -> 11.0f
        else -> 15.0f
    }
    val scrollSpeed = when {
        poolIndex >= 0 -> 0.62f
        level == 1 -> 0.44f
        level == 2 -> 0.58f
        else -> 0.68f
    }
    val spawnIntervalSec = when {
        poolIndex >= 0 -> 0.85f
        level == 1 -> 1.15f
        level == 2 -> 0.90f
        else -> 0.78f
    }

    LaunchedEffect(level, poolIndex) {
        var lastNs = System.nanoTime()
        var spawnTimer = 0.5f
        var elapsed = 0f
        while (true) {
            delay(16L)
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = now
            elapsed += dt

            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                spawnTimer = spawnIntervalSec
                val doubleWall = (level >= 2 || poolIndex >= 0) && rng.nextInt(100) < 55
                val sweeper = (level == 3 && poolIndex < 0) && rng.nextInt(100) < 35
                if (sweeper) {
                    obstacles.add(SpamObstacle(x = -0.05f, lane = 1f, isSweeper = true, phase = rng.nextFloat() * 6.28f))
                } else if (doubleWall) {
                    val gapLane = rng.nextInt(3)
                    for (l in 0..2) {
                        if (l != gapLane) obstacles.add(SpamObstacle(x = -0.05f, lane = l.toFloat()))
                    }
                } else {
                    obstacles.add(SpamObstacle(x = -0.05f, lane = rng.nextInt(3).toFloat()))
                }
            }

            var hit = false
            for (i in obstacles.indices.reversed()) {
                val o = obstacles[i]
                val nx = o.x + scrollSpeed * dt
                val nLane = if (o.isSweeper) 1f + sin(elapsed * 3.4f + o.phase) * 0.95f else o.lane
                if (nx > 1.08f) {
                    obstacles.removeAt(i)
                } else {
                    obstacles[i] = o.copy(x = nx, lane = nLane)
                    // Player marker sits at x = 0.84f
                    if (abs(nx - 0.84f) < 0.065f && abs(nLane - playerLane.toFloat()) < 0.45f) {
                        hit = true
                    }
                }
            }

            if (hit) {
                barProgress = 0f
                obstacles.clear()
                spawnTimer = 0.7f
                cb.onRedXMistake()
            } else {
                barProgress = (barProgress + dt / durationSec).coerceAtMost(1f)
                if (barProgress >= 1f) {
                    barProgress = 0f
                    obstacles.clear()
                    if (level == 3 && poolIndex < 0) {
                        cb.onCompleteMiniGame()
                    } else {
                        cb.onFarmToken(1, poolIndex)
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val laneH = size.height / 3f
                    // Lane dividers
                    for (i in 1..2) {
                        drawLine(UnverifiedPalette.Hairline.copy(alpha = 0.45f), Offset(0f, laneH * i), Offset(size.width, laneH * i), 1.dp.toPx())
                    }
                    // Obstacles
                    for (o in obstacles) {
                        val ox = o.x * size.width
                        val oy = (o.lane + 0.5f) * laneH
                        val bw = 24.dp.toPx()
                        val bh = laneH * 0.58f
                        drawRoundRect(
                            color = if (o.isSweeper) Color(0xFFFF4D4D) else UnverifiedPalette.CrimsonAlert,
                            topLeft = Offset(ox - bw / 2f, oy - bh / 2f),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(6.dp.toPx())
                        )
                    }
                    // Player marker on right
                    val px = size.width * 0.84f
                    val py = (playerLane + 0.5f) * laneH
                    drawCircle(UnverifiedPalette.Alabaster, 13.dp.toPx(), Offset(px, py))
                    drawCircle(UnverifiedPalette.BrassBright, 5.dp.toPx(), Offset(px, py))
                }
            }

            MinimalProgressBar(fraction = barProgress)
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Up", "Down"),
            onPress = { idx ->
                cb.onInternalTap()
                playerLane = if (idx == 0) (playerLane - 1).coerceAtLeast(0) else (playerLane + 1).coerceAtMost(2)
            }
        )
    }
}

// ==================== PAGE 4: CROSSWALK FREEZE (3 LEVELS) ====================

private enum class BulbState { GREEN, YELLOW, RED }

@Composable
fun CrosswalkFreezeGame(
    level: Int,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(404 + level * 37) }

    val stepsNeeded = if (level == 3) 28 else 14
    var stepPos by remember(level) { mutableIntStateOf(0) }
    var frozen by remember(level) { mutableStateOf(true) }
    var bulb by remember(level) { mutableStateOf(BulbState.GREEN) }
    var l3Crossings by remember(level) { mutableIntStateOf(0) }

    LaunchedEffect(level) {
        while (true) {
            // Green phase
            bulb = BulbState.GREEN
            val fakeShortGreen = level >= 2 && rng.nextInt(100) < 35
            val greenMs = when {
                fakeShortGreen -> rng.nextLong(380L, 560L)
                level == 1 -> rng.nextLong(1400L, 2300L)
                level == 2 -> rng.nextLong(1000L, 1800L)
                else -> rng.nextLong(950L, 1750L)
            }
            delay(greenMs)

            // Yellow warning (L3 skips yellow randomly!)
            val skipYellow = level == 3 && rng.nextInt(100) < 42
            if (!skipYellow) {
                bulb = BulbState.YELLOW
                val yellowMs = if (level == 1) 650L else 420L
                delay(yellowMs)
            }

            // Red phase! If player failed to press Freeze and has stepped off curb, trigger grace check
            bulb = BulbState.RED
            delay(220L) // Brief human reaction grace window
            if (!frozen && stepPos > 0) {
                stepPos = 0
                frozen = true
                cb.onRedXMistake()
            }
            val redMs = rng.nextLong(950L, 1550L)
            delay(redMs)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(UnverifiedPalette.DeepCharcoal)
                .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                // Traffic light bulb at top center
                val bulbCol = when (bulb) {
                    BulbState.GREEN -> UnverifiedPalette.EmeraldGlow
                    BulbState.YELLOW -> UnverifiedPalette.AmberGlow
                    BulbState.RED -> UnverifiedPalette.CrimsonAlert
                }
                drawCircle(bulbCol.copy(alpha = 0.25f), 38.dp.toPx(), Offset(cx, 54.dp.toPx()))
                drawCircle(bulbCol, 22.dp.toPx(), Offset(cx, 54.dp.toPx()))

                // Crosswalk zebra stripes across lower half
                val laneY = size.height * 0.72f
                val startX = size.width * 0.1f
                val endX = size.width * 0.9f
                for (i in 0..7) {
                    val sx = startX + (endX - startX) * (i / 8f)
                    drawRoundRect(
                        color = UnverifiedPalette.SurfaceElevated,
                        topLeft = Offset(sx, laneY - 22.dp.toPx()),
                        size = Size((endX - startX) / 12f, 44.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
                // Finish mark line on right
                drawLine(UnverifiedPalette.BrassBright, Offset(endX, laneY - 32.dp.toPx()), Offset(endX, laneY + 32.dp.toPx()), 3.dp.toPx())

                // Small minimalist walker figure
                val frac = (stepPos.toFloat() / stepsNeeded.toFloat()).coerceIn(0f, 1f)
                val fx = startX + (endX - startX) * frac
                val figCol = if (frozen) UnverifiedPalette.CyanGlow else UnverifiedPalette.Alabaster
                drawCircle(figCol, 8.dp.toPx(), Offset(fx, laneY - 16.dp.toPx()))
                drawLine(figCol, Offset(fx, laneY - 8.dp.toPx()), Offset(fx, laneY + 12.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
                val stride = if (frozen) 2.dp.toPx() else if (stepPos % 2 == 0) 9.dp.toPx() else -9.dp.toPx()
                drawLine(figCol, Offset(fx, laneY + 12.dp.toPx()), Offset(fx + stride, laneY + 24.dp.toPx()), 2.6.dp.toPx(), StrokeCap.Round)
                drawLine(figCol, Offset(fx, laneY + 12.dp.toPx()), Offset(fx - stride, laneY + 24.dp.toPx()), 2.6.dp.toPx(), StrokeCap.Round)
            }

            if (level == 3) {
                Text(
                    text = "$l3Crossings / 3",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = UnverifiedPalette.BrassBright,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Step", "Freeze"),
            accentColors = listOf(
                if (bulb == BulbState.GREEN) UnverifiedPalette.EmeraldGlow else UnverifiedPalette.AlabasterMuted,
                if (frozen) UnverifiedPalette.CyanGlow else UnverifiedPalette.AlabasterMuted
            ),
            onPress = { idx ->
                cb.onInternalTap()
                if (idx == 0) {
                    if (bulb == BulbState.RED) {
                        stepPos = 0
                        frozen = true
                        cb.onRedXMistake()
                    } else {
                        frozen = false
                        val next = stepPos + 1
                        if (next >= stepsNeeded) {
                            stepPos = 0
                            frozen = true
                            if (level == 3) {
                                l3Crossings++
                                if (l3Crossings >= 3) {
                                    l3Crossings = 0
                                    cb.onCompleteMiniGame()
                                }
                            } else {
                                cb.onFarmToken(1, -1)
                            }
                        } else {
                            stepPos = next
                        }
                    }
                } else {
                    frozen = true
                }
            }
        )
    }
}

// ==================== PAGE 5: INBOX CATCH (3 LEVELS) ====================

private data class FallingItem(val lane: Int, val y: Float, val isSpam: Boolean)

@Composable
fun InboxCatchGame(
    level: Int,
    progress: PersistedMiniGameProgress,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(505 + level * 41) }

    if (level == 3) {
        // Level 3: Rapidly tap to dump farmed crates into verification shredder, pausing during red spam warnings!
        val targetCrates = 22
        val fed = progress.feederBars.getOrElse(0) { 0 }
        val banked = progress.availableTokens
        var redWarning by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            while (true) {
                redWarning = false
                delay(rng.nextLong(1100L, 2200L))
                redWarning = true
                delay(rng.nextLong(700L, 1200L))
            }
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(1.5.dp, if (redWarning) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${((fed * 100) / targetCrates).coerceAtMost(100)}%",
                        fontSize = 44.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (redWarning) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.Alabaster
                    )
                    MinimalProgressBar(
                        fraction = fed.toFloat() / targetCrates.toFloat(),
                        barColor = if (redWarning) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.BrassBright
                    )
                    Text(
                        text = "$fed / $targetCrates  •  CRATES: $banked",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (banked == 0 && fed < targetCrates) UnverifiedPalette.AmberGlow else UnverifiedPalette.AlabasterMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            MiniGameButtonRow(
                labels = listOf("Left", "Right"),
                warningFlash = redWarning,
                onPress = {
                    cb.onInternalTap()
                    if (redWarning) {
                        val knocked = (fed - 1).coerceAtLeast(0)
                        cb.onUpdateFeederBars(listOf(knocked, 0, 0, 0))
                        cb.onRedXMistake()
                    } else if (fed < targetCrates && cb.onConsumeToken(1, -1)) {
                        val next = fed + 1
                        cb.onUpdateFeederBars(listOf(next, 0, 0, 0))
                        if (next >= targetCrates) cb.onCompleteMiniGame()
                    }
                }
            )
        }
        return
    }

    // Level 1 & Level 2: Catch 8 (or 10) white checkmarks across 3 columns without touching red or dropping a checkmark
    val targetCatches = if (level == 1) 8 else 10
    var trayLane by remember(level) { mutableIntStateOf(1) }
    var caught by remember(level) { mutableIntStateOf(0) }
    val items = remember(level) { mutableStateListOf<FallingItem>() }

    LaunchedEffect(level) {
        var lastNs = System.nanoTime()
        var spawnTimer = 0.45f
        val fallSpeed = if (level == 1) 0.44f else 0.56f
        val spawnGap = if (level == 1) 0.95f else 0.78f

        while (true) {
            delay(16L)
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = now

            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                spawnTimer = spawnGap
                val checkLane = rng.nextInt(3)
                items.add(FallingItem(lane = checkLane, y = -0.05f, isSpam = false))
                if (level == 2 || rng.nextInt(100) < 48) {
                    val otherLanes = (0..2).filter { it != checkLane }
                    val spamLane = otherLanes[rng.nextInt(otherLanes.size)]
                    items.add(FallingItem(lane = spamLane, y = if (level == 2) -0.14f else -0.05f, isSpam = true))
                }
            }

            var failed = false
            for (i in items.indices.reversed()) {
                val it = items[i]
                val ny = it.y + fallSpeed * dt
                if (ny >= 0.84f && ny <= 0.94f && it.lane == trayLane) {
                    items.removeAt(i)
                    if (it.isSpam) {
                        failed = true
                        break
                    } else {
                        caught++
                        if (caught >= targetCatches) {
                            caught = 0
                            items.clear()
                            cb.onFarmToken(1, -1)
                            break
                        }
                    }
                } else if (ny > 0.96f) {
                    items.removeAt(i)
                    if (!it.isSpam) {
                        failed = true
                        break
                    }
                } else {
                    items[i] = it.copy(y = ny)
                }
            }

            if (failed) {
                caught = 0
                items.clear()
                spawnTimer = 0.65f
                cb.onRedXMistake()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val colW = size.width / 3f
                    for (i in 1..2) {
                        drawLine(UnverifiedPalette.Hairline.copy(alpha = 0.45f), Offset(colW * i, 0f), Offset(colW * i, size.height), 1.dp.toPx())
                    }
                    // Falling checkmarks & red spam icons
                    for (item in items) {
                        val ix = (item.lane + 0.5f) * colW
                        val iy = item.y * size.height
                        if (item.isSpam) {
                            val r = 11.dp.toPx()
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(ix - r, iy - r), Offset(ix + r, iy + r), 3.dp.toPx(), StrokeCap.Round)
                            drawLine(UnverifiedPalette.CrimsonAlert, Offset(ix + r, iy - r), Offset(ix - r, iy + r), 3.dp.toPx(), StrokeCap.Round)
                        } else {
                            val p = Path().apply {
                                moveTo(ix - 10.dp.toPx(), iy)
                                lineTo(ix - 2.dp.toPx(), iy + 8.dp.toPx())
                                lineTo(ix + 12.dp.toPx(), iy - 8.dp.toPx())
                            }
                            drawPath(p, UnverifiedPalette.Alabaster, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                        }
                    }

                    // Catch tray at bottom
                    val tx = (trayLane + 0.5f) * colW
                    val ty = size.height * 0.89f
                    drawRoundRect(
                        color = UnverifiedPalette.BrassBright,
                        topLeft = Offset(tx - colW * 0.34f, ty - 7.dp.toPx()),
                        size = Size(colW * 0.68f, 14.dp.toPx()),
                        cornerRadius = CornerRadius(6.dp.toPx())
                    )
                }
            }
            MinimalProgressBar(fraction = caught.toFloat() / targetCatches.toFloat())
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Left", "Right"),
            onPress = { idx ->
                cb.onInternalTap()
                trayLane = if (idx == 0) (trayLane - 1).coerceAtLeast(0) else (trayLane + 1).coerceAtMost(2)
            }
        )
    }
}
