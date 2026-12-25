package com.unverified.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.unverified.app.core.ActiveDestination
import com.unverified.app.core.MiniGameId
import com.unverified.app.ui.GameUiState
import com.unverified.app.ui.theme.UnverifiedPalette

/**
 * Slim right-edge vertical icon rail (zero Tier 2 dots).
 * Uses wrapContentHeight inside safeDrawing insets so it never overlaps the top-right Settings icon.
 */
@Composable
fun EdgeNavigationRail(
    state: GameUiState,
    onSelectMain: () -> Unit,
    onSelectMiniGame: (MiniGameId) -> Unit,
    onSelectStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unlocked = state.unlockedMiniGames
    val isVisible = unlocked.isNotEmpty() || state.finaleCompleted || state.playtestUnlocked
    val railAlpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(600),
        label = "rail_alpha"
    )

    if (!isVisible && railAlpha <= 0.01f) return

    Box(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 68.dp, bottom = 24.dp, end = 6.dp)
            .width(46.dp)
            .wrapContentHeight()
            .alpha(railAlpha),
        contentAlignment = Alignment.CenterEnd
    ) {
        if (isVisible) {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(UnverifiedPalette.SurfaceElevated.copy(alpha = 0.84f))
                    .border(1.dp, UnverifiedPalette.Hairline.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                    .padding(vertical = 8.dp, horizontal = 4.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NavRailIconButton(
                    selected = state.activeDestination == ActiveDestination.MAIN,
                    completed = false,
                    onClick = onSelectMain
                ) { tint ->
                    MiniGameNavGlyph(miniGameId = null, tint = tint, modifier = Modifier.size(20.dp))
                }

                if (state.finaleCompleted || state.playtestUnlocked) {
                    NavRailIconButton(
                        selected = state.activeDestination == ActiveDestination.STATS_LEDGER,
                        completed = true,
                        onClick = onSelectStats
                    ) { tint ->
                        MiniGameNavGlyph(miniGameId = null, isStatsLedger = true, tint = tint, modifier = Modifier.size(20.dp))
                    }
                }

                for (id in unlocked) {
                    val isSelected = state.activeDestination == ActiveDestination.MINI_GAME && state.activeMiniGameId == id
                    val isDone = id in state.completedMiniGames
                    NavRailIconButton(
                        selected = isSelected,
                        completed = isDone,
                        onClick = { onSelectMiniGame(id) }
                    ) { tint ->
                        MiniGameNavGlyph(miniGameId = id, tint = tint, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun NavRailIconButton(
    selected: Boolean,
    completed: Boolean,
    onClick: () -> Unit,
    content: @Composable (tint: androidx.compose.ui.graphics.Color) -> Unit
) {
    val bg = if (selected) UnverifiedPalette.Alabaster.copy(alpha = 0.16f) else UnverifiedPalette.CanvasCharcoal.copy(alpha = 0.01f)
    val borderColor = when {
        completed -> UnverifiedPalette.BrassBright
        selected -> UnverifiedPalette.Alabaster.copy(alpha = 0.72f)
        else -> UnverifiedPalette.Hairline.copy(alpha = 0.45f)
    }
    val tint = when {
        completed -> UnverifiedPalette.BrassBright
        selected -> UnverifiedPalette.Alabaster
        else -> UnverifiedPalette.AlabasterMuted
    }

    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(bg)
            .border(width = if (completed) 1.5.dp else 1.dp, color = borderColor, shape = CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content(tint)
    }
}
