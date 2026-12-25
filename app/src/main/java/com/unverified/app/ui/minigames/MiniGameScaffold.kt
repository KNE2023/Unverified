package com.unverified.app.ui.minigames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unverified.app.core.MiniGameId
import com.unverified.app.data.PersistedMiniGameProgress
import com.unverified.app.ui.theme.UnverifiedPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Callbacks emitted by every self-contained mini-game back to GameViewModel
 * so progress persists immediately after every single tap, farm, mistake, or full clear.
 */
data class MiniGameCallbacks(
    val onInternalTap: () -> Unit,
    val onFarmToken: (amount: Int, poolIndex: Int) -> Unit,
    val onConsumeToken: (amount: Int, poolIndex: Int) -> Boolean,
    val onUpdateFeederBars: (bars: List<Int>) -> Unit,
    val onRedXMistake: () -> Unit,
    val onCompleteMiniGame: () -> Unit
)

/**
 * Shared chrome for all 15 self-contained mini-game pages:
 * - Top-left fixed stack: Dialogue Log button + dedicated Back button directly underneath
 * - Compact unlocked level tab strip: Hub (•) + unlocked levels (1..3 or 1..5)
 * - Fixed-height bold Clive dialogue zone
 * - Isolated Mini Button Hub (tab 0) OR live level arena (tab 1..N)
 * - Blunt Red X flash overlay on any mistake
 */
@Composable
fun MiniGamePageScaffold(
    miniGameId: MiniGameId,
    progress: PersistedMiniGameProgress,
    redXFlashNonce: Long,
    onSelectTab: (Int) -> Unit,
    onTapMiniButton: () -> Unit,
    onUnlockNextLevel: () -> Unit,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit,
    levelContent: @Composable (level: Int) -> Unit
) {
    val redXAlpha = rememberRedXFlashAnimatable(redXFlashNonce)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(UnverifiedPalette.CanvasCharcoal)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 12.dp, start = 18.dp, end = 56.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Left fixed stack = [Dialogue Log] + [Back] directly underneath;
            // Right = Hub + unlocked level tabs + banked token badge.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Dedicated top-left stack: Log button on top, Back button directly underneath
                Column(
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

                    // Dedicated flat Back button underneath Dialogue Log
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

                // Right side: Hub & Unlocked Level Tabs + Isolated Bank Counter
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Compact level tab strip: Hub (•) + unlocked levels (1..unlockedLevel)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(UnverifiedPalette.SurfaceElevated.copy(alpha = 0.85f))
                            .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(16.dp))
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MiniTabPill(
                            label = "•",
                            selected = progress.activeTab == 0,
                            completed = progress.completed,
                            onClick = { onSelectTab(0) }
                        )
                        for (lvl in 1..progress.unlockedLevel.coerceAtMost(miniGameId.totalLevels)) {
                            MiniTabPill(
                                label = "$lvl",
                                selected = progress.activeTab == lvl,
                                completed = progress.completed || lvl < progress.unlockedLevel,
                                onClick = { onSelectTab(lvl) }
                            )
                        }
                    }

                    // Isolated internal farmed token readout (never main points!)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (miniGameId == MiniGameId.THE_FINAL_QUEUE) {
                            val p = progress.poolAvailable
                            Text(
                                text = "P:${p.getOrElse(0) { 0 }}  S:${p.getOrElse(1) { 0 }}  K:${p.getOrElse(2) { 0 }}  F:${p.getOrElse(3) { 0 }}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = UnverifiedPalette.BrassBright
                            )
                        } else if (progress.unlockedLevel > 0 || progress.farmedTokens > 0) {
                            Text(
                                text = "${miniGameId.tokenPlural.uppercase()}: ${progress.availableTokens}",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = UnverifiedPalette.BrassBright
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Mini-Game Content: Isolated Mini Button Hub (tab 0) or Active Level (1..N)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (progress.activeTab == 0 || progress.activeTab > progress.unlockedLevel) {
                    MiniButtonHubView(
                        miniGameId = miniGameId,
                        progress = progress,
                        onTapMiniButton = onTapMiniButton,
                        onUnlockNextLevel = onUnlockNextLevel,
                        onEnterLevel = { onSelectTab(it) }
                    )
                } else {
                    levelContent(progress.activeTab)
                }
            }
        }

        // Instant blunt Red X Flash Overlay on any mistake
        if (redXAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = redXAlpha.value }
                    .background(UnverifiedPalette.CrimsonAlert.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(160.dp)) {
                    val pad = 16.dp.toPx()
                    val sw = 18.dp.toPx()
                    drawLine(
                        color = UnverifiedPalette.CrimsonAlert,
                        start = Offset(pad, pad),
                        end = Offset(size.width - pad, size.height - pad),
                        strokeWidth = sw,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = UnverifiedPalette.CrimsonAlert,
                        start = Offset(size.width - pad, pad),
                        end = Offset(pad, size.height - pad),
                        strokeWidth = sw,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniTabPill(
    label: String,
    selected: Boolean,
    completed: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 30.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    selected -> UnverifiedPalette.Alabaster.copy(alpha = 0.18f)
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) UnverifiedPalette.Alabaster.copy(alpha = 0.7f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = when {
                selected -> UnverifiedPalette.Alabaster
                completed -> UnverifiedPalette.BrassBright
                else -> UnverifiedPalette.AlabasterMuted
            }
        )
    }
}

/**
 * Isolated internal "Just Button" Mini Button Hub inside every mini-game page.
 * Tapping builds only this page's internal counter; farmed tokens multiply internal click power
 * to reach the next level's unlock threshold.
 */
@Composable
private fun MiniButtonHubView(
    miniGameId: MiniGameId,
    progress: PersistedMiniGameProgress,
    onTapMiniButton: () -> Unit,
    onUnlockNextLevel: () -> Unit,
    onEnterLevel: (Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val nextLevel = progress.unlockedLevel + 1
    val hasMoreToUnlock = nextLevel <= miniGameId.totalLevels
    val requiredScore = if (hasMoreToUnlock) miniGameId.miniButtonThresholds[nextLevel - 1] else 0
    val requiredTokens = if (hasMoreToUnlock) miniGameId.levelFarmTargets[nextLevel - 1] else 0
    val totalFarmed = if (miniGameId == MiniGameId.THE_FINAL_QUEUE) progress.poolFarmed.sum() else progress.farmedTokens
    val clickPower = 1 + totalFarmed
    val tokensMet = totalFarmed >= requiredTokens
    val scoreMet = progress.miniButtonScore >= requiredScore
    val canUnlock = hasMoreToUnlock && tokensMet && scoreMet

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Internal isolated counter
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${progress.miniButtonScore}",
                fontSize = 44.sp,
                fontWeight = FontWeight.Light,
                fontFamily = FontFamily.SansSerif,
                color = UnverifiedPalette.Alabaster
            )
            Text(
                text = "+$clickPower / tap",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = if (totalFarmed > 0) UnverifiedPalette.Brass else UnverifiedPalette.AlabasterDim
            )
        }

        // Isolated tactile Mini Button
        Box(
            modifier = Modifier
                .size(164.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        scope.launch { scale.animateTo(0.93f, spring(stiffness = Spring.StiffnessHigh)) }
                        val up = waitForUpOrCancellation()
                        scope.launch { scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)) }
                        if (up != null) onTapMiniButton()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.44f
                drawCircle(
                    color = if (progress.completed) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster,
                    radius = r,
                    center = center
                )
                drawCircle(
                    color = UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.2f),
                    radius = r * 0.56f,
                    center = center,
                    style = Stroke(2.dp.toPx())
                )
                drawCircle(
                    color = UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.45f),
                    radius = 4.dp.toPx(),
                    center = center
                )
            }
        }

        // Bottom clean unlock / enter button (zero tutorial text!)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasMoreToUnlock) {
                val unlockLabel = if (!tokensMet) {
                    "LVL $nextLevel  •  $totalFarmed / $requiredTokens ${miniGameId.tokenPlural.uppercase()}"
                } else {
                    "UNLOCK LVL $nextLevel  •  ${progress.miniButtonScore} / $requiredScore"
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (canUnlock) UnverifiedPalette.Brass
                            else UnverifiedPalette.SurfaceElevated
                        )
                        .border(
                            1.dp,
                            if (canUnlock) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable(enabled = canUnlock, onClick = onUnlockNextLevel),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = unlockLabel,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = if (canUnlock) UnverifiedPalette.DeepCharcoal else UnverifiedPalette.AlabasterMuted
                    )
                }
            } else {
                // All levels unlocked — quick jump into final level or show cleared state
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (progress.completed) UnverifiedPalette.Brass.copy(alpha = 0.24f)
                            else UnverifiedPalette.SurfaceElevated
                        )
                        .border(
                            1.2.dp,
                            if (progress.completed) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster.copy(alpha = 0.7f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onEnterLevel(miniGameId.totalLevels) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (progress.completed) "VERIFIED  •  ${miniGameId.perkName.uppercase()}" else "ENTER LVL ${miniGameId.totalLevels}",
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = if (progress.completed) UnverifiedPalette.BrassBright else UnverifiedPalette.Alabaster
                    )
                }
            }
        }
    }
}

/**
 * Shared flat 2- or 3-button bottom control bar used across all 15 click-intensive mini-games.
 */
@Composable
fun MiniGameButtonRow(
    labels: List<String>,
    accentColors: List<Color> = emptyList(),
    warningFlash: Boolean = false,
    onPress: (index: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        labels.forEachIndexed { idx, label ->
            val accent = accentColors.getOrNull(idx)
            val borderCol = when {
                warningFlash -> UnverifiedPalette.CrimsonAlert
                accent != null -> accent
                else -> UnverifiedPalette.Alabaster.copy(alpha = 0.65f)
            }
            val bgCol = when {
                warningFlash -> UnverifiedPalette.CrimsonAlert.copy(alpha = 0.25f)
                accent != null -> accent.copy(alpha = 0.16f)
                else -> UnverifiedPalette.SurfaceElevated
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgCol)
                    .border(1.5.dp, borderCol, RoundedCornerShape(14.dp))
                    .clickable { onPress(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label.uppercase(),
                    fontSize = if (labels.size == 3) 12.sp else 14.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = if (warningFlash) UnverifiedPalette.CrimsonAlert else UnverifiedPalette.Alabaster,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Clean minimal horizontal completion bar used inside mini-game arenas.
 */
@Composable
fun MinimalProgressBar(
    fraction: Float,
    barColor: Color = UnverifiedPalette.BrassBright,
    modifier: Modifier = Modifier
) {
    val animFrac by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(120), label = "bar_f")
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(UnverifiedPalette.DeepCharcoal)
            .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(5.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animFrac)
                .fillMaxSize()
                .clip(RoundedCornerShape(5.dp))
                .background(barColor)
        )
    }
}
