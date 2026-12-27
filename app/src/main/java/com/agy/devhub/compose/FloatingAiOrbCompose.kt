package com.agy.devhub.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

data class AiOrbQuickChip(
    val label: String,
    val prompt: String
)

data class AiOrbUiState(
    val visible: Boolean = true,
    val isOpen: Boolean = false,
    val currentSection: Int = 0,
    val isArabic: Boolean = false,
    val specialistTitle: String = "AI Specialist",
    val contextSummary: String = "",
    val quickChips: List<AiOrbQuickChip> = emptyList()
)

interface AiOrbActions {
    fun onToggleOpen()
    fun onClose()
    fun onExpandToFullAi()
    fun onQuickPrompt(prompt: String)
}

@Composable
fun FloatingAiOrbOverlay(
    orbState: AiOrbUiState,
    chatState: AiChatUiState,
    orbActions: AiOrbActions,
    chatActions: AiChatComposeActions
) {
    if (!orbState.visible) return

    val ar = orbState.isArabic
    val accent = when (orbState.currentSection) {
        0 -> MsfColors.Teal
        1 -> MsfColors.Purple
        2 -> MsfColors.PurplePrimary
        4 -> MsfColors.Orange
        else -> MsfColors.Teal
    }

    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenW = with(density) { config.screenWidthDp.dp.toPx() }
    val screenH = with(density) { config.screenHeightDp.dp.toPx() }
    val orbSizePx = with(density) { 56.dp.toPx() }

    var offsetX by remember { mutableStateOf(screenW - orbSizePx - with(density) { 18.dp.toPx() }) }
    var offsetY by remember { mutableStateOf(screenH - orbSizePx - with(density) { 140.dp.toPx() }) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Glassmorphic Popup Overlay when Orb is tapped
        AnimatedVisibility(
            visible = orbState.isOpen,
            enter = fadeIn() + slideInVertically { it / 5 },
            exit = fadeOut() + slideOutVertically { it / 5 }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable(onClick = orbActions::onClose),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                    color = MsfColors.BgCard.copy(alpha = 0.94f),
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.28f),
                                accent.copy(alpha = 0.65f),
                                Color.White.copy(alpha = 0.14f)
                            )
                        )
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.76f)
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                        .clickable(enabled = false) {}
                ) {
                    OrbSheetContent(orbState, chatState, accent, ar, orbActions, chatActions)
                }
            }
        }

        // Draggable Floating Glass Orb
        if (!orbState.isOpen) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                    .size(56.dp)
                    .shadow(14.dp, CircleShape, ambientColor = accent, spotColor = accent)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                Color.White.copy(alpha = 0.28f),
                                accent.copy(alpha = 0.36f),
                                MsfColors.BgCard.copy(alpha = 0.88f)
                            )
                        )
                    )
                    .border(
                        1.5.dp,
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.55f), accent.copy(alpha = 0.85f))
                        ),
                        CircleShape
                    )
                    .pointerInput(screenW, screenH) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            offsetX = (offsetX + dragAmount.x).coerceIn(12f, (screenW - orbSizePx - 12f).coerceAtLeast(12f))
                            offsetY = (offsetY + dragAmount.y).coerceIn(60f, (screenH - orbSizePx - 80f).coerceAtLeast(60f))
                        }
                    }
                    .clickable { orbActions.onToggleOpen() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "AI Glass Orb",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun OrbSheetContent(
    orbState: AiOrbUiState,
    chatState: AiChatUiState,
    accent: Color,
    ar: Boolean,
    orbActions: AiOrbActions,
    chatActions: AiChatComposeActions
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(chatState.messages.size, chatState.isSending, chatState.agentTraceLogs.size) {
        if (chatState.messages.isNotEmpty()) {
            listState.animateScrollToItem(chatState.messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // Glass Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f))
                    .border(1.dp, accent.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = orbState.specialistTitle,
                    color = MsfColors.TextMain,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (orbState.contextSummary.isNotEmpty()) {
                    Text(
                        text = orbState.contextSummary,
                        color = accent,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = orbActions::onExpandToFullAi, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = "Expand", tint = MsfColors.TextSub, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = orbActions::onClose, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MsfColors.TextSub, modifier = Modifier.size(19.dp))
            }
        }

        // Quick Specialist Chips
        if (orbState.quickChips.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(orbState.quickChips) { chip ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                        modifier = Modifier.clickable(enabled = !chatState.isSending) {
                            orbActions.onQuickPrompt(chip.prompt)
                        }
                    ) {
                        Text(
                            text = chip.label,
                            color = MsfColors.TextMain,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Messages + Live Thinking Trace
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MsfColors.BgCanvas.copy(alpha = 0.65f))
                .border(1.dp, MsfColors.Border, RoundedCornerShape(14.dp))
                .padding(8.dp)
        ) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(chatState.messages, key = { it.id }) { msg ->
                    AiChatBubbleView(msg, ar, chatActions)
                }
                if (chatState.isSending) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MsfColors.BgCard,
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 2.dp,
                                        color = accent
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (chatState.agentStepText.isNotEmpty()) chatState.agentStepText
                                        else (if (ar) "جاري التفكير..." else "Thinking..."),
                                        color = MsfColors.TextMain,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (ar) "إيقاف" else "Stop",
                                        color = MsfColors.Danger,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { chatActions.onStopAgent() }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (chatState.agentTraceLogs.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(5.dp))
                                    chatState.agentTraceLogs.takeLast(4).forEach { line ->
                                        Text(
                                            text = "• $line",
                                            color = MsfColors.Teal,
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Composer Row
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MsfColors.BgCardAlt,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        Text(
                            text = if (ar) "اسأل المساعد المتخصص..." else "Ask screen specialist...",
                            color = MsfColors.TextSub,
                            fontSize = 12.sp
                        )
                    },
                    maxLines = 3,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = MsfColors.TextMain,
                        unfocusedTextColor = MsfColors.TextMain
                    ),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent)
                        .clickable(enabled = !chatState.isSending) {
                            val txt = input.trim()
                            if (txt.isEmpty()) return@clickable
                            input = ""
                            chatActions.onSendPrompt(txt)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}
