package com.agy.devhub.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class OsintUiState(
    val isArabic: Boolean = false,
    val activeSubTab: Int = 0, // 0=Recon, 1=IOC, 2=Threat&VT, 3=FileLab, 4=Dossiers
    val targetInput: String = "cloudflare.com",
    val reconOutput: String = "",
    val iocInput: String = "",
    val iocOutput: String = "",
    val intelInput: String = "",
    val intelOutput: String = "",
    val fileReport: String = "",
    val dossiersCount: Int = 0,
    val pluginsCount: Int = 0,
    val isBusy: Boolean = false
)

interface OsintComposeActions {
    fun onSelectSubTab(tab: Int)
    fun onOpenWorkshop()
    fun onRunRecon(target: String)
    fun onSaveDossier(title: String, content: String)
    fun onCopyOutput(text: String)
    fun onExtractIocs(rawText: String)
    fun onRunThreatLookup(indicator: String)
    fun onConfigureVtKey()
    fun onPickForensicFile()
    fun onOpenInPortal(url: String)
}

@Composable
fun OsintDashboardScreen(
    state: OsintUiState,
    actions: OsintComposeActions
) {
    val ar = state.isArabic
    val scroll = rememberScrollState()
    var targetText by remember(state.targetInput) { mutableStateOf(state.targetInput) }
    var iocText by remember(state.iocInput) { mutableStateOf(state.iocInput) }
    var intelText by remember(state.intelInput) { mutableStateOf(state.intelInput) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MsfColors.BgCanvas)
            .verticalScroll(scroll)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (ar) "مركز استخبارات OSINT" else "OSINT COMMAND CENTER",
                    color = MsfColors.TextMain,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "DoH DNS • RDAP • TLS X.509 • crt.sh • VT • File Lab",
                    color = MsfColors.TextSub,
                    fontSize = 10.5.sp
                )
            }
            OutlinedButton(
                onClick = actions::onOpenWorkshop,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MsfColors.Border),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text(
                    text = if (ar) "إضافات (${state.pluginsCount})" else "Workshop (${state.pluginsCount})",
                    color = MsfColors.Purple,
                    fontSize = 10.5.sp
                )
            }
        }

        // Sub-Tab Pill Strip
        val tabs = listOf(
            if (ar) "استطلاع النطاق" else "Recon",
            if (ar) "مستخرج IOCs" else "IOC Lab",
            if (ar) "التهديدات و VT" else "Threat & VT",
            if (ar) "مختبر الملفات" else "File Lab",
            if (ar) "السجل (${state.dossiersCount})" else "Dossiers (${state.dossiersCount})"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val sel = state.activeSubTab == idx
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) MsfColors.PurplePrimary else MsfColors.BgCard)
                        .border(1.dp, if (sel) Color.Transparent else MsfColors.Border, RoundedCornerShape(12.dp))
                        .clickable { actions.onSelectSubTab(idx) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = label,
                        color = if (sel) Color.White else MsfColors.TextSub,
                        fontSize = 11.5.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        when (state.activeSubTab) {
            0 -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MsfColors.BgCard,
                    border = BorderStroke(1.dp, MsfColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (ar) "استطلاع عميق للنطاق أو IP" else "Deep Domain / IP Recon",
                            color = MsfColors.TextMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = targetText,
                            onValueChange = { targetText = it },
                            placeholder = { Text("example.com or 1.1.1.1", color = MsfColors.TextSub, fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MsfColors.BgCardAlt,
                                unfocusedContainerColor = MsfColors.BgCardAlt,
                                focusedBorderColor = MsfColors.PurplePrimary,
                                unfocusedBorderColor = MsfColors.Border,
                                focusedTextColor = MsfColors.TextMain,
                                unfocusedTextColor = MsfColors.TextMain
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { actions.onRunRecon(targetText) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MsfColors.PurplePrimary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (state.isBusy) "Scanning..." else if (ar) "بدء الاستطلاع" else "Run Recon", color = Color.White, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { actions.onOpenInPortal("https://crt.sh/?q=" + targetText.trim()) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MsfColors.BorderStrong)
                            ) {
                                Text("crt.sh", color = MsfColors.Teal, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
                if (state.reconOutput.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OsintOutputCard(state.reconOutput, ar, { actions.onCopyOutput(state.reconOutput) }, { actions.onSaveDossier("Recon: $targetText", state.reconOutput) })
                }
            }
            1 -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MsfColors.BgCard,
                    border = BorderStroke(1.dp, MsfColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (ar) "مستخرج المؤشرات (IP / Domain / Hash / Email)" else "IOC Extractor (IP / URL / Hash / MAC)",
                            color = MsfColors.TextMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = iocText,
                            onValueChange = { iocText = it },
                            placeholder = { Text(if (ar) "الصق سجلات أو نصاً هنا..." else "Paste raw logs or text...", color = MsfColors.TextSub, fontSize = 12.sp) },
                            minLines = 4,
                            maxLines = 8,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MsfColors.BgCardAlt,
                                unfocusedContainerColor = MsfColors.BgCardAlt,
                                focusedBorderColor = MsfColors.PurplePrimary,
                                unfocusedBorderColor = MsfColors.Border,
                                focusedTextColor = MsfColors.TextMain,
                                unfocusedTextColor = MsfColors.TextMain
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { actions.onExtractIocs(iocText) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MsfColors.Teal),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (ar) "استخراج المؤشرات" else "Extract IOCs", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
                if (state.iocOutput.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OsintOutputCard(state.iocOutput, ar, { actions.onCopyOutput(state.iocOutput) }, { actions.onSaveDossier("IOC Extract", state.iocOutput) })
                }
            }
            2 -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MsfColors.BgCard,
                    border = BorderStroke(1.dp, MsfColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (ar) "فحص التهديدات و VirusTotal" else "Threat Intel & VirusTotal Lookup",
                            color = MsfColors.TextMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = intelText,
                            onValueChange = { intelText = it },
                            placeholder = { Text("Domain, IP, URL or SHA-256", color = MsfColors.TextSub, fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MsfColors.BgCardAlt,
                                unfocusedContainerColor = MsfColors.BgCardAlt,
                                focusedBorderColor = MsfColors.PurplePrimary,
                                unfocusedBorderColor = MsfColors.Border,
                                focusedTextColor = MsfColors.TextMain,
                                unfocusedTextColor = MsfColors.TextMain
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { actions.onRunThreatLookup(intelText) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MsfColors.Danger),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (state.isBusy) "Checking..." else if (ar) "فحص التهديد" else "Lookup", color = Color.White, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = actions::onConfigureVtKey,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MsfColors.BorderStrong)
                            ) {
                                Text("VT Key", color = MsfColors.Purple, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
                if (state.intelOutput.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OsintOutputCard(state.intelOutput, ar, { actions.onCopyOutput(state.intelOutput) }, { actions.onSaveDossier("Intel: $intelText", state.intelOutput) })
                }
            }
            3 -> {
                BentoActionCard(
                    icon = Icons.Rounded.FilePresent,
                    iconTint = MsfColors.Orange,
                    title = if (ar) "مختبر فحص الملفات الجنائي" else "Forensic File Lab",
                    subtitle = "Magic-Bytes, Shannon Entropy, SHA-256/MD5 & VT",
                    buttonText = if (ar) "اختر ملفاً للفحص" else "Pick File to Analyze",
                    onClick = actions::onPickForensicFile
                )
                if (state.fileReport.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OsintOutputCard(state.fileReport, ar, { actions.onCopyOutput(state.fileReport) }, { actions.onSaveDossier("File Audit", state.fileReport) })
                }
            }
            else -> {
                BentoActionCard(
                    icon = Icons.Rounded.Folder,
                    iconTint = MsfColors.Teal,
                    title = if (ar) "التقارير المحفوظة (${state.dossiersCount})" else "Saved OSINT Dossiers (${state.dossiersCount})",
                    subtitle = if (ar) "تصدير أو مراجعة نتائج الاستطلاع السابقة" else "Review saved recon & threat reports",
                    buttonText = if (ar) "عرض في البوابة الكلاسيكية" else "Open Saved Dossiers",
                    onClick = { actions.onSelectSubTab(0) }
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun OsintOutputCard(
    text: String,
    ar: Boolean,
    onCopy: () -> Unit,
    onSave: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MsfColors.BgCard,
        border = BorderStroke(1.dp, MsfColors.Border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCopy,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MsfColors.BorderStrong),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(if (ar) "نسخ" else "Copy", color = MsfColors.Teal, fontSize = 10.5.sp)
                }
                OutlinedButton(
                    onClick = onSave,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MsfColors.BorderStrong),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(if (ar) "حفظ التقرير" else "Save Dossier", color = MsfColors.Purple, fontSize = 10.5.sp)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = text,
                color = MsfColors.TextMain,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 16.sp
            )
        }
    }
}
