package com.unverified.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unverified.app.narrative.DialogueId
import com.unverified.app.narrative.DialogueRegistry
import com.unverified.app.ui.FinaleOverlayStage
import com.unverified.app.ui.GameUiState
import com.unverified.app.ui.theme.UnverifiedPalette

// ==================== TRANSLUCENT SETTINGS OVERLAY ====================

@Composable
fun SettingsOverlayModal(
    state: GameUiState,
    onToggleSound: () -> Unit,
    onToggleHaptics: () -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean,
    onUnlockPlaytest: () -> Unit,
    onOpenPlaytest: () -> Unit,
    onClose: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showImportField by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var feedbackMsg by remember { mutableStateOf("") }
    var versionTapCount by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClose
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .clip(RoundedCornerShape(20.dp))
                .background(UnverifiedPalette.SurfaceElevated.copy(alpha = 0.96f))
                .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(20.dp))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                )
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SETTINGS",
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 2.sp,
                    color = UnverifiedPalette.Alabaster
                )
                Text(
                    text = "CLOSE",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = UnverifiedPalette.AlabasterMuted,
                    modifier = Modifier.clickable(onClick = onClose)
                )
            }

            // Sound Effects Independent Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sound Effects", fontSize = 15.sp, color = UnverifiedPalette.Alabaster)
                Switch(
                    checked = state.soundEnabled,
                    onCheckedChange = { onToggleSound() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = UnverifiedPalette.CanvasCharcoal,
                        checkedTrackColor = UnverifiedPalette.Brass
                    )
                )
            }

            // Haptic Feedback Independent Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Haptic Feedback", fontSize = 15.sp, color = UnverifiedPalette.Alabaster)
                Switch(
                    checked = state.hapticsEnabled,
                    onCheckedChange = { onToggleHaptics() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = UnverifiedPalette.CanvasCharcoal,
                        checkedTrackColor = UnverifiedPalette.Brass
                    )
                )
            }

            // Local JSON Save Export / Import
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnverifiedPalette.DeepCharcoal)
                        .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(10.dp))
                        .clickable {
                            val exported = onExportJson()
                            clipboard.setText(AnnotatedString(exported))
                            feedbackMsg = "Save JSON copied to clipboard."
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("EXPORT SAVE", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = UnverifiedPalette.AlabasterMuted)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnverifiedPalette.DeepCharcoal)
                        .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(10.dp))
                        .clickable { showImportField = !showImportField }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("IMPORT SAVE", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = UnverifiedPalette.AlabasterMuted)
                }
            }

            if (showImportField) {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text("Paste exported JSON...", fontSize = 12.sp, color = UnverifiedPalette.AlabasterDim) },
                    modifier = Modifier.fillMaxWidth().height(92.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = UnverifiedPalette.Alabaster,
                        unfocusedTextColor = UnverifiedPalette.AlabasterMuted,
                        focusedBorderColor = UnverifiedPalette.Brass,
                        unfocusedBorderColor = UnverifiedPalette.Hairline
                    )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnverifiedPalette.Brass.copy(alpha = 0.25f))
                        .border(1.dp, UnverifiedPalette.Brass, RoundedCornerShape(10.dp))
                        .clickable {
                            val ok = onImportJson(importText)
                            feedbackMsg = if (ok) "Save restored." else "Invalid JSON payload."
                            if (ok) showImportField = false
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("RESTORE BACKUP", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = UnverifiedPalette.BrassBright)
                }
            }

            if (feedbackMsg.isNotEmpty()) {
                Text(feedbackMsg, fontSize = 12.sp, color = UnverifiedPalette.Brass)
            }

            if (state.playtestUnlocked) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnverifiedPalette.DeepCharcoal)
                        .border(1.dp, UnverifiedPalette.BrassDark, RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenPlaytest)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("PLAYTEST DRAWER", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = UnverifiedPalette.BrassBright)
                }
            }

            // Quiet version footer — tapping 7 times silently unlocks the hidden Playtest Drawer!
            Text(
                text = "Unverified v1.0.0",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = UnverifiedPalette.AlabasterDim,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) {
                        versionTapCount++
                        if (versionTapCount >= 7) {
                            versionTapCount = 0
                            onUnlockPlaytest()
                        }
                    }
                    .padding(top = 4.dp)
            )
        }
    }
}

// ==================== TRANSLUCENT DIALOGUE LOG DRAWER ====================

@Composable
fun DialogueLogModal(
    state: GameUiState,
    onClose: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.dialogueLog.size) {
        if (state.dialogueLog.isNotEmpty()) {
            listState.scrollToItem(state.dialogueLog.lastIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClose
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .fillMaxHeight(0.74f)
                .clip(RoundedCornerShape(20.dp))
                .background(UnverifiedPalette.SurfaceElevated.copy(alpha = 0.96f))
                .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(20.dp))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                )
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // STRICT RULE: Before Level 200, "Clive" MUST NEVER appear in the log header!
                Text(
                    text = if (state.nameRevealed) "CLIVE'S TRANSCRIPT" else "TRANSCRIPT",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.8.sp,
                    color = UnverifiedPalette.Alabaster
                )
                Text(
                    text = "CLOSE",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = UnverifiedPalette.AlabasterMuted,
                    modifier = Modifier.clickable(onClick = onClose)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (state.dialogueLog.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("...", color = UnverifiedPalette.AlabasterDim)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.dialogueLog) { entry ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(UnverifiedPalette.DeepCharcoal.copy(alpha = 0.72f))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = entry.text,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                color = UnverifiedPalette.AlabasterMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==================== LEVEL 200 FINALE & ERROR 401 OVERLAY ====================

@Composable
fun FinaleOverlay(
    stage: FinaleOverlayStage,
    onLaunchActualApp: () -> Unit,
    onDismissError401: () -> Unit
) {
    if (stage == FinaleOverlayStage.NONE) return

    val pulse = rememberInfiniteTransition(label = "finale_ring")
    val ringScale by pulse.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "ring_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.86f)),
        contentAlignment = Alignment.Center
    ) {
        when (stage) {
            FinaleOverlayStage.CELEBRATION -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(UnverifiedPalette.SurfaceElevated)
                        .border(1.5.dp, UnverifiedPalette.BrassBright, RoundedCornerShape(22.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(modifier = Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(UnverifiedPalette.Brass.copy(alpha = 0.25f), size.minDimension * 0.44f * ringScale)
                            drawCircle(UnverifiedPalette.BrassBright, size.minDimension * 0.38f, style = Stroke(2.5.dp.toPx()))
                            drawCircle(UnverifiedPalette.Alabaster, size.minDimension * 0.14f)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.5.dp, UnverifiedPalette.BrassBright, RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "CERTIFIED HUMAN",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.2.sp,
                            color = UnverifiedPalette.BrassBright
                        )
                    }

                    Text(
                        text = DialogueRegistry.textOf(DialogueId.FINALE_200_1),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = UnverifiedPalette.Alabaster,
                        textAlign = TextAlign.Center
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(UnverifiedPalette.Brass)
                            .clickable(onClick = onLaunchActualApp)
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "LAUNCH ACTUAL APP",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
                            color = UnverifiedPalette.DeepCharcoal
                        )
                    }
                }
            }

            FinaleOverlayStage.LOADING_REDIRECT -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    CircularProgressIndicator(
                        color = UnverifiedPalette.Alabaster,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Verifying session...",
                        fontSize = 13.5.sp,
                        color = UnverifiedPalette.AlabasterMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }

            FinaleOverlayStage.ERROR_401 -> {
                // Stark deadpan system error dialog
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF232325))
                        .border(1.dp, UnverifiedPalette.AlabasterDim, RoundedCornerShape(10.dp))
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Text(
                        text = "SESSION NOTICE",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.6.sp,
                        color = UnverifiedPalette.CrimsonAlert
                    )
                    Text(
                        text = DialogueRegistry.textOf(DialogueId.FINALE_200_2),
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        fontFamily = FontFamily.Monospace,
                        color = UnverifiedPalette.Alabaster
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .clip(RoundedCornerShape(8.dp))
                            .background(UnverifiedPalette.Alabaster)
                            .clickable(onClick = onDismissError401)
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "OK",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = UnverifiedPalette.DeepCharcoal
                        )
                    }
                }
            }

            FinaleOverlayStage.NONE -> {}
        }
    }
}

// ==================== HIDDEN DEVELOPER / PLAYTEST DRAWER ====================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaytestDrawerModal(
    state: GameUiState,
    onSetLevel: (Int) -> Unit,
    onCompleteAllMiniGames: () -> Unit,
    onJumpLinearStage: (com.unverified.app.core.MiniGameId, Int, Int) -> Unit,
    onCompleteCurrent: () -> Unit,
    onTriggerFinale: () -> Unit,
    onResetSave: () -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClose
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.84f)
                .clip(RoundedCornerShape(20.dp))
                .background(UnverifiedPalette.SurfaceElevated)
                .border(1.dp, UnverifiedPalette.Brass, RoundedCornerShape(20.dp))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {}
                )
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "PLAYTEST QA DRAWER (L${state.amplifyLevel})",
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    color = UnverifiedPalette.BrassBright
                )
                Text(
                    text = "CLOSE",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = UnverifiedPalette.AlabasterMuted,
                    modifier = Modifier.clickable(onClick = onClose)
                )
            }

            Text("Jump Amplify Level (with funds):", fontSize = 12.sp, color = UnverifiedPalette.AlabasterMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 6, 16, 28, 42, 55, 70, 84, 98, 112, 126, 140, 154, 168, 180, 192, 199, 200, 225).forEach { lvl ->
                    DevChip("L$lvl") { onSetLevel(lvl) }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DevChip("Clear All 15") { onCompleteAllMiniGames() }
                DevChip("Clear Current") { onCompleteCurrent() }
                DevChip("Run Finale") {
                    onClose()
                    onTriggerFinale()
                }
            }

            Text("Jump to Any Mini-Game & Stage:", fontSize = 12.sp, color = UnverifiedPalette.AlabasterMuted)
            for (id in com.unverified.app.core.MiniGameId.ordered) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnverifiedPalette.DeepCharcoal)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${id.pageNumber}. ${id.title} (${id.perkName})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = UnverifiedPalette.Alabaster
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DevChip("R0") { onClose(); onJumpLinearStage(id, 0, 0) }
                        for (lvl in 1..id.totalLevels) {
                            DevChip("L$lvl") { onClose(); onJumpLinearStage(id, lvl, 0) }
                        }
                        DevChip("L${id.totalLevels}@99") { onClose(); onJumpLinearStage(id, id.totalLevels, 99) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(UnverifiedPalette.CrimsonAlert.copy(alpha = 0.25f))
                    .border(1.dp, UnverifiedPalette.CrimsonAlert, RoundedCornerShape(10.dp))
                    .clickable {
                        onResetSave()
                        onClose()
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("WIPE ALL SAVE DATA", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = UnverifiedPalette.CrimsonAlert)
            }
        }
    }
}

@Composable
private fun DevChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(UnverifiedPalette.SurfaceElevated)
            .border(1.dp, UnverifiedPalette.Hairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(label, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = UnverifiedPalette.Alabaster)
    }
}
