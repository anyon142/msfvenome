package com.agy.devhub.compose

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.shape.RoundedCornerShape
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
    val usageSummary: String = ""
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
}

@Composable
fun AiChatStandaloneScreen(
    state: AiChatUiState,
    actions: AiChatComposeActions
) {
    val ar = state.isArabic
    var input by remember { mutableStateOf("") }
    var imageGenMode by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MsfColors.BgCanvas)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // Header
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MsfColors.BgCard,
            border = BorderStroke(1.dp, MsfColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BentoIconBadge(Icons.Rounded.AutoAwesome, MsfColors.Purple, 34)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (ar) "محادثة الذكاء الاصطناعي" else "MSFVENOME AI STUDIO",
                        color = MsfColors.TextMain,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${state.providerName.uppercase()} • ${state.modelName} • ${state.totalTokens} tok",
                        color = MsfColors.Teal,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = actions::onOpenProvidersAndHealth, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Providers", tint = MsfColors.TextMain, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = actions::onClearChat, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear", tint = MsfColors.Danger, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Active Model & Usage Bar
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MsfColors.BgCardAlt,
            border = BorderStroke(1.dp, MsfColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val modelShown = state.activeModelDisplay.ifEmpty { state.modelName }
                    Text(
                        text = "${state.providerName.uppercase()} • $modelShown",
                        color = MsfColors.Purple,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (ar) "${state.totalTokens} توكن" else "${state.totalTokens} tok",
                        color = MsfColors.Teal,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                val usageProgress = ((state.totalTokens % 100000L).toFloat() / 100000f).coerceIn(0.03f, 1f)
                LinearProgressIndicator(
                    progress = { usageProgress },
                    color = MsfColors.Teal,
                    trackColor = MsfColors.BgCanvas,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                if (state.usageSummary.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = state.usageSummary,
                        color = MsfColors.TextSub,
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Multi-Chat Session Strip (+ New Chat, Session Chips, Save Chat)
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MsfColors.PurplePrimary.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, MsfColors.Purple),
                    modifier = Modifier.clickable { actions.onNewChat() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = MsfColors.Purple, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (ar) "محادثة جديدة" else "New Chat",
                            color = MsfColors.TextMain,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            items(state.sessions, key = { it.id }) { sess ->
                val isActive = sess.id == state.activeSessionId
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isActive) MsfColors.BgCardAlt else MsfColors.BgCard,
                    border = BorderStroke(1.dp, if (isActive) MsfColors.Teal else MsfColors.Border),
                    modifier = Modifier.clickable { actions.onSwitchSession(sess.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${sess.title} (${sess.msgCount})",
                            color = if (isActive) MsfColors.Teal else MsfColors.TextSub,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 130.dp)
                        )
                        if (state.sessions.size > 1) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Delete Session",
                                tint = MsfColors.TextSub,
                                modifier = Modifier.size(13.dp).clickable { actions.onDeleteSession(sess.id) }
                            )
                        }
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MsfColors.BgCard,
                    border = BorderStroke(1.dp, MsfColors.BorderStrong),
                    modifier = Modifier.clickable { actions.onSaveFullChat() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, tint = MsfColors.Teal, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (ar) "حفظ" else "Save",
                            color = MsfColors.TextMain,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Capability Chips: Keep Memory | Shizuku Agent | Auto Pool
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (state.keepMemory) MsfColors.PurplePrimary.copy(alpha = 0.2f) else MsfColors.BgCard,
                border = BorderStroke(1.dp, if (state.keepMemory) MsfColors.Purple else MsfColors.Border),
                modifier = Modifier.weight(1f).clickable { actions.onToggleKeepMemory() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = (if (ar) "ذاكرة: " else "Memory: ") + (if (state.keepMemory) "ON (${state.memoryCount})" else "OFF"),
                        color = if (state.keepMemory) MsfColors.Purple else MsfColors.TextSub,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = "View Memory",
                        tint = MsfColors.TextSub,
                        modifier = Modifier.size(14.dp).clickable { actions.onViewMemory() }
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (state.shizukuAgentMode) MsfColors.Teal.copy(alpha = 0.16f) else MsfColors.BgCard,
                border = BorderStroke(1.dp, if (state.shizukuAgentMode) MsfColors.Teal else MsfColors.Border),
                modifier = Modifier.weight(1.1f).clickable { actions.onToggleShizukuAgent() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = if (state.shizukuAgentMode) MsfColors.Teal else MsfColors.TextSub,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = (if (ar) "وكيل Shizuku: " else "Shizuku: ") + (if (state.shizukuAgentMode) "ON" else "OFF"),
                        color = if (state.shizukuAgentMode) MsfColors.Teal else MsfColors.TextSub,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            val isAuto = state.modelName.equals("auto", ignoreCase = true)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isAuto) MsfColors.Teal.copy(alpha = 0.15f) else MsfColors.BgCard,
                border = BorderStroke(1.dp, if (isAuto) MsfColors.Teal else MsfColors.Border),
                modifier = Modifier.clickable { actions.onToggleAutoPool() }
            ) {
                Text(
                    text = if (isAuto) "Auto Pool" else "Fixed",
                    color = if (isAuto) MsfColors.Teal else MsfColors.TextSub,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
            if (state.shizukuAgentMode) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (state.autoLoopAgent) MsfColors.Orange.copy(alpha = 0.18f) else MsfColors.BgCard,
                    border = BorderStroke(1.dp, if (state.autoLoopAgent) MsfColors.Orange else MsfColors.Border),
                    modifier = Modifier.clickable { actions.onToggleAutoLoop() }
                ) {
                    Text(
                        text = if (state.autoLoopAgent) "Auto-Loop" else "Manual",
                        color = if (state.autoLoopAgent) MsfColors.Orange else MsfColors.TextSub,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Chat List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MsfColors.BgBar.copy(alpha = 0.65f))
                .border(1.dp, MsfColors.Border, RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            if (state.messages.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BentoIconBadge(Icons.Rounded.AutoAwesome, MsfColors.Purple, 52)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (ar) "محادثة ذكاء اصطناعي مستقلة" else "Standalone AI Chat & Studio",
                        color = MsfColors.TextMain,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (ar) "أرسل صوراً أو ملفات للتحليل، اطلب توليد صور، أو احفظ الردود كملفات جاهزة."
                        else "Send images or files for analysis, generate images, or export AI replies as files.",
                        color = MsfColors.TextSub,
                        fontSize = 11.5.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.messages, key = { it.id }) { msg ->
                        AiChatBubbleView(msg, ar, actions)
                    }
                    if (state.isSending) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MsfColors.BgCard,
                                border = BorderStroke(1.dp, MsfColors.Purple.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = MsfColors.Purple
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (state.agentStepText.isNotEmpty()) state.agentStepText
                                            else (if (ar) "جاري التفكير والمعالجة..." else "Thinking & processing..."),
                                            color = MsfColors.TextMain,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (state.shizukuAgentMode) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (ar) "إيقاف" else "Stop",
                                                color = MsfColors.Danger,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MsfColors.Danger.copy(alpha = 0.14f))
                                                    .clickable { actions.onStopAgent() }
                                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    if (state.agentTraceLogs.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MsfColors.BgCanvas.copy(alpha = 0.85f))
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            state.agentTraceLogs.takeLast(6).forEach { line ->
                                                Text(
                                                    text = "• $line",
                                                    color = MsfColors.Teal,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    lineHeight = 14.sp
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
                        modifier = Modifier.size(16.dp).clickable { actions.onClearAttachment() }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Quick Tools Strip: Attach Image | Attach File | Generate Image Mode
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = actions::onAttachImage,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MsfColors.BorderStrong),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).height(30.dp)
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, tint = MsfColors.Teal, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (ar) "صورة" else "Image", color = MsfColors.TextMain, fontSize = 10.5.sp)
            }
            OutlinedButton(
                onClick = actions::onAttachFile,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MsfColors.BorderStrong),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).height(30.dp)
            ) {
                Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = MsfColors.Purple, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (ar) "ملف" else "File", color = MsfColors.TextMain, fontSize = 10.5.sp)
            }
            OutlinedButton(
                onClick = { imageGenMode = !imageGenMode },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (imageGenMode) MsfColors.Orange else MsfColors.BorderStrong),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1.2f).height(30.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = if (imageGenMode) MsfColors.Orange else MsfColors.TextSub, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (ar) (if (imageGenMode) "توليد صورة: ON" else "توليد صورة") else (if (imageGenMode) "Gen Image: ON" else "Gen Image"),
                    color = if (imageGenMode) MsfColors.Orange else MsfColors.TextMain,
                    fontSize = 10.5.sp
                )
            }
        }

        // Composer Row
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MsfColors.BgCardAlt,
            border = BorderStroke(1.dp, if (imageGenMode) MsfColors.Orange else MsfColors.BorderStrong),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        Text(
                            text = if (imageGenMode) (if (ar) "اكتب وصف الصورة لتوليدها..." else "Describe image to generate...")
                            else (if (ar) "اكتب رسالتك أو اسأل عن الملف/الصورة..." else "Message AI or ask about file/image..."),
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
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (imageGenMode) MsfColors.Orange else MsfColors.PurplePrimary)
                        .clickable(enabled = !state.isSending) {
                            val txt = input.trim()
                            if (txt.isEmpty() && state.attachedLabel.isEmpty()) return@clickable
                            input = ""
                            if (imageGenMode) {
                                imageGenMode = false
                                actions.onGenerateImage(txt)
                            } else {
                                actions.onSendPrompt(txt)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (imageGenMode) Icons.Rounded.AutoAwesome else Icons.Rounded.Send,
                        contentDescription = "Send",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun AiChatBubbleView(
    msg: AiChatBubbleItem,
    ar: Boolean,
    actions: AiChatComposeActions
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (msg.isUser) MsfColors.PurplePrimary else MsfColors.BgCard,
            border = if (msg.isUser) null else BorderStroke(1.dp, MsfColors.Border),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(modifier = Modifier.padding(11.dp)) {
                if (!msg.isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Text(
                            text = msg.modelTag.ifEmpty { "AI" },
                            color = MsfColors.Purple,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (ar) "حفظ ملف" else "Save File",
                            color = MsfColors.Orange,
                            fontSize = 9.5.sp,
                            modifier = Modifier
                                .clickable { actions.onSaveAsFile(msg.text) }
                                .padding(horizontal = 5.dp)
                        )
                        Text(
                            text = if (ar) "نطق" else "Speak",
                            color = MsfColors.Teal,
                            fontSize = 9.5.sp,
                            modifier = Modifier
                                .clickable { actions.onSpeakText(msg.text) }
                                .padding(horizontal = 5.dp)
                        )
                        Text(
                            text = if (ar) "نسخ" else "Copy",
                            color = MsfColors.TextSub,
                            fontSize = 9.5.sp,
                            modifier = Modifier
                                .clickable { actions.onCopyText(msg.text) }
                                .padding(start = 5.dp)
                        )
                    }
                }
                if (msg.attachmentLabel.isNotEmpty()) {
                    Text(
                        text = "[${msg.attachmentLabel}]",
                        color = if (msg.isUser) Color.White.copy(alpha = 0.85f) else MsfColors.Teal,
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
                            contentDescription = "Generated/Attached Image",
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
                    color = if (msg.isUser) Color.White else MsfColors.TextMain,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
                if (msg.shizukuCmd.isNotEmpty() && !msg.isUser) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MsfColors.BgCanvas,
                        border = BorderStroke(1.dp, MsfColors.Teal.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = msg.shizukuCmd,
                                color = MsfColors.Teal,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { actions.onRunShizukuCmd(msg.shizukuCmd) },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MsfColors.Teal),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MsfColors.Teal, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (ar) "تنفيذ عبر Shizuku" else "Run via Shizuku",
                                    color = MsfColors.Teal,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                if (msg.appAction.isNotEmpty() && !msg.isUser) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MsfColors.BgCanvas,
                        border = BorderStroke(1.dp, MsfColors.Purple.copy(alpha = 0.75f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = msg.appAction,
                                color = MsfColors.Purple,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { actions.onRunAppAction(msg.appAction) },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MsfColors.Purple),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MsfColors.Purple, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (ar) "تنفيذ الإجراء" else "Run App Action",
                                    color = MsfColors.Purple,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                if (msg.time.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = msg.time,
                        color = if (msg.isUser) Color.White.copy(alpha = 0.7f) else MsfColors.TextSub,
                        fontSize = 9.sp,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}
