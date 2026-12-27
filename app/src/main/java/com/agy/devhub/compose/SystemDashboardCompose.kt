package com.agy.devhub.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class SystemUiState(
    val isArabic: Boolean = false,
    val versionName: String = "19.0",
    val usedRamGb: Float = 0.0f,
    val totalRamGb: Float = 0.0f,
    val ramFreePct: Int = 0,
    val usedStorageGb: Float = 0.0f,
    val totalStorageGb: Float = 0.0f,
    val storageFreePct: Int = 0,
    val cpuPct: Int = 0,
    val cpuMhz: Int = 0,
    val gpuStatus: String = "N/A",
    val gpuPct: Int = -1,
    val cacheScanStatus: String = "",
    val isCacheCleaning: Boolean = false,
    val shizukuRunning: Boolean = false,
    val dnsLabel: String = "Off",
    val dnsCustom: Boolean = false,
    val batterySaverOn: Boolean = false,
    val animScale: String = "1.0x",
    val entryLockActive: Boolean = false,
    val privacyScreenOn: Boolean = false,
    val clipboardAutoWipe: Boolean = true,
    val webViewFlagsCount: Int = 0,
    val openTabsCount: Int = 1,
    val vpnRunning: Boolean = false,
    val optimizeBanner: String = ""
)

interface SystemDashboardActions {
    fun onLiveTick()
    fun onPurgeRam()
    fun onFastCacheClean()
    fun onSyncTelemetry()
    fun onOpenWebViewFlags()
    fun onOpenHardwareSpecs()
    fun onManageEntryLock()
    fun onWipeTrace()
    fun onOpenLivePermMonitor()
    fun onOpenPrivateDns()
    fun onTogglePrivacyScreen()
    fun onToggleClipboardWipe()
    fun onAutoStartShizuku()
    fun onOpenShizukuPanel()
    fun onOpenShizukuCore()
    fun onOpenAppManager()
    fun onOpenProShizuku()
    fun onOpenSettingsKeys()
    fun onOpenBatteryHal()
    fun onOpenFstrimArt()
    fun onOpenDisplayAnims()
    fun onOpenPowerCenter()
    fun onOpenQuickMacros()
    fun onOpenSystemWorkshop()
    fun onOpenVpnManager()
    fun onOpenThreatIntel()
}

@Composable
fun SystemDashboardScreen(
    state: SystemUiState,
    actions: SystemDashboardActions,
    onScrollAtTopChanged: (Boolean) -> Unit = {}
) {
    var showBanner by remember(state.optimizeBanner) { mutableStateOf(state.optimizeBanner.isNotEmpty()) }
    var searchQuery by remember { mutableStateOf("") }
    val ar = state.isArabic
    val scroll = rememberScrollState()
    val nestedInterop = rememberNestedScrollInteropConnection()

    LaunchedEffect(scroll.value) {
        onScrollAtTopChanged(scroll.value == 0)
    }

    LaunchedEffect(Unit) {
        while (true) {
            actions.onLiveTick()
            kotlinx.coroutines.delay(500L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MsfColors.BgCanvas)
            .nestedScroll(nestedInterop)
            .verticalScroll(scroll)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // 1. Top Dismissible Optimize / Status Pill Banner
        AnimatedVisibility(visible = showBanner && state.optimizeBanner.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                shape = RoundedCornerShape(14.dp),
                color = MsfColors.BgCard,
                border = BorderStroke(1.dp, MsfColors.Border)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MsfColors.PurplePrimary.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MsfColors.Purple,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = state.optimizeBanner,
                        color = MsfColors.TextMain,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = MsfColors.TextSub,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { showBanner = false }
                    )
                }
            }
        }

        // 2. Clean Header: SYSTEM DASHBOARD + v18.0 pill + Sync button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (ar) "لوحة النظام" else "SYSTEM DASHBOARD",
                color = MsfColors.TextMain,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MsfColors.BgCardAlt)
                    .border(1.dp, MsfColors.Border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "v${state.versionName}",
                    color = MsfColors.TextSub,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = actions::onSyncTelemetry, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Sync",
                    tint = MsfColors.TextSub,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // 3. Hero Live 0.5s Telemetry Card (RAM, Storage, CPU, GPU + Purge RAM & Fast Cache Clean)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MsfColors.BgCard,
            border = BorderStroke(1.dp, MsfColors.Border)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (ar) "مراقبة العتاد الحية (0.5s)" else "LIVE TELEMETRY (0.5s)",
                        color = MsfColors.Teal,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Shizuku: ${if (state.shizukuRunning) "ON" else "OFF"}  •  DNS: ${state.dnsLabel}",
                        color = MsfColors.TextSub,
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                // 2x2 Live Gauges: RAM | Storage | CPU | GPU
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveMeterTile(
                        label = "RAM",
                        value = if (state.totalRamGb > 0f) String.format("%.2f / %.1f GB (%d%% Free)", state.usedRamGb, state.totalRamGb, state.ramFreePct) else "—",
                        progress = if (state.totalRamGb > 0f) (state.usedRamGb / state.totalRamGb).coerceIn(0f, 1f) else 0f,
                        tint = MsfColors.Teal,
                        modifier = Modifier.weight(1f)
                    )
                    LiveMeterTile(
                        label = if (ar) "التخزين" else "STORAGE",
                        value = if (state.totalStorageGb > 0f) String.format("%.1f / %.0f GB (%d%% Free)", state.usedStorageGb, state.totalStorageGb, state.storageFreePct) else "—",
                        progress = if (state.totalStorageGb > 0f) (state.usedStorageGb / state.totalStorageGb).coerceIn(0f, 1f) else 0f,
                        tint = MsfColors.PurplePrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveMeterTile(
                        label = "CPU",
                        value = "${state.cpuPct}%  •  ${if (state.cpuMhz > 0) "${state.cpuMhz} MHz" else "Active"}",
                        progress = (state.cpuPct / 100f).coerceIn(0f, 1f),
                        tint = MsfColors.Purple,
                        modifier = Modifier.weight(1f)
                    )
                    LiveMeterTile(
                        label = "GPU",
                        value = state.gpuStatus,
                        progress = if (state.gpuPct >= 0) (state.gpuPct / 100f).coerceIn(0f, 1f) else 0.15f,
                        tint = MsfColors.Orange,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 1-Tap Purge RAM & Fast All-Apps Cache Clean
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = actions::onPurgeRam,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MsfColors.Teal),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(if (ar) "تفريغ الرام" else "Purge RAM", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        onClick = actions::onFastCacheClean,
                        enabled = !state.isCacheCleaning,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MsfColors.PurplePrimary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(34.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (state.isCacheCleaning) (if (ar) "جاري التنظيف..." else "Cleaning...")
                            else (if (ar) "فحص وحذف الكاش" else "Fast Cache Clean"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }

                if (state.cacheScanStatus.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.cacheScanStatus,
                        color = MsfColors.Teal,
                        fontSize = 10.5.sp
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = actions::onOpenWebViewFlags,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MsfColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).height(30.dp)
                    ) {
                        Text(
                            text = if (ar) "أعلام WebView (${state.webViewFlagsCount})" else "WebView Flags (${state.webViewFlagsCount})",
                            color = MsfColors.TextMain,
                            fontSize = 10.5.sp
                        )
                    }
                    OutlinedButton(
                        onClick = actions::onOpenHardwareSpecs,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MsfColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).height(30.dp)
                    ) {
                        Text(
                            text = if (ar) "تفاصيل العتاد" else "Hardware Specs",
                            color = MsfColors.TextMain,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search Box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = if (ar) "ابحث في أدوات النظام..." else "Filter system tools...",
                    color = MsfColors.TextSub,
                    fontSize = 12.sp
                )
            },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = MsfColors.TextSub, modifier = Modifier.size(18.dp))
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MsfColors.BgCard,
                unfocusedContainerColor = MsfColors.BgCard,
                focusedBorderColor = MsfColors.PurplePrimary,
                unfocusedBorderColor = MsfColors.Border,
                focusedTextColor = MsfColors.TextMain,
                unfocusedTextColor = MsfColors.TextMain
            ),
            modifier = Modifier.fillMaxWidth()
        )

        val q = searchQuery.trim().lowercase()
        fun matches(vararg s: String): Boolean = q.isEmpty() || s.any { it.lowercase().contains(q) }

        // 4. SECURITY & SYSTEM ACCESS
        if (matches("lock", "vault", "wipe", "panic", "perm", "dns", "privacy", "clipboard")) {
            SectionHeader(if (ar) "الأمان والوصول للنظام" else "SECURITY & SYSTEM ACCESS")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(
                    icon = Icons.Rounded.Lock,
                    iconTint = if (state.entryLockActive) MsfColors.Teal else MsfColors.TextSub,
                    title = if (ar) "القفل والخزنة" else "Entry Lock & Vault",
                    subtitle = if (state.entryLockActive) "Active (Biometric / PIN)" else "Open",
                    buttonText = if (ar) "إدارة الوصول" else "Manage Access",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onManageEntryLock
                )
                BentoActionCard(
                    icon = Icons.Rounded.BugReport,
                    iconTint = MsfColors.Danger,
                    title = if (ar) "المحو والطوارئ" else "Wipe & Panic",
                    subtitle = if (ar) "إجراء بلمسة واحدة" else "Single-tap action",
                    buttonText = if (ar) "مسح الأثر" else "Wipe Trace",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onWipeTrace
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(
                    icon = Icons.Rounded.Shield,
                    iconTint = MsfColors.Purple,
                    title = if (ar) "مراقب الأذونات" else "Live Perm Monitor",
                    subtitle = "Camera, mic, location",
                    buttonText = if (ar) "فتح المراقب" else "Open Monitor",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenLivePermMonitor
                )
                BentoToggleCard(
                    icon = Icons.Rounded.Public,
                    iconTint = MsfColors.Teal,
                    title = "Private DNS",
                    subtitle = state.dnsLabel,
                    checked = state.dnsCustom,
                    modifier = Modifier.weight(1f),
                    onToggle = actions::onOpenPrivateDns
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoToggleCard(
                    icon = Icons.Rounded.VisibilityOff,
                    iconTint = MsfColors.PurplePrimary,
                    title = if (ar) "شاشة الخصوصية" else "Privacy Screen",
                    subtitle = "Prevent screenshots",
                    checked = state.privacyScreenOn,
                    modifier = Modifier.weight(1f),
                    onToggle = actions::onTogglePrivacyScreen
                )
                BentoToggleCard(
                    icon = Icons.Rounded.Timer,
                    iconTint = MsfColors.Teal,
                    title = if (ar) "مسح الحافظة" else "Clipboard Auto-Wipe",
                    subtitle = "Auto-purge after 20s",
                    checked = state.clipboardAutoWipe,
                    modifier = Modifier.weight(1f),
                    onToggle = actions::onToggleClipboardWipe
                )
            }
        }

        // 5. SHIZUKU & CORE SERVICES
        if (matches("shizuku", "adb", "app", "manager", "settings", "keys", "pro")) {
            SectionHeader(if (ar) "SHIZUKU والخدمات الأساسية" else "SHIZUKU & CORE SERVICES")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(
                    icon = Icons.Rounded.Terminal,
                    iconTint = if (state.shizukuRunning) MsfColors.Teal else MsfColors.Orange,
                    title = "1-Tap Auto-Start",
                    subtitle = "Wi-Fi ADB & boot",
                    buttonText = if (state.shizukuRunning) "Active" else "Boot Now",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onAutoStartShizuku
                )
                BentoToggleCard(
                    icon = Icons.Rounded.Terminal,
                    iconTint = MsfColors.Teal,
                    title = "Shizuku Panel",
                    subtitle = "Wireless pairing",
                    checked = state.shizukuRunning,
                    modifier = Modifier.weight(1f),
                    onToggle = actions::onOpenShizukuPanel
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(
                    icon = Icons.Rounded.Memory,
                    iconTint = MsfColors.Purple,
                    title = "Shizuku Core",
                    subtitle = "Battery spoof, DPI & shell",
                    buttonText = "Open Core",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenShizukuCore
                )
                BentoActionCard(
                    icon = Icons.Rounded.GridView,
                    iconTint = MsfColors.PurplePrimary,
                    title = if (ar) "مدير التطبيقات" else "App Manager",
                    subtitle = "Force-stop, freeze & APK",
                    buttonText = if (ar) "إدارة" else "Manage",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenAppManager
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(
                    icon = Icons.Rounded.Build,
                    iconTint = MsfColors.Teal,
                    title = "Pro Shizuku Toolkit",
                    subtitle = "Debloat, Split APK",
                    buttonText = "Open Pro",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenProShizuku
                )
                BentoActionCard(
                    icon = Icons.Rounded.Tune,
                    iconTint = MsfColors.TextSub,
                    title = "Settings Keys",
                    subtitle = "Global / Secure DB",
                    buttonText = "Explore",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenSettingsKeys
                )
            }
        }

        // 6. HARDWARE & PERFORMANCE
        if (matches("battery", "thermal", "fstrim", "art", "display", "hz", "power", "macro", "vpn", "intel")) {
            SectionHeader(if (ar) "العتاد والأداء والشبكة" else "HARDWARE & PERFORMANCE")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(
                    icon = Icons.Rounded.Thermostat,
                    iconTint = MsfColors.Teal,
                    title = "Battery HAL & Thermal",
                    subtitle = "Voltage, mA & thermal",
                    buttonText = "HAL Live",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenBatteryHal
                )
                BentoActionCard(
                    icon = Icons.Rounded.Speed,
                    iconTint = MsfColors.Orange,
                    title = "UFS FSTRIM & ART",
                    subtitle = "NAND TRIM & compile",
                    buttonText = "Turbo",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenFstrimArt
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(
                    icon = Icons.Rounded.Refresh,
                    iconTint = MsfColors.Purple,
                    title = "Display & Anims",
                    subtitle = "Hz control & WakeLocks",
                    buttonText = "Tuner",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenDisplayAnims
                )
                BentoActionCard(
                    icon = Icons.Rounded.FlashOn,
                    iconTint = MsfColors.PurplePrimary,
                    title = "Power Center",
                    subtitle = "Firewall, Doze & DPI",
                    buttonText = "No-Root",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenPowerCenter
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(
                    icon = Icons.Rounded.PlayArrow,
                    iconTint = MsfColors.Teal,
                    title = "Quick Macros",
                    subtitle = "1-tap Shizuku chains",
                    buttonText = "Run",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenQuickMacros
                )
                BentoToggleCard(
                    icon = Icons.Rounded.VpnLock,
                    iconTint = MsfColors.Teal,
                    title = "VPN Manager",
                    subtitle = if (state.vpnRunning) "Tunnel Active" else "Phone VPNs",
                    checked = state.vpnRunning,
                    modifier = Modifier.weight(1f),
                    onToggle = actions::onOpenVpnManager
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(
                    icon = Icons.Rounded.Extension,
                    iconTint = MsfColors.Purple,
                    title = "System Workshop",
                    subtitle = "Plugins & repos",
                    buttonText = "Store",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenSystemWorkshop
                )
                BentoActionCard(
                    icon = Icons.Rounded.Security,
                    iconTint = MsfColors.Danger,
                    title = "Threat Intel",
                    subtitle = "URLhaus & Hash lookup",
                    buttonText = "Scan",
                    modifier = Modifier.weight(1f),
                    onClick = actions::onOpenThreatIntel
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun LiveMeterTile(
    label: String,
    value: String,
    progress: Float,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MsfColors.BgCardAlt)
            .border(1.dp, MsfColors.Border, RoundedCornerShape(12.dp))
            .padding(9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = MsfColors.TextMain,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(5.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            color = tint,
            trackColor = MsfColors.BgCard,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
fun FloatingBottomDock(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    data class DockTab(val index: Int, val label: String, val icon: ImageVector)
    val tabs = listOf(
        DockTab(0, "Shield", Icons.Rounded.Shield),
        DockTab(1, "System", Icons.Rounded.Terminal),
        DockTab(4, "OSINT", Icons.Rounded.Search),
        DockTab(2, "Portal", Icons.Rounded.Public),
        DockTab(5, "AI", Icons.Rounded.AutoAwesome),
        DockTab(3, "Settings", Icons.Rounded.Tune)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(horizontal = 18.dp, vertical = 4.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MsfColors.BgBar,
            border = BorderStroke(1.dp, MsfColors.Border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val active = selectedTab == tab.index
                    val pillColor by animateColorAsState(
                        targetValue = if (active) MsfColors.PurplePrimary.copy(alpha = 0.25f) else Color.Transparent,
                        animationSpec = tween(180),
                        label = "pill"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (active) MsfColors.TextMain else MsfColors.TextSub,
                        animationSpec = tween(180),
                        label = "tint"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectTab(tab.index) }
                            .padding(vertical = 1.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(pillColor)
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (active) MsfColors.Purple else contentColor,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = tab.label,
                            color = contentColor,
                            fontSize = 9.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
