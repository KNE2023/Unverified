package com.unverified.app.ui.minigames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import com.unverified.app.data.PersistedMiniGameProgress
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ==================== PAGE 11: GLITCH WATCH (5 LEVELS) ====================

private enum class FaceState { NORMAL, WINK, BLUE_DECOY, RED_GLITCH }

@Composable
fun GlitchWatchGame(
    level: Int,
    progress: PersistedMiniGameProgress,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(1111 + level * 29) }

    if (level == 5) {
        // Level 5: Rapidly tap Left/Center/Right to feed farmed logs into 3 parallel containment bars (18 each = 54)
        val perBarTarget = 18
        val bars = listOf(
            progress.feederBars.getOrElse(0) { 0 },
            progress.feederBars.getOrElse(1) { 0 },
            progress.feederBars.getOrElse(2) { 0 }
        )
        val banked = progress.availableTokens

        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "LOGS BANKED: $banked",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (banked == 0 && bars.any { it < perBarTarget }) UnverifiedPalette.AmberGlow else UnverifiedPalette.BrassBright
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        bars.forEach { count ->
                            val frac = (count.toFloat() / perBarTarget.toFloat()).coerceIn(0f, 1f)
                            Column(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Text(
                                    text = "${(frac * 100).toInt()}%",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (count >= perBarTarget) UnverifiedPalette.EmeraldGlow else UnverifiedPalette.AlabasterMuted
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(UnverifiedPalette.CanvasCharcoal)
                                        .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(frac)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (count >= perBarTarget) UnverifiedPalette.EmeraldGlow else UnverifiedPalette.BrassBright)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            MiniGameButtonRow(
                labels = listOf("Left", "Center", "Right"),
                onPress = { idx ->
                    cb.onInternalTap()
                    if (bars[idx] < perBarTarget && cb.onConsumeToken(1, -1)) {
                        val next = bars.toMutableList()
                        next[idx] = next[idx] + 1
                        cb.onUpdateFeederBars(listOf(next[0], next[1], next[2], 0))
                        if (next.all { it >= perBarTarget }) cb.onCompleteMiniGame()
                    }
                }
            )
        }
        return
    }

    // Levels 1..4: 3 blinking faces; catch red glitches (L2 wink fakeouts, L3 blue decoys, L4 twin glitches!)
    val targetStreak = 6
    var streak by remember(level) { mutableIntStateOf(0) }
    val faces = remember(level) { mutableStateListOf(FaceState.NORMAL, FaceState.NORMAL, FaceState.NORMAL) }
    var eventRemainingSec by remember(level) { mutableFloatStateOf(0f) }

    LaunchedEffect(level) {
        var cooldown = 0.7f
        var lastNs = System.nanoTime()
        while (true) {
            delay(16L)
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = now

            if (eventRemainingSec > 0f) {
                eventRemainingSec -= dt
                if (eventRemainingSec <= 0f) {
                    val missedRed = faces.any { it == FaceState.RED_GLITCH }
                    for (i in 0..2) faces[i] = FaceState.NORMAL
                    if (missedRed) {
                        streak = 0
                        cb.onRedXMistake()
                    }
                    cooldown = rng.nextFloat() * 0.65f + (if (level == 1) 0.55f else 0.38f)
                }
            } else {
                cooldown -= dt
                if (cooldown <= 0f) {
                    for (i in 0..2) faces[i] = FaceState.NORMAL
                    val roll = rng.nextInt(100)
                    when {
                        level >= 3 && roll < 26 -> {
                            // Blue decoy flicker — must be IGNORED!
                            faces[rng.nextInt(3)] = FaceState.BLUE_DECOY
                            eventRemainingSec = 0.75f
                        }
                        level >= 2 && roll < 44 -> {
                            // Innocent wink fakeout
                            faces[rng.nextInt(3)] = FaceState.WINK
                            eventRemainingSec = 0.55f
                        }
                        level == 4 -> {
                            // Twin glitches on two faces at once!
                            val safeSlot = rng.nextInt(3)
                            for (i in 0..2) if (i != safeSlot) faces[i] = FaceState.RED_GLITCH
                            eventRemainingSec = 1.35f
                        }
                        else -> {
                            faces[rng.nextInt(3)] = FaceState.RED_GLITCH
                            eventRemainingSec = if (level == 1) 1.35f else 1.0f
                        }
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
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
                    val colW = size.width / 3f
                    val cy = size.height * 0.5f
                    val r = (colW * 0.34f).coerceAtMost(38.dp.toPx())
                    for (i in 0..2) {
                        val cx = (i + 0.5f) * colW
                        val st = faces[i]
                        val faceCol = when (st) {
                            FaceState.RED_GLITCH -> UnverifiedPalette.CrimsonAlert
                            FaceState.BLUE_DECOY -> UnverifiedPalette.CyanGlow
                            else -> UnverifiedPalette.Alabaster
                        }
                        drawCircle(faceCol, r, Offset(cx, cy), style = Stroke(3.dp.toPx()))
                        when (st) {
                            FaceState.RED_GLITCH -> {
                                // Flipped glitch X eyes & jagged mouth
                                val e = 5.dp.toPx()
                                val lx = cx - r * 0.35f; val rx = cx + r * 0.35f; val ey = cy - r * 0.18f
                                drawLine(faceCol, Offset(lx - e, ey - e), Offset(lx + e, ey + e), 2.5.dp.toPx())
                                drawLine(faceCol, Offset(lx + e, ey - e), Offset(lx - e, ey + e), 2.5.dp.toPx())
                                drawLine(faceCol, Offset(rx - e, ey - e), Offset(rx + e, ey + e), 2.5.dp.toPx())
                                drawLine(faceCol, Offset(rx + e, ey - e), Offset(rx - e, ey + e), 2.5.dp.toPx())
                                drawLine(faceCol, Offset(cx - r * 0.4f, cy + r * 0.35f), Offset(cx + r * 0.4f, cy + r * 0.2f), 2.5.dp.toPx())
                            }
                            FaceState.WINK -> {
                                drawCircle(faceCol, 3.5.dp.toPx(), Offset(cx - r * 0.34f, cy - r * 0.16f))
                                drawLine(faceCol, Offset(cx + r * 0.16f, cy - r * 0.16f), Offset(cx + r * 0.52f, cy - r * 0.16f), 2.5.dp.toPx())
                                drawLine(faceCol, Offset(cx - r * 0.3f, cy + r * 0.28f), Offset(cx + r * 0.3f, cy + r * 0.28f), 2.2.dp.toPx())
                            }
                            else -> {
                                drawCircle(faceCol, 3.5.dp.toPx(), Offset(cx - r * 0.34f, cy - r * 0.16f))
                                drawCircle(faceCol, 3.5.dp.toPx(), Offset(cx + r * 0.34f, cy - r * 0.16f))
                                drawLine(faceCol, Offset(cx - r * 0.3f, cy + r * 0.28f), Offset(cx + r * 0.3f, cy + r * 0.28f), 2.2.dp.toPx())
                            }
                        }
                    }
                }
                Text(
                    text = "$streak / $targetStreak",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = UnverifiedPalette.BrassBright,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                )
            }
            MinimalProgressBar(fraction = streak.toFloat() / targetStreak.toFloat())
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Left", "Center", "Right"),
            onPress = { idx ->
                cb.onInternalTap()
                if (faces[idx] == FaceState.RED_GLITCH) {
                    faces[idx] = FaceState.NORMAL
                    // In L4 twin glitch, count hit once ALL red glitches in this wave are cleared!
                    if (faces.none { it == FaceState.RED_GLITCH }) {
                        eventRemainingSec = 0f
                        val next = streak + 1
                        if (next >= targetStreak) {
                            streak = 0
                            cb.onFarmToken(1, -1)
                        } else {
                            streak = next
                        }
                    }
                } else {
                    streak = 0
                    for (i in 0..2) faces[i] = FaceState.NORMAL
                    eventRemainingSec = 0f
                    cb.onRedXMistake()
                }
            }
        )
    }
}

// ==================== PAGE 12: FUSE TRIM (5 LEVELS) ====================

private data class LiveFuse(
    val colorId: Int,  // 0=Red, 1=Blue, 2=Yellow
    val lane: Int,     // 0, 1, 2 (can swap mid-burn in L4 & L5!)
    val burnY: Float,  // 0.08f -> 1f
    val speed: Float,
    val surged: Boolean = false
)

@Composable
fun FuseTrimGame(
    level: Int,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(1212 + level * 37) }

    val l5Target = 20
    var l5Streak by remember(level) { mutableIntStateOf(0) }
    val fuses = remember(level) {
        mutableStateListOf(
            LiveFuse(0, 0, 0.12f, 0.24f),
            LiveFuse(1, 1, 0.30f, 0.29f),
            LiveFuse(2, 2, 0.05f, 0.21f)
        )
    }

    fun respawnFuse(idx: Int) {
        val cur = fuses[idx]
        val base = when (level) {
            1 -> rng.nextFloat() * 0.12f + 0.18f
            2 -> rng.nextFloat() * 0.12f + 0.24f
            else -> rng.nextFloat() * 0.14f + 0.25f
        }
        // In L2, sync slightly toward an active neighbor so two enter green close together!
        val startY = if (level == 2) (fuses[(idx + 1) % 3].burnY - 0.18f).coerceIn(0.05f, 0.35f) else 0.06f
        fuses[idx] = cur.copy(burnY = startY, speed = base, surged = false)
    }

    LaunchedEffect(level) {
        var lastNs = System.nanoTime()
        var swapTimer = 2.4f
        while (true) {
            delay(16L)
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = now

            if (level >= 4) {
                swapTimer -= dt
                if (swapTimer <= 0f) {
                    swapTimer = rng.nextFloat() * 1.4f + 1.8f
                    val a = rng.nextInt(3)
                    val b = (a + 1 + rng.nextInt(2)) % 3
                    val laneA = fuses[a].lane
                    fuses[a] = fuses[a].copy(lane = fuses[b].lane)
                    fuses[b] = fuses[b].copy(lane = laneA)
                }
            }

            var exploded = false
            for (i in fuses.indices) {
                val f = fuses[i]
                var spd = f.speed
                var surged = f.surged
                // L3+: Sudden speed surge right before entering green zone!
                if (level >= 3 && !surged && f.burnY in 0.44f..0.54f && rng.nextInt(100) < 6) {
                    spd *= 1.55f
                    surged = true
                }
                val ny = f.burnY + spd * dt
                if (ny >= 0.90f) {
                    exploded = true
                    break
                } else {
                    fuses[i] = f.copy(burnY = ny, speed = spd, surged = surged)
                }
            }

            if (exploded) {
                l5Streak = 0
                fuses[0] = LiveFuse(0, 0, 0.10f, 0.24f)
                fuses[1] = LiveFuse(1, 1, 0.28f, 0.27f)
                fuses[2] = LiveFuse(2, 2, 0.05f, 0.20f)
                cb.onRedXMistake()
            }
        }
    }

    val fuseColors = listOf(UnverifiedPalette.CrimsonAlert, UnverifiedPalette.CyanGlow, UnverifiedPalette.AmberGlow)

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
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
                    val colW = size.width / 3f
                    val greenTop = size.height * 0.64f
                    val greenBot = size.height * 0.86f

                    // Green snip zone band & bottom spark line
                    drawRect(
                        color = UnverifiedPalette.EmeraldGlow.copy(alpha = 0.2f),
                        topLeft = Offset(0f, greenTop),
                        size = Size(size.width, greenBot - greenTop)
                    )
                    drawLine(UnverifiedPalette.EmeraldGlow, Offset(0f, greenTop), Offset(size.width, greenTop), 1.5.dp.toPx())
                    drawLine(UnverifiedPalette.CrimsonAlert, Offset(0f, size.height * 0.90f), Offset(size.width, size.height * 0.90f), 2.5.dp.toPx())

                    // Draw each burning fuse in its current lane!
                    for (f in fuses) {
                        val x = (f.lane + 0.5f) * colW
                        val tipY = f.burnY * size.height
                        val col = fuseColors[f.colorId]
                        // Unburned fuse cord below tip
                        drawLine(col, Offset(x, tipY), Offset(x, size.height * 0.90f), 6.dp.toPx(), StrokeCap.Round)
                        // Burning spark tip
                        drawCircle(Color.White, 7.dp.toPx(), Offset(x, tipY))
                        drawCircle(col, 11.dp.toPx(), Offset(x, tipY), style = Stroke(2.dp.toPx()))
                    }
                }

                if (level == 5) {
                    Text(
                        text = "$l5Streak / $l5Target",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = UnverifiedPalette.BrassBright,
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                    )
                }
            }

            if (level == 5) {
                MinimalProgressBar(fraction = l5Streak.toFloat() / l5Target.toFloat())
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Red", "Blue", "Yellow"),
            accentColors = fuseColors,
            onPress = { colorIdx ->
                cb.onInternalTap()
                val fIdx = fuses.indexOfFirst { it.colorId == colorIdx }
                if (fIdx >= 0 && fuses[fIdx].burnY in 0.63f..0.88f) {
                    respawnFuse(fIdx)
                    if (level == 5) {
                        l5Streak++
                        if (l5Streak >= l5Target) {
                            l5Streak = 0
                            cb.onCompleteMiniGame()
                        }
                    } else {
                        cb.onFarmToken(1, -1)
                    }
                } else {
                    l5Streak = 0
                    fuses[0] = LiveFuse(0, 0, 0.10f, 0.24f)
                    fuses[1] = LiveFuse(1, 1, 0.28f, 0.27f)
                    fuses[2] = LiveFuse(2, 2, 0.05f, 0.20f)
                    cb.onRedXMistake()
                }
            }
        )
    }
}

// ==================== PAGE 13: SHAPE CHUTE (5 LEVELS) ====================

@Composable
fun ShapeChuteGame(
    level: Int,
    progress: PersistedMiniGameProgress,
    callbacks: MiniGameCallbacks,
    poolIndex: Int = -1 // -1 for Page 13, 3 for Page 15 Glitch Filter reuse!
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(1313 + level * 47) }
    val shapeNames = listOf("Circle", "Square", "Triangle")

    if (level == 5 && poolIndex < 0) {
        // Level 5: Rapidly tap the 3 shape buttons to feed farmed batches into final furnace meter (54 total)
        val targetBatches = 54
        val fed = progress.feederBars.getOrElse(0) { 0 }
        val banked = progress.availableTokens

        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(UnverifiedPalette.DeepCharcoal)
                    .border(1.5.dp, UnverifiedPalette.Hairline, RoundedCornerShape(18.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${((fed * 100) / targetBatches).coerceAtMost(100)}%",
                        fontSize = 44.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = if (fed >= targetBatches) UnverifiedPalette.EmeraldGlow else UnverifiedPalette.Alabaster
                    )
                    MinimalProgressBar(fraction = fed.toFloat() / targetBatches.toFloat())
                    Text(
                        text = "$fed / $targetBatches  •  BATCHES: $banked",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (banked == 0 && fed < targetBatches) UnverifiedPalette.AmberGlow else UnverifiedPalette.AlabasterMuted
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            MiniGameButtonRow(
                labels = shapeNames,
                onPress = {
                    cb.onInternalTap()
                    if (fed < targetBatches && cb.onConsumeToken(1, -1)) {
                        val next = fed + 1
                        cb.onUpdateFeederBars(listOf(next, 0, 0, 0))
                        if (next >= targetBatches) cb.onCompleteMiniGame()
                    }
                }
            )
        }
        return
    }

    // Levels 1..4 (plus Page 15 L4 Glitch Filter!)
    val targetClears = 10
    var cleared by remember(level) { mutableIntStateOf(0) }
    var currentShape by remember(level) { mutableIntStateOf(rng.nextInt(3)) } // 0=Circle, 1=Square, 2=Triangle
    var isRed by remember(level) { mutableStateOf(false) }
    var buttonOrder by remember(level) { mutableStateOf(listOf(0, 1, 2)) }
    var sprintTimer by remember(level) { mutableFloatStateOf(1f) }

    fun spawnShape() {
        currentShape = rng.nextInt(3)
        isRed = (level >= 2 || poolIndex >= 0) && rng.nextInt(100) < 42
        sprintTimer = 1f
    }

    // L4 sprint countdown timer
    LaunchedEffect(level, cleared) {
        if (level == 4 && poolIndex < 0) {
            var lastNs = System.nanoTime()
            while (true) {
                delay(16L)
                val now = System.nanoTime()
                val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                lastNs = now
                sprintTimer -= dt / 1.45f
                if (sprintTimer <= 0f) {
                    cleared = 0
                    buttonOrder = listOf(0, 1, 2)
                    spawnShape()
                    cb.onRedXMistake()
                    break
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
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
                    val r = 46.dp.toPx()
                    val col = if (isRed) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.Alabaster

                    // Central chute frame
                    drawRoundRect(
                        color = UnverifiedPalette.Hairline,
                        topLeft = Offset(cx - r * 1.45f, cy - r * 1.45f),
                        size = Size(r * 2.9f, r * 2.9f),
                        cornerRadius = CornerRadius(14.dp.toPx()),
                        style = Stroke(2.dp.toPx())
                    )

                    when (currentShape) {
                        0 -> drawCircle(col, r, Offset(cx, cy))
                        1 -> drawRoundRect(col, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), CornerRadius(8.dp.toPx()))
                        else -> {
                            val tri = Path().apply {
                                moveTo(cx, cy - r)
                                lineTo(cx + r * 1.05f, cy + r * 0.9f)
                                lineTo(cx - r * 1.05f, cy + r * 0.9f)
                                close()
                            }
                            drawPath(tri, col)
                        }
                    }
                }

                Text(
                    text = "$cleared / $targetClears",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = UnverifiedPalette.BrassBright,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                )
            }

            MinimalProgressBar(
                fraction = if (level == 4 && poolIndex < 0) sprintTimer else cleared.toFloat() / targetClears.toFloat(),
                barColor = if (level == 4 && poolIndex < 0) UnverifiedPalette.CyanGlow else UnverifiedPalette.BrassBright
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = buttonOrder.map { shapeNames[it] },
            onPress = { slotIdx ->
                cb.onInternalTap()
                val chosenShape = buttonOrder[slotIdx]
                val ok = if (isRed) (chosenShape != currentShape) else (chosenShape == currentShape)
                if (ok) {
                    val next = cleared + 1
                    if (level >= 3 && poolIndex < 0 && next % 5 == 0) {
                        buttonOrder = buttonOrder.shuffled(rng)
                    }
                    if (next >= targetClears) {
                        cleared = 0
                        spawnShape()
                        cb.onFarmToken(1, poolIndex)
                    } else {
                        cleared = next
                        spawnShape()
                    }
                } else {
                    cleared = 0
                    buttonOrder = listOf(0, 1, 2)
                    spawnShape()
                    cb.onRedXMistake()
                }
            }
        )
    }
}

// ==================== PAGE 14: RING CATCH (5 LEVELS) ====================

@Composable
fun RingCatchGame(
    level: Int,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val rng = remember(level) { Random(1414 + level * 61) }

    val targetPins = if (level == 5) 18 else 6
    var pinsLocked by remember(level) { mutableIntStateOf(0) }
    var dotAngle by remember(level) { mutableFloatStateOf(0f) }        // degrees 0..360
    var spinDir by remember(level) { mutableFloatStateOf(1f) }         // +1f or -1f
    var notchAngle by remember(level) { mutableFloatStateOf(270f) }
    var guardSide by remember(level) { mutableIntStateOf(1) }          // +1 = guard on +28deg side, -1 = -28deg side

    val hasGuard = level >= 2
    val hasDualNotch = level == 4

    fun angleDiff(a: Float, b: Float): Float {
        var d = (a - b) % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    LaunchedEffect(level) {
        var lastNs = System.nanoTime()
        while (true) {
            delay(16L)
            val now = System.nanoTime()
            val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
            lastNs = now

            val accelPerPin = if (level >= 3) 14f else 0f
            val baseSpeed = when (level) {
                1 -> 135f
                2 -> 148f
                3 -> 150f
                4 -> 165f
                else -> 160f
            }
            val speed = (baseSpeed + pinsLocked * accelPerPin).coerceAtMost(290f)
            val prevAngle = dotAngle
            dotAngle = (dotAngle + spinDir * speed * dt + 360f) % 360f

            // Check collision with sliding red guard in L2+!
            if (hasGuard) {
                val guardAngle = (notchAngle + guardSide * 30f + 360f) % 360f
                val dNow = abs(angleDiff(dotAngle, guardAngle))
                val dPrev = abs(angleDiff(prevAngle, guardAngle))
                if (dNow < 9f && dPrev >= 9f) {
                    pinsLocked = 0
                    notchAngle = 270f
                    dotAngle = 90f
                    cb.onRedXMistake()
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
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
                    val r = size.minDimension * 0.36f
                    // Base orbit ring
                    drawCircle(UnverifiedPalette.Hairline, r, center, style = Stroke(4.dp.toPx()))

                    // Target notch(es)
                    val notches = if (hasDualNotch) listOf(notchAngle, (notchAngle + 180f) % 360f) else listOf(notchAngle)
                    for (na in notches) {
                        drawArc(
                            color = UnverifiedPalette.BrassBright,
                            startAngle = na - 16f,
                            sweepAngle = 32f,
                            useCenter = false,
                            topLeft = Offset(center.x - r, center.y - r),
                            size = Size(r * 2f, r * 2f),
                            style = Stroke(8.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // Red guard arc on one side of notch (L2+)
                    if (hasGuard) {
                        val ga = (notchAngle + guardSide * 30f + 360f) % 360f
                        drawArc(
                            color = UnverifiedPalette.CrimsonAlert,
                            startAngle = ga - 10f,
                            sweepAngle = 20f,
                            useCenter = false,
                            topLeft = Offset(center.x - r, center.y - r),
                            size = Size(r * 2f, r * 2f),
                            style = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // Orbiting white dot
                    val rad = dotAngle * PI / 180.0
                    val dx = center.x + (r * cos(rad)).toFloat()
                    val dy = center.y + (r * sin(rad)).toFloat()
                    drawCircle(UnverifiedPalette.Alabaster, 10.dp.toPx(), Offset(dx, dy))
                }

                Text(
                    text = "$pinsLocked / $targetPins",
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = UnverifiedPalette.BrassBright
                )
            }

            MinimalProgressBar(fraction = pinsLocked.toFloat() / targetPins.toFloat())
        }

        Spacer(modifier = Modifier.height(14.dp))

        MiniGameButtonRow(
            labels = listOf("Click", "Reverse"),
            onPress = { idx ->
                cb.onInternalTap()
                if (idx == 1) {
                    spinDir = -spinDir
                } else {
                    val notches = if (hasDualNotch) listOf(notchAngle, (notchAngle + 180f) % 360f) else listOf(notchAngle)
                    val hit = notches.any { abs(angleDiff(dotAngle, it)) <= 20f }
                    if (hit) {
                        spinDir = -spinDir
                        notchAngle = (notchAngle + 70f + rng.nextFloat() * 160f) % 360f
                        if (hasGuard) guardSide = if (rng.nextBoolean()) 1 else -1
                        val next = pinsLocked + 1
                        if (next >= targetPins) {
                            pinsLocked = 0
                            if (level == 5) cb.onCompleteMiniGame() else cb.onFarmToken(1, -1)
                        } else {
                            pinsLocked = next
                        }
                    } else {
                        pinsLocked = 0
                        cb.onRedXMistake()
                    }
                }
            }
        )
    }
}

// ==================== PAGE 15: THE FINAL QUEUE (5 LEVELS) ====================

@Composable
fun TheFinalQueueGame(
    level: Int,
    progress: PersistedMiniGameProgress,
    callbacks: MiniGameCallbacks
) {
    when (level) {
        // Level 1: Ping Trap (Crumb / Trap -> farms Pings into pool 0)
        1 -> PingTrapGame(callbacks = callbacks, poolIndex = 0)
        // Level 2: Inverse Seal (12-slice Left/Right Stamp -> farms Stamps into pool 1)
        2 -> OppositeStampGame(level = 2, callbacks = callbacks, poolIndex = 1)
        // Level 3: Packet Sprint (3-lane double-wall Firewall -> farms Packets into pool 2)
        3 -> FirewallLanesGame(level = 2, callbacks = callbacks, poolIndex = 2)
        // Level 4: Glitch Filter (3-button shape sorting with red inversions -> farms Filters into pool 3)
        4 -> ShapeChuteGame(level = 2, progress = progress, callbacks = callbacks, poolIndex = 3)
        // Level 5: The Verification Furnace (4 tall clearance bars fed by Pings, Stamps, Packets, Filters!)
        else -> FinalQueueFurnaceLevel(progress = progress, callbacks = callbacks)
    }
}

@Composable
private fun FinalQueueFurnaceLevel(
    progress: PersistedMiniGameProgress,
    callbacks: MiniGameCallbacks
) {
    val cb by rememberUpdatedState(callbacks)
    val perBarTarget = 14
    val barLabels = listOf("PINGS", "STAMPS", "PACKETS", "FILTERS")
    val barColors = listOf(
        UnverifiedPalette.BrassBright,
        UnverifiedPalette.CyanGlow,
        UnverifiedPalette.EmeraldGlow,
        UnverifiedPalette.AmberGlow
    )
    val bars = List(4) { i -> progress.feederBars.getOrElse(i) { 0 } }
    val avail = List(4) { i -> progress.poolAvailable.getOrElse(i) { 0 } }

    fun feedPool(poolIdx: Int) {
        if (bars[poolIdx] < perBarTarget && cb.onConsumeToken(1, poolIdx)) {
            val next = bars.toMutableList()
            next[poolIdx] = next[poolIdx] + 1
            cb.onUpdateFeederBars(next)
            if (next.all { it >= perBarTarget }) cb.onCompleteMiniGame()
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(UnverifiedPalette.DeepCharcoal)
                .border(1.5.dp, UnverifiedPalette.BrassDark, RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                for (i in 0 until 4) {
                    val frac = (bars[i].toFloat() / perBarTarget.toFloat()).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(
                            text = "${(frac * 100).toInt()}%",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (bars[i] >= perBarTarget) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(UnverifiedPalette.CanvasCharcoal)
                                .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(frac)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(barColors[i])
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = barLabels[i].take(3),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = UnverifiedPalette.AlabasterMuted
                        )
                        Text(
                            text = "${avail[i]}",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (avail[i] == 0 && bars[i] < perBarTarget) UnverifiedPalette.CrimsonAlert else barColors[i]
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Strictly 2 flat bottom buttons: Feed Left Pair (Pings/Stamps) & Feed Right Pair (Packets/Filters)
        MiniGameButtonRow(
            labels = listOf("Feed P / S", "Feed K / F"),
            accentColors = listOf(UnverifiedPalette.BrassBright, UnverifiedPalette.EmeraldGlow),
            onPress = { idx ->
                cb.onInternalTap()
                if (idx == 0) {
                    if (bars[0] < perBarTarget && avail[0] > 0) feedPool(0)
                    else if (bars[1] < perBarTarget && avail[1] > 0) feedPool(1)
                } else {
                    if (bars[2] < perBarTarget && avail[2] > 0) feedPool(2)
                    else if (bars[3] < perBarTarget && avail[3] > 0) feedPool(3)
                }
            }
        )
    }
}
