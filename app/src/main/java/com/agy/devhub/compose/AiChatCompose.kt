package com.agy.devhub.compose

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

data class AiChatBubbleItem(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val time: String,
    val modelTag: String,
    val imagePath: String = "",
    val attachmentLabel: String = "",
    val shizukuCmd: String = "",
    val appAction: String = ""
)

data class AiSessionSummary(
    val id: String,
    val title: String,
    val msgCount: Int
)

data class AiChatUiState(
    val isArabic: Boolean = false,
    val providerName: String = "openrouter",
    val modelName: String = "auto",
    val totalTokens: Long = 0L,
    val isSending: Boolean = false,
    val attachedLabel: String = "",
    val attachedIsImage: Boolean = false,
    val messages: List<AiChatBubbleItem> = emptyList(),
    val keepMemory: Boolean = true,
    val memoryCount: Int = 0,
    val shizukuAgentMode: Boolean = false,
    val shizukuAvailable: Boolean = false,
    val activeSessionId: String = "default",
    val sessions: List<AiSessionSummary> = emptyList(),
    val autoLoopAgent: Boolean = false,
    val agentStepText: String = "",
    val agentTraceLogs: List<String> = emptyList(),
    val activeModelDisplay: String = "",
    val usageSummary: String = "",
    val floatingOrbEnabled: Boolean = true
)

interface AiChatComposeActions {
    fun onSendPrompt(prompt: String)
    fun onGenerateImage(prompt: String)
    fun onAttachImage()
    fun onAttachFile()
    fun onClearAttachment()
    fun onClearChat()
    fun onOpenProvidersAndHealth()
    fun onCopyText(text: String)
    fun onSpeakText(text: String)
    fun onSaveAsFile(text: String)
    fun onOpenImageFile(path: String)
    fun onNewChat()
    fun onSwitchSession(sessionId: String)
    fun onDeleteSession(sessionId: String)
    fun onSaveFullChat()
    fun onToggleKeepMemory()
    fun onViewMemory()
    fun onToggleShizukuAgent()
    fun onRunShizukuCmd(cmd: String)
    fun onToggleAutoPool()
    fun onToggleAutoLoop()
    fun onStopAgent()
    fun onRunAppAction(action: String)
    fun onToggleFloatingOrb()
}

@Composable
fun AiChatStandaloneScreen(
    state: AiChatUiState,
    actions: AiChatComposeActions
) {
    val ar = state.isArabic
    var input by remember { mutableStateOf("") }
    var imageGenMode by remember { mutableStateOf(false) }
    var showToolsSheet by remember { mutableStateOf(false) }
    var showSessionsSheet by remember { mutableStateOf(false) }
    var showPlusMenu by remember { mutableStateOf(false) }
    val dismissedCmdIds = remember { mutableStateMapOf<String, Boolean>() }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.isSending) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem((state.messages.size - 1).coerceAtLeast(0))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MsfColors.BgCanvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Minimal Top Header (Menu | Title + Model/Tokens | Tools)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MsfColors.BgCard,
                    border = BorderStroke(1.dp, MsfColors.Border),
                    modifier = Modifier
                        .size(36.dp)
                        .clickable { showSessionsSheet = true }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Sessions",
                            tint = MsfColors.TextMain,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { actions.onOpenProvidersAndHealth() }
                        .padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "MSFVENOME AI",
                        color = MsfColors.TextMain,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val modelShown = state.activeModelDisplay.ifEmpty { state.modelName }
                    Text(
                        text = "${state.providerName}/$modelShown • ${state.totalTokens} tok",
                        color = MsfColors.TextSub,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MsfColors.BgCard,
                    border = BorderStroke(1.dp, MsfColors.BorderStrong),
                    modifier = Modifier.clickable { showToolsSheet = true }
                ) {
                    Text(
                        text = if (ar) "الأدوات" else "Tools",
                        color = MsfColors.TextMain,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            // Chat Feed
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (state.messages.isEmpty() && !state.isSending) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        BentoIconBadge(Icons.Rounded.AutoAwesome, MsfColors.Purple, 52)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "MSFVENOME AI",
                            color = MsfColors.TextMain,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (ar) "اسأل أي شيء، حلّل صوراً أو ملفات، أو شغّل أوامر عبر Shizuku."
                            else "Ask anything, analyze images/files, or run device commands via Shizuku.",
                            color = MsfColors.TextSub,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(state.messages, key = { it.id }) { msg ->
                            AiChatBubbleView(
                                msg = msg,
                                ar = ar,
                                actions = actions,
                                cmdDismissed = dismissedCmdIds[msg.id] == true,
                                onDismissCmd = { dismissedCmdIds[msg.id] = true }
                            )
                        }
                        if (state.isSending) {
                            item {
                                WorkingProgressCard(state = state, ar = ar)
                            }
                        }
                    }
                }
            }

            // Attachment Preview Chip
            if (state.attachedLabel.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MsfColors.BgCardAlt,
                    border = BorderStroke(1.dp, MsfColors.Teal.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (state.attachedIsImage) Icons.Rounded.Image else Icons.Rounded.AttachFile,
                            contentDescription = null,
                            tint = MsfColors.Teal,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = state.attachedLabel,
                            color = MsfColors.TextMain,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove",
                            tint = MsfColors.Danger,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { actions.onClearAttachment() }
                        )
                    }
                }
            }

            if (imageGenMode) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (ar) "وضع توليد الصور مُفعّل" else "Image Generation Mode ON",
                    color = MsfColors.Orange,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Clean Single-Row Bottom Composer Bar (+ | Input | Send/Stop)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box {
                    Surface(
                        shape = CircleShape,
                        color = MsfColors.BgCard,
                        border = BorderStroke(
                            1.dp,
                            if (imageGenMode) MsfColors.Orange else MsfColors.BorderStrong
                        ),
                        modifier = Modifier
                            .size(40.dp)
                            .clickable { showPlusMenu = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Attach",
                                tint = if (imageGenMode) MsfColors.Orange else MsfColors.TextMain,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showPlusMenu,
                        onDismissRequest = { showPlusMenu = false },
                        modifier = Modifier.background(MsfColors.BgCardAlt)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (ar) "إرفاق صورة" else "Attach Image",
                                    color = MsfColors.TextMain,
                                    fontSize = 12.5.sp
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = MsfColors.Teal)
                            },
                            onClick = {
                                showPlusMenu = false
                                actions.onAttachImage()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (ar) "إرفاق ملف" else "Attach File",
                                    color = MsfColors.TextMain,
                                    fontSize = 12.5.sp
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = MsfColors.Purple)
                            },
                            onClick = {
                                showPlusMenu = false
                                actions.onAttachFile()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (ar) (if (imageGenMode) "إلغاء توليد الصور" else "وضع توليد الصور")
                                    else (if (imageGenMode) "Disable Image Gen" else "Generate Image Mode"),
                                    color = if (imageGenMode) MsfColors.Orange else MsfColors.TextMain,
                                    fontSize = 12.5.sp
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MsfColors.Orange)
                            },
                            onClick = {
                                showPlusMenu = false
                                imageGenMode = !imageGenMode
                            }
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MsfColors.BgCard,
                    border = BorderStroke(1.dp, if (imageGenMode) MsfColors.Orange else MsfColors.Border),
                    modifier = Modifier.weight(1f)
                ) {
                    TextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = {
                            Text(
                                text = if (imageGenMode) (if (ar) "صف الصورة لتوليدها..." else "Describe image...")
                                else (if (ar) "اكتب رسالتك..." else "Write your message..."),
                                color = MsfColors.TextSub,
                                fontSize = 12.5.sp
                            )
                        },
                        maxLines = 4,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = MsfColors.TextMain,
                            unfocusedTextColor = MsfColors.TextMain
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = when {
                        state.isSending -> MsfColors.PurplePrimary.copy(alpha = 0.28f)
                        imageGenMode -> MsfColors.Orange
                        else -> MsfColors.PurplePrimary
                    },
                    border = if (state.isSending) BorderStroke(1.dp, MsfColors.Purple) else null,
                    modifier = Modifier
                        .height(44.dp)
                        .clickable {
                            if (state.isSending) {
                                actions.onStopAgent()
                            } else {
                                val txt = input.trim()
                                if (txt.isEmpty() && state.attachedLabel.isEmpty()) return@clickable
                                input = ""
                                if (imageGenMode) {
                                    imageGenMode = false
                                    actions.onGenerateImage(txt)
                                } else {
                                    actions.onSendPrompt(txt)
                                }
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                state.isSending -> if (ar) "إيقاف" else "Stop"
                                imageGenMode -> if (ar) "توليد" else "Gen"
                                else -> if (ar) "إرسال" else "Send"
                            },
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Screen 3: Tools Sheet Overlay
        AnimatedVisibility(
            visible = showToolsSheet,
            enter = fadeIn() + slideInVertically { it / 4 },
            exit = fadeOut() + slideOutVertically { it / 4 }
        ) {
            ToolsModalOverlay(
                state = state,
                ar = ar,
                imageGenMode = imageGenMode,
                onToggleImageGen = { imageGenMode = !imageGenMode },
                onClose = { showToolsSheet = false },
                actions = actions
            )
        }

        // Sessions Drawer Sheet Overlay
        AnimatedVisibility(
            visible = showSessionsSheet,
            enter = fadeIn() + slideInVertically { it / 4 },
            exit = fadeOut() + slideOutVertically { it / 4 }
        ) {
            SessionsModalOverlay(
                state = state,
                ar = ar,
                onClose = { showSessionsSheet = false },
                actions = actions
            )
        }
    }
}

@Composable
private fun WorkingProgressCard(state: AiChatUiState, ar: Boolean) {
    val logs = state.agentTraceLogs
    val lastCmd = logs.lastOrNull { it.startsWith("$") || it.contains("SHIZUKU") || it.contains("Exec") } ?: ""
    val hasCmd = lastCmd.isNotEmpty() || state.agentStepText.contains("خطوة") || state.agentStepText.contains("Step")

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MsfColors.BgCard,
        border = BorderStroke(1.dp, MsfColors.BorderStrong),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MsfColors.Purple)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = state.agentStepText.ifEmpty {
                        if (ar) "ينفّذ أمراً..." else "Working on your request..."
                    },
                    color = MsfColors.TextMain,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (lastCmd.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF090910))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = lastCmd,
                        color = MsfColors.TextMain,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            StepStatusRow(done = true, active = false, label = if (ar) "الاتصال بالمزوّد" else "Connected to provider")
            StepStatusRow(done = hasCmd, active = !hasCmd, label = if (ar) "التفكير" else "Thinking")
            StepStatusRow(done = false, active = hasCmd, label = if (ar) "تنفيذ الأمر" else "Running command")
            StepStatusRow(done = false, active = false, label = if (ar) "كتابة الرد" else "Writing reply")
        }
    }
}

@Composable
private fun StepStatusRow(done: Boolean, active: Boolean, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Text(
            text = when {
                done -> "✓"
                active -> "●"
                else -> "○"
            },
            color = when {
                done -> MsfColors.Teal
                active -> MsfColors.Purple
                else -> MsfColors.TextSub
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(16.dp)
        )
        Text(
            text = label,
            color = if (active || done) MsfColors.TextMain else MsfColors.TextSub,
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun ToolsModalOverlay(
    state: AiChatUiState,
    ar: Boolean,
    imageGenMode: Boolean,
    onToggleImageGen: () -> Unit,
    onClose: () -> Unit,
    actions: AiChatComposeActions
) {
    val isAuto = state.modelName.equals("auto", ignoreCase = true)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = MsfColors.BgCanvas,
            border = BorderStroke(1.dp, MsfColors.BorderStrong),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (ar) "الأدوات" else "Tools",
                        color = MsfColors.TextMain,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (ar) "تم" else "Done",
                        color = MsfColors.Purple,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onClose() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                ToolSwitchCard(
                    title = if (ar) "الذاكرة" else "Memory",
                    subtitle = if (ar) "تذكّر الحقائق المهمة (${state.memoryCount})" else "Remember important facts (${state.memoryCount})",
                    checked = state.keepMemory,
                    onCheckedChange = { actions.onToggleKeepMemory() },
                    onRowClick = {
                        onClose()
                        actions.onViewMemory()
                    }
                )
                ToolSwitchCard(
                    title = if (ar) "وكيل Shizuku" else "Shizuku Agent",
                    subtitle = if (ar) "تنفيذ أوامر على الجهاز" else "Run commands on device",
                    checked = state.shizukuAgentMode,
                    onCheckedChange = { actions.onToggleShizukuAgent() }
                )
                ToolSwitchCard(
                    title = "Auto Pool",
                    subtitle = if (ar) "تبديل المزوّد عند الخطأ" else "Auto failover across providers",
                    checked = isAuto,
                    onCheckedChange = { actions.onToggleAutoPool() }
                )
                ToolSwitchCard(
                    title = "Auto-Loop",
                    subtitle = if (ar) "أوامر القراءة، حتى 6 خطوات" else "Read-only commands, up to 6 steps",
                    checked = state.autoLoopAgent,
                    onCheckedChange = { actions.onToggleAutoLoop() }
                )
                ToolSwitchCard(
                    title = if (ar) "توليد الصور" else "Image Generation",
                    subtitle = if (ar) "وضع Gen Image" else "Gen Image mode",
                    checked = imageGenMode,
                    onCheckedChange = { onToggleImageGen() }
                )
                ToolSwitchCard(
                    title = if (ar) "الكرة العائمة" else "Floating AI Orb",
                    subtitle = if (ar) "إظهار أو إخفاء الكرة العائمة فوق الشاشات" else "Show or hide floating glass orb",
                    checked = state.floatingOrbEnabled,
                    onCheckedChange = { actions.onToggleFloatingOrb() }
                )

                Spacer(modifier = Modifier.height(6.dp))

                ToolActionRow(
                    title = if (ar) "المزوّدون ومفتاح API" else "Providers & API Keys",
                    color = MsfColors.Purple,
                    onClick = {
                        onClose()
                        actions.onOpenProvidersAndHealth()
                    }
                )
                ToolActionRow(
                    title = if (ar) "حفظ المحادثة كملف" else "Save Chat as File",
                    color = MsfColors.TextMain,
                    onClick = {
                        onClose()
                        actions.onSaveFullChat()
                    }
                )
                ToolActionRow(
                    title = if (ar) "مسح المحادثة" else "Clear Chat",
                    color = MsfColors.Danger,
                    onClick = {
                        onClose()
                        actions.onClearChat()
                    }
                )
            }
        }
    }
}

@Composable
private fun ToolSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRowClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MsfColors.BgCard,
        border = BorderStroke(1.dp, MsfColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .let { if (onRowClick != null) it.clickable { onRowClick() } else it }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = MsfColors.TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = MsfColors.TextSub, fontSize = 11.sp)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MsfColors.PurplePrimary,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = MsfColors.BorderStrong
                )
            )
        }
    }
}

@Composable
private fun ToolActionRow(title: String, color: Color, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MsfColors.BgCard,
        border = BorderStroke(1.dp, MsfColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onClick() }
    ) {
        Text(
            text = title,
            color = color,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)
        )
    }
}

@Composable
private fun SessionsModalOverlay(
    state: AiChatUiState,
    ar: Boolean,
    onClose: () -> Unit,
    actions: AiChatComposeActions
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            color = MsfColors.BgCanvas,
            border = BorderStroke(1.dp, MsfColors.BorderStrong),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .clickable(enabled = false) {}
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (ar) "المحادثات" else "Chats",
                        color = MsfColors.TextMain,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MsfColors.PurplePrimary,
                        modifier = Modifier.clickable {
                            onClose()
                            actions.onNewChat()
                        }
                    ) {
                        Text(
                            text = if (ar) "+ محادثة جديدة" else "+ New Chat",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(state.sessions, key = { it.id }) { sess ->
                        val active = sess.id == state.activeSessionId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) MsfColors.BgCardAlt else MsfColors.BgCard,
                            border = BorderStroke(1.dp, if (active) MsfColors.Purple else MsfColors.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onClose()
                                    actions.onSwitchSession(sess.id)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = sess.title,
                                    color = if (active) MsfColors.Purple else MsfColors.TextMain,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "(${sess.msgCount})",
                                    color = MsfColors.TextSub,
                                    fontSize = 11.sp
                                )
                                if (state.sessions.size > 1) {
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Delete",
                                        tint = MsfColors.Danger,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { actions.onDeleteSession(sess.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiChatBubbleView(
    msg: AiChatBubbleItem,
    ar: Boolean,
    actions: AiChatComposeActions,
    cmdDismissed: Boolean = false,
    onDismissCmd: () -> Unit = {}
) {
    var showDetails by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        if (msg.isUser) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MsfColors.PurplePrimary,
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    if (msg.attachmentLabel.isNotEmpty()) {
                        Text(
                            text = "[${msg.attachmentLabel}]",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    if (msg.imagePath.isNotEmpty()) {
                        val bmp = remember(msg.imagePath) {
                            val f = File(msg.imagePath)
                            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Attached Image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { actions.onOpenImageFile(msg.imagePath) }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                    Text(
                        text = msg.text,
                        color = Color.White,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MsfColors.BgCard,
                border = BorderStroke(1.dp, MsfColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Collapsible status header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { showDetails = !showDetails }
                            .padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = if (ar) {
                                if (showDetails) "✓ اكتمل • إخفاء التفاصيل" else "✓ اكتمل • عرض التفاصيل"
                            } else {
                                if (showDetails) "✓ Completed • Hide details" else "✓ Completed • Show details"
                            },
                            color = MsfColors.TextSub,
                            fontSize = 10.5.sp
                        )
                    }

                    if (showDetails) {
                        Text(
                            text = "${msg.modelTag.ifEmpty { "AI" }} • ${msg.time}",
                            color = MsfColors.Purple,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }

                    if (msg.imagePath.isNotEmpty()) {
                        val bmp = remember(msg.imagePath) {
                            val f = File(msg.imagePath)
                            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Generated Image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { actions.onOpenImageFile(msg.imagePath) }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }

                    Text(
                        text = msg.text,
                        color = MsfColors.TextMain,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (ar) "نسخ" else "Copy",
                            color = MsfColors.TextSub,
                            fontSize = 10.5.sp,
                            modifier = Modifier.clickable { actions.onCopyText(msg.text) }
                        )
                        Text("•", color = MsfColors.TextSub, fontSize = 10.5.sp)
                        Text(
                            text = if (ar) "قراءة صوتية" else "Speak",
                            color = MsfColors.TextSub,
                            fontSize = 10.5.sp,
                            modifier = Modifier.clickable { actions.onSpeakText(msg.text) }
                        )
                        Text("•", color = MsfColors.TextSub, fontSize = 10.5.sp)
                        Text(
                            text = if (ar) "حفظ كملف" else "Save File",
                            color = MsfColors.TextSub,
                            fontSize = 10.5.sp,
                            modifier = Modifier.clickable { actions.onSaveAsFile(msg.text) }
                        )
                    }
                }
            }

            // Amber Command Approval Card (Screen 2)
            if (msg.shizukuCmd.isNotEmpty() && !cmdDismissed) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MsfColors.BgCard,
                    border = BorderStroke(1.dp, MsfColors.Orange),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (ar) "أمر يحتاج موافقتك" else "Command requires approval",
                            color = MsfColors.Orange,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF090910))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = msg.shizukuCmd,
                                color = MsfColors.TextMain,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (ar) "ينفّذ الأمر بصلاحيات Shizuku على جهازك" else "Runs via Shizuku on your device",
                            color = MsfColors.TextSub,
                            fontSize = 10.5.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onDismissCmd() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (ar) "رفض" else "Reject",
                                    color = MsfColors.TextSub,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MsfColors.Orange,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clickable { actions.onRunShizukuCmd(msg.shizukuCmd) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (ar) "موافقة" else "Approve",
                                        color = Color.Black,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (msg.appAction.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MsfColors.BgCard,
                    border = BorderStroke(1.dp, MsfColors.Purple.copy(alpha = 0.75f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg.appAction,
                            color = MsfColors.Purple,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MsfColors.PurplePrimary,
                            modifier = Modifier.clickable { actions.onRunAppAction(msg.appAction) }
                        ) {
                            Text(
                                text = if (ar) "تنفيذ" else "Run",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
