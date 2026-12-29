package com.agy.devhub.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ShieldUiState(
    val isArabic: Boolean = false,
    val posturePct: Int = 50,
    val vpnActive: Boolean = false,
    val localPcapActive: Boolean = false,
    val cfFixOn: Boolean = false,
    val dailyModeOn: Boolean = true,
    val sensorPanicOn: Boolean = false,
    val dnsLabel: String = "Off",
    val dnsCustom: Boolean = false,
    val activeRulesK: Int = 55,
    val blockedCount: Long = 0L,
    val shizuWallCount: Int = 0,
    val shizukuReady: Boolean = false,
    val spoofOn: Boolean = true,
    val shieldPluginsCount: Int = 0
)

interface ShieldDashboardActions {
    fun onSync()
    fun onOpenPlugins()
    fun onToggleCfFix()
    fun onToggleLocalPcapVpn()
    fun onToggleDailyMode()
    fun onTriggerSensorPanic()
    fun onToggleShieldVpn()
    fun onOpenVpnBlocklists()
    fun onOpenFingerprintSpoof()
    fun onOpenApkScanner()
    fun onOpenSpyDetector()
    fun onOpenWifiDnsGuard()
    fun onOpenThreatIntel()
    fun onOpenPermMonitor()
    fun onOpenSecurityAuditor()
    fun onOpenExifShredder()
    fun onOpenLanScanner()
    fun onOpenOsintCenter()
    fun onOpenNetworkLeakAuditor()
    fun onOpenWirelessRadar()
    fun onOpenSecurityPlaybooks()
    fun onOpenTrafficMonitor()
    fun onOpenVpnController()
    fun onOpenPortalShield()
    fun onOpenPrivateDns()
    fun onOpenLogcatNetStat()
    fun onOpenNetMonitor()
    fun onOpenShizuWall()
    fun onOpenSandboxId()
    fun onOpenProShizuku()
    fun onOpenShizukuPanel()
    fun onOpenAppManager()
    fun onOpenPowerCenter()
    fun onOpenPrivacyAppOps()
    fun onOpenApkIntegrity()
    fun onOpenWorkSandbox()
}

@Composable
fun ShieldDashboardScreen(
    state: ShieldUiState,
    actions: ShieldDashboardActions,
    onScrollAtTopChanged: (Boolean) -> Unit = {}
) {
    val ar = state.isArabic
    val scroll = rememberScrollState()
    val nestedInterop = rememberNestedScrollInteropConnection()
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(scroll.value) {
        onScrollAtTopChanged(scroll.value == 0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MsfColors.BgCanvas)
            .nestedScroll(nestedInterop)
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
            Text(
                text = if (ar) "لوحة الحماية والدرع" else "SHIELD & FORENSICS",
                color = MsfColors.TextMain,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.weight(1f))
            OutlinedButton(
                onClick = actions::onOpenPlugins,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MsfColors.Border),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text(
                    text = if (ar) "إضافات (${state.shieldPluginsCount})" else "Plugins (${state.shieldPluginsCount})",
                    color = MsfColors.Purple,
                    fontSize = 10.5.sp
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(onClick = actions::onSync, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Sync", tint = MsfColors.TextSub, modifier = Modifier.size(18.dp))
            }
        }

        // Security Posture Hero Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MsfColors.BgCard,
            border = BorderStroke(1.dp, MsfColors.Border)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BentoIconBadge(Icons.Rounded.Shield, MsfColors.Teal, 32)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (ar) "جاهزية الحماية والأنفاق" else "SECURITY & TUNNEL POSTURE",
                            color = MsfColors.TextMain,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (ar) "تم حظر ${state.blockedCount}  •  قواعد ${state.activeRulesK}k  •  DNS: ${state.dnsLabel}"
                            else "Blocked ${state.blockedCount}  •  ${state.activeRulesK}k Rules  •  DNS: ${state.dnsLabel}",
                            color = MsfColors.TextSub,
                            fontSize = 10.5.sp
                        )
                    }
                    Text(
                        text = "${state.posturePct}%",
                        color = if (state.posturePct >= 75) MsfColors.Teal else MsfColors.Purple,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (state.posturePct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp),
                    color = MsfColors.Teal,
                    trackColor = MsfColors.BgCardAlt,
                    strokeCap = StrokeCap.Round
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = actions::onToggleShieldVpn,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (state.vpnActive) MsfColors.Teal else MsfColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                    ) {
                        Text(
                            text = if (state.vpnActive) "VPN: ON" else "Start VPN",
                            color = if (state.vpnActive) MsfColors.Teal else MsfColors.TextMain,
                            fontSize = 10.5.sp
                        )
                    }
                    OutlinedButton(
                        onClick = actions::onOpenVpnBlocklists,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MsfColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                    ) {
                        Text(text = "30+ Lists", color = MsfColors.Purple, fontSize = 10.5.sp)
                    }
                    OutlinedButton(
                        onClick = actions::onOpenFingerprintSpoof,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MsfColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                    ) {
                        Text(text = "Spoof ID", color = MsfColors.TextMain, fontSize = 10.5.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2x2 Quick Controls
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoToggleCard(
                icon = Icons.Rounded.Bolt,
                iconTint = MsfColors.PurplePrimary,
                title = "CF Fix",
                subtitle = if (state.cfFixOn) "Turnstile Safe" else "Strict ETP",
                checked = state.cfFixOn,
                modifier = Modifier.weight(1f),
                onToggle = actions::onToggleCfFix
            )
            BentoToggleCard(
                icon = Icons.Rounded.VpnLock,
                iconTint = MsfColors.Teal,
                title = "Local PCAP",
                subtitle = if (state.localPcapActive) "Capturing" else "Firewall Off",
                checked = state.localPcapActive,
                modifier = Modifier.weight(1f),
                onToggle = actions::onToggleLocalPcapVpn
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoToggleCard(
                icon = Icons.Rounded.Shield,
                iconTint = MsfColors.Purple,
                title = "Daily Mode",
                subtitle = if (state.dailyModeOn) "Persistent" else "Ghost Wipe",
                checked = state.dailyModeOn,
                modifier = Modifier.weight(1f),
                onToggle = actions::onToggleDailyMode
            )
            BentoActionCard(
                icon = Icons.Rounded.Warning,
                iconTint = MsfColors.Danger,
                title = "Sensor Panic",
                subtitle = "Zero-trace wipe",
                buttonText = if (ar) "تفعيل الطوارئ" else "Lock & Wipe",
                modifier = Modifier.weight(1f),
                onClick = actions::onTriggerSensorPanic
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = if (ar) "ابحث في أدوات الحماية والشبكة..." else "Search shields, forensics & network...",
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
        fun m(vararg s: String) = q.isEmpty() || s.any { it.lowercase().contains(q) }

        if (m("apk", "threat", "intel", "perm", "audit", "exif", "lan", "osint", "leak", "wifi", "playbook")) {
            SectionHeader(if (ar) "الفحص الجنائي والتدقيق" else "FORENSICS & AUDIT")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.Search, MsfColors.Purple, "APK Tracker Scan", "Offline DEX SDK audit", "Scan APK", Modifier.weight(1f), actions::onOpenApkScanner)
                BentoActionCard(Icons.Rounded.BugReport, MsfColors.Danger, "Threat Intel", "URLhaus & Hash lookup", "Lookup", Modifier.weight(1f), actions::onOpenThreatIntel)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.Shield, MsfColors.Teal, "Live Perm Monitor", "Cam, mic & watchdog", "Monitor", Modifier.weight(1f), actions::onOpenPermMonitor)
                BentoActionCard(Icons.Rounded.Security, MsfColors.PurplePrimary, "Privacy Auditor", "Spyware & clipboard", "Audit", Modifier.weight(1f), actions::onOpenSecurityAuditor)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.DeleteSweep, MsfColors.Orange, "EXIF & Shredder", "Strip GPS & 3-pass wipe", "Clean", Modifier.weight(1f), actions::onOpenExifShredder)
                BentoActionCard(Icons.Rounded.Wifi, MsfColors.Teal, "LAN /24 Scanner", "Discover local devices", "Scan LAN", Modifier.weight(1f), actions::onOpenLanScanner)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.Public, MsfColors.Purple, "OSINT Center", "DNS, RDAP, TLS & VT", "Open OSINT", Modifier.weight(1f), actions::onOpenOsintCenter)
                BentoActionCard(Icons.Rounded.NetworkCheck, MsfColors.Teal, "Leak & SSL Audit", "DNS/WebRTC & CA check", "Inspect", Modifier.weight(1f), actions::onOpenNetworkLeakAuditor)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.VisibilityOff, MsfColors.Danger, if (ar) "كاشف التجسس" else "Spy Detector", if (ar) "كاميرا وميكروفون بالخلفية" else "Silent AppOps audit", if (ar) "فحص" else "Audit", Modifier.weight(1f), actions::onOpenSpyDetector)
                BentoActionCard(Icons.Rounded.Security, MsfColors.Teal, if (ar) "حارس الواي فاي وDNS" else "Wi-Fi & DNS Guard", if (ar) "كشف التلاعب والتنصت" else "Hijack & DoT check", if (ar) "فحص" else "Probe", Modifier.weight(1f), actions::onOpenWifiDnsGuard)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.BluetoothSearching, MsfColors.PurplePrimary, "Wireless Radar", "BLE & Wi-Fi telemetry", "Radar", Modifier.weight(1f), actions::onOpenWirelessRadar)
                BentoActionCard(Icons.Rounded.PlayArrow, MsfColors.Orange, "Playbooks", "1-tap security presets", "Run", Modifier.weight(1f), actions::onOpenSecurityPlaybooks)
            }
        }

        if (m("vpn", "pcap", "dns", "shield", "logcat", "netstat", "shizuwall", "sandbox", "blocklist")) {
            SectionHeader(if (ar) "الشبكة وجدار الحماية" else "NETWORK & VPN FIREWALL")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.VpnLock, MsfColors.Teal, "DNS Firewall & PCAP", "Live sockets & .pcap", "Inspect", Modifier.weight(1f), actions::onOpenTrafficMonitor)
                BentoActionCard(Icons.Rounded.Shield, MsfColors.Purple, "VPN Blocklists", "${state.activeRulesK}k active rules", "Configure", Modifier.weight(1f), actions::onOpenVpnBlocklists)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.Tune, MsfColors.PurplePrimary, "VPN Controller", "Tunnels & Killswitch", "Control", Modifier.weight(1f), actions::onOpenVpnController)
                BentoActionCard(Icons.Rounded.Public, MsfColors.Teal, "55k Browser Shield", "WebRTC, RFP & DoH", "Configure", Modifier.weight(1f), actions::onOpenPortalShield)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.Dns, MsfColors.Teal, "Private DNS", state.dnsLabel, "Switch", Modifier.weight(1f), actions::onOpenPrivateDns)
                BentoActionCard(Icons.Rounded.Terminal, MsfColors.Purple, "Logcat & NetStat", "Live logs & ports", "Inspect", Modifier.weight(1f), actions::onOpenLogcatNetStat)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.Speed, MsfColors.TextSub, "Net Monitor", "Ping, TCP & Public IP", "Probe", Modifier.weight(1f), actions::onOpenNetMonitor)
                BentoActionCard(Icons.Rounded.Security, if (state.shizuWallCount > 0) MsfColors.Danger else MsfColors.Teal, "ShizuWall", "${state.shizuWallCount} blocked apps", "Manage", Modifier.weight(1f), actions::onOpenShizuWall)
            }
            Spacer(modifier = Modifier.height(8.dp))
            BentoActionCard(Icons.Rounded.Lock, MsfColors.Purple, "Sandbox Burner ID", "Disposable email & isolated container tab", "Launch Sandbox", Modifier.fillMaxWidth(), actions::onOpenSandboxId)
        }

        if (m("shizuku", "app", "power", "appops", "debloat", "sandbox")) {
            SectionHeader(if (ar) "أدوات SHIZUKU والنظام" else "SHIZUKU PRO & SYSTEM")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.Build, MsfColors.PurplePrimary, "Pro Shizuku", "Debloat & Split APK", "Open", Modifier.weight(1f), actions::onOpenProShizuku)
                BentoActionCard(Icons.Rounded.Terminal, if (state.shizukuReady) MsfColors.Teal else MsfColors.Orange, "Built-in Shizuku", if (state.shizukuReady) "Active" else "Activate", "Panel", Modifier.weight(1f), actions::onOpenShizukuPanel)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.GridView, MsfColors.TextSub, "App Manager", "Freeze & extract APK", "Manage", Modifier.weight(1f), actions::onOpenAppManager)
                BentoActionCard(Icons.Rounded.FlashOn, MsfColors.Teal, "Power & Firewall", "ART, Doze & battery", "Tune", Modifier.weight(1f), actions::onOpenPowerCenter)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoActionCard(Icons.Rounded.Shield, MsfColors.Purple, "Privacy & AppOps", "Restrict permissions", "Audit", Modifier.weight(1f), actions::onOpenPrivacyAppOps)
                BentoActionCard(Icons.Rounded.VerifiedUser, MsfColors.Teal, "APK Integrity", "Signatures & Debloat", "Verify", Modifier.weight(1f), actions::onOpenApkIntegrity)
            }
            Spacer(modifier = Modifier.height(8.dp))
            BentoActionCard(Icons.Rounded.Workspaces, MsfColors.PurplePrimary, "Work Profile Sandbox", "Isolated Android work profile container", "Open Sandbox", Modifier.fillMaxWidth(), actions::onOpenWorkSandbox)
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

data class SettingsUiState(
    val isArabic: Boolean = false,
    val appName: String = "MSFVENOME",
    val versionName: String = "20.0",
    val ghostMode: Boolean = false,
    val cfFix: Boolean = false,
    val rawMode: Boolean = false,
    val cleanLinks: Boolean = true,
    val isolatedTabs: Boolean = true,
    val etpStrict: Boolean = true,
    val privateLinksDefault: Boolean = false,
    val privacyScreen: Boolean = false,
    val clipboardWipe: Boolean = true,
    val lockEnabled: Boolean = false,
    val savedLoginsCount: Int = 0,
    val lockedCookiesCount: Int = 0,
    val pluginsCount: Int = 0
)

interface SettingsVaultActions {
    fun onToggleLanguage()
    fun onOpenPlugins()
    fun onOpenAppSettings()
    fun onOpenWhatsNew()
    fun onOpenAbout()
    fun onOpenThemeStudio()
    fun onOpenFullPhotoLook()
    fun onOpenAppLock()
    fun onWipeAllTraces()
    fun onToggleGhostMode()
    fun onToggleCfFix()
    fun onToggleRawMode()
    fun onToggleCleanLinks()
    fun onToggleIsolatedTabs()
    fun onToggleEtpStrict()
    fun onTogglePrivateLinks()
    fun onTogglePrivacyScreen()
    fun onToggleClipboardWipe()
    fun onOpenPasswordVault()
    fun onOpenCookieVault()
    fun onOpenTotpVault()
    fun onOpenZkBackup()
    fun onExportBackup()
    fun onImportBackup()
    fun onOpenBranding()
}

@Composable
fun SettingsVaultScreen(
    state: SettingsUiState,
    actions: SettingsVaultActions
) {
    val ar = state.isArabic
    val scroll = rememberScrollState()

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
                    text = if (ar) "الإعدادات والخزنة" else "SETTINGS & VAULT",
                    color = MsfColors.TextMain,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${state.appName}  •  v${state.versionName}",
                    color = MsfColors.TextSub,
                    fontSize = 11.sp
                )
            }
            OutlinedButton(
                onClick = actions::onToggleLanguage,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MsfColors.Border),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text(text = if (ar) "EN" else "العربية", color = MsfColors.TextMain, fontSize = 10.5.sp)
            }
            Spacer(modifier = Modifier.width(6.dp))
            OutlinedButton(
                onClick = actions::onOpenPlugins,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MsfColors.Border),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text(text = "Plugins (${state.pluginsCount})", color = MsfColors.Purple, fontSize = 10.5.sp)
            }
        }

        // Quick App Actions
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoActionCard(Icons.Rounded.Tune, MsfColors.PurplePrimary, if (ar) "إعدادات التطبيق" else "App Settings", "Sessions & Guard", if (ar) "فتح" else "Open", Modifier.weight(1f), actions::onOpenAppSettings)
            BentoActionCard(Icons.Rounded.NewReleases, MsfColors.Teal, if (ar) "ما الجديد" else "What's New", "v${state.versionName} Changelog", if (ar) "عرض" else "View", Modifier.weight(1f), actions::onOpenWhatsNew)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoActionCard(Icons.Rounded.Info, MsfColors.Purple, if (ar) "حول التطبيق" else "About", "Security Score & Specs", if (ar) "عرض" else "Inspect", Modifier.weight(1f), actions::onOpenAbout)
            BentoActionCard(Icons.Rounded.Lock, if (state.lockEnabled) MsfColors.Teal else MsfColors.Orange, if (ar) "قفل البصمة" else "App Lock & PIN", if (state.lockEnabled) "Active" else "Unlocked", if (ar) "إعداد" else "Setup", Modifier.weight(1f), actions::onOpenAppLock)
        }

        // Appearance & Full Photo Customizer
        SectionHeader(if (ar) "المظهر والهوية" else "APPEARANCE & BRANDING")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoActionCard(Icons.Rounded.Palette, MsfColors.Purple, if (ar) "استوديو الثيمات" else "Theme Studio", "5 Designs + Full Gray", if (ar) "تخصيص" else "Customize", Modifier.weight(1f), actions::onOpenThemeStudio)
            BentoActionCard(Icons.Rounded.Image, MsfColors.PurplePrimary, if (ar) "تغيير الشكل من صورة" else "Photo Look Studio", "Auto colors + Name + Icon", if (ar) "رفع صورة" else "Upload", Modifier.weight(1f), actions::onOpenFullPhotoLook)
        }
        Spacer(modifier = Modifier.height(8.dp))
        BentoActionCard(Icons.Rounded.Badge, MsfColors.Teal, if (ar) "هوية التطبيق والاختصار" else "App Name, Icon & Launcher Alias", "Disguise & custom shortcut", if (ar) "تعديل الهوية" else "Edit Branding", Modifier.fillMaxWidth(), actions::onOpenBranding)

        // Browser & Privacy Toggles
        SectionHeader(if (ar) "الخصوصية وأوضاع التصفح" else "PRIVACY & BROWSING MODES")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoToggleCard(Icons.Rounded.VisibilityOff, MsfColors.Purple, "Ghost Mode", "Wipe on exit", state.ghostMode, Modifier.weight(1f), actions::onToggleGhostMode)
            BentoToggleCard(Icons.Rounded.Bolt, MsfColors.PurplePrimary, "CF Fix", "Turnstile compat", state.cfFix, Modifier.weight(1f), actions::onToggleCfFix)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoToggleCard(Icons.Rounded.Public, MsfColors.Danger, "Raw Mode", "Disable shields", state.rawMode, Modifier.weight(1f), actions::onToggleRawMode)
            BentoToggleCard(Icons.Rounded.CleaningServices, MsfColors.Teal, "Clean Links", "Strip utm/fbclid", state.cleanLinks, Modifier.weight(1f), actions::onToggleCleanLinks)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoToggleCard(Icons.Rounded.Layers, MsfColors.PurplePrimary, "Containers", "Per-tab isolation", state.isolatedTabs, Modifier.weight(1f), actions::onToggleIsolatedTabs)
            BentoToggleCard(Icons.Rounded.Shield, MsfColors.Teal, "ETP Strict", "Gecko trackers", state.etpStrict, Modifier.weight(1f), actions::onToggleEtpStrict)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoToggleCard(Icons.Rounded.ScreenLockPortrait, MsfColors.Purple, "Privacy Screen", "Block screenshots", state.privacyScreen, Modifier.weight(1f), actions::onTogglePrivacyScreen)
            BentoToggleCard(Icons.Rounded.Timer, MsfColors.Teal, "Clipboard Wipe", "20s auto-purge", state.clipboardWipe, Modifier.weight(1f), actions::onToggleClipboardWipe)
        }

        // Encrypted Vault & Backups
        SectionHeader(if (ar) "الخزنة المشفرة والنسخ الاحتياطي" else "AES-256 VAULT & BACKUPS")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoActionCard(Icons.Rounded.Key, MsfColors.PurplePrimary, if (ar) "كلمات المرور" else "Password Vault", "${state.savedLoginsCount} saved", if (ar) "فتح" else "Open", Modifier.weight(1f), actions::onOpenPasswordVault)
            BentoActionCard(Icons.Rounded.Cookie, MsfColors.Teal, if (ar) "خزنة الكوكيز" else "Cookie Vault", "${state.lockedCookiesCount} sessions", if (ar) "فتح" else "Open", Modifier.weight(1f), actions::onOpenCookieVault)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoActionCard(Icons.Rounded.Pin, MsfColors.Purple, "TOTP 2FA Vault", "Offline OTP codes", "Open 2FA", Modifier.weight(1f), actions::onOpenTotpVault)
            BentoActionCard(Icons.Rounded.CloudSync, MsfColors.Teal, "ZK Backup", "Encrypted Argon2id", "Manage", Modifier.weight(1f), actions::onOpenZkBackup)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BentoActionCard(Icons.Rounded.Upload, MsfColors.TextSub, if (ar) "تصدير JSON" else "Export Backup", "Save config", "Export", Modifier.weight(1f), actions::onExportBackup)
            BentoActionCard(Icons.Rounded.Download, MsfColors.TextSub, if (ar) "استيراد JSON" else "Import Backup", "Restore config", "Import", Modifier.weight(1f), actions::onImportBackup)
        }
        Spacer(modifier = Modifier.height(8.dp))
        BentoActionCard(Icons.Rounded.DeleteForever, MsfColors.Danger, if (ar) "مسح جميع آثار التصفح الآن" else "Wipe All Browser Traces Now", "Cookies, cache, history & session storage", if (ar) "مسح فوري" else "Wipe Now", Modifier.fillMaxWidth(), actions::onWipeAllTraces)

        Spacer(modifier = Modifier.height(20.dp))
    }
}
