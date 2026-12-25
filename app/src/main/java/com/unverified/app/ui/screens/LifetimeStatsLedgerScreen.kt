package com.unverified.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unverified.app.core.EconomyEngine
import com.unverified.app.core.MiniGameId
import com.unverified.app.ui.GameUiState
import com.unverified.app.ui.theme.UnverifiedPalette

/**
 * Post-Level 200 Lifetime Stats Ledger (no Tier 2 or Par Mastery).
 * Tracks total taps, highest single tap, precision accuracy, and completion/tap stats for all 15 mini-games.
 */
@Composable
fun LifetimeStatsLedgerScreen(
    state: GameUiState,
    onOpenDialogueLog: () -> Unit,
    onBackToMain: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(UnverifiedPalette.CanvasCharcoal)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 12.dp, start = 18.dp, end = 58.dp, bottom = 24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "LIFETIME STATS LEDGER",
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                    color = UnverifiedPalette.BrassBright
                )
                if (state.finaleCompleted) {
                    Text(
                        text = "CERTIFIED HUMAN  •  SIGNED: CLIVE",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = UnverifiedPalette.AlabasterMuted
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(UnverifiedPalette.SurfaceElevated)
                .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatRow("Total Active Taps", state.totalTaps.toString())
            StatRow("Highest Single Tap", EconomyEngine.formatNumber(state.highestSingleTap))
            StatRow("Amplify Calibrations", state.amplifyLevel.toString())
            StatRow("Precision Core Accuracy", "${state.precisionAccuracyPercent}%")
            StatRow("Peak Focus Chain", "${state.bestFocusChain} stacks")
            StatRow("Verification Tabs Cleared", "${state.completedMiniGames.size} / 15")
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "VERIFICATION MINI GAMES",
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.6.sp,
            color = UnverifiedPalette.AlabasterMuted
        )

        for (id in MiniGameId.ordered) {
            val completed = when (id) {
                MiniGameId.BAIT_THE_BOT -> state.baitTheBot.completed
                MiniGameId.OPPOSITE_STAMP -> state.flipTheScript.completed
                MiniGameId.FIREWALL_LANES -> state.firewallLanes.completed
                MiniGameId.CROSSWALK_FREEZE -> state.cursorCrawl.completed
                MiniGameId.INBOX_CATCH -> state.factorSync.completed
                MiniGameId.CONVEYOR_PRESS -> state.botFilter.completed
                MiniGameId.SIGNAL_FLIP -> state.tileAudit.completed
                MiniGameId.BEAM_BALANCE -> state.uprightCheck.completed
                MiniGameId.PAPER_PEEL -> state.sliderFit.completed
                MiniGameId.SCANNER_SHAFT -> state.checkBurst.completed
                MiniGameId.GLITCH_WATCH -> state.traceVerify.completed
                MiniGameId.FUSE_TRIM -> state.ddosGuard.completed
                MiniGameId.SHAPE_CHUTE -> state.passkeyEcho.completed
                MiniGameId.RING_CATCH -> state.biometricRing.completed
                MiniGameId.THE_FINAL_QUEUE -> state.finalAudit.completed
            }
            val taps = when (id) {
                MiniGameId.BAIT_THE_BOT -> state.baitTheBot.totalTaps
                MiniGameId.OPPOSITE_STAMP -> state.flipTheScript.totalTaps
                MiniGameId.FIREWALL_LANES -> state.firewallLanes.totalTaps
                MiniGameId.CROSSWALK_FREEZE -> state.cursorCrawl.totalTaps
                MiniGameId.INBOX_CATCH -> state.factorSync.totalTaps
                MiniGameId.CONVEYOR_PRESS -> state.botFilter.totalTaps
                MiniGameId.SIGNAL_FLIP -> state.tileAudit.totalTaps
                MiniGameId.BEAM_BALANCE -> state.uprightCheck.totalTaps
                MiniGameId.PAPER_PEEL -> state.sliderFit.totalTaps
                MiniGameId.SCANNER_SHAFT -> state.checkBurst.totalTaps
                MiniGameId.GLITCH_WATCH -> state.traceVerify.totalTaps
                MiniGameId.FUSE_TRIM -> state.ddosGuard.totalTaps
                MiniGameId.SHAPE_CHUTE -> state.passkeyEcho.totalTaps
                MiniGameId.RING_CATCH -> state.biometricRing.totalTaps
                MiniGameId.THE_FINAL_QUEUE -> state.finalAudit.totalTaps
            }
            val redXs = when (id) {
                MiniGameId.BAIT_THE_BOT -> state.baitTheBot.redXCount
                MiniGameId.OPPOSITE_STAMP -> state.flipTheScript.redXCount
                MiniGameId.FIREWALL_LANES -> state.firewallLanes.redXCount
                MiniGameId.CROSSWALK_FREEZE -> state.cursorCrawl.redXCount
                MiniGameId.INBOX_CATCH -> state.factorSync.redXCount
                MiniGameId.CONVEYOR_PRESS -> state.botFilter.redXCount
                MiniGameId.SIGNAL_FLIP -> state.tileAudit.redXCount
                MiniGameId.BEAM_BALANCE -> state.uprightCheck.redXCount
                MiniGameId.PAPER_PEEL -> state.sliderFit.redXCount
                MiniGameId.SCANNER_SHAFT -> state.checkBurst.redXCount
                MiniGameId.GLITCH_WATCH -> state.traceVerify.redXCount
                MiniGameId.FUSE_TRIM -> state.ddosGuard.redXCount
                MiniGameId.SHAPE_CHUTE -> state.passkeyEcho.redXCount
                MiniGameId.RING_CATCH -> state.biometricRing.redXCount
                MiniGameId.THE_FINAL_QUEUE -> state.finalAudit.redXCount
            }
            fun fmtBadge(ordinal: Int, maxLvl: Int, r0: Int, count: Int): String = when {
                ordinal == 0 -> "R0 $r0/${id.round0Target}"
                ordinal > maxLvl -> "∞ $count"
                else -> "L$ordinal $count/100"
            }
            val stageBadge = when (id) {
                MiniGameId.BAIT_THE_BOT -> fmtBadge(state.baitTheBot.phase.ordinal, 3, state.baitTheBot.round0Clicks, state.baitTheBot.botsTrapped)
                MiniGameId.OPPOSITE_STAMP -> fmtBadge(state.flipTheScript.phase.ordinal, 3, state.flipTheScript.round0Clicks, state.flipTheScript.idsStamped)
                MiniGameId.FIREWALL_LANES -> fmtBadge(state.firewallLanes.phase.ordinal, 3, state.firewallLanes.round0Clicks, state.firewallLanes.clearancesEarned)
                MiniGameId.CROSSWALK_FREEZE -> fmtBadge(state.cursorCrawl.phase.ordinal, 3, state.cursorCrawl.round0Clicks, state.cursorCrawl.checksPassed)
                MiniGameId.INBOX_CATCH -> fmtBadge(state.factorSync.phase.ordinal, 3, state.factorSync.round0Clicks, state.factorSync.tokensSynced)
                MiniGameId.CONVEYOR_PRESS -> fmtBadge(state.botFilter.phase.ordinal, 3, state.botFilter.round0Clicks, state.botFilter.batchesAudited)
                MiniGameId.SIGNAL_FLIP -> fmtBadge(state.tileAudit.phase.ordinal, 3, state.tileAudit.round0Clicks, state.tileAudit.sheetsVerified)
                MiniGameId.BEAM_BALANCE -> fmtBadge(state.uprightCheck.phase.ordinal, 3, state.uprightCheck.round0Clicks, state.uprightCheck.auditsVerified)
                MiniGameId.PAPER_PEEL -> fmtBadge(state.sliderFit.phase.ordinal, 3, state.sliderFit.round0Clicks, state.sliderFit.cardsVerified)
                MiniGameId.SCANNER_SHAFT -> fmtBadge(state.checkBurst.phase.ordinal, 3, state.checkBurst.round0Clicks, state.checkBurst.panelsVerified)
                MiniGameId.GLITCH_WATCH -> fmtBadge(state.traceVerify.phase.ordinal, 5, state.traceVerify.round0Clicks, state.traceVerify.tracesVerified)
                MiniGameId.FUSE_TRIM -> fmtBadge(state.ddosGuard.phase.ordinal, 5, state.ddosGuard.round0Clicks, state.ddosGuard.wavesDefended)
                MiniGameId.SHAPE_CHUTE -> fmtBadge(state.passkeyEcho.phase.ordinal, 5, state.passkeyEcho.round0Clicks, state.passkeyEcho.auditsVerified)
                MiniGameId.RING_CATCH -> fmtBadge(state.biometricRing.phase.ordinal, 5, state.biometricRing.round0Clicks, state.biometricRing.scansVerified)
                MiniGameId.THE_FINAL_QUEUE -> fmtBadge(state.finalAudit.phase.ordinal, 5, state.finalAudit.round0Clicks, state.finalAudit.certificatesVerified)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(UnverifiedPalette.SurfaceElevated.copy(alpha = 0.72f))
                    .border(
                        1.dp,
                        if (completed) UnverifiedPalette.Brass.copy(alpha = 0.65f) else UnverifiedPalette.Hairline.copy(alpha = 0.5f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${id.pageNumber}. ${id.title}",
                        fontSize = 13.sp,
                        color = UnverifiedPalette.Alabaster
                    )
                    Text(
                        text = "Taps: $taps  •  Red X: $redXs",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = UnverifiedPalette.AlabasterDim
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (completed) UnverifiedPalette.Brass.copy(alpha = 0.28f) else UnverifiedPalette.DeepCharcoal)
                        .border(1.dp, if (completed) UnverifiedPalette.BrassBright else UnverifiedPalette.Hairline, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stageBadge,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (completed) UnverifiedPalette.BrassBright else UnverifiedPalette.AlabasterDim
                    )
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 13.5.sp, color = UnverifiedPalette.AlabasterMuted)
        Text(value, fontSize = 14.sp, fontFamily = FontFamily.Monospace, color = UnverifiedPalette.Alabaster)
    }
}
