package com.unverified.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.unverified.app.core.MiniGameId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure flat minimal vector glyphs for the right-edge navigation rail:
 * Main Loop Button, Lifetime Stats Ledger, and all 15 click-intensive mini-games.
 */
@Composable
fun MiniGameNavGlyph(
    miniGameId: MiniGameId?,
    isStatsLedger: Boolean = false,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.36f
        val stroke = Stroke(width = minOf(w, h) * 0.088f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        if (isStatsLedger) {
            drawLine(tint, Offset(cx - r, cy + r * 0.6f), Offset(cx - r, cy - r * 0.1f), stroke.width, StrokeCap.Round)
            drawLine(tint, Offset(cx, cy + r * 0.6f), Offset(cx, cy - r * 0.8f), stroke.width, StrokeCap.Round)
            drawLine(tint, Offset(cx + r, cy + r * 0.6f), Offset(cx + r, cy - r * 0.45f), stroke.width, StrokeCap.Round)
            return@Canvas
        }

        if (miniGameId == null) {
            // The Loop Button icon
            drawCircle(tint, radius = r * 0.25f, center = Offset(cx, cy))
            drawCircle(tint, radius = r * 0.62f, center = Offset(cx, cy), style = stroke)
            drawArc(
                color = tint,
                startAngle = -15f,
                sweepAngle = 310f,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = stroke.width * 0.85f, cap = StrokeCap.Round)
            )
            return@Canvas
        }

        when (miniGameId) {
            MiniGameId.BAIT_THE_BOT -> {
                // Crosshair target
                drawCircle(tint, r * 0.72f, Offset(cx, cy), style = stroke)
                drawLine(tint, Offset(cx - r, cy), Offset(cx + r, cy), stroke.width * 0.75f)
                drawLine(tint, Offset(cx, cy - r), Offset(cx, cy + r), stroke.width * 0.75f)
                drawCircle(tint, r * 0.2f, Offset(cx, cy))
            }
            MiniGameId.OPPOSITE_STAMP -> {
                // Split stamp seal
                drawLine(tint, Offset(cx, cy - r), Offset(cx, cy + r), stroke.width * 0.8f)
                drawRect(tint, Offset(cx - r * 0.9f, cy - r * 0.45f), Size(r * 0.6f, r * 0.9f), style = stroke)
                drawRect(tint, Offset(cx + r * 0.3f, cy - r * 0.45f), Size(r * 0.6f, r * 0.9f))
            }
            MiniGameId.FIREWALL_LANES -> {
                // 3 horizontal lanes + runner dot
                drawLine(tint, Offset(cx - r, cy - r * 0.65f), Offset(cx + r, cy - r * 0.65f), stroke.width * 0.75f)
                drawLine(tint, Offset(cx - r, cy), Offset(cx + r, cy), stroke.width * 0.75f)
                drawLine(tint, Offset(cx - r, cy + r * 0.65f), Offset(cx + r, cy + r * 0.65f), stroke.width * 0.75f)
                drawCircle(tint, r * 0.25f, Offset(cx + r * 0.55f, cy))
            }
            MiniGameId.CROSSWALK_FREEZE -> {
                // Vertical traffic signal housing + 3 bulbs
                drawRoundRect(tint, Offset(cx - r * 0.45f, cy - r), Size(r * 0.9f, r * 2f), CornerRadius(r * 0.3f), style = stroke)
                drawCircle(tint, r * 0.16f, Offset(cx, cy - r * 0.52f))
                drawCircle(tint, r * 0.16f, Offset(cx, cy))
                drawCircle(tint, r * 0.16f, Offset(cx, cy + r * 0.52f))
            }
            MiniGameId.INBOX_CATCH -> {
                // Catch tray + checkmark dropping in
                val p = Path().apply {
                    moveTo(cx - r * 0.9f, cy + r * 0.15f)
                    lineTo(cx - r * 0.9f, cy + r * 0.8f)
                    lineTo(cx + r * 0.9f, cy + r * 0.8f)
                    lineTo(cx + r * 0.9f, cy + r * 0.15f)
                }
                drawPath(p, tint, style = stroke)
                val chk = Path().apply {
                    moveTo(cx - r * 0.4f, cy - r * 0.2f)
                    lineTo(cx - r * 0.08f, cy + r * 0.15f)
                    lineTo(cx + r * 0.48f, cy - r * 0.55f)
                }
                drawPath(chk, tint, style = stroke)
            }
            MiniGameId.CONVEYOR_PRESS -> {
                // Press piston above horizontal conveyor belt
                drawLine(tint, Offset(cx - r, cy + r * 0.55f), Offset(cx + r, cy + r * 0.55f), stroke.width)
                drawLine(tint, Offset(cx, cy - r), Offset(cx, cy - r * 0.05f), stroke.width)
                drawLine(tint, Offset(cx - r * 0.55f, cy - r * 0.05f), Offset(cx + r * 0.55f, cy - r * 0.05f), stroke.width)
            }
            MiniGameId.SIGNAL_FLIP -> {
                // Opposing left/right arrows
                drawLine(tint, Offset(cx - r * 0.8f, cy - r * 0.4f), Offset(cx + r * 0.8f, cy - r * 0.4f), stroke.width * 0.85f)
                drawLine(tint, Offset(cx + r * 0.4f, cy - r * 0.78f), Offset(cx + r * 0.8f, cy - r * 0.4f), stroke.width * 0.85f)
                drawLine(tint, Offset(cx - r * 0.8f, cy + r * 0.4f), Offset(cx + r * 0.8f, cy + r * 0.4f), stroke.width * 0.85f)
                drawLine(tint, Offset(cx - r * 0.4f, cy + r * 0.78f), Offset(cx - r * 0.8f, cy + r * 0.4f), stroke.width * 0.85f)
            }
            MiniGameId.BEAM_BALANCE -> {
                // Tilting bar + perched white dot
                drawLine(tint, Offset(cx - r, cy + r * 0.35f), Offset(cx + r, cy - r * 0.1f), stroke.width)
                drawCircle(tint, r * 0.28f, Offset(cx, cy - r * 0.32f))
                drawLine(tint, Offset(cx, cy + r * 0.15f), Offset(cx, cy + r * 0.85f), stroke.width * 0.8f)
            }
            MiniGameId.PAPER_PEEL -> {
                // Stacked sheets with top curled corner
                drawRect(tint, Offset(cx - r * 0.72f, cy - r * 0.55f), Size(r * 1.44f, r * 1.44f), style = stroke)
                drawLine(tint, Offset(cx - r * 0.5f, cy - r * 0.85f), Offset(cx + r * 0.85f, cy - r * 0.85f), stroke.width * 0.8f)
                drawLine(tint, Offset(cx + r * 0.85f, cy - r * 0.85f), Offset(cx + r * 0.85f, cy + r * 0.5f), stroke.width * 0.8f)
            }
            MiniGameId.SCANNER_SHAFT -> {
                // Vertical walls + horizontal laser beam
                drawLine(tint, Offset(cx - r * 0.75f, cy - r), Offset(cx - r * 0.75f, cy + r), stroke.width * 0.85f)
                drawLine(tint, Offset(cx + r * 0.75f, cy - r), Offset(cx + r * 0.75f, cy + r), stroke.width * 0.85f)
                drawLine(tint, Offset(cx - r * 0.75f, cy), Offset(cx + r * 0.75f, cy), stroke.width)
                drawCircle(tint, r * 0.22f, Offset(cx, cy + r * 0.52f))
            }
            MiniGameId.GLITCH_WATCH -> {
                // 3 minimalist eyes/dots in a row with center glitch ring
                drawCircle(tint, r * 0.2f, Offset(cx - r * 0.75f, cy))
                drawCircle(tint, r * 0.32f, Offset(cx, cy), style = stroke)
                drawCircle(tint, r * 0.2f, Offset(cx + r * 0.75f, cy))
            }
            MiniGameId.FUSE_TRIM -> {
                // 3 vertical fuses + horizontal spark cut line
                drawLine(tint, Offset(cx - r * 0.65f, cy - r), Offset(cx - r * 0.65f, cy + r * 0.5f), stroke.width * 0.85f)
                drawLine(tint, Offset(cx, cy - r), Offset(cx, cy + r * 0.8f), stroke.width * 0.85f)
                drawLine(tint, Offset(cx + r * 0.65f, cy - r), Offset(cx + r * 0.65f, cy + r * 0.3f), stroke.width * 0.85f)
                drawLine(tint, Offset(cx - r, cy + r * 0.55f), Offset(cx + r, cy + r * 0.55f), stroke.width * 0.7f)
            }
            MiniGameId.SHAPE_CHUTE -> {
                // Triangle inside chute
                val tri = Path().apply {
                    moveTo(cx, cy - r * 0.85f)
                    lineTo(cx + r * 0.85f, cy + r * 0.72f)
                    lineTo(cx - r * 0.85f, cy + r * 0.72f)
                    close()
                }
                drawPath(tri, tint, style = stroke)
            }
            MiniGameId.RING_CATCH -> {
                // Orbit ring + notch + orbiting dot
                drawCircle(tint, r * 0.85f, Offset(cx, cy), style = stroke)
                drawLine(tint, Offset(cx, cy - r * 1.15f), Offset(cx, cy - r * 0.55f), stroke.width)
                val a = 40.0 * PI / 180.0
                drawCircle(tint, r * 0.22f, Offset(cx + (r * 0.85f * cos(a)).toFloat(), cy + (r * 0.85f * sin(a)).toFloat()))
            }
            MiniGameId.THE_FINAL_QUEUE -> {
                // 4 vertical verification furnace bars
                val xs = listOf(-0.75f, -0.25f, 0.25f, 0.75f)
                val hs = listOf(0.55f, 0.85f, 0.7f, 0.95f)
                for (i in xs.indices) {
                    val x = cx + r * xs[i]
                    drawLine(tint, Offset(x, cy + r * 0.85f), Offset(x, cy + r * 0.85f - r * 1.6f * hs[i]), stroke.width * 0.95f, StrokeCap.Round)
                }
            }
        }
    }
}
