package com.agy.devhub;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.ContentBlocking;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebRequestError;
import org.mozilla.geckoview.WebResponse;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bilingual (Arabic/English) smooth dark-themed Hub:
 * 1) Searchable & categorized universal Android/OEM hidden developer tools + live hardware specs.
 * 2) Multi-tab Mozilla GeckoView (Firefox engine) browser with a Portal File Chooser on entry,
 *    persistent file selection, primary file replacement, custom HTML importer, and browser routing.
 */
public class MainActivity extends androidx.activity.ComponentActivity {

    private static final String PREFS_NAME = "devhub_prefs";
    private static final String KEY_LANG_AR = "lang_ar";
    private static final String KEY_PRIVATE_LINKS = "private_links";
    private static final String KEY_OPEN_EXTERNAL = "open_external_browser";
    private static final String KEY_EXTERNAL_PKG = "external_browser_pkg";
    private static final String KEY_SELECTED_FILE = "selected_portal_file"; // "primary" or "custom:<id>"
    private static final String KEY_AUTO_OPEN_SAVED = "auto_open_saved_portal";
    private static final String KEY_DESKTOP_UA = "portal_desktop_ua";
    private static final String KEY_ETP_STRICT = "portal_etp_strict";

    private static final int REQ_FILE_PICK = 9001;
    private static final int REQ_HTML_IMPORT = 9002;
    private static final int REQ_PRIMARY_OVERRIDE = 9003;
    private static final int REQ_AVATAR_PICK = 9004;
    private static final int REQ_CONFIRM_LOCK = 9005;
    private static final int REQ_BACKUP_EXPORT = 9006;
    private static final int REQ_BACKUP_IMPORT = 9007;
    private static final int REQ_PDF_SAVE = 9008;
    private static final int REQ_PERM_JSON_EXPORT = 9009;
    private static final int REQ_THEME_WALLPAPER = 9010;
    private static final int REQ_EXIF_IMG = 9011;
    private static final int REQ_SHRED_FILE = 9012;
    private static final int REQ_FORENSIC_FILE_LAB = 9013;
    private static final int REQ_VOICE_SEARCH = 9014;
    private static final int REQ_DEFAULT_BROWSER_ROLE = 9015;
    private static final int REQ_RUNTIME_ACTIVITY = 9305;
    private static final int REQ_FULL_CUSTOM_LOOK = 9306;
    private static final int REQ_AI_IMAGE_PICK = 9307;
    private static final int REQ_AI_CHAT_IMAGE = 9308;
    private static final int REQ_AI_CHAT_FILE = 9309;

    private static final String KEY_LAST_SECTION = "saved_last_section_v1";
    private static final String KEY_OPEN_TABS = "saved_open_tabs_v1";
    private static final String KEY_ACTIVE_TAB_IDX = "saved_active_tab_idx_v1";

    private static GeckoRuntime sGeckoRuntime;

    private static final class BrowserTab {
        final GeckoSession session;
        final boolean isPortal;
        final boolean isPrivate;
        String title = "";
        String url = "";
        String previewText = "";
        String group = "Default";
        boolean sleeping = false;
        boolean pinned = false;
        boolean canGoBack = false;
        boolean canGoForward = false;
        int progress = 100;
        boolean loading = false;

        BrowserTab(GeckoSession session, boolean isPortal, boolean isPrivate) {
            this.session = session;
            this.isPortal = isPortal;
            this.isPrivate = isPrivate;
        }

        String displayLabel(boolean ar) {
            if (isPortal) {
                return ar ? "البوابة" : "Portal";
            }
            String label = title != null ? title.trim() : "";
            if (label.isEmpty() && url != null && !url.isEmpty()) {
                try {
                    String host = Uri.parse(url).getHost();
                    if (host != null && !host.isEmpty()) {
                        label = host.startsWith("www.") ? host.substring(4) : host;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (label.isEmpty()) {
                label = ar ? "تبويب" : "Tab";
            }
            if (label.length() > 18) {
                label = label.substring(0, 17) + "…";
            }
            return (isPrivate ? "" : "") + label;
        }
    }

    private SharedPreferences prefs;
    private boolean isArabic = true;
    private boolean privateLinksMode = true;
    private boolean openExternalBrowser = false;
    private String externalBrowserPkg = "";
    private String selectedPortalFile = "primary";
    private boolean autoOpenSavedPortal = false;
    private boolean desktopUserAgent = false;
    private boolean etpStrictMode = true;
    private boolean portalFocusMode = false;
    private boolean portalDarkPageMode = false;
    private byte[] pendingPdfBytes;
    private int currentSection = 0; // 0 = Shield, 1 = System, 2 = Portal, 3 = Vault, 4 = OSINT
    private int containerCounter = 0;

    // Root & navigation views
    private LinearLayout rootLayout;
    private LinearLayout appTopBar;
    private View appBottomHairline;
    private LinearLayout appBottomBar;
    private ImageView headerAvatarView;
    private TextView headerTitleView;
    private TextView headerSubView;
    private ImageView appSettingsBtn;
    private TextView langToggleBtn;
    private LinearLayout navShieldTab;
    private LinearLayout navSystemTab;
    private LinearLayout navOsintTab;
    private LinearLayout navPortalTab;
    private LinearLayout navVaultTab;

    // Tab 0: Shield views
    private SwipeRefreshLayout shieldSwipeRefresh;
    private LinearLayout shieldRoot;
    private FrameLayout contentHost;
    private long lastProgressUiMs = 0L;
    private long lastBadgeUiMs = 0L;
    private final java.util.concurrent.ExecutorService bgPerfExec = java.util.concurrent.Executors.newSingleThreadExecutor();

    // Tab 1: System Tools views
    private SwipeRefreshLayout toolsSwipeRefresh;
    private ScrollView toolsScroll;
    private LinearLayout toolsRoot;
    private RecyclerView toolsRecycler;
    private TextView toolsEmptyView;
    private EditText toolSearchBox;
    private LinearLayout toolCatsStrip;
    private TextView statusBodyView;
    private TextView hwInspectorBtn;
    private TextView webViewFlagsBadge;
    private LinearLayout commandGridHost;
    private ShizukuHelper shizukuHelper;
    private FrameLayout outerShell;
    private LinearLayout lockOverlayView;
    private LinearLayout entrySplashOverlay;

    // Tab 3: Vault Stealth & Identity views
    private View vaultScroll;
    private LinearLayout vaultRoot;

    // Tab 4: Native OSINT Command Center (no Portal needed)
    private View osintScroll;
    private LinearLayout osintRoot;
    private View aiChatView;
    private String selectedCategory = DeviceToolsRegistry.CAT_ALL;
    private String toolQuery = "";
    private List<DeviceToolsRegistry.ToolEntry> cachedAllTools = new ArrayList<>();
    private final List<DeviceToolsRegistry.ToolEntry> visibleTools = new ArrayList<>();
    private ToolsRecyclerAdapter toolsAdapter;
    private final List<String> cachedWebViewFlags = new ArrayList<>();

    // Tab 1: Multi-tab Firefox / GeckoView views
    private LinearLayout portalContainer;
    private LinearLayout portalToolbar;
    private HorizontalScrollView browserTabsScroll;
    private LinearLayout portalQuickBar;
    private TextView shieldQuickPill;
    private TextView modeQuickPill;
    private TextView vpnQuickPill;
    private TextView cfQuickPill;
    private TextView dohQuickPill;
    private TextView rawQuickPill;
    private GeckoView geckoView;
    private ProgressBar progressBar;
    private EditText urlBarView;
    private ImageView btnHome;
    private ImageView btnBack;
    private ImageView btnForward;
    private ImageView btnReload;
    private ImageView btnFiles;
    private ImageView btnPageTools;
    private ImageView btnPortalSettings;
    private ImageView btnPortalShield;
    private TextView tabCountPill;
    private LinearLayout immersiveExitFab;
    private LinearLayout browserTabsStrip;

    private LocalPortalServer portalServer;
    private final List<BrowserTab> openTabs = new ArrayList<>();
    private final List<String[]> closedTabsHistory = new ArrayList<>();
    private int activeTabIndex = 0;
    private LinearLayout addressSuggestBox;
    private ImageView siteSecurityBadge;
    private boolean portalInitialized = false;
    private boolean restoredTabsOnBoot = false;
    private AlertDialog activeChooserDialog;

    private GeckoResult<GeckoSession.PromptDelegate.PromptResponse> pendingFileResult;
    private GeckoSession.PromptDelegate.FilePrompt pendingFilePrompt;
    private GeckoResult<Intent> pendingRuntimeActivityResult;

    private final com.agy.devhub.compose.ComposeBridge.DashboardStateHolder composeSysHolder =
            new com.agy.devhub.compose.ComposeBridge.DashboardStateHolder();
    private final com.agy.devhub.compose.ComposeBridge.ShieldStateHolder composeShieldHolder =
            new com.agy.devhub.compose.ComposeBridge.ShieldStateHolder();
    private final com.agy.devhub.compose.ComposeBridge.SettingsStateHolder composeSettingsHolder =
            new com.agy.devhub.compose.ComposeBridge.SettingsStateHolder();
    private final com.agy.devhub.compose.ComposeBridge.OsintStateHolder composeOsintHolder =
            new com.agy.devhub.compose.ComposeBridge.OsintStateHolder();
    private final com.agy.devhub.compose.ComposeBridge.AiChatStateHolder composeAiHolder =
            new com.agy.devhub.compose.ComposeBridge.AiChatStateHolder();
    private final com.agy.devhub.compose.ComposeBridge.AiOrbStateHolder composeOrbHolder =
            new com.agy.devhub.compose.ComposeBridge.AiOrbStateHolder();
    private androidx.compose.ui.platform.ComposeView composeOrbView;
    private boolean aiOrbIsOpen = false;
    private boolean aiOrbEnabled = true;
    private final com.agy.devhub.compose.ComposeBridge.DockStateHolder composeDockHolder =
            new com.agy.devhub.compose.ComposeBridge.DockStateHolder();
    private androidx.compose.ui.platform.ComposeView composeDockView;

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event != null && event.getAction() == KeyEvent.ACTION_DOWN
                && event.getKeyCode() == KeyEvent.KEYCODE_P
                && event.isCtrlPressed() && event.isShiftPressed()) {
            openCommandPalette();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AppBrandingManager.ensureV32DefaultIcon(this);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (!prefs.getBoolean("v64_normal_default_done", false)) {
            PortalPrivacyShield.applyNormalSafeDefaults(this);
            PrivacySecuritySuite.setGhostMode(this, false);
            prefs.edit()
                    .putBoolean("v64_normal_default_done", true)
                    .putString(KEY_SELECTED_FILE, "standalone")
                    .putBoolean(KEY_PRIVATE_LINKS, false)
                    .putBoolean(KEY_ETP_STRICT, false)
                    .apply();
        }
        if (!prefs.getBoolean("v641_home_hub_done", false)) {
            prefs.edit()
                    .putBoolean("v641_home_hub_done", true)
                    .putString(KEY_SELECTED_FILE, "home")
                    .apply();
        }
        boolean defaultAr = "ar".equalsIgnoreCase(java.util.Locale.getDefault().getLanguage());
        isArabic = prefs.getBoolean(KEY_LANG_AR, defaultAr);
        privateLinksMode = prefs.getBoolean(KEY_PRIVATE_LINKS, false);
        openExternalBrowser = prefs.getBoolean(KEY_OPEN_EXTERNAL, false);
        externalBrowserPkg = prefs.getString(KEY_EXTERNAL_PKG, "");
        selectedPortalFile = prefs.getString(KEY_SELECTED_FILE, "home");
        autoOpenSavedPortal = prefs.getBoolean(KEY_AUTO_OPEN_SAVED, true);
        desktopUserAgent = prefs.getBoolean(KEY_DESKTOP_UA, false);
        etpStrictMode = prefs.getBoolean(KEY_ETP_STRICT, false);
        aiOrbEnabled = prefs.getBoolean("ai_floating_orb_enabled", true);

        ThemeStudioManager.applyTheme(this);
        getWindow().setStatusBarColor(UiKit.BG_BAR);
        getWindow().setNavigationBarColor(UiKit.BG_BAR);
        PrivacySecuritySuite.applyPrivacyScreenFlag(this);

        buildRootShell();
        outerShell = new FrameLayout(this);
        outerShell.addView(rootLayout, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        AiAssistantManager.setAppActionBridge(createAppActionBridge());
        composeOrbView = com.agy.devhub.compose.ComposeBridge.createFloatingAiOrbView(
                this,
                composeOrbHolder,
                composeAiHolder,
                new com.agy.devhub.compose.AiOrbActions() {
                    @Override public void onToggleOpen() {
                        aiOrbIsOpen = !aiOrbIsOpen;
                        pushComposeAiState();
                        pushComposeOrbState();
                    }
                    @Override public void onClose() {
                        aiOrbIsOpen = false;
                        pushComposeOrbState();
                    }
                    @Override public void onExpandToFullAi() {
                        aiOrbIsOpen = false;
                        pushComposeOrbState();
                        switchSection(5, true);
                    }
                    @Override public void onQuickPrompt(String prompt) {
                        createComposeAiActions().onSendPrompt(prompt);
                    }
                },
                createComposeAiActions()
        );
        outerShell.addView(composeOrbView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        pushComposeOrbState();

        if (SecurityBackupHelper.isLockEnabled(this)) {
            lockOverlayView = SecurityBackupHelper.buildLockScreenOverlay(
                    this, isArabic, REQ_CONFIRM_LOCK, this::unlockAppOverlay);
            outerShell.addView(lockOverlayView, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else {
            entrySplashOverlay = SecurityBackupHelper.buildEntrySplashOverlay(this, isArabic);
            outerShell.addView(entrySplashOverlay, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            outerShell.postDelayed(() -> {
                if (entrySplashOverlay != null && outerShell != null) {
                    entrySplashOverlay.animate().alpha(0f).setDuration(110).withEndAction(() -> {
                        if (outerShell != null && entrySplashOverlay != null) {
                            outerShell.removeView(entrySplashOverlay);
                            entrySplashOverlay = null;
                        }
                    }).start();
                }
            }, 40);
        }

        setContentView(outerShell);
        shizukuHelper = new ShizukuHelper(this);
        shizukuHelper.init(() -> {
            renderShieldSection();
            refreshSystemStatus();
        });
        if (BuiltInAdbManager.isAutoStartEnabled(this)) {
            java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
                if (!shizukuHelper.hasShizukuPermission()) {
                    BuiltInAdbManager.get(this).autoStartWirelessAndShizukuBlocking(this);
                    runOnUiThread(() -> {
                        renderShieldSection();
                        refreshSystemStatus();
                    });
                }
            });
        }
        outerShell.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                LivePermissionMonitorEngine.get(this).attachNativeWatchers();
            }
        }, 350);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(panicTileReceiver,
                        new android.content.IntentFilter(PanicQuickTileService.ACTION_PANIC_WIPE_NOW),
                        RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(panicTileReceiver,
                        new android.content.IntentFilter(PanicQuickTileService.ACTION_PANIC_WIPE_NOW));
            }
        } catch (Throwable ignored) {
        }
        applyLanguageAndRender();
        int savedSection = AppSettingsAboutDialog.isKeepSessionStateEnabled(this)
                ? prefs.getInt(KEY_LAST_SECTION, 0)
                : 0;
        if (!"last".equals(UiKit.START_TAB)) {
            try { savedSection = Integer.parseInt(UiKit.START_TAB); } catch (Throwable ignored) {}
        }
        if (savedSection < 0 || savedSection > 4) savedSection = 0;
        switchSection(savedSection, false);
        handleIncomingBrowserIntent(getIntent());

        if (PermissionsOnboardingDialog.shouldShowOnFirstLaunch(this)
                && !SecurityBackupHelper.isLockEnabled(this)) {
            outerShell.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    PermissionsOnboardingDialog.show(this, shizukuHelper, isArabic, true);
                }
            }, 450);
        } else if (AppSettingsAboutDialog.consumeShouldShowWhatsNewOnUpdate(this)
                && !SecurityBackupHelper.isLockEnabled(this)) {
            outerShell.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    openAppSettingsAbout(1);
                }
            }, 680);
        }
    }

    private volatile boolean activityResumed = false;

    @Override
    protected void onPause() {
        activityResumed = false;
        saveSessionState();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        PrivacySecuritySuite.scheduleClipboardWipe(this);
        updatePortalStatusPills();
        if (currentSection == 0) {
            renderShieldSection();
        } else if (currentSection == 1) {
            refreshSystemStatus();
        } else if (currentSection == 3) {
            renderVaultSection();
        }
    }

    @Override
    protected void onStop() {
        saveSessionState();
        super.onStop();
        if (!isChangingConfigurations() && PrivacySecuritySuite.isGhostMode(this)) {
            performZeroTracePortalWipe(false);
            PortalPrivacyShield.rotateSessionNoiseSeed();
        }
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(panicTileReceiver);
        } catch (Throwable ignored) {
        }
        if (PrivacySecuritySuite.isGhostMode(this)) {
            performZeroTracePortalWipe(false);
        }
        for (BrowserTab tab : openTabs) {
            tab.session.close();
        }
        openTabs.clear();
        if (portalServer != null) {
            portalServer.stop();
            portalServer = null;
        }
        if (shizukuHelper != null) {
            shizukuHelper.destroy();
            shizukuHelper = null;
        }
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (currentSection == 2 && portalInitialized) {
            BrowserTab active = getActiveTab();
            if (active != null && active.canGoBack) {
                active.session.goBack();
                return;
            }
            if (active != null && !active.isPortal) {
                closeBrowserTab(activeTabIndex);
                return;
            }
            switchSection(0, false);
            return;
        }
        if (currentSection != 0) {
            switchSection(0, false);
            return;
        }
        saveSessionState();
        moveTaskToBack(true);
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_PICK && pendingFileResult != null && pendingFilePrompt != null) {
            GeckoResult<GeckoSession.PromptDelegate.PromptResponse> res = pendingFileResult;
            GeckoSession.PromptDelegate.FilePrompt prompt = pendingFilePrompt;
            pendingFileResult = null;
            pendingFilePrompt = null;

            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                res.complete(prompt.confirm(this, data.getData()));
            } else {
                res.complete(prompt.dismiss());
            }
            return;
        }

        if (requestCode == TrafficMonitorDialog.REQ_LOCAL_VPN_PREPARE) {
            if (resultCode == RESULT_OK) {
                TrafficMonitorDialog.startLocalVpnAfterPrepare(this);
                Toast.makeText(this, Strings.t(isArabic, "تم تشغيل جدار DNS المحلي و PCAP", "Local DNS Firewall & PCAP active"), Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (requestCode == REQ_CONFIRM_LOCK) {
            if (resultCode == RESULT_OK) {
                unlockAppOverlay();
            }
            return;
        }

        if (requestCode == REQ_VOICE_SEARCH && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                navigateFromAddressBar(matches.get(0));
            }
            return;
        }

        if (requestCode == REQ_DEFAULT_BROWSER_ROLE) {
            Toast.makeText(this, resultCode == RESULT_OK
                    ? Strings.t(isArabic, "تم تعيين MSFVENOME كمتصفح افتراضي!", "MSFVENOME set as Default Browser!")
                    : Strings.t(isArabic, "يمكنك تغييره من إعدادات التطبيقات الافتراضية", "Manage in Default Apps settings"),
                    Toast.LENGTH_SHORT).show();
            return;
        }

        if (requestCode == REQ_RUNTIME_ACTIVITY && pendingRuntimeActivityResult != null) {
            GeckoResult<Intent> res = pendingRuntimeActivityResult;
            pendingRuntimeActivityResult = null;
            if (resultCode == RESULT_OK) {
                res.complete(data != null ? data : new Intent());
            } else {
                res.completeExceptionally(new RuntimeException("Activity cancelled: " + resultCode));
            }
            return;
        }

        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            if (requestCode == REQ_HTML_IMPORT) {
                handleCustomHtmlPicked(data.getData());
            } else if (requestCode == REQ_PRIMARY_OVERRIDE) {
                handlePrimaryOverridePicked(data.getData());
            } else if (requestCode == REQ_AVATAR_PICK) {
                handleCustomAvatarPicked(data.getData());
            } else if (requestCode == REQ_BACKUP_EXPORT) {
                try {
                    SecurityBackupHelper.writeBackupToUri(this, data.getData());
                    Toast.makeText(this, Strings.t(isArabic, "تم حفظ النسخة الاحتياطية بنجاح", "Backup exported successfully"), Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Toast.makeText(this, Strings.t(isArabic, "فشل التصدير: ", "Export failed: ") + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            } else if (requestCode == REQ_BACKUP_IMPORT) {
                try {
                    int filesRestored = SecurityBackupHelper.restoreBackupFromUri(this, data.getData());
                    boolean defaultAr = "ar".equalsIgnoreCase(java.util.Locale.getDefault().getLanguage());
        isArabic = prefs.getBoolean(KEY_LANG_AR, defaultAr);
                    privateLinksMode = prefs.getBoolean(KEY_PRIVATE_LINKS, true);
                    openExternalBrowser = prefs.getBoolean(KEY_OPEN_EXTERNAL, false);
                    externalBrowserPkg = prefs.getString(KEY_EXTERNAL_PKG, "");
                    desktopUserAgent = prefs.getBoolean(KEY_DESKTOP_UA, false);
                    etpStrictMode = prefs.getBoolean(KEY_ETP_STRICT, true);
                    applyLanguageAndRender();
                    Toast.makeText(this, Strings.t(isArabic, "تم استيراد الإعدادات و" + filesRestored + " ملف HTML", "Restored settings & " + filesRestored + " HTML files"), Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Toast.makeText(this, Strings.t(isArabic, "فشل الاستيراد: ", "Import failed: ") + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            } else if (requestCode == REQ_PDF_SAVE && pendingPdfBytes != null) {
                byte[] pdfData = pendingPdfBytes;
                pendingPdfBytes = null;
                try (java.io.OutputStream os = getContentResolver().openOutputStream(data.getData())) {
                    if (os != null) {
                        os.write(pdfData);
                        Toast.makeText(this, Strings.t(isArabic, "تم حفظ الصفحة كملف PDF", "Saved page as PDF"), Toast.LENGTH_LONG).show();
                    }
                } catch (Throwable t) {
                    Toast.makeText(this, Strings.t(isArabic, "فشل حفظ PDF: ", "PDF save failed: ") + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            } else if (requestCode == ProShizukuToolsDialog.REQ_PRO_INSTALL_PKG) {
                ProShizukuToolsDialog.handlePickedPackage(this, data.getData());
            } else if (requestCode == REQ_PERM_JSON_EXPORT) {
                try {
                    LivePermissionMonitorEngine.get(this).writeExportToUri(data.getData());
                    Toast.makeText(this, Strings.t(isArabic, "تم تصدير سجل الأذونات (JSON)", "Exported Permission Timeline JSON"), Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Toast.makeText(this, Strings.t(isArabic, "فشل التصدير: ", "Export failed: ") + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            } else if (requestCode == REQ_THEME_WALLPAPER) {
                boolean ok = ThemeStudioManager.saveWallpaperFromUri(this, data.getData());
                if (ok) {
                    applyDynamicThemeNow();
                    Toast.makeText(this, Strings.t(isArabic, "تم تطبيق خلفية التطبيق", "Custom wallpaper applied"), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, Strings.t(isArabic, "تعذر تحميل الصورة", "Failed to load wallpaper"), Toast.LENGTH_SHORT).show();
                }
            } else if (requestCode == REQ_FULL_CUSTOM_LOOK) {
                try {
                    android.graphics.Bitmap bmp = AppBrandingManager.saveCustomAvatar(this, data.getData());
                    SharedPreferences sp = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                    boolean ext = sp.getBoolean("photo_extract_colors", true);
                    boolean wall = sp.getBoolean("photo_use_wallpaper", true);
                    if (ext) {
                        ThemeStudioManager.applyThemeFromPhoto(this, bmp, wall);
                    } else if (wall) {
                        ThemeStudioManager.saveWallpaperFromUri(this, data.getData());
                    }
                    applyDynamicThemeNow();
                    Toast.makeText(this, Strings.t(isArabic, "تم تغيير شكل وألوان وأيقونة التطبيق بالكامل!", "Full app look transformed from photo!"), Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Toast.makeText(this, Strings.t(isArabic, "تعذر تحميل الصورة: ", "Failed: ") + t.getMessage(), Toast.LENGTH_SHORT).show();
                }
            } else if (requestCode == REQ_AI_IMAGE_PICK) {
                AiAssistantManager.analyzeImageFromUri(this, data.getData(), isArabic);
            } else if (requestCode == REQ_AI_CHAT_IMAGE) {
                aiAttachedImageUri = data.getData();
                aiAttachedFileLabel = "Image Ready";
                aiAttachedFileText = "";
                pushComposeAiState();
            } else if (requestCode == REQ_AI_CHAT_FILE) {
                Uri fUri = data.getData();
                if (fUri != null) {
                    aiAttachedImageUri = null;
                    aiAttachedFileLabel = fUri.getLastPathSegment() != null ? fUri.getLastPathSegment() : "File";
                    try (java.io.InputStream is = getContentResolver().openInputStream(fUri);
                         java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream()) {
                        byte[] buf = new byte[4096];
                        int n, total = 0;
                        while (is != null && (n = is.read(buf)) != -1 && total < 16384) {
                            bos.write(buf, 0, n);
                            total += n;
                        }
                        aiAttachedFileText = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    } catch (Throwable ignored) {
                        aiAttachedFileText = "(Binary or unreadable file)";
                    }
                    pushComposeAiState();
                }
            } else if (requestCode == REQ_EXIF_IMG) {
                ExifAndShredderDialog.handleExifCleanResult(this, data.getData(), isArabic);
            } else if (requestCode == REQ_SHRED_FILE) {
                ExifAndShredderDialog.handleShredFileResult(this, data.getData(), isArabic);
            } else if (requestCode == REQ_FORENSIC_FILE_LAB) {
                OsintAndFileLabDialog.handlePickedFileResult(this, data.getData());
            } else if (requestCode == ZeroKnowledgeBackupManager.REQ_ZK_EXPORT) {
                ZeroKnowledgeBackupManager.handleExportResult(this, data.getData(), isArabic);
            } else if (requestCode == ZeroKnowledgeBackupManager.REQ_ZK_IMPORT) {
                ZeroKnowledgeBackupManager.handleImportResult(this, data.getData(), isArabic, this::applyLanguageAndRender);
            }
        }
    }

    private void buildRootShell() {
        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        ThemeStudioManager.applyRootWallpaper(this, rootLayout);

        rootLayout.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(WindowInsets.Type.systemBars());
                rootLayout.setPadding(sys.left, sys.top, sys.right, sys.bottom);
            } else {
                rootLayout.setPadding(
                        insets.getSystemWindowInsetLeft(),
                        insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(),
                        insets.getSystemWindowInsetBottom()
                );
            }
            return insets;
        });

        // Material 3 Tonal Top App Bar
        LinearLayout topBar = new LinearLayout(this);
        appTopBar = topBar;
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(UiKit.BG_CANVAS);
        topBar.setPadding(dp(12), dp(6), dp(12), dp(6));

        headerAvatarView = new ImageView(this);
        headerAvatarView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setColor(UiKit.BG_CARD);
        avBg.setCornerRadius(dp(999));
        avBg.setStroke(dp(1), UiKit.BORDER_STRONG);
        headerAvatarView.setBackground(avBg);
        headerAvatarView.setClipToOutline(true);
        headerAvatarView.setPadding(dp(2), dp(2), dp(2), dp(2));
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        avLp.setMarginEnd(dp(8));
        headerAvatarView.setLayoutParams(avLp);
        headerAvatarView.setOnClickListener(v -> showAppBrandingSettingsDialog());
        topBar.addView(headerAvatarView);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        headerTitleView = new TextView(this);
        headerTitleView.setTextColor(UiKit.TEXT_MAIN);
        headerTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        headerTitleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleCol.addView(headerTitleView);

        headerSubView = new TextView(this);
        headerSubView.setVisibility(View.GONE);
        titleCol.addView(headerSubView);

        topBar.addView(titleCol);

        TextView topVpnPill = UiKit.makePill(this,
                LocalDnsVpnService.isRunning ? "VPN ON" : "VPN",
                UiKit.BG_CARD, UiKit.BORDER,
                LocalDnsVpnService.isRunning ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB, 10.5f, 999);
        LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tvLp.setMarginEnd(dp(5));
        topVpnPill.setLayoutParams(tvLp);
        topVpnPill.setOnClickListener(v -> {
            if (LocalDnsVpnService.isRunning) {
                Intent stopIntent = new Intent(this, LocalDnsVpnService.class);
                stopIntent.setAction(LocalDnsVpnService.ACTION_STOP);
                startService(stopIntent);
                topVpnPill.setText("VPN");
                topVpnPill.setTextColor(UiKit.TEXT_SUB);
                Toast.makeText(this, Strings.t(isArabic, "تم إيقاف VPN الدرع", "Shield VPN stopped"), Toast.LENGTH_SHORT).show();
            } else {
                Intent prep = android.net.VpnService.prepare(this);
                if (prep != null) {
                    startActivityForResult(prep, 9402);
                } else {
                    Intent startIntent = new Intent(this, LocalDnsVpnService.class);
                    startIntent.setAction(LocalDnsVpnService.ACTION_START);
                    if (Build.VERSION.SDK_INT >= 26) startForegroundService(startIntent);
                    else startService(startIntent);
                    topVpnPill.setText("VPN ON");
                    topVpnPill.setTextColor(UiKit.ACCENT_GREEN);
                    Toast.makeText(this, Strings.t(isArabic, "تم تشغيل VPN الدرع", "Shield VPN active"), Toast.LENGTH_SHORT).show();
                }
            }
            refreshSystemStatus();
        });
        topBar.addView(topVpnPill);

        TextView topPluginsPill = UiKit.makePill(this, "Plugins",
                UiKit.BG_CARD, UiKit.BORDER, UiKit.ACCENT_PURPLE, 11f, 999);
        LinearLayout.LayoutParams tpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tpLp.setMarginEnd(dp(6));
        topPluginsPill.setLayoutParams(tpLp);
        topPluginsPill.setOnClickListener(v -> {
            if (currentSection == 3) {
                openAppSettingsAbout(0);
                return;
            }
            String sec = WorkshopManager.SECTION_SHIELD;
            if (currentSection == 1) sec = WorkshopManager.SECTION_SYSTEM;
            else if (currentSection == 2) sec = WorkshopManager.SECTION_BROWSER;
            else if (currentSection == 4) sec = WorkshopManager.SECTION_OSINT;
            WorkshopDialog.show(this, shizukuHelper, sGeckoRuntime, isArabic, sec, true, () -> {
                applyContentBlockingSettings();
                refreshSystemStatus();
            });
        });
        topBar.addView(topPluginsPill);

        appSettingsBtn = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_sliders);
        appSettingsBtn.setBackground(UiKit.rippleRound(this, UiKit.BG_CARD, UiKit.BORDER, 999));
        LinearLayout.LayoutParams asLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        asLp.setMarginEnd(dp(8));
        appSettingsBtn.setLayoutParams(asLp);
        appSettingsBtn.setOnClickListener(v -> openAppSettingsAbout(0));
        topBar.addView(appSettingsBtn);

        langToggleBtn = UiKit.makePill(this, "EN / ع", UiKit.BG_CARD, UiKit.BORDER, UiKit.TEXT_MAIN, 12f, 999);
        langToggleBtn.setOnClickListener(v -> {
            isArabic = !isArabic;
            prefs.edit().putBoolean(KEY_LANG_AR, isArabic).apply();
            applyLanguageAndRender();
        });
        topBar.addView(langToggleBtn);
        topBar.setVisibility(View.GONE);
        rootLayout.addView(topBar);

        // Main Content Host (Lazy-mounted on first visit for instant cold startup)
        contentHost = new FrameLayout(this);
        contentHost.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        rootLayout.addView(contentHost);

        // Floating Pill 5-Tab Bottom Navigation Bar (Shield | System | OSINT | Portal | Settings)
        View botHairline = new View(this);
        appBottomHairline = botHairline;
        botHairline.setBackgroundColor(UiKit.BORDER);
        botHairline.setVisibility(View.GONE);
        rootLayout.addView(botHairline, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout bottomBar = new LinearLayout(this);
        appBottomBar = bottomBar;
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        android.graphics.drawable.GradientDrawable baseDockBg = new android.graphics.drawable.GradientDrawable();
        baseDockBg.setColor(UiKit.BG_BAR);
        baseDockBg.setCornerRadius(dp(22));
        baseDockBg.setStroke(dp(1), UiKit.BORDER);
        bottomBar.setBackground(baseDockBg);
        bottomBar.setPadding(dp(6), dp(5), dp(6), dp(5));
        LinearLayout.LayoutParams baseDockLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        baseDockLp.setMargins(dp(12), dp(4), dp(12), dp(8));
        bottomBar.setLayoutParams(baseDockLp);

        navShieldTab = UiKit.makeBottomNavTab(this, R.drawable.ic_vec_shield, "Shield");
        navShieldTab.setOnClickListener(v -> switchSection(0, false));
        LinearLayout.LayoutParams nb1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nb1.setMarginEnd(dp(3));
        bottomBar.addView(navShieldTab, nb1);

        navSystemTab = UiKit.makeBottomNavTab(this, R.drawable.ic_vec_terminal, "System");
        navSystemTab.setOnClickListener(v -> switchSection(1, false));
        LinearLayout.LayoutParams nb2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nb2.setMarginEnd(dp(3));
        bottomBar.addView(navSystemTab, nb2);

        navOsintTab = UiKit.makeBottomNavTab(this, R.drawable.ic_vec_search, "OSINT");
        navOsintTab.setOnClickListener(v -> switchSection(4, false));
        LinearLayout.LayoutParams nbOsint = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nbOsint.setMarginEnd(dp(3));
        bottomBar.addView(navOsintTab, nbOsint);

        navPortalTab = UiKit.makeBottomNavTab(this, R.drawable.ic_vec_dns, "Portal");
        navPortalTab.setOnClickListener(v -> switchSection(2, true));
        LinearLayout.LayoutParams nb3 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nb3.setMarginEnd(dp(3));
        bottomBar.addView(navPortalTab, nb3);

        navVaultTab = UiKit.makeBottomNavTab(this, R.drawable.ic_vec_sliders, "Settings");
        navVaultTab.setOnClickListener(v -> switchSection(3, false));
        bottomBar.addView(navVaultTab, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if ("top".equals(UiKit.NAV_POS)) {
            int idx = rootLayout.indexOfChild(contentHost);
            if (idx >= 0) {
                rootLayout.addView(bottomBar, idx);
                rootLayout.addView(botHairline, idx + 1, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
            } else {
                rootLayout.addView(bottomBar);
            }
        } else if ("floating".equals(UiKit.NAV_POS)) {
            android.graphics.drawable.GradientDrawable dockBg = new android.graphics.drawable.GradientDrawable();
            dockBg.setColor(UiKit.BG_BAR);
            dockBg.setCornerRadius(dp(24));
            dockBg.setStroke(dp(1), UiKit.BORDER_STRONG);
            bottomBar.setBackground(dockBg);
            LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dockLp.setMargins(dp(12), dp(4), dp(12), dp(10));
            botHairline.setVisibility(View.GONE);
            rootLayout.addView(bottomBar, dockLp);
        } else {
            rootLayout.addView(bottomBar);
        }
        composeDockView = com.agy.devhub.compose.ComposeBridge.createFloatingDockView(
                this, composeDockHolder, sec -> {
                    switchSection(sec, false);
                    return kotlin.Unit.INSTANCE;
                });
        rootLayout.addView(composeDockView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        if (bottomBar != null) bottomBar.setVisibility(View.GONE);
    }

    private void buildToolsShell(LinearLayout root) {
        buildStatusCard(root);

        // Material 3 Tonal Expressive Search Box
        toolSearchBox = new EditText(this);
        toolSearchBox.setTextColor(UiKit.TEXT_MAIN);
        toolSearchBox.setHintTextColor(UiKit.TEXT_SUB);
        toolSearchBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        toolSearchBox.setSingleLine(true);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(UiKit.BG_CARD);
        searchBg.setCornerRadius(dp(999));
        searchBg.setStroke(dp(1), UiKit.BORDER);
        toolSearchBox.setBackground(searchBg);
        toolSearchBox.setPadding(dp(16), dp(11), dp(16), dp(11));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        sLp.topMargin = dp(2);
        sLp.bottomMargin = dp(10);
        toolSearchBox.setLayoutParams(sLp);
        toolSearchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                toolQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                renderFilteredTools(false);
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });
        root.addView(toolSearchBox);
        if (!UiKit.SHOW_SEARCH) toolSearchBox.setVisibility(View.GONE);

        HorizontalScrollView catScroll = new HorizontalScrollView(this);
        catScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        csLp.bottomMargin = dp(10);
        catScroll.setLayoutParams(csLp);

        toolCatsStrip = new LinearLayout(this);
        toolCatsStrip.setOrientation(LinearLayout.HORIZONTAL);
        catScroll.addView(toolCatsStrip);
        root.addView(catScroll);

        toolsRecycler = new RecyclerView(this);
        toolsRecycler.setLayoutManager(new LinearLayoutManager(this));
        toolsRecycler.setNestedScrollingEnabled(false);
        toolsAdapter = new ToolsRecyclerAdapter();
        toolsRecycler.setAdapter(toolsAdapter);
        root.addView(toolsRecycler, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        toolsEmptyView = new TextView(this);
        toolsEmptyView.setTextColor(UiKit.TEXT_SUB);
        toolsEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        toolsEmptyView.setPadding(dp(8), dp(24), dp(8), dp(24));
        toolsEmptyView.setGravity(Gravity.CENTER);
        toolsEmptyView.setVisibility(View.GONE);
        root.addView(toolsEmptyView);
    }

    private LinearLayout buildPortalContainer() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(UiKit.BG_CANVAS);

        // Slim Single-Row Browser Omnibar (v14.0 Spacious Viewport)
        portalToolbar = new LinearLayout(this);
        portalToolbar.setOrientation(LinearLayout.HORIZONTAL);
        portalToolbar.setGravity(Gravity.CENTER_VERTICAL);
        portalToolbar.setBackgroundColor(UiKit.BG_CARD);
        portalToolbar.setPadding(dp(6), dp(5), dp(6), dp(5));
        LinearLayout bar = portalToolbar;

        // Keep legacy action icons initialized for safe state updates; surfaced in Shield Hub
        btnHome = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_home);
        btnForward = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_forward);
        btnReload = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_reload);
        btnPageTools = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_lock);
        btnFiles = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_folder);

        btnBack = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_back);
        btnBack.setOnClickListener(v -> {
            BrowserTab active = getActiveTab();
            if (active != null && active.canGoBack) {
                active.session.goBack();
            } else if (active != null && !active.isPortal) {
                closeBrowserTab(activeTabIndex);
            }
        });
        bar.addView(btnBack, new LinearLayout.LayoutParams(dp(26), dp(26)));

        btnHome.setOnClickListener(v -> openBrowserHome());
        bar.addView(btnHome, new LinearLayout.LayoutParams(dp(26), dp(26)));

        siteSecurityBadge = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_lock);
        siteSecurityBadge.setColorFilter(UiKit.ACCENT_GREEN);
        siteSecurityBadge.setPadding(dp(5), dp(5), dp(5), dp(5));
        siteSecurityBadge.setOnClickListener(v -> showSiteShieldStatusDialog());
        bar.addView(siteSecurityBadge, new LinearLayout.LayoutParams(dp(26), dp(26)));

        urlBarView = new EditText(this);
        urlBarView.setTextColor(UiKit.TEXT_MAIN);
        urlBarView.setHintTextColor(UiKit.TEXT_SUB);
        urlBarView.setHint(Strings.t(isArabic, "ابحث أو اكتب رابطاً...", "Search or enter URL..."));
        urlBarView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        urlBarView.setSingleLine(true);
        urlBarView.setSelectAllOnFocus(true);
        urlBarView.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlBarView.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlBarView.setGravity(Gravity.CENTER_VERTICAL);
        urlBarView.setBackground(UiKit.rippleRound(this, UiKit.BG_CANVAS, UiKit.BORDER, 999));
        urlBarView.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams urlLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        urlLp.setMarginStart(dp(3));
        urlLp.setMarginEnd(dp(3));
        urlBarView.setLayoutParams(urlLp);
        urlBarView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (urlBarView.hasFocus()) {
                    updateAddressSuggestions(s != null ? s.toString() : "");
                }
            }
        });
        urlBarView.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && addressSuggestBox != null) {
                addressSuggestBox.setVisibility(View.GONE);
            }
        });
        urlBarView.setOnEditorActionListener((tv, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                navigateFromAddressBar(tv.getText() != null ? tv.getText().toString() : "");
                return true;
            }
            return false;
        });
        bar.addView(urlBarView);

        ImageView voiceBtn = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_mic);
        voiceBtn.setColorFilter(UiKit.TEXT_SUB);
        voiceBtn.setPadding(dp(5), dp(5), dp(5), dp(5));
        voiceBtn.setOnClickListener(v -> launchVoiceSearch());
        voiceBtn.setOnLongClickListener(v -> {
            showQrScannerDialog();
            return true;
        });
        bar.addView(voiceBtn, new LinearLayout.LayoutParams(dp(26), dp(26)));

        btnReload.setOnClickListener(v -> {
            BrowserTab active = getActiveTab();
            if (active != null) {
                if (active.loading) active.session.stop();
                else active.session.reload();
            }
        });
        bar.addView(btnReload, new LinearLayout.LayoutParams(dp(26), dp(26)));

        // Prominent Shield Hub Icon above browser (shows current site status: Standard / Strict / OFF + Forget on Close + blocked count)
        btnPortalShield = UiKit.makeToolbarVectorIcon(this, R.drawable.ic_vec_shield);
        btnPortalShield.setPadding(dp(5), dp(5), dp(5), dp(5));
        btnPortalShield.setOnClickListener(v -> showSiteShieldStatusDialog());
        btnPortalShield.setOnLongClickListener(v -> {
            boolean raw = !PortalPrivacyShield.isRawBrowsingEnabled(this);
            PortalPrivacyShield.setRawBrowsingEnabled(this, raw);
            applyContentBlockingSettings();
            Toast.makeText(this, raw
                    ? Strings.t(isArabic, "تم إيقاف الدروع مؤقتاً (Raw)", "Shields OFF (Raw Mode)")
                    : Strings.t(isArabic, "تم تفعيل درع الخصوصية 55k", "55k Privacy Shield ACTIVE"), Toast.LENGTH_SHORT).show();
            BrowserTab active = getActiveTab();
            if (active != null) active.session.reload();
            return true;
        });
        LinearLayout.LayoutParams shLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        shLp.setMarginEnd(dp(4));
        bar.addView(btnPortalShield, shLp);

        // Compact Tab Counter Pill ([N]) -> opens Tab Switcher Modal
        tabCountPill = new TextView(this);
        tabCountPill.setText("1");
        tabCountPill.setTextColor(UiKit.TEXT_MAIN);
        tabCountPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tabCountPill.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tabCountPill.setGravity(Gravity.CENTER);
        tabCountPill.setBackground(UiKit.rippleRound(this, UiKit.BG_CANVAS, UiKit.BORDER_STRONG, 7));
        tabCountPill.setOnClickListener(v -> showTabSwitcherModal());
        tabCountPill.setOnLongClickListener(v -> {
            ensurePortalServerAndRuntime();
            String homeUrl = portalServer != null ? portalServer.getStartHubUrl() : "https://www.google.com";
            BrowserTab newTab = createBrowserTab(false, privateLinksMode, true);
            newTab.url = homeUrl;
            newTab.title = Strings.t(isArabic, "تبويب جديد", "New Tab");
            openTabs.add(newTab);
            selectBrowserTab(openTabs.size() - 1);
            newTab.session.loadUri(homeUrl);
            return true;
        });
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(dp(26), dp(26));
        tcLp.setMarginEnd(dp(3));
        bar.addView(tabCountPill, tcLp);

        TextView threeDotsBtn = UiKit.makePill(this, "⋮", UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 16f, 8);
        threeDotsBtn.setPadding(dp(9), dp(2), dp(9), dp(2));
        threeDotsBtn.setOnClickListener(v -> showVerticalAccordionBrowserMenu());
        threeDotsBtn.setOnLongClickListener(v -> {
            togglePortalFocusMode(!portalFocusMode);
            return true;
        });
        bar.addView(threeDotsBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(28)));

        box.addView(bar);

        addressSuggestBox = new LinearLayout(this);
        addressSuggestBox.setOrientation(LinearLayout.VERTICAL);
        addressSuggestBox.setBackgroundColor(UiKit.BG_CARD);
        addressSuggestBox.setPadding(dp(8), dp(4), dp(8), dp(6));
        addressSuggestBox.setVisibility(View.GONE);
        box.addView(addressSuggestBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // Multi-tab Strip (collapsed by default in v14.0; accessible via [N] Tab Switcher)
        browserTabsScroll = new HorizontalScrollView(this);
        browserTabsScroll.setHorizontalScrollBarEnabled(false);
        browserTabsScroll.setBackgroundColor(UiKit.BG_BAR);
        browserTabsScroll.setPadding(dp(8), dp(6), dp(8), dp(6));
        browserTabsScroll.setVisibility(View.GONE);

        browserTabsStrip = new LinearLayout(this);
        browserTabsStrip.setOrientation(LinearLayout.HORIZONTAL);
        browserTabsStrip.setGravity(Gravity.CENTER_VERTICAL);
        browserTabsScroll.addView(browserTabsStrip);
        box.addView(browserTabsScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        box.addView(progressBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(3)
        ));

        FrameLayout webStage = new FrameLayout(this);
        geckoView = new GeckoView(this);
        geckoView.setActivityContextDelegate(() -> MainActivity.this);
        webStage.addView(geckoView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Floating compact Shield/Exit pill shown only in Immersive Focus Mode
        immersiveExitFab = new LinearLayout(this);
        immersiveExitFab.setOrientation(LinearLayout.HORIZONTAL);
        immersiveExitFab.setGravity(Gravity.CENTER_VERTICAL);
        immersiveExitFab.setBackground(UiKit.rippleRound(this, Color.parseColor("#CC141922"), UiKit.ACCENT_GREEN, 999));
        immersiveExitFab.setPadding(dp(10), dp(6), dp(10), dp(6));
        immersiveExitFab.setVisibility(View.GONE);
        ImageView fabShield = new ImageView(this);
        fabShield.setImageResource(R.drawable.ic_vec_shield);
        fabShield.setColorFilter(UiKit.ACCENT_GREEN);
        LinearLayout.LayoutParams fsLp = new LinearLayout.LayoutParams(dp(15), dp(15));
        fsLp.setMarginEnd(dp(5));
        immersiveExitFab.addView(fabShield, fsLp);
        TextView fabTxt = new TextView(this);
        fabTxt.setText(Strings.t(isArabic, "الحماية / خروج", "Shield / Exit"));
        fabTxt.setTextColor(UiKit.TEXT_MAIN);
        fabTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        fabTxt.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        immersiveExitFab.addView(fabTxt);
        immersiveExitFab.setOnClickListener(v -> showUnifiedPortalControlsDialog());
        immersiveExitFab.setOnLongClickListener(v -> {
            togglePortalFocusMode(false);
            return true;
        });
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        fabLp.topMargin = dp(10);
        fabLp.setMarginEnd(dp(10));
        webStage.addView(immersiveExitFab, fabLp);

        box.addView(webStage, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        if (UiKit.BROWSER_BAR_BOTTOM) {
            box.removeView(bar);
            box.addView(bar);

        addressSuggestBox = new LinearLayout(this);
        addressSuggestBox.setOrientation(LinearLayout.VERTICAL);
        addressSuggestBox.setBackgroundColor(UiKit.BG_CARD);
        addressSuggestBox.setPadding(dp(8), dp(4), dp(8), dp(6));
        addressSuggestBox.setVisibility(View.GONE);
        box.addView(addressSuggestBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        // Legacy quick bar kept hidden by default in v14.0 (all controls live in btnPortalShield)
        portalQuickBar = new LinearLayout(this);
        portalQuickBar.setOrientation(LinearLayout.HORIZONTAL);
        portalQuickBar.setGravity(Gravity.CENTER_VERTICAL);
        portalQuickBar.setBackgroundColor(UiKit.BG_BAR);
        portalQuickBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        portalQuickBar.setVisibility(View.GONE);

        shieldQuickPill = addPortalQuickPill("All Controls", this::showUnifiedPortalControlsDialog);
        ((LinearLayout.LayoutParams) shieldQuickPill.getLayoutParams()).weight = 1.2f;
        ((LinearLayout.LayoutParams) shieldQuickPill.getLayoutParams()).width = 0;
        shieldQuickPill.setGravity(Gravity.CENTER);

        modeQuickPill = addPortalQuickPill("Ghost", () -> {
            boolean nextGhost = !PrivacySecuritySuite.isGhostMode(this);
            PrivacySecuritySuite.setGhostMode(this, nextGhost);
            privateLinksMode = nextGhost;
            prefs.edit().putBoolean(KEY_PRIVATE_LINKS, nextGhost).apply();
            updatePortalStatusPills();
            Toast.makeText(this,
                    nextGhost
                            ? Strings.t(isArabic, "وضع الشبح (Ghost): يمسح الكوكيز والجلسة عند الخروج", "Ghost Mode: Wipes cookies & cache on exit")
                            : Strings.t(isArabic, "الوضع اليومي (Daily): يحفظ الجلسات مع إبقاء الدروع مفعلة", "Daily Mode: Saves logins while keeping Shield 55k & DoH"),
                    Toast.LENGTH_LONG).show();
        });
        ((LinearLayout.LayoutParams) modeQuickPill.getLayoutParams()).weight = 0.85f;
        ((LinearLayout.LayoutParams) modeQuickPill.getLayoutParams()).width = 0;
        modeQuickPill.setGravity(Gravity.CENTER);

        vpnQuickPill = addPortalQuickPill("VPN OFF", () ->
                VpnControlDialog.show(this, shizukuHelper, isArabic, () -> {
                    refreshSystemStatus();
                    updatePortalStatusPills();
                }));
        ((LinearLayout.LayoutParams) vpnQuickPill.getLayoutParams()).weight = 0.95f;
        ((LinearLayout.LayoutParams) vpnQuickPill.getLayoutParams()).width = 0;
        vpnQuickPill.setGravity(Gravity.CENTER);

        cfQuickPill = addPortalQuickPill("CF Fix", () -> {
            boolean nextCf = !PortalPrivacyShield.isCfBypassEnabled(this);
            PortalPrivacyShield.setCfBypassEnabled(this, nextCf);
            applyContentBlockingSettings();
            Toast.makeText(this,
                    nextCf
                            ? Strings.t(isArabic, "إصلاح Cloudflare مفعّل: تم إيقاف العوائق المؤثرة على التحقق مع إبقاء الحجب 55k", "CF Fix ON: Bypassed Turnstile blockers (Shield 55k kept)")
                            : Strings.t(isArabic, "تم إيقاف وضع CF Fix واستعادة كامل دروع البصمة", "CF Fix OFF: Full anti-fingerprint shields restored"),
                    Toast.LENGTH_LONG).show();
            BrowserTab active = getActiveTab();
            if (active != null) active.session.reload();
        });
        ((LinearLayout.LayoutParams) cfQuickPill.getLayoutParams()).weight = 0.95f;
        ((LinearLayout.LayoutParams) cfQuickPill.getLayoutParams()).width = 0;
        cfQuickPill.setGravity(Gravity.CENTER);

        dohQuickPill = null;
        rawQuickPill = null;
        updatePortalStatusPills();

        box.addView(portalQuickBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        return box;
    }

    private void launchVoiceSearch() {
        try {
            Intent intent = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,
                    Strings.t(isArabic, "تحدث للبحث...", "Speak to search..."));
            startActivityForResult(intent, REQ_VOICE_SEARCH);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "البحث الصوتي غير مدعوم على هذا الجهاز", "Voice search unavailable"), Toast.LENGTH_SHORT).show();
        }
    }

    private void showQrScannerDialog() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        EditText qrInput = new EditText(this);
        qrInput.setHint(Strings.t(isArabic, "ألصق رابط QR أو افتح الماسح الخارجي...", "Paste QR URL or launch scanner..."));
        qrInput.setTextColor(UiKit.TEXT_MAIN);
        qrInput.setHintTextColor(UiKit.TEXT_SUB);
        qrInput.setBackground(UiKit.rippleRound(this, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
        qrInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        body.addView(qrInput);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = dp(10);
        row.setLayoutParams(rLp);

        TextView goBtn = UiKit.makePill(this, Strings.t(isArabic, "فتح الرابط", "Open URL"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        goBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1.setMarginEnd(dp(6));
        row.addView(goBtn, b1);

        TextView camBtn = UiKit.makePill(this, Strings.t(isArabic, "فتح ماسح الكاميرا", "Open QR Camera"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        camBtn.setGravity(Gravity.CENTER);
        row.addView(camBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(row);

        AlertDialog d = UiKit.showStyledModal(this, Strings.t(isArabic, "ماسح QR والروابط", "QR & Link Scanner"),
                null, body, Strings.t(isArabic, "إغلاق", "Close"));
        goBtn.setOnClickListener(v -> {
            String u = qrInput.getText().toString().trim();
            if (!u.isEmpty()) { d.dismiss(); navigateFromAddressBar(u); }
        });
        camBtn.setOnClickListener(v -> {
            d.dismiss();
            try {
                startActivity(new Intent("com.google.zxing.client.android.SCAN"));
            } catch (Throwable err) {
                Toast.makeText(this, Strings.t(isArabic, "ثبّت تطبيق قارئ QR أو الصق الرابط مباشرة", "Paste QR URL directly above"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateAddressSuggestions(String query) {
        if (addressSuggestBox == null) return;
        String q = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        addressSuggestBox.removeAllViews();
        if (q.isEmpty()) {
            addressSuggestBox.setVisibility(View.GONE);
            return;
        }
        List<String[]> hits = new ArrayList<>();
        try {
            for (PortalExtrasHelper.BookmarkItem bm : PortalExtrasHelper.getBookmarks(this)) {
                if (bm.title.toLowerCase(Locale.ROOT).contains(q) || bm.url.toLowerCase(Locale.ROOT).contains(q)) {
                    hits.add(new String[]{"★ " + bm.title, bm.url});
                    if (hits.size() >= 3) break;
                }
            }
            JSONArray hist = new JSONArray(prefs != null ? prefs.getString("portal_history_json", "[]") : "[]");
            for (int i = 0; i < hist.length() && hits.size() < 6; i++) {
                JSONObject o = hist.optJSONObject(i);
                if (o == null) continue;
                String t = o.optString("title", "");
                String u = o.optString("url", "");
                if (t.toLowerCase(Locale.ROOT).contains(q) || u.toLowerCase(Locale.ROOT).contains(q)) {
                    hits.add(new String[]{t, u});
                }
            }
        } catch (Throwable ignored) {}

        if (hits.isEmpty()) {
            addressSuggestBox.setVisibility(View.GONE);
            return;
        }
        for (String[] h : hits) {
            LinearLayout row = UiKit.makeOptionRow(this, h[0], h[1], false, UiKit.ACCENT_BLUE);
            row.setOnClickListener(v -> {
                addressSuggestBox.setVisibility(View.GONE);
                navigateFromAddressBar(h[1]);
            });
            addressSuggestBox.addView(row);
        }
        addressSuggestBox.setVisibility(View.VISIBLE);
    }

    private void requestDefaultBrowserRole() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.app.role.RoleManager rm = (android.app.role.RoleManager) getSystemService(android.content.Context.ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER)
                        && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)) {
                    startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER), REQ_DEFAULT_BROWSER_ROLE);
                    return;
                }
            }
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "افتح إعدادات التطبيقات الافتراضية", "Open Default Apps settings"), Toast.LENGTH_SHORT).show();
        }
    }

    private void openBrowserHome() {
        ensurePortalServerAndRuntime();
        if (portalServer == null) return;
        String homeUrl = portalServer.getStartHubUrl();
        BrowserTab active = getActiveTab();
        if (active != null && active.isPortal) {
            active.session.loadUri(homeUrl);
        } else if (!openTabs.isEmpty() && openTabs.get(0).isPortal) {
            selectBrowserTab(0);
            openTabs.get(0).session.loadUri(homeUrl);
        } else {
            BrowserTab homeTab = createBrowserTab(true, privateLinksMode, true);
            homeTab.url = homeUrl;
            homeTab.title = Strings.t(isArabic, "الرئيسية", "Home");
            openTabs.add(0, homeTab);
            selectBrowserTab(0);
            homeTab.session.loadUri(homeUrl);
        }
    }

    private String extractHostLower(String url) {
        if (url == null || url.isEmpty() || isLocalLoopbackUrl(url)) return "";
        try {
            String h = Uri.parse(url).getHost();
            return h != null ? h.toLowerCase(Locale.ROOT) : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private boolean isForgetOnCloseHost(String host) {
        if (host == null || host.isEmpty() || prefs == null) return false;
        java.util.Set<String> set = prefs.getStringSet("forget_on_close_hosts", java.util.Collections.emptySet());
        return set.contains(host.toLowerCase(Locale.ROOT));
    }

    private void setForgetOnCloseHost(String host, boolean enabled) {
        if (host == null || host.isEmpty() || prefs == null) return;
        java.util.Set<String> set = new java.util.HashSet<>(
                prefs.getStringSet("forget_on_close_hosts", java.util.Collections.emptySet()));
        String h = host.toLowerCase(Locale.ROOT);
        if (enabled) set.add(h);
        else set.remove(h);
        prefs.edit().putStringSet("forget_on_close_hosts", set).apply();
    }

    private void wipeForgetHostDataIfNeeded(String url) {
        String h = extractHostLower(url);
        if (!h.isEmpty() && isForgetOnCloseHost(h) && sGeckoRuntime != null) {
            try {
                sGeckoRuntime.getStorageController().clearDataFromHost(h, org.mozilla.geckoview.StorageController.ClearFlags.ALL);
            } catch (Throwable ignored) {}
        }
    }

    private void recordBrowserHistory(String title, String url) {
        if (prefs == null || url == null || url.isEmpty() || isLocalLoopbackUrl(url)
                || url.startsWith("data:") || url.startsWith("about:")
                || PrivacySecuritySuite.isGhostMode(this)) {
            return;
        }
        try {
            JSONArray arr = new JSONArray(prefs.getString("portal_history_json", "[]"));
            JSONArray next = new JSONArray();
            JSONObject entry = new JSONObject();
            entry.put("title", (title != null && !title.trim().isEmpty()) ? title.trim() : url);
            entry.put("url", url);
            entry.put("ts", System.currentTimeMillis());
            next.put(entry);
            for (int i = 0; i < arr.length() && next.length() < 80; i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !url.equalsIgnoreCase(o.optString("url"))) {
                    next.put(o);
                }
            }
            prefs.edit().putString("portal_history_json", next.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private void showBrowserHistoryDialog() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];
        try {
            JSONArray arr = new JSONArray(prefs != null ? prefs.getString("portal_history_json", "[]") : "[]");
            if (arr.length() == 0) {
                TextView empty = new TextView(this);
                empty.setText(Strings.t(isArabic, "سجل التصفح فارغ حالياً.", "Browsing history is empty."));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setPadding(0, dp(10), 0, dp(10));
                body.addView(empty);
            } else {
                TextView clearBtn = UiKit.makePill(this, Strings.t(isArabic, "مسح السجل بالكامل", "Clear All History"),
                        UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 11f, 9);
                clearBtn.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                cLp.bottomMargin = dp(10);
                clearBtn.setOnClickListener(v -> {
                    if (prefs != null) prefs.edit().putString("portal_history_json", "[]").apply();
                    if (holder[0] != null) holder[0].dismiss();
                    Toast.makeText(this, Strings.t(isArabic, "تم مسح السجل", "History cleared"), Toast.LENGTH_SHORT).show();
                });
                body.addView(clearBtn, cLp);

                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String t = o.optString("title", "");
                    String u = o.optString("url", "");
                    LinearLayout row = UiKit.makeOptionRow(this, t, u, false, UiKit.ACCENT_BLUE);
                    row.setOnClickListener(v -> {
                        if (holder[0] != null) holder[0].dismiss();
                        openUrlInPortalOrNewTab(u);
                    });
                    body.addView(row);
                }
            }
        } catch (Throwable ignored) {}
        holder[0] = UiKit.showStyledModal(this,
                Strings.t(isArabic, "سجل التصفح (History)", "Browsing History"),
                null, body, Strings.t(isArabic, "إغلاق", "Close"));
    }

    private void showSiteShieldStatusDialog() {
        BrowserTab active = getActiveTab();
        String curUrl = (active != null && active.url != null) ? active.url : "";
        String host = extractHostLower(curUrl);
        FilterListManager flm = FilterListManager.get(this);
        long totalBlocked = flm.getTotalBlockedCount();
        Integer siteBlockedObj = host.isEmpty() ? null : flm.getPerSiteBlockedCounts().get(host);
        long siteBlocked = siteBlockedObj != null ? siteBlockedObj.longValue() : 0L;

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            body.removeAllViews();
            boolean raw = PortalPrivacyShield.isRawBrowsingEnabled(this);
            boolean cf = !raw && PortalPrivacyShield.isCfBypassEnabled(this);
            String siteRule = host.isEmpty() ? null : PortalPrivacyShield.getSiteRule(this, host);
            String effectiveMode = siteRule != null ? siteRule : (raw ? "raw" : (cf ? "standard" : "strict"));
            boolean isHttps = curUrl.startsWith("https://");
            boolean isLocal = isLocalLoopbackUrl(curUrl) || curUrl.isEmpty();

            // 1. Live Site Status Card
            LinearLayout statCard = UiKit.makeCard(this, 16, 14);
            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);
            int statusCol = isLocal ? UiKit.ACCENT_PURPLE : (isHttps ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE);
            int statusIcon = isLocal ? R.drawable.ic_vec_home : (isHttps ? R.drawable.ic_vec_lock : R.drawable.ic_vec_alert);
            topRow.addView(UiKit.makeIconBadge(this, statusIcon, statusCol, 34, 18));

            LinearLayout titleCol = new LinearLayout(this);
            titleCol.setOrientation(LinearLayout.VERTICAL);
            titleCol.setPadding(dp(10), 0, 0, 0);
            TextView hostTv = new TextView(this);
            hostTv.setText(host.isEmpty() ? Strings.t(isArabic, "البوابة المحلية", "Local Start Hub") : host);
            hostTv.setTextColor(UiKit.TEXT_MAIN);
            hostTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            hostTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            titleCol.addView(hostTv);

            TextView tlsTv = new TextView(this);
            String connState = isLocal
                    ? Strings.t(isArabic, "اتصال محلي آمن", "Local Secure Context")
                    : (isHttps ? Strings.t(isArabic, "اتصال مشفر HTTPS", "HTTPS Encrypted Connection")
                    : Strings.t(isArabic, "اتصال غير مشفر HTTP", "Unencrypted HTTP"));
            tlsTv.setText(connState + "  •  " + effectiveMode.toUpperCase(Locale.ROOT));
            tlsTv.setTextColor(statusCol);
            tlsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            titleCol.addView(tlsTv);
            topRow.addView(titleCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            statCard.addView(topRow);

            TextView blkTv = new TextView(this);
            blkTv.setText(Strings.t(isArabic,
                    "محظور في هذا الموقع: " + siteBlocked + "   |   الإجمالي: " + totalBlocked
                            + "   |   DNS: " + PortalPrivacyShield.getDohMode(this).toUpperCase(Locale.ROOT),
                    "Site blocked: " + siteBlocked + "   |   Total: " + totalBlocked
                            + "   |   DNS: " + PortalPrivacyShield.getDohMode(this).toUpperCase(Locale.ROOT)));
            blkTv.setTextColor(UiKit.TEXT_SUB);
            blkTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            blkTv.setPadding(0, dp(8), 0, 0);
            statCard.addView(blkTv);
            body.addView(statCard);

            // 2. Site Protection Mode Selector
            LinearLayout modeRow = new LinearLayout(this);
            modeRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            mrLp.bottomMargin = dp(6);
            modeRow.setLayoutParams(mrLp);
            String[][] modes = {
                    {"normal", Strings.t(isArabic, "قياسي", "Standard")},
                    {"strict", Strings.t(isArabic, "مشدّد", "Strict")},
                    {"raw", Strings.t(isArabic, "إيقاف OFF", "OFF")}
            };
            for (int i = 0; i < modes.length; i++) {
                final String mv = modes[i][0];
                boolean sel = mv.equals(effectiveMode) || ("normal".equals(mv) && "standard".equals(effectiveMode));
                TextView pill = UiKit.makePill(this, modes[i][1],
                        sel ? ("raw".equals(mv) ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN) : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_MAIN, 11.5f, 10);
                pill.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < modes.length - 1) lp.setMarginEnd(dp(6));
                pill.setOnClickListener(v -> {
                    if (!host.isEmpty()) {
                        PortalPrivacyShield.setSiteRule(this, host, mv);
                    } else {
                        if ("raw".equals(mv)) PortalPrivacyShield.setRawBrowsingEnabled(this, true);
                        else if ("strict".equals(mv)) {
                            PortalPrivacyShield.setRawBrowsingEnabled(this, false);
                            PortalPrivacyShield.setCfBypassEnabled(this, false);
                        } else {
                            PortalPrivacyShield.setRawBrowsingEnabled(this, false);
                            PortalPrivacyShield.setCfBypassEnabled(this, true);
                        }
                    }
                    applyContentBlockingSettings();
                    if (active != null) active.session.reload();
                    rebuild[0].run();
                });
                modeRow.addView(pill, lp);
            }
            body.addView(modeRow);

            // 3. Expandable: Site-Affecting Shields & Page Controls (open by default)
            LinearLayout shieldsBox = UiKit.makeModernAccordion(this, body, R.drawable.ic_vec_shield,
                    UiKit.ACCENT_GREEN, Strings.t(isArabic, "إعدادات الحماية والعرض المؤثرة على الموقع", "Site Protection & Display Controls"), true);

            boolean adblockOn = !raw && flm.isBlockerEnabled();
            boolean antiTrackOn = !raw && !PortalPrivacyShield.isCfBypassEnabled(this);
            boolean cfOn = PortalPrivacyShield.isCfBypassEnabled(this);
            boolean httpsOnlyOn = PortalPrivacyShield.isHttpsOnly(this);
            boolean dohOn = !"off".equals(PortalPrivacyShield.getDohMode(this));
            boolean webrtcOn = !raw && PortalPrivacyShield.isWebRtcBlocked(this);
            boolean jsOn = sGeckoRuntime == null || sGeckoRuntime.getSettings().getJavaScriptEnabled();

            shieldsBox.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_shield, UiKit.ACCENT_GREEN,
                    Strings.t(isArabic, "مانع الإعلانات", "AdBlock (30+ Lists)"),
                    Strings.t(isArabic, "حظر الإعلانات والنوافذ المزعجة", "Block ads & trackers"),
                    adblockOn, () -> {
                        flm.setBlockerEnabled(!adblockOn);
                        PortalPrivacyShield.syncExtensionState(this);
                        applyContentBlockingSettings();
                        if (active != null) active.session.reload();
                        rebuild[0].run();
                    }));
            shieldsBox.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_bolt, UiKit.ACCENT_BLUE,
                    Strings.t(isArabic, "إصلاح Cloudflare", "CF Fix (Turnstile)"),
                    Strings.t(isArabic, "تخطي عوائق التحقق مع إبقاء الحماية", "Bypass challenge blockers"),
                    cfOn, () -> {
                        PortalPrivacyShield.setCfBypassEnabled(this, !cfOn);
                        applyContentBlockingSettings();
                        if (active != null) active.session.reload();
                        rebuild[0].run();
                    }));
            shieldsBox.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_lock, UiKit.ACCENT_GREEN,
                    "HTTPS-Only",
                    Strings.t(isArabic, "إجبار الاتصال المشفر للموقع", "Force encrypted HTTPS"),
                    httpsOnlyOn, () -> {
                        prefs.edit().putBoolean("shield_https_only", !httpsOnlyOn).apply();
                        applyContentBlockingSettings();
                        if (active != null) active.session.reload();
                        rebuild[0].run();
                    }));
            shieldsBox.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_dns, UiKit.ACCENT_PURPLE,
                    Strings.t(isArabic, "DNS المشفر (DoH)", "Encrypted DNS (DoH)"),
                    Strings.t(isArabic, "حماية استعلامات النطاق", "Protect DNS queries"),
                    dohOn, () -> {
                        prefs.edit().putString("shield_doh_mode", dohOn ? "off" : "adguard").apply();
                        applyContentBlockingSettings();
                        rebuild[0].run();
                    }));
            shieldsBox.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_network, UiKit.ACCENT_ORANGE,
                    Strings.t(isArabic, "حماية WebRTC والبصمة", "WebRTC & Fingerprint Guard"),
                    Strings.t(isArabic, "منع تسرب IP الحقيقي والبصمة", "Prevent WebRTC IP & canvas leaks"),
                    webrtcOn, () -> {
                        prefs.edit().putBoolean("shield_webrtc_block", !webrtcOn).apply();
                        applyContentBlockingSettings();
                        if (active != null) active.session.reload();
                        rebuild[0].run();
                    }));
            shieldsBox.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_desktop, UiKit.ACCENT_BLUE,
                    Strings.t(isArabic, "وضع سطح المكتب", "Desktop Mode"),
                    Strings.t(isArabic, "طلب نسخة الكمبيوتر من الموقع", "Request desktop layout"),
                    desktopUserAgent, () -> {
                        desktopUserAgent = !desktopUserAgent;
                        prefs.edit().putBoolean(KEY_DESKTOP_UA, desktopUserAgent).apply();
                        if (active != null) {
                            active.session.getSettings().setUserAgentMode(desktopUserAgent
                                    ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                                    : GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
                            active.session.reload();
                        }
                        rebuild[0].run();
                    }));
            shieldsBox.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_reader, UiKit.ACCENT_PURPLE,
                    Strings.t(isArabic, "الوضع الداكن للصفحة", "Dark Page Mode"),
                    Strings.t(isArabic, "تعتيم ألوان الصفحة للقراءة", "Inject dark theme CSS"),
                    portalDarkPageMode, () -> {
                        portalDarkPageMode = !portalDarkPageMode;
                        if (active != null) PortalExtrasHelper.injectDarkReaderCss(active.session);
                        rebuild[0].run();
                    }));
            shieldsBox.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_terminal, UiKit.ACCENT_BLUE,
                    "JavaScript",
                    Strings.t(isArabic, "تشغيل سكربتات الموقع التفاعلية", "Enable interactive page scripts"),
                    jsOn, () -> {
                        if (sGeckoRuntime != null) {
                            sGeckoRuntime.getSettings().setJavaScriptEnabled(!jsOn);
                        }
                        if (active != null) active.session.reload();
                        rebuild[0].run();
                    }));

            // 4. Expandable: Site Cookies & Session
            if (!host.isEmpty()) {
                LinearLayout ckBox = UiKit.makeModernAccordion(this, body, R.drawable.ic_vec_key,
                        UiKit.ACCENT_PURPLE, Strings.t(isArabic, "الكوكيز والجلسة لهذا الموقع", "Cookies & Session"), false);
                boolean forgetOn = isForgetOnCloseHost(host);
                boolean keepLoginsActive = !forgetOn && !PrivacySecuritySuite.isGhostMode(this);

                LinearLayout ckRow = new LinearLayout(this);
                ckRow.setOrientation(LinearLayout.HORIZONTAL);
                TextView keepBtn = UiKit.makePill(this, Strings.t(isArabic, "حفظ الدخول", "Keep Logins"),
                        keepLoginsActive ? UiKit.ACCENT_GREEN : UiKit.BG_CARD_ALT,
                        keepLoginsActive ? Color.TRANSPARENT : UiKit.BORDER,
                        keepLoginsActive ? Color.WHITE : UiKit.TEXT_MAIN, 10.5f, 10);
                keepBtn.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                kLp.setMarginEnd(dp(5));
                keepBtn.setOnClickListener(v -> {
                    setForgetOnCloseHost(host, false);
                    if (PrivacySecuritySuite.isGhostMode(this)) {
                        PrivacySecuritySuite.setGhostMode(this, false);
                        privateLinksMode = false;
                        prefs.edit().putBoolean(KEY_PRIVATE_LINKS, false).apply();
                        updatePortalStatusPills();
                    }
                    Toast.makeText(this, Strings.t(isArabic, "تم تفعيل حفظ الدخول", "Keep Logins enabled"), Toast.LENGTH_SHORT).show();
                    rebuild[0].run();
                });
                ckRow.addView(keepBtn, kLp);

                TextView wipeNowBtn = UiKit.makePill(this, Strings.t(isArabic, "حذف الكوكيز", "Clear Cookies"),
                        UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 10.5f, 10);
                wipeNowBtn.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                wLp.setMarginEnd(dp(5));
                wipeNowBtn.setOnClickListener(v -> {
                    if (sGeckoRuntime != null) {
                        try {
                            sGeckoRuntime.getStorageController().clearDataFromHost(
                                    host, org.mozilla.geckoview.StorageController.ClearFlags.ALL);
                        } catch (Throwable ignored) {}
                    }
                    Toast.makeText(this, Strings.t(isArabic, "تم حذف كوكيز " + host, "Cleared cookies for " + host), Toast.LENGTH_SHORT).show();
                    if (active != null) active.session.reload();
                });
                ckRow.addView(wipeNowBtn, wLp);

                TextView forgetBtn = UiKit.makePill(this, Strings.t(isArabic, "نسيان عند الخروج", "Forget on Close"),
                        forgetOn ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                        forgetOn ? Color.TRANSPARENT : UiKit.BORDER,
                        forgetOn ? Color.WHITE : UiKit.TEXT_MAIN, 10.5f, 10);
                forgetBtn.setGravity(Gravity.CENTER);
                forgetBtn.setOnClickListener(v -> {
                    setForgetOnCloseHost(host, !forgetOn);
                    rebuild[0].run();
                });
                ckRow.addView(forgetBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f));
                ckBox.addView(ckRow);
            }

            // 5. Expandable: All 9 Site Permissions inline!
            LinearLayout permBox = UiKit.makeModernAccordion(this, body, R.drawable.ic_vec_sliders,
                    UiKit.ACCENT_ORANGE, Strings.t(isArabic, "أذونات الموقع الكاملة (الكاميرا، الميكروفون...)", "All Site Permissions (Camera, Mic, Location...)"), false);
            String targetHost = host.isEmpty() ? "global" : host;
            String[][] permLabels = {
                    {"camera", Strings.t(isArabic, "الكاميرا (Camera)", "Camera")},
                    {"microphone", Strings.t(isArabic, "الميكروفون (Microphone)", "Microphone")},
                    {"location", Strings.t(isArabic, "الموقع الجغرافي (Location)", "Location")},
                    {"notifications", Strings.t(isArabic, "الإشعارات (Notifications)", "Notifications")},
                    {"clipboard", Strings.t(isArabic, "الحافظة (Clipboard)", "Clipboard")},
                    {"popups", Strings.t(isArabic, "النوافذ المنبثقة (Pop-ups)", "Pop-ups")},
                    {"javascript", "JavaScript"},
                    {"cookies", Strings.t(isArabic, "ملفات الارتباط (Cookies)", "Cookies")},
                    {"downloads", Strings.t(isArabic, "التنزيلات (Downloads)", "Downloads")}
            };
            for (String[] p : permLabels) {
                String val = BrowserFeatureSuite.getSitePermission(this, targetHost, p[0]);
                LinearLayout pRow = UiKit.makeCard(this, 12, 10);
                TextView pName = new TextView(this);
                pName.setText(p[1]);
                pName.setTextColor(UiKit.TEXT_MAIN);
                pName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                pName.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                pName.setPadding(0, 0, 0, dp(5));
                pRow.addView(pName);

                LinearLayout opts = new LinearLayout(this);
                opts.setOrientation(LinearLayout.HORIZONTAL);
                String[][] states = {
                        {"allow", Strings.t(isArabic, "سماح", "Allow"), String.valueOf(UiKit.ACCENT_GREEN)},
                        {"ask", Strings.t(isArabic, "سؤال", "Ask"), String.valueOf(UiKit.ACCENT_BLUE)},
                        {"block", Strings.t(isArabic, "حظر", "Block"), String.valueOf(UiKit.ACCENT_DANGER)}
                };
                for (int i = 0; i < states.length; i++) {
                    final String st = states[i][0];
                    boolean isSel = st.equals(val);
                    int col = Integer.parseInt(states[i][2]);
                    TextView pBtn = UiKit.makePill(this, states[i][1],
                            isSel ? col : UiKit.BG_CARD_ALT,
                            isSel ? Color.TRANSPARENT : UiKit.BORDER,
                            isSel ? Color.WHITE : UiKit.TEXT_SUB, 10f, 8);
                    pBtn.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    if (i < states.length - 1) lp.setMarginEnd(dp(4));
                    pBtn.setOnClickListener(v -> {
                        BrowserFeatureSuite.setSitePermission(this, targetHost, p[0], st);
                        applyContentBlockingSettings();
                        rebuild[0].run();
                    });
                    opts.addView(pBtn, lp);
                }
                pRow.addView(opts);
                permBox.addView(pRow);
            }
            TextView resetPermsBtn = UiKit.makePill(this,
                    Strings.t(isArabic, "إعادة ضبط أذونات الموقع", "Reset Site Permissions"),
                    UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11f, 10);
            resetPermsBtn.setGravity(Gravity.CENTER);
            resetPermsBtn.setOnClickListener(v -> {
                BrowserFeatureSuite.resetSitePermissions(this, targetHost);
                applyContentBlockingSettings();
                rebuild[0].run();
            });
            permBox.addView(resetPermsBtn);
        };
        rebuild[0].run();

        holder[0] = UiKit.showStyledModal(
                this,
                Strings.t(isArabic, "درع وإعدادات الموقع", "Site Shield & Controls"),
                Strings.t(isArabic, "كل هذه الإعدادات متوفرة أيضاً في الإعدادات", "All controls are also available in Settings"),
                body,
                Strings.t(isArabic, "إغلاق", "Close")
        );
    }

    private void showVerticalAccordionBrowserMenu() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        BrowserTab active = getActiveTab();
        String curUrl = (active != null && active.url != null) ? active.url : "";
        String curTitle = (active != null && active.title != null) ? active.title : "";

        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_search, UiKit.ACCENT_PURPLE,
                Strings.t(isArabic, "لوحة الأوامر السريعة (Ctrl+Shift+P)", "Command Palette (Ctrl+Shift+P)"),
                Strings.t(isArabic, "بحث فوري في الأوامر والتبويبات والأدوات", "Fast search across commands, tabs & tools"),
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    openCommandPalette();
                }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_layers, UiKit.ACCENT_GREEN,
                Strings.t(isArabic, "مساحات العمل (Workspaces)", "Workspace Manager"),
                Strings.t(isArabic, "تنظيم التبويبات العادية وحفظها حسب المهمة", "Organize normal tab collections & notes"),
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    openWorkspacesDialog();
                }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_shield, UiKit.ACCENT_ORANGE,
                Strings.t(isArabic, "الخط الزمني للأحداث الأمنية", "Security Event Timeline"),
                Strings.t(isArabic, "تتبع الحجب، DNS، الأذونات، والكوكيز", "Real-time tracker, DNS & cookie events"),
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    SecurityTimelineManager.showDialog(this, isArabic);
                }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_ai, UiKit.ACCENT_PURPLE,
                Strings.t(isArabic, "مساعد الذكاء الاصطناعي (AI Hub)", "AI Assistant (Multi-Model)"),
                Strings.t(isArabic, "تلخيص، ترجمة وتحليل الصفحة الحالية", "Summarize, translate & analyze current page"),
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    AiAssistantManager.showDialog(this, curUrl, curTitle, isArabic);
                }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_reader, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "وضع القراءة (Reader Mode + TTS)", "Reader Mode + Text-to-Speech"),
                Strings.t(isArabic, "استخراج المقال النظيف وحفظه أوفلاين", "Distraction-free article & offline save"),
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    BrowserFeatureSuite.openReaderMode(this, curUrl, curTitle, isArabic);
                }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_bookmark, UiKit.ACCENT_ORANGE,
                Strings.t(isArabic, "الإشارات المرجعية (Bookmarks)", "Bookmark Manager"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            BrowserFeatureSuite.showBookmarkManager(this, curUrl, curTitle, isArabic, this::openUrlInPortalOrNewTab);
        }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_download, UiKit.ACCENT_GREEN,
                Strings.t(isArabic, "مركز التنزيلات (Downloads)", "Download Center"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            BrowserFeatureSuite.showDownloadCenter(this, isArabic);
        }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_history, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "سجل التصفح والبحث (History)", "History"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            showBrowserHistoryDialog();
        }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_sliders, UiKit.ACCENT_ORANGE,
                Strings.t(isArabic, "أذونات الموقع (Site Permissions)", "Website Permission Manager"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            BrowserFeatureSuite.showPermissionManagerDialog(this, curUrl, isArabic, this::applyContentBlockingSettings);
        }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_chart, UiKit.ACCENT_GREEN,
                Strings.t(isArabic, "لوحة الخصوصية الحية", "Real-Time Privacy Dashboard"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            BrowserFeatureSuite.showPrivacyDashboard(this, isArabic);
        }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_bolt, UiKit.ACCENT_PURPLE,
                Strings.t(isArabic, "الإعدادات السريعة (Quick Settings)", "Quick Settings Panel"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            BrowserFeatureSuite.showQuickSettingsPanel(this, sGeckoRuntime, isArabic, desktopUserAgent, portalDarkPageMode,
                    () -> {
                        desktopUserAgent = !desktopUserAgent;
                        prefs.edit().putBoolean(KEY_DESKTOP_UA, desktopUserAgent).apply();
                        if (active != null) {
                            active.session.getSettings().setUserAgentMode(desktopUserAgent
                                    ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                                    : GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
                            active.session.reload();
                        }
                    },
                    () -> {
                        portalDarkPageMode = !portalDarkPageMode;
                        if (active != null) PortalExtrasHelper.injectDarkReaderCss(active.session);
                    },
                    this::applyContentBlockingSettings);
        }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_globe, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "تعيين كمتصفح افتراضي", "Set as Default Browser"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            requestDefaultBrowserRole();
        }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_settings, UiKit.TEXT_SUB,
                Strings.t(isArabic, "الإعدادات (Settings)", "Settings"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            switchSection(3, false);
        }));
        body.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_fullscreen, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "ملء الشاشة", "Fullscreen"), null, portalFocusMode, () -> {
            if (holder[0] != null) holder[0].dismiss();
            togglePortalFocusMode(!portalFocusMode);
        }));
        body.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_desktop, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "وضع سطح المكتب", "Desktop Mode"), null, desktopUserAgent, () -> {
            desktopUserAgent = !desktopUserAgent;
            prefs.edit().putBoolean(KEY_DESKTOP_UA, desktopUserAgent).apply();
            if (active != null) {
                active.session.getSettings().setUserAgentMode(desktopUserAgent
                        ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                        : GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
                active.session.reload();
            }
            if (holder[0] != null) holder[0].dismiss();
        }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_share, UiKit.ACCENT_GREEN,
                Strings.t(isArabic, "مشاركة / البحث في الصفحة", "Share / Find in Page"),
                curUrl.isEmpty() ? null : curUrl,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    if (!curUrl.isEmpty() && !isLocalLoopbackUrl(curUrl)) {
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType("text/plain");
                        share.putExtra(Intent.EXTRA_TEXT, curUrl);
                        startActivity(Intent.createChooser(share, Strings.t(isArabic, "مشاركة الرابط", "Share URL")));
                    } else if (active != null) {
                        PortalExtrasHelper.showPageToolsAndBookmarks(
                                this, active.url, active.title, active.session, isArabic,
                                this::openUrlInPortalOrNewTab);
                    }
                }));
        body.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_trash, UiKit.ACCENT_DANGER,
                Strings.t(isArabic, "مسح بيانات التصفح", "Clear Browsing Data"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            performZeroTracePortalWipe(true);
            Toast.makeText(this, Strings.t(isArabic, "تم مسح بيانات التصفح", "Browsing data cleared"), Toast.LENGTH_SHORT).show();
        }));

        LinearLayout pageContent = UiKit.makeModernAccordion(this, body, R.drawable.ic_vec_layers,
                UiKit.ACCENT_BLUE, "PAGE & PORTAL TOOLS", false);
        pageContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_reload, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "إعادة تحميل / الرئيسية", "Reload / Home"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            if (active != null) active.session.reload();
        }));
        pageContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_bookmark, UiKit.ACCENT_ORANGE,
                Strings.t(isArabic, "الإشارات والبحث في الصفحة", "Bookmarks & Find in Page"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            if (active != null) {
                PortalExtrasHelper.showPageToolsAndBookmarks(
                        this, active.url, active.title, active.session, isArabic,
                        this::openUrlInPortalOrNewTab);
            }
        }));
        pageContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_download, UiKit.ACCENT_GREEN,
                Strings.t(isArabic, "التنزيلات والسكربتات", "Downloads & Scripts"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            PortalExtrasHelper.showDownloadsAndScriptsModal(this, isArabic);
        }));
        pageContent.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_reader, UiKit.ACCENT_PURPLE,
                Strings.t(isArabic, "الوضع الداكن للصفحة", "Dark Page Mode"), null, portalDarkPageMode, () -> {
            portalDarkPageMode = !portalDarkPageMode;
            if (active != null) PortalExtrasHelper.injectDarkReaderCss(active.session);
            if (holder[0] != null) holder[0].dismiss();
        }));
        pageContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_terminal, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "أدوات المطور (DevTools)", "Mini DevTools"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            MiniDevToolsDialog.showDialog(this, curUrl, isArabic, () -> {
                applyContentBlockingSettings();
                updatePortalStatusPills();
            });
        }));

        LinearLayout netContent = UiKit.makeModernAccordion(this, body, R.drawable.ic_vec_network,
                UiKit.ACCENT_GREEN, "NETWORK, TUNNEL & IDENTITY", false);
        netContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_lock, UiKit.ACCENT_GREEN,
                Strings.t(isArabic, "التشفير DoH والبروكسي", "Encrypted DoH & Proxy"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            PortalPrivacyShield.showDialog(this, sGeckoRuntime, isArabic, this::openUrlInPortalOrNewTab, this::applyContentBlockingSettings);
        }));
        netContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_layers, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "الحاويات المعزولة (Containers)", "Tab Containers"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            PortalExtrasHelper.showContainersDialog(this, sGeckoRuntime, isArabic, prof -> {
                ensurePortalServerAndRuntime();
                String homeUrl = portalServer != null ? portalServer.getStartHubUrl() : "https://www.google.com";
                BrowserTab newTab = createBrowserTab(false, privateLinksMode, true);
                newTab.url = homeUrl;
                newTab.title = prof.toUpperCase(Locale.ROOT);
                openTabs.add(newTab);
                selectBrowserTab(openTabs.size() - 1);
                newTab.session.loadUri(homeUrl);
            });
        }));
        netContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_sliders, UiKit.ACCENT_PURPLE,
                Strings.t(isArabic, "استوديو البصمة (Spoof Studio)", "Fingerprint Spoof Studio"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            FingerprintSpoofStudio.show(this, sGeckoRuntime, isArabic, this::openUrlInPortalOrNewTab, this::applyContentBlockingSettings);
        }));
        netContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_shield, UiKit.ACCENT_ORANGE,
                Strings.t(isArabic, "خزنة الكوكيز", "Cookie Vault"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            CookieVaultHelper.showVaultDialog(this, sGeckoRuntime, curUrl, curTitle, isArabic, this::openUrlInPortalOrNewTab);
        }));
        netContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_key, UiKit.ACCENT_GREEN,
                Strings.t(isArabic, "خزنة كلمات المرور", "Password Vault"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            EncryptedVaultDialog.showDialog(this, curUrl, isArabic);
        }));

        LinearLayout protContent = UiKit.makeModernAccordion(this, body, R.drawable.ic_vec_shield,
                UiKit.ACCENT_PURPLE, "PROTECTION & BROWSING MODES", false);
        boolean cfOn = PortalPrivacyShield.isCfBypassEnabled(this);
        boolean rawOn = PortalPrivacyShield.isRawBrowsingEnabled(this);
        boolean ghostOn = PrivacySecuritySuite.isGhostMode(this);
        protContent.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_bolt, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "إصلاح Cloudflare", "CF Fix"), null, cfOn, () -> {
            PortalPrivacyShield.setCfBypassEnabled(this, !cfOn);
            applyContentBlockingSettings();
            if (active != null) active.session.reload();
            if (holder[0] != null) holder[0].dismiss();
        }));
        protContent.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_alert, UiKit.ACCENT_DANGER,
                Strings.t(isArabic, "الوضع الخام (Raw)", "Raw Mode"), null, rawOn, () -> {
            PortalPrivacyShield.setRawBrowsingEnabled(this, !rawOn);
            applyContentBlockingSettings();
            if (active != null) active.session.reload();
            if (holder[0] != null) holder[0].dismiss();
        }));
        protContent.addView(UiKit.makeModernToggleRow(this, R.drawable.ic_vec_lock, UiKit.ACCENT_PURPLE,
                Strings.t(isArabic, "وضع الشبح (Ghost)", "Ghost Mode"), null, ghostOn, () -> {
            boolean next = !ghostOn;
            PrivacySecuritySuite.setGhostMode(this, next);
            privateLinksMode = next;
            prefs.edit().putBoolean(KEY_PRIVATE_LINKS, next).apply();
            updatePortalStatusPills();
            if (holder[0] != null) holder[0].dismiss();
        }));
        protContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_shield, UiKit.ACCENT_GREEN,
                Strings.t(isArabic, "درع الخصوصية الكامل", "Full Privacy Shield (WebRTC/Geo/TZ)"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            PortalPrivacyShield.showDialog(this, sGeckoRuntime, isArabic, this::openUrlInPortalOrNewTab, () -> {
                applyContentBlockingSettings();
                if (active != null) active.session.reload();
            });
        }));
        protContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_vpn, UiKit.ACCENT_BLUE,
                Strings.t(isArabic, "حواجب الـ VPN وقوائم 30+", "Shield VPN & Blocklists"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            switchSection(0, false);
        }));
        protContent.addView(UiKit.makeModernMenuRow(this, R.drawable.ic_vec_apps, UiKit.ACCENT_PURPLE,
                Strings.t(isArabic, "إضافات المتصفح (Firefox Add-ons)", "Browser Plugins (.xpi)"), null, () -> {
            if (holder[0] != null) holder[0].dismiss();
            WorkshopDialog.show(this, shizukuHelper, sGeckoRuntime, isArabic, WorkshopManager.SECTION_BROWSER, true, () -> {
                applyContentBlockingSettings();
                if (active != null) active.session.reload();
            });
        }));

        holder[0] = UiKit.showStyledModal(
                this,
                Strings.t(isArabic, "قائمة المتصفح", "Browser Menu"),
                curUrl.isEmpty() ? null : curUrl,
                body,
                Strings.t(isArabic, "إغلاق", "Close")
        );
    }

    private LinearLayout addAccordionSection(LinearLayout parent, String title, int accentColor) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackground(UiKit.rippleRound(this, UiKit.BG_CARD_ALT, UiKit.BORDER, 12));
        header.setPadding(dp(12), dp(11), dp(12), dp(11));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = dp(8);
        header.setLayoutParams(hLp);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(accentColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(tv);

        TextView arrow = new TextView(this);
        arrow.setText("▾");
        arrow.setTextColor(UiKit.TEXT_SUB);
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        header.addView(arrow);
        parent.addView(header);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(6), dp(6), dp(6), dp(2));
        content.setVisibility(View.GONE);
        parent.addView(content);

        header.setOnClickListener(v -> {
            boolean show = content.getVisibility() != View.VISIBLE;
            content.setVisibility(show ? View.VISIBLE : View.GONE);
            arrow.setText(show ? "▴" : "▾");
        });
        return content;
    }

    private void addMenuItemRow(LinearLayout parent, String title, String subtitle, Runnable onClick) {
        LinearLayout row = UiKit.makeOptionRow(this, title, subtitle, false, UiKit.ACCENT_BLUE);
        row.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });
        parent.addView(row);
    }

    private void showUnifiedPortalControlsDialog() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        boolean rawOn = PortalPrivacyShield.isRawBrowsingEnabled(this);
        boolean cfOn = !rawOn && PortalPrivacyShield.isCfBypassEnabled(this);
        boolean ghost = PrivacySecuritySuite.isGhostMode(this);
        boolean vpnOn = VpnControlDialog.isAnyVpnTunnelActive(this);
        String doh = PortalPrivacyShield.getDohMode(this);
        long blockedCnt = FilterListManager.get(this).getTotalBlockedCount();
        int rulesCnt = FilterListManager.get(this).getActiveDomainCount();

        // Group 0: Quick Browser Navigation Bar (moved here to keep Omnibar spacious)
        LinearLayout navRow = new LinearLayout(this);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams nrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nrLp.bottomMargin = dp(10);

        String[] navLabels = {
                Strings.t(isArabic, "الرئيسية", "Home"),
                Strings.t(isArabic, "تحديث", "Reload"),
                Strings.t(isArabic, "للأمام", "Forward"),
                Strings.t(isArabic, "التبويبات (" + openTabs.size() + ")", "Tabs (" + openTabs.size() + ")")
        };
        Runnable[] navActions = {
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    ensurePortalServerAndRuntime();
                    if (portalServer == null) return;
                    String homeUrl = portalServer.getStartHubUrl();
                    BrowserTab active = getActiveTab();
                    if (active != null) {
                        active.url = homeUrl;
                        active.title = Strings.t(isArabic, "نافذة البداية والأدوات", "Start Hub");
                        active.session.loadUri(homeUrl);
                        updateBrowserChrome();
                    }
                },
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    BrowserTab active = getActiveTab();
                    if (active != null) active.session.reload();
                },
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    BrowserTab active = getActiveTab();
                    if (active != null && active.canGoForward) active.session.goForward();
                },
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showTabSwitcherModal();
                }
        };
        for (int i = 0; i < navLabels.length; i++) {
            final int idx = i;
            TextView p = UiKit.makePill(this, navLabels[i], UiKit.BG_CARD_ALT, UiKit.BORDER_STRONG, UiKit.TEXT_MAIN, 11f, 9);
            p.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMarginStart(dp(5));
            p.setOnClickListener(v -> navActions[idx].run());
            navRow.addView(p, lp);
        }
        body.addView(navRow, nrLp);

        // Group 1: Privacy & Protection Modes
        TextView g1 = new TextView(this);
        g1.setText(Strings.t(isArabic, "الحماية والخصوصية وأوضاع التصفح", "PROTECTION & BROWSING MODES"));
        g1.setTextColor(UiKit.ACCENT_BLUE);
        g1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        g1.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        g1.setPadding(0, 0, 0, dp(6));
        body.addView(g1);

        LinearLayout row1 = makeTwoBtnRow();
        addHubTile(row1,
                Strings.t(isArabic, "درع البصمة 55k", "Fingerprint Shield"),
                rawOn ? Strings.t(isArabic, "معطّل (Raw)", "OFF (Raw)") : (blockedCnt > 0 ? ("Blocked: " + blockedCnt) : ((rulesCnt / 1000) + "k rules")),
                rawOn ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    PortalPrivacyShield.showDialog(this, sGeckoRuntime, isArabic,
                            this::openUrlInPortalOrNewTab,
                            () -> {
                                applyContentBlockingSettings();
                                BrowserTab active = getActiveTab();
                                if (active != null) active.session.reload();
                            });
                });
        addHubTile(row1,
                Strings.t(isArabic, "إصلاح Cloudflare", "CF Fix (Turnstile)"),
                cfOn ? Strings.t(isArabic, "مفعّل (تجاوز العوائق)", "ON (Allow CF)") : Strings.t(isArabic, "متوقف (تشديد عادي)", "OFF (Strict)"),
                cfOn ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                () -> {
                    PortalPrivacyShield.setCfBypassEnabled(this, !cfOn);
                    applyContentBlockingSettings();
                    if (holder[0] != null) holder[0].dismiss();
                    BrowserTab active = getActiveTab();
                    if (active != null) active.session.reload();
                });
        body.addView(row1);

        LinearLayout row2 = makeTwoBtnRow();
        addHubTile(row2,
                Strings.t(isArabic, "تعطيل كل الحماية (Raw)", "Vanilla Raw Mode"),
                rawOn ? Strings.t(isArabic, "مفعّل (بدون قيود)", "ALL SHIELDS OFF") : Strings.t(isArabic, "إيقاف كل الحماية", "Normal Protected"),
                rawOn ? UiKit.ACCENT_DANGER : UiKit.TEXT_SUB,
                () -> {
                    PortalPrivacyShield.setRawBrowsingEnabled(this, !rawOn);
                    applyContentBlockingSettings();
                    if (holder[0] != null) holder[0].dismiss();
                    BrowserTab active = getActiveTab();
                    if (active != null) active.session.reload();
                });
        addHubTile(row2,
                Strings.t(isArabic, "وضع التصفح (Ghost/Daily)", "Session Mode"),
                ghost ? Strings.t(isArabic, "شبح (يمسح عند الخروج)", "Ghost (Auto-Wipe)") : Strings.t(isArabic, "يومي (يحفظ الدخول)", "Daily (Keep Logins)"),
                ghost ? UiKit.ACCENT_PURPLE : UiKit.ACCENT_BLUE,
                () -> {
                    boolean nextGhost = !ghost;
                    PrivacySecuritySuite.setGhostMode(this, nextGhost);
                    privateLinksMode = nextGhost;
                    prefs.edit().putBoolean(KEY_PRIVATE_LINKS, nextGhost).apply();
                    updatePortalStatusPills();
                    if (holder[0] != null) holder[0].dismiss();
                    showUnifiedPortalControlsDialog();
                });
        body.addView(row2);

        // Group 2: Network & Identity
        TextView g2 = new TextView(this);
        g2.setText(Strings.t(isArabic, "الشبكة والهوية المشفرة", "NETWORK, TUNNEL & IDENTITY"));
        g2.setTextColor(UiKit.ACCENT_BLUE);
        g2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        g2.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        g2.setPadding(0, dp(8), 0, dp(6));
        body.addView(g2);

        LinearLayout row3 = makeTwoBtnRow();
        addHubTile(row3,
                "VPN Tunnel",
                vpnOn ? Strings.t(isArabic, "متصل الآن (VPN ON)", "VPN ON") : Strings.t(isArabic, "غير متصل (VPN OFF)", "VPN OFF"),
                vpnOn ? UiKit.ACCENT_GREEN : UiKit.ACCENT_DANGER,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    VpnControlDialog.show(this, shizukuHelper, isArabic, () -> {
                        refreshSystemStatus();
                        updatePortalStatusPills();
                    });
                });
        addHubTile(row3,
                "Encrypted DoH",
                (!rawOn && !"off".equals(doh)) ? ("ON: " + doh.toUpperCase(Locale.ROOT)) : "OFF",
                (!rawOn && !"off".equals(doh)) ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    PortalPrivacyShield.showDialog(this, sGeckoRuntime, isArabic,
                            this::openUrlInPortalOrNewTab,
                            () -> {
                                applyContentBlockingSettings();
                                BrowserTab active = getActiveTab();
                                if (active != null) active.session.reload();
                            });
                });
        body.addView(row3);

        LinearLayout row4 = makeTwoBtnRow();
        String activePlat = FingerprintSpoofStudio.getEffectivePlatform(this);
        addHubTile(row4,
                Strings.t(isArabic, "استوديو تزييف البصمات (Spoofs)", "Spoof & Persona Studio"),
                activePlat.isEmpty()
                        ? prefs.getString(PortalExtrasHelper.KEY_UA_PROFILE, "rfp_android")
                        : (activePlat + " | " + FingerprintSpoofStudio.getEffectiveFontPack(this).toUpperCase(Locale.ROOT)),
                UiKit.ACCENT_PURPLE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    FingerprintSpoofStudio.show(this, sGeckoRuntime, isArabic,
                            this::openUrlInPortalOrNewTab,
                            () -> {
                                applyContentBlockingSettings();
                                BrowserTab active = getActiveTab();
                                if (active != null) active.session.reload();
                            });
                });
        addHubTile(row4,
                Strings.t(isArabic, "إعدادات البوابة والمتصفح", "Engine & Data"),
                openExternalBrowser ? "External" : "Built-in Firefox",
                UiKit.TEXT_MAIN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showPortalSettingsDialog();
                });
        body.addView(row4);

        LinearLayout rowWorkshop = makeTwoBtnRow();
        int brwPlg = WorkshopManager.getInstalledForSection(this, WorkshopManager.SECTION_BROWSER).size();
        addHubTile(rowWorkshop,
                Strings.t(isArabic, "متجر المتصفح (Workshop)", "Browser Workshop"),
                brwPlg > 0 ? (brwPlg + " plugins") : Strings.t(isArabic, "إضافات .xpi وسكربتات", ".xpi & UserScripts"),
                UiKit.ACCENT_PURPLE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    WorkshopDialog.show(this, shizukuHelper, sGeckoRuntime, isArabic,
                            WorkshopManager.SECTION_BROWSER, () -> {
                                applyContentBlockingSettings();
                                BrowserTab active = getActiveTab();
                                if (active != null) active.session.reload();
                            });
                });
        addHubTile(rowWorkshop,
                Strings.t(isArabic, "متجر الدرع (Shield Store)", "Shield Workshop"),
                Strings.t(isArabic, "قوائم حجب ومصادر خارجية", "Filter lists & custom repos"),
                UiKit.ACCENT_GREEN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    WorkshopDialog.show(this, shizukuHelper, sGeckoRuntime, isArabic,
                            WorkshopManager.SECTION_SHIELD, this::applyContentBlockingSettings);
                });
        body.addView(rowWorkshop);

        // Group 2B: Encrypted Secrets, Cookie Locker & Mini DevTools
        TextView g2b = new TextView(this);
        g2b.setText(Strings.t(isArabic, "خزنة الكوكيز وكلمات المرور وأدوات المطور", "COOKIE LOCKER, PASSWORDS & DEVTOOLS"));
        g2b.setTextColor(UiKit.ACCENT_GREEN);
        g2b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        g2b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        g2b.setPadding(0, dp(8), 0, dp(6));
        body.addView(g2b);

        BrowserTab curTabForModal = getActiveTab();
        String activeUrlForModal = (curTabForModal != null && curTabForModal.url != null) ? curTabForModal.url : "";
        String activeTitleForModal = (curTabForModal != null && curTabForModal.title != null) ? curTabForModal.title : "";

        LinearLayout rowV1 = makeTwoBtnRow();
        addHubTile(rowV1,
                Strings.t(isArabic, "خزنة الكوكيز المشفرة", "Cookie Vault (Stash & Wipe)"),
                Strings.t(isArabic, "حفظ الجلسة ومسحها من الموقع (" + CookieVaultHelper.loadAllSessions(this).size() + ")",
                        "Zero trace on site (" + CookieVaultHelper.loadAllSessions(this).size() + " saved)"),
                UiKit.ACCENT_GREEN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    CookieVaultHelper.showVaultDialog(this, sGeckoRuntime, activeUrlForModal, activeTitleForModal,
                            isArabic, this::openUrlInPortalOrNewTab);
                });
        addHubTile(rowV1,
                Strings.t(isArabic, "كلمات المرور والمولد العشوائي", "Passwords & Generator"),
                Strings.t(isArabic, "حفظ تلقائي وتعبئة AES-256 (" + EncryptedVaultDialog.loadLogins(this).size() + ")",
                        "Auto-save & Autofill (" + EncryptedVaultDialog.loadLogins(this).size() + ")"),
                UiKit.ACCENT_BLUE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    EncryptedVaultDialog.showDialog(this, activeUrlForModal, isArabic);
                });
        body.addView(rowV1);

        LinearLayout rowV2 = makeTwoBtnRow();
        addHubTile(rowV2,
                Strings.t(isArabic, "Mini DevTools وبروكسي Tor", "DevTools, Site Rules & Proxy"),
                "Proxy: " + PortalPrivacyShield.getProxySummary(this),
                UiKit.ACCENT_PURPLE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    MiniDevToolsDialog.showDialog(this, activeUrlForModal, isArabic, () -> {
                        applyContentBlockingSettings();
                        updatePortalStatusPills();
                    });
                });
        addHubTile(rowV2,
                Strings.t(isArabic, "تخصيص مظهر التطبيق", "Custom UI Theme Studio"),
                Strings.t(isArabic, "ألوان، AMOLED وخلفية مخصصة", "Presets, Accents & Wallpaper"),
                UiKit.ACCENT_ORANGE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    ThemeStudioManager.showDialog(this, isArabic, this::launchWallpaperPicker, () -> {
                        applyDynamicThemeNow();
                        recreate();
                    });
                });
        body.addView(rowV2);

        LinearLayout rowV3 = makeTwoBtnRow();
        addHubTile(rowV3,
                Strings.t(isArabic, "مدقق التسربات وشهادات SSL", "Leak Audit & SSL Certs"),
                NetworkLeakAuditorDialog.isStrictDohOnly(this) ? "DoH ONLY" : "Audit / MITM",
                UiKit.ACCENT_GREEN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    NetworkLeakAuditorDialog.show(this, sGeckoRuntime, activeUrlForModal, isArabic, () -> {
                        applyContentBlockingSettings();
                        updatePortalStatusPills();
                    });
                });
        addHubTile(rowV3,
                Strings.t(isArabic, "هوية العزل (Sandbox Signup)", "Sandbox Burner ID"),
                Strings.t(isArabic, "بريد مؤقت وحاوية معزولة", "Alias + Isolated Fill"),
                UiKit.ACCENT_PURPLE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    SandboxIdentityDialog.show(this, activeUrlForModal, isArabic, this::openIsolatedSandboxTab);
                });
        body.addView(rowV3);

        // Group 3: Page & Session Tools
        TextView g3 = new TextView(this);
        g3.setText(Strings.t(isArabic, "أدوات الصفحة والملفات", "PAGE & PORTAL TOOLS"));
        g3.setTextColor(UiKit.ACCENT_BLUE);
        g3.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        g3.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        g3.setPadding(0, dp(8), 0, dp(6));
        body.addView(g3);

        LinearLayout row5 = makeTwoBtnRow();
        addHubTile(row5,
                Strings.t(isArabic, "الوضع الداكن للصفحة", "Dark Page CSS"),
                portalDarkPageMode ? "ACTIVE" : "TOGGLE",
                portalDarkPageMode ? UiKit.ACCENT_GREEN : UiKit.TEXT_MAIN,
                () -> {
                    portalDarkPageMode = !portalDarkPageMode;
                    BrowserTab active = getActiveTab();
                    if (active != null) PortalExtrasHelper.injectDarkReaderCss(active.session);
                    if (holder[0] != null) holder[0].dismiss();
                });
        addHubTile(row5,
                Strings.t(isArabic, "ملء الشاشة (Immersive)", "Immersive Fullscreen"),
                portalFocusMode ? "ON (TAP TO EXIT)" : "EXPAND VIEW",
                portalFocusMode ? UiKit.ACCENT_GREEN : UiKit.TEXT_MAIN,
                () -> {
                    togglePortalFocusMode(!portalFocusMode);
                    if (holder[0] != null) holder[0].dismiss();
                });
        body.addView(row5);

        LinearLayout row6 = makeTwoBtnRow();
        addHubTile(row6,
                Strings.t(isArabic, "حفظ كـ PDF", "Save Page PDF"),
                "Export",
                UiKit.ACCENT_FIREFOX,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    exportActiveTabAsPdf();
                });
        addHubTile(row6,
                Strings.t(isArabic, "التحميلات والسكربتات", "Downloads & JS"),
                "DL / Userscript",
                UiKit.TEXT_MAIN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    PortalExtrasHelper.showDownloadsAndScriptsModal(this, isArabic);
                });
        body.addView(row6);

        LinearLayout row7 = makeTwoBtnRow();
        addHubTile(row7,
                Strings.t(isArabic, "نافذة البداية والأدوات (Home)", "Start Hub (Search & Tools)"),
                Strings.t(isArabic, "العودة للبحث والأدوات المدمجة", "Return to search + built-in HTML"),
                UiKit.ACCENT_BLUE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    ensurePortalServerAndRuntime();
                    if (portalServer != null && getActiveTab() != null) {
                        getActiveTab().session.loadUri(portalServer.getStartHubUrl());
                    }
                });
        addHubTile(row7,
                Strings.t(isArabic, "الأداة المدمجة الأساسية", "Primary Built-in Tool"),
                LocalPortalServer.getPrimaryFileInfo(this, isArabic).name,
                UiKit.ACCENT_FIREFOX,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    selectAndLaunchPortalFile("primary", openExternalBrowser);
                });
        body.addView(row7);

        LinearLayout row8 = makeTwoBtnRow();
        addHubTile(row8,
                Strings.t(isArabic, "مساحات البروفايل (Containers)", "Profile Workspaces"),
                PortalExtrasHelper.getActiveContainerId(this).toUpperCase(Locale.ROOT),
                UiKit.ACCENT_PURPLE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    PortalExtrasHelper.showContainersDialog(this, sGeckoRuntime, isArabic, prof -> {
                        ensurePortalServerAndRuntime();
                        String homeUrl = portalServer != null ? portalServer.getStartHubUrl() : "https://www.google.com";
                        BrowserTab newTab = createBrowserTab(false, privateLinksMode, true);
                        newTab.url = homeUrl;
                        newTab.title = prof.toUpperCase(Locale.ROOT);
                        openTabs.add(newTab);
                        selectBrowserTab(openTabs.size() - 1);
                        newTab.session.loadUri(homeUrl);
                    });
                });
        addHubTile(row8,
                Strings.t(isArabic, "فحص التهديدات (Threat Intel)", "Threat Intel Scan"),
                "URLhaus / MalwareBazaar",
                UiKit.ACCENT_DANGER,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    BrowserTab active = getActiveTab();
                    String target = (active != null && active.url != null && !isLocalLoopbackUrl(active.url))
                            ? active.url : "";
                    ThreatIntelHelper.showDialog(this, target, isArabic);
                });
        body.addView(row8);

        LinearLayout row9 = makeTwoBtnRow();
        addHubTile(row9,
                Strings.t(isArabic, "ملفات HTML المدمجة", "Portal HTML Files"),
                getSelectionDisplayName(selectedPortalFile),
                UiKit.ACCENT_FIREFOX,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    showPortalFileChooserDialog();
                });
        addHubTile(row9,
                Strings.t(isArabic, "إشارات وأدوات الصفحة", "Bookmarks & Find"),
                "Inspect / Save",
                UiKit.TEXT_MAIN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    BrowserTab active = getActiveTab();
                    if (active != null) {
                        PortalExtrasHelper.showPageToolsAndBookmarks(
                                this, active.url, active.title, active.session, isArabic,
                                this::openUrlInPortalOrNewTab);
                    }
                });
        body.addView(row9);

        holder[0] = UiKit.showStyledModal(
                this,
                Strings.t(isArabic, "مركز تحكم البوابة الشامل", "Unified Portal Control Center"),
                Strings.t(isArabic, "كل أزرار الحماية، الشبكة، وأدوات التصفح مرتبة في مكان واحد", "All shields, network toggles & browser tools organized in one place"),
                body,
                Strings.t(isArabic, "إغلاق", "Close")
        );
    }

    private LinearLayout makeTwoBtnRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);
        return row;
    }

    private void addHubTile(LinearLayout row, String title, String sub, int accent, Runnable action) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(UiKit.rippleRound(this, UiKit.BG_CARD, UiKit.BORDER, 10));
        tile.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (row.getChildCount() > 0) lp.setMarginStart(dp(6));
        tile.setLayoutParams(lp);

        TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(UiKit.TEXT_MAIN);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tTv.setSingleLine(true);
        tile.addView(tTv);

        TextView sTv = new TextView(this);
        sTv.setText(sub);
        sTv.setTextColor(accent);
        sTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        sTv.setTypeface(Typeface.MONOSPACE);
        sTv.setSingleLine(true);
        tile.addView(sTv);

        tile.setOnClickListener(v -> action.run());
        row.addView(tile);
    }

    private TextView addPortalQuickPill(String label, Runnable onClick) {
        TextView p = UiKit.makePill(this, label, UiKit.BG_CARD, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 8);
        p.setSingleLine(true);
        p.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (portalQuickBar.getChildCount() > 0) lp.setMarginStart(dp(6));
        p.setPadding(dp(12), dp(6), dp(12), dp(6));
        p.setLayoutParams(lp);
        p.setOnClickListener(v -> onClick.run());
        portalQuickBar.addView(p);
        return p;
    }

    @SuppressWarnings("deprecation")
    private void exportActiveTabAsPdf() {
        BrowserTab active = getActiveTab();
        if (active == null) return;
        Toast.makeText(this, Strings.t(isArabic, "جاري تجهيز ملف PDF...", "Generating PDF..."), Toast.LENGTH_SHORT).show();
        active.session.saveAsPdf().accept(stream -> {
            if (stream == null) {
                runOnUiThread(() -> Toast.makeText(this, Strings.t(isArabic, "تعذر إنشاء PDF", "Failed to render PDF"), Toast.LENGTH_SHORT).show());
                return;
            }
            try (java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int r;
                while ((r = stream.read(buf)) != -1) bos.write(buf, 0, r);
                pendingPdfBytes = bos.toByteArray();
                runOnUiThread(() -> {
                    Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    create.addCategory(Intent.CATEGORY_OPENABLE);
                    create.setType("application/pdf");
                    create.putExtra(Intent.EXTRA_TITLE, "MSFVENOME_Page.pdf");
                    startActivityForResult(create, REQ_PDF_SAVE);
                });
            } catch (Throwable t) {
                runOnUiThread(() -> Toast.makeText(this, "PDF Error: " + t.getMessage(), Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void ensureSectionMounted(int section) {
        if (contentHost == null) return;
        if (section == 0 && shieldSwipeRefresh == null) {
            shieldSwipeRefresh = new SwipeRefreshLayout(this);
            shieldSwipeRefresh.setColorSchemeColors(UiKit.ACCENT_BLUE);
            shieldSwipeRefresh.setProgressBackgroundColorSchemeColor(UiKit.BG_CARD);
            shieldSwipeRefresh.setOnChildScrollUpCallback((parent, child) -> !composeShieldHolder.isScrollAtTop);
            shieldSwipeRefresh.setOnRefreshListener(() -> {
                renderShieldSection();
                shieldSwipeRefresh.setRefreshing(false);
            });
            androidx.compose.ui.platform.ComposeView shieldComposeView =
                    com.agy.devhub.compose.ComposeBridge.createShieldDashboardView(
                            this, composeShieldHolder, createComposeShieldActions());
            shieldSwipeRefresh.addView(shieldComposeView, new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
            ));
            contentHost.addView(shieldSwipeRefresh, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else if (section == 1 && toolsSwipeRefresh == null) {
            toolsSwipeRefresh = new SwipeRefreshLayout(this);
            toolsSwipeRefresh.setColorSchemeColors(UiKit.ACCENT_BLUE);
            toolsSwipeRefresh.setProgressBackgroundColorSchemeColor(UiKit.BG_CARD);
            toolsSwipeRefresh.setOnChildScrollUpCallback((parent, child) -> !composeSysHolder.isScrollAtTop);
            toolsSwipeRefresh.setOnRefreshListener(() -> {
                refreshSystemStatus();
                toolsSwipeRefresh.setRefreshing(false);
            });
            toolsSwipeRefresh.setVisibility(View.GONE);
            androidx.compose.ui.platform.ComposeView sysComposeView =
                    com.agy.devhub.compose.ComposeBridge.createSystemDashboardView(
                            this, composeSysHolder, createComposeSystemActions());
            toolsSwipeRefresh.addView(sysComposeView, new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
            ));
            contentHost.addView(toolsSwipeRefresh, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else if (section == 2 && portalContainer == null) {
            portalContainer = buildPortalContainer();
            portalContainer.setVisibility(View.GONE);
            contentHost.addView(portalContainer, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else if (section == 3 && vaultScroll == null) {
            vaultScroll = com.agy.devhub.compose.ComposeBridge.createSettingsVaultView(
                    this, composeSettingsHolder, createComposeSettingsActions());
            vaultScroll.setVisibility(View.GONE);
            contentHost.addView(vaultScroll, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else if (section == 4 && osintScroll == null) {
            osintScroll = com.agy.devhub.compose.ComposeBridge.createOsintDashboardView(
                    this, composeOsintHolder, createComposeOsintActions());
            osintScroll.setVisibility(View.GONE);
            contentHost.addView(osintScroll, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else if (section == 5 && aiChatView == null) {
            aiChatView = com.agy.devhub.compose.ComposeBridge.createAiChatView(
                    this, composeAiHolder, createComposeAiActions());
            aiChatView.setVisibility(View.GONE);
            contentHost.addView(aiChatView, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }
    }

    private void switchSection(int section, boolean fromUserTabClick) {
        ensureSectionMounted(section);
        currentSection = section;
        AiAssistantManager.setCurrentSection(section);
        if (section == 5) aiOrbIsOpen = false;
        pushComposeOrbState();
        if (section != 2 && portalFocusMode) {
            togglePortalFocusMode(false);
        }
        if (prefs != null) {
            prefs.edit().putInt(KEY_LAST_SECTION, section).apply();
        }
        BrowserTab activePortalTab = getActiveTab();
        if (activePortalTab != null && activePortalTab.session != null) {
            try { activePortalTab.session.setActive(section == 2); } catch (Throwable ignored) {}
        }

        if (shieldSwipeRefresh != null) {
            shieldSwipeRefresh.setVisibility(section == 0 ? View.VISIBLE : View.GONE);
        }
        if (toolsSwipeRefresh != null) {
            toolsSwipeRefresh.setVisibility(section == 1 ? View.VISIBLE : View.GONE);
        }
        if (portalContainer != null) {
            portalContainer.setVisibility(section == 2 ? View.VISIBLE : View.GONE);
        }
        if (vaultScroll != null) {
            vaultScroll.setVisibility(section == 3 ? View.VISIBLE : View.GONE);
        }
        if (osintScroll != null) {
            osintScroll.setVisibility(section == 4 ? View.VISIBLE : View.GONE);
        }
        if (aiChatView != null) {
            aiChatView.setVisibility(section == 5 ? View.VISIBLE : View.GONE);
        }
        updateSectionButtons();

        if (section == 0) {
            UiKit.animateFadeSlide(shieldSwipeRefresh);
            renderShieldSection();
        } else if (section == 1) {
            UiKit.animateFadeSlide(toolsSwipeRefresh);
            refreshSystemStatus();
        } else if (section == 2) {
            UiKit.animateFadeSlide(portalContainer);
            ensurePortalServerAndRuntime();
            if (fromUserTabClick) {
                openBrowserHome();
            } else {
                openSavedPortalSelectionInPlace();
            }
        } else if (section == 3) {
            UiKit.animateFadeSlide(vaultScroll);
            renderVaultSection();
        } else if (section == 4) {
            UiKit.animateFadeSlide(osintScroll);
            renderOsintSection();
        } else if (section == 5) {
            UiKit.animateFadeSlide(aiChatView);
            pushComposeAiState();
        }
    }

    private int osintSubTab = 0;
    private String osintTarget = "cloudflare.com";
    private String osintReconOut = "";
    private String osintIocIn = "";
    private String osintIocOut = "";
    private String osintIntelIn = "";
    private String osintIntelOut = "";
    private String osintFileOut = "";
    private boolean osintBusy = false;

    private void renderOsintSection() {
        pushComposeOsintState();
    }

    private void pushComposeOsintState() {
        com.agy.devhub.compose.ComposeBridge.updateOsintState(
                composeOsintHolder,
                new com.agy.devhub.compose.OsintUiState(
                        isArabic,
                        osintSubTab,
                        osintTarget,
                        osintReconOut,
                        osintIocIn,
                        osintIocOut,
                        osintIntelIn,
                        osintIntelOut,
                        osintFileOut,
                        OsintCommandCenterView.getDossiersCountPublic(this),
                        WorkshopManager.getInstalledForSection(this, WorkshopManager.SECTION_OSINT).size(),
                        osintBusy
                )
        );
    }

    private com.agy.devhub.compose.OsintComposeActions createComposeOsintActions() {
        return new com.agy.devhub.compose.OsintComposeActions() {
            @Override public void onSelectSubTab(int tab) {
                osintSubTab = tab;
                pushComposeOsintState();
            }
            @Override public void onOpenWorkshop() {
                WorkshopDialog.show(MainActivity.this, shizukuHelper, sGeckoRuntime, isArabic, WorkshopManager.SECTION_OSINT, MainActivity.this::pushComposeOsintState);
            }
            @Override public void onRunRecon(String target) {
                osintTarget = target;
                osintBusy = true;
                pushComposeOsintState();
                java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
                    String res = OsintCommandCenterView.runExtendedReconPublic(MainActivity.this, target);
                    runOnUiThread(() -> {
                        osintReconOut = res;
                        osintBusy = false;
                        pushComposeOsintState();
                    });
                });
            }
            @Override public void onSaveDossier(String title, String content) {
                OsintCommandCenterView.saveDossierPublic(MainActivity.this, title, content);
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم حفظ التقرير", "Dossier saved"), Toast.LENGTH_SHORT).show();
                pushComposeOsintState();
            }
            @Override public void onCopyOutput(String text) {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("OSINT", text));
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم النسخ", "Copied"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onExtractIocs(String rawText) {
                osintIocIn = rawText;
                osintIocOut = OsintCommandCenterView.extractIocsPublic(rawText);
                pushComposeOsintState();
            }
            @Override public void onRunThreatLookup(String indicator) {
                osintIntelIn = indicator;
                osintBusy = true;
                pushComposeOsintState();
                java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
                    String res = ThreatIntelHelper.querySync(MainActivity.this, indicator, isArabic);
                    runOnUiThread(() -> {
                        osintIntelOut = res;
                        osintBusy = false;
                        pushComposeOsintState();
                    });
                });
            }
            @Override public void onConfigureVtKey() { VirusTotalHelper.showApiKeySetupDialog(MainActivity.this, isArabic, null); }
            @Override public void onPickForensicFile() { launchForensicFilePicker(); }
            @Override public void onOpenInPortal(String url) { openIsolatedSandboxTab(url, "", ""); }
        };
    }

    private void renderShieldSection() {
        pushComposeShieldState();
    }

    private void renderVaultSection() {
        pushComposeSettingsState();
    }

    private void pushComposeShieldState() {
        boolean vpnOn = VpnControlDialog.isAnyVpnTunnelActive(this);
        boolean pcapOn = LocalDnsVpnService.isRunning;
        boolean cfOn = PortalPrivacyShield.isCfBypassEnabled(this);
        boolean dailyOn = !PrivacySecuritySuite.isGhostMode(this);
        String dnsVal = readGlobal("private_dns_mode", "auto");
        String dnsHost = readGlobal("private_dns_specifier", "");
        boolean dnsCustom = "hostname".equals(dnsVal) && !dnsHost.isEmpty();
        String dnsLabel = dnsCustom ? dnsHost : dnsVal;
        int rulesK = FilterListManager.get(this).getActiveDomainCount() / 1000;
        long blocked = FilterListManager.get(this).getTotalBlockedCount();
        int swCnt = ShizuWallDialog.getBlockedPackages(this).size();
        boolean szReady = (shizukuHelper != null && shizukuHelper.hasShizukuPermission())
                || BuiltInAdbManager.get(this).isConnectedSafe();
        boolean spoofOn = PortalPrivacyShield.isWebRtcBlocked(this);
        int plgCnt = WorkshopManager.getInstalledForSection(this, WorkshopManager.SECTION_SHIELD).size();

        int posture = 30;
        if (vpnOn || pcapOn) posture += 20;
        if (dnsCustom) posture += 15;
        if (spoofOn) posture += 15;
        if (SecurityBackupHelper.isLockEnabled(this)) posture += 10;
        if (PrivacySecuritySuite.isPrivacyScreenEnabled(this)) posture += 10;
        if (posture > 100) posture = 100;

        com.agy.devhub.compose.ComposeBridge.updateShieldState(
                composeShieldHolder,
                new com.agy.devhub.compose.ShieldUiState(
                        isArabic, posture, vpnOn, pcapOn, cfOn, dailyOn, false,
                        dnsLabel, dnsCustom, rulesK, blocked, swCnt, szReady, spoofOn, plgCnt
                )
        );
    }

    private void pushComposeSettingsState() {
        int plgCnt = WorkshopManager.getInstalledForSection(this, WorkshopManager.SECTION_SYSTEM).size()
                + WorkshopManager.getInstalledForSection(this, WorkshopManager.SECTION_SHIELD).size()
                + WorkshopManager.getInstalledForSection(this, WorkshopManager.SECTION_OSINT).size()
                + WorkshopManager.getInstalledForSection(this, WorkshopManager.SECTION_BROWSER).size();
        com.agy.devhub.compose.ComposeBridge.updateSettingsState(
                composeSettingsHolder,
                new com.agy.devhub.compose.SettingsUiState(
                        isArabic,
                        AppBrandingManager.getDisplayName(this),
                        "20.0",
                        PrivacySecuritySuite.isGhostMode(this),
                        PortalPrivacyShield.isCfBypassEnabled(this),
                        PortalPrivacyShield.isRawBrowsingEnabled(this),
                        PrivacySecuritySuite.isCleanLinksEnabled(this),
                        PrivacySecuritySuite.isIsolatedContainersEnabled(this),
                        etpStrictMode,
                        privateLinksMode,
                        PrivacySecuritySuite.isPrivacyScreenEnabled(this),
                        PrivacySecuritySuite.isClipboardGuardEnabled(this),
                        SecurityBackupHelper.isLockEnabled(this),
                        EncryptedVaultDialog.loadLogins(this).size(),
                        CookieVaultHelper.loadAllSessions(this).size(),
                        plgCnt
                )
        );
    }

    private com.agy.devhub.compose.ShieldDashboardActions createComposeShieldActions() {
        return new com.agy.devhub.compose.ShieldDashboardActions() {
            @Override public void onSync() { pushComposeShieldState(); }
            @Override public void onOpenPlugins() {
                WorkshopDialog.show(MainActivity.this, shizukuHelper, sGeckoRuntime, isArabic, WorkshopManager.SECTION_SHIELD, MainActivity.this::pushComposeShieldState);
            }
            @Override public void onToggleCfFix() {
                PortalPrivacyShield.setCfBypassEnabled(MainActivity.this, !PortalPrivacyShield.isCfBypassEnabled(MainActivity.this));
                applyContentBlockingSettings();
                pushComposeShieldState();
            }
            @Override public void onToggleLocalPcapVpn() {
                TrafficMonitorDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState);
            }
            @Override public void onToggleDailyMode() {
                boolean nextGhost = !PrivacySecuritySuite.isGhostMode(MainActivity.this);
                PrivacySecuritySuite.setGhostMode(MainActivity.this, nextGhost);
                privateLinksMode = nextGhost;
                prefs.edit().putBoolean(KEY_PRIVATE_LINKS, nextGhost).apply();
                applyContentBlockingSettings();
                pushComposeShieldState();
            }
            @Override public void onTriggerSensorPanic() {
                performZeroTracePortalWipe(true);
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم مسح الأثر فوراً", "Panic wipe executed"), Toast.LENGTH_SHORT).show();
                pushComposeShieldState();
            }
            @Override public void onToggleShieldVpn() {
                if (LocalDnsVpnService.isRunning) {
                    Intent stop = new Intent(MainActivity.this, LocalDnsVpnService.class);
                    stop.setAction(LocalDnsVpnService.ACTION_STOP);
                    startService(stop);
                } else {
                    Intent prep = android.net.VpnService.prepare(MainActivity.this);
                    if (prep != null) startActivityForResult(prep, TrafficMonitorDialog.REQ_LOCAL_VPN_PREPARE);
                    else TrafficMonitorDialog.startLocalVpnAfterPrepare(MainActivity.this);
                }
                pushComposeShieldState();
            }
            @Override public void onOpenVpnBlocklists() { ShieldAndVaultViews.showShieldVpnBlocklistsModal(MainActivity.this, isArabic, createDashboardCallbacks()); }
            @Override public void onOpenFingerprintSpoof() { FingerprintSpoofStudio.show(MainActivity.this, sGeckoRuntime, isArabic, u -> { switchSection(2, false); openUrlInPortalOrNewTab(u); }, MainActivity.this::applyContentBlockingSettings); }
            @Override public void onOpenApkScanner() { ApkSecurityScannerDialog.show(MainActivity.this, isArabic, MainActivity.this::sendPromptToAiFromTool); }
            @Override public void onOpenSpyDetector() { BackgroundSpyDetectorDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::sendPromptToAiFromTool); }
            @Override public void onOpenWifiDnsGuard() { WifiDnsHijackGuardDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::sendPromptToAiFromTool); }
            @Override public void onOpenThreatIntel() { ThreatIntelHelper.showDialog(MainActivity.this, "", isArabic); }
            @Override public void onOpenPermMonitor() { PermissionMonitorDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::launchPermissionJsonExport); }
            @Override public void onOpenSecurityAuditor() { PrivacySecuritySuite.showSecurityAuditorDialog(MainActivity.this, shizukuHelper, isArabic); }
            @Override public void onOpenExifShredder() { ExifAndShredderDialog.showDialog(MainActivity.this, isArabic, MainActivity.this::launchExifImagePicker, MainActivity.this::launchShredFilePicker); }
            @Override public void onOpenLanScanner() { LanScannerDialog.showDialog(MainActivity.this, isArabic); }
            @Override public void onOpenOsintCenter() { switchSection(4, false); }
            @Override public void onOpenNetworkLeakAuditor() {
                BrowserTab act = getActiveTab();
                NetworkLeakAuditorDialog.show(MainActivity.this, sGeckoRuntime, act != null ? act.url : "", isArabic, MainActivity.this::pushComposeShieldState);
            }
            @Override public void onOpenWirelessRadar() { WirelessRadarDialog.show(MainActivity.this, shizukuHelper, isArabic); }
            @Override public void onOpenSecurityPlaybooks() { SecurityPlaybooksManager.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState); }
            @Override public void onOpenTrafficMonitor() { TrafficMonitorDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState); }
            @Override public void onOpenVpnController() { VpnControlDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState); }
            @Override public void onOpenPortalShield() { PortalPrivacyShield.showDialog(MainActivity.this, sGeckoRuntime, isArabic, u -> { switchSection(2, false); openUrlInPortalOrNewTab(u); }, MainActivity.this::pushComposeShieldState); }
            @Override public void onOpenPrivateDns() { SystemTweaksDialogs.showPrivateDnsDialog(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState); }
            @Override public void onOpenLogcatNetStat() { LiveLogcatAndNetStatDialog.show(MainActivity.this, shizukuHelper, isArabic); }
            @Override public void onOpenNetMonitor() { NetworkMonitorAndSettingsDialog.showNetworkMonitor(MainActivity.this, shizukuHelper, isArabic); }
            @Override public void onOpenShizuWall() { ShizuWallDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState); }
            @Override public void onOpenSandboxId() {
                BrowserTab act = getActiveTab();
                SandboxIdentityDialog.show(MainActivity.this, act != null ? act.url : "", isArabic, MainActivity.this::openIsolatedSandboxTab);
            }
            @Override public void onOpenProShizuku() { ProShizukuToolsDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState); }
            @Override public void onOpenShizukuPanel() { SystemTweaksDialogs.showShizukuPanelDialog(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState); }
            @Override public void onOpenAppManager() { AppManagerDialog.show(MainActivity.this, shizukuHelper, isArabic); }
            @Override public void onOpenPowerCenter() { PowerTuningDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState); }
            @Override public void onOpenPrivacyAppOps() { PrivacyAndAppOpsDialog.show(MainActivity.this, shizukuHelper, isArabic); }
            @Override public void onOpenApkIntegrity() { ApkIntegrityAndDebloatDialog.show(MainActivity.this, shizukuHelper, isArabic); }
            @Override public void onOpenWorkSandbox() { WorkSandboxDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::pushComposeShieldState); }
        };
    }

    private com.agy.devhub.compose.SettingsVaultActions createComposeSettingsActions() {
        return new com.agy.devhub.compose.SettingsVaultActions() {
            @Override public void onToggleLanguage() {
                isArabic = !isArabic;
                prefs.edit().putBoolean(KEY_LANG_AR, isArabic).apply();
                applyLanguageAndRender();
            }
            @Override public void onOpenPlugins() {
                WorkshopDialog.show(MainActivity.this, shizukuHelper, sGeckoRuntime, isArabic, WorkshopManager.SECTION_SYSTEM, false, MainActivity.this::pushComposeSettingsState);
            }
            @Override public void onOpenAppSettings() { openAppSettingsAbout(0); }
            @Override public void onOpenWhatsNew() { openAppSettingsAbout(1); }
            @Override public void onOpenAbout() { openAppSettingsAbout(2); }
            @Override public void onOpenThemeStudio() { ThemeStudioManager.showDialog(MainActivity.this, isArabic, MainActivity.this::launchWallpaperPicker, MainActivity.this::applyDynamicThemeNow); }
            @Override public void onOpenFullPhotoLook() {
                ThemeStudioManager.showFullCustomLookDialog(MainActivity.this, isArabic, () -> {
                    Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    pick.addCategory(Intent.CATEGORY_OPENABLE);
                    pick.setType("image/*");
                    startActivityForResult(pick, REQ_FULL_CUSTOM_LOOK);
                }, MainActivity.this::applyDynamicThemeNow);
            }
            @Override public void onOpenAppLock() { SecurityBackupHelper.showLockSetupDialog(MainActivity.this, isArabic); }
            @Override public void onWipeAllTraces() {
                performZeroTracePortalWipe(true);
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم مسح جميع آثار التصفح", "All browser traces wiped"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onToggleGhostMode() {
                boolean next = !PrivacySecuritySuite.isGhostMode(MainActivity.this);
                PrivacySecuritySuite.setGhostMode(MainActivity.this, next);
                privateLinksMode = next;
                prefs.edit().putBoolean(KEY_PRIVATE_LINKS, next).apply();
                applyContentBlockingSettings();
                pushComposeSettingsState();
            }
            @Override public void onToggleCfFix() {
                PortalPrivacyShield.setCfBypassEnabled(MainActivity.this, !PortalPrivacyShield.isCfBypassEnabled(MainActivity.this));
                applyContentBlockingSettings();
                pushComposeSettingsState();
            }
            @Override public void onToggleRawMode() {
                PortalPrivacyShield.setRawBrowsingEnabled(MainActivity.this, !PortalPrivacyShield.isRawBrowsingEnabled(MainActivity.this));
                applyContentBlockingSettings();
                pushComposeSettingsState();
            }
            @Override public void onToggleCleanLinks() {
                PrivacySecuritySuite.setCleanLinksEnabled(MainActivity.this, !PrivacySecuritySuite.isCleanLinksEnabled(MainActivity.this));
                pushComposeSettingsState();
            }
            @Override public void onToggleIsolatedTabs() {
                PrivacySecuritySuite.setIsolatedContainersEnabled(MainActivity.this, !PrivacySecuritySuite.isIsolatedContainersEnabled(MainActivity.this));
                pushComposeSettingsState();
            }
            @Override public void onToggleEtpStrict() {
                etpStrictMode = !etpStrictMode;
                prefs.edit().putBoolean(KEY_ETP_STRICT, etpStrictMode).apply();
                applyContentBlockingSettings();
                pushComposeSettingsState();
            }
            @Override public void onTogglePrivateLinks() {
                privateLinksMode = !privateLinksMode;
                prefs.edit().putBoolean(KEY_PRIVATE_LINKS, privateLinksMode).apply();
                pushComposeSettingsState();
            }
            @Override public void onTogglePrivacyScreen() {
                boolean next = !PrivacySecuritySuite.isPrivacyScreenEnabled(MainActivity.this);
                PrivacySecuritySuite.setPrivacyScreenEnabled(MainActivity.this, next);
                PrivacySecuritySuite.applyPrivacyScreenFlag(MainActivity.this);
                pushComposeSettingsState();
            }
            @Override public void onToggleClipboardWipe() {
                boolean next = !PrivacySecuritySuite.isClipboardGuardEnabled(MainActivity.this);
                PrivacySecuritySuite.setClipboardGuardEnabled(MainActivity.this, next);
                pushComposeSettingsState();
            }
            @Override public void onOpenPasswordVault() {
                BrowserTab act = getActiveTab();
                EncryptedVaultDialog.showDialog(MainActivity.this, act != null ? act.url : "", isArabic);
            }
            @Override public void onOpenCookieVault() {
                BrowserTab act = getActiveTab();
                CookieVaultHelper.showVaultDialog(MainActivity.this, sGeckoRuntime, act != null ? act.url : "", act != null ? act.title : "", isArabic, u -> { switchSection(2, false); openUrlInPortalOrNewTab(u); });
            }
            @Override public void onOpenTotpVault() { TotpVaultDialog.show(MainActivity.this, isArabic); }
            @Override public void onOpenZkBackup() { ZeroKnowledgeBackupManager.showDialog(MainActivity.this, isArabic); }
            @Override public void onExportBackup() { launchBackupExport(); }
            @Override public void onImportBackup() { launchBackupImport(); }
            @Override public void onOpenBranding() { showAppBrandingSettingsDialog(); }
        };
    }

    private void performZeroTracePortalWipe(boolean showToast) {
        if (sGeckoRuntime == null) return;
        try {
            sGeckoRuntime.getStorageController().clearData(StorageController.ClearFlags.ALL);
            if (showToast) {
                Toast.makeText(this,
                        Strings.t(isArabic, "تم مسح أثر المتصفح تلقائياً (Zero-Trace)", "Zero-Trace: Portal cookies & cache cleared"),
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    private ShieldAndVaultViews.Callbacks createDashboardCallbacks() {
        return new ShieldAndVaultViews.Callbacks() {
            @Override
            public boolean isArabic() {
                return MainActivity.this.isArabic;
            }

            @Override
            public ShizukuHelper getShizukuHelper() {
                return MainActivity.this.shizukuHelper;
            }

            @Override
            public GeckoRuntime getGeckoRuntime() {
                return sGeckoRuntime;
            }

            @Override
            public void onRefreshAll() {
                refreshBrandingHeader();
                renderShieldSection();
                refreshSystemStatus();
                renderVaultSection();
            }

            @Override
            public void onSwitchSection(int section) {
                switchSection(section, false);
            }

            @Override
            public void onOpenUrlInPortal(String url) {
                openUrlInPortalOrNewTab(url);
            }

            @Override
            public void onExportPermJson() {
                launchPermissionJsonExport();
            }

            @Override
            public void onLaunchImagePicker() {
                launchImagePicker();
            }

            @Override
            public void onLaunchBackupExport() {
                launchBackupExport();
            }

            @Override
            public void onLaunchBackupImport() {
                launchBackupImport();
            }

            @Override
            public void onRestartApp() {
                restartAppCleanly();
            }

            @Override
            public boolean isPrivateLinksMode() {
                return MainActivity.this.privateLinksMode;
            }

            @Override
            public void setPrivateLinksMode(boolean val) {
                MainActivity.this.privateLinksMode = val;
                prefs.edit().putBoolean(KEY_PRIVATE_LINKS, val).apply();
            }

            @Override
            public boolean isEtpStrictMode() {
                return MainActivity.this.etpStrictMode;
            }

            @Override
            public void setEtpStrictMode(boolean val) {
                MainActivity.this.etpStrictMode = val;
                prefs.edit().putBoolean(KEY_ETP_STRICT, val).apply();
            }

            @Override
            public void onPortalPrivacyChanged() {
                applyContentBlockingSettings();
            }

            @Override
            public void onLaunchToolEntry(DeviceToolsRegistry.ToolEntry entry) {
                if (entry != null) {
                    launchWithFallback(entry.primary, entry.secondary, entry.fallbackPkg, entry.tip);
                }
            }

            @Override
            public void onPickWallpaper() {
                launchWallpaperPicker();
            }

            @Override
            public void onPickExifImage() {
                launchExifImagePicker();
            }

            @Override
            public void onPickShredFile() {
                launchShredFilePicker();
            }

            @Override
            public String getActivePortalUrl() {
                BrowserTab active = getActiveTab();
                return (active != null && active.url != null) ? active.url : "";
            }

            @Override
            public String getActivePortalTitle() {
                BrowserTab active = getActiveTab();
                return (active != null && active.title != null) ? active.title : "";
            }

            @Override
            public void onThemeChanged() {
                applyDynamicThemeNow();
                recreate();
            }

            @Override
            public void onOpenAppSettings(int initialTab) {
                openAppSettingsAbout(initialTab);
            }

            @Override
            public void onPickForensicFile() {
                launchForensicFilePicker();
            }

            @Override
            public void onOpenIsolatedSandboxTab(String url, String usernameOrEmail, String password) {
                openIsolatedSandboxTab(url, usernameOrEmail, password);
            }
        };
    }

    private final android.content.BroadcastReceiver panicTileReceiver = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(android.content.Context context, Intent intent) {
            performZeroTracePortalWipe(false);
            closeAllSiteTabs();
            if (SecurityBackupHelper.isLockEnabled(MainActivity.this) && lockOverlayView == null && outerShell != null) {
                lockOverlayView = SecurityBackupHelper.buildLockScreenOverlay(
                        MainActivity.this, isArabic, REQ_CONFIRM_LOCK, MainActivity.this::unlockAppOverlay);
                outerShell.addView(lockOverlayView, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            }
        }
    };

    private void openIsolatedSandboxTab(String url, String usernameOrEmail, String password) {
        switchSection(2, false);
        ensurePortalServerAndRuntime();
        BrowserTab isoTab = createBrowserTab(false, true, true, "msf_sandbox_" + System.currentTimeMillis());
        isoTab.url = url;
        isoTab.title = "Sandbox ID";
        openTabs.add(isoTab);
        selectBrowserTab(openTabs.size() - 1);
        isoTab.session.loadUri(url);

        outerShell.postDelayed(() -> {
            if (PortalPrivacyShield.hasActivePort()) {
                try {
                    JSONObject msg = new JSONObject();
                    msg.put("type", "autofill_login");
                    msg.put("username", usernameOrEmail != null ? usernameOrEmail : "");
                    msg.put("password", password != null ? password : "");
                    PortalPrivacyShield.sendBridgeMessage(msg);
                } catch (Throwable ignored) {
                }
            }
        }, 2800);
    }

    @SuppressWarnings("deprecation")
    private void launchForensicFilePicker() {
        try {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("*/*");
            startActivityForResult(pick, REQ_FORENSIC_FILE_LAB);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "تعذر فتح منتقي الملفات", "Cannot open file picker"), Toast.LENGTH_SHORT).show();
        }
    }

    private void openAppSettingsAbout(int initialTab) {
        AppSettingsAboutDialog.show(this, shizukuHelper, isArabic, initialTab, new AppSettingsAboutDialog.Actions() {
            @Override
            public void onToggleLanguage() {
                isArabic = !isArabic;
                prefs.edit().putBoolean(KEY_LANG_AR, isArabic).apply();
                applyLanguageAndRender();
            }

            @Override
            public void onOpenThemeStudio() {
                ThemeStudioManager.showDialog(MainActivity.this, isArabic,
                        MainActivity.this::launchWallpaperPicker, () -> {
                            applyDynamicThemeNow();
                            recreate();
                        });
            }

            @Override
            public void onOpenVaultPasswords() {
                BrowserTab active = getActiveTab();
                EncryptedVaultDialog.showDialog(MainActivity.this,
                        active != null && active.url != null ? active.url : "", isArabic);
            }

            @Override
            public void onOpenCookieVault() {
                BrowserTab active = getActiveTab();
                CookieVaultHelper.showVaultDialog(
                        MainActivity.this, sGeckoRuntime,
                        active != null && active.url != null ? active.url : "",
                        active != null && active.title != null ? active.title : "",
                        isArabic, MainActivity.this::openUrlInPortalOrNewTab);
            }

            @Override
            public void onOpenAppLock() {
                SecurityBackupHelper.showLockSetupDialog(MainActivity.this, isArabic);
            }

            @Override
            public void onOpenBranding() {
                showAppBrandingSettingsDialog();
            }

            @Override
            public void onBackupExport() {
                launchBackupExport();
            }

            @Override
            public void onBackupImport() {
                launchBackupImport();
            }

            @Override
            public void onRefreshUi() {
                applyLanguageAndRender();
            }

            @Override
            public String getActiveUrl() {
                BrowserTab active = getActiveTab();
                return active != null && active.url != null ? active.url : "";
            }

            @Override
            public String getActiveTitle() {
                BrowserTab active = getActiveTab();
                return active != null && active.title != null ? active.title : "";
            }

            @Override
            public GeckoRuntime getGeckoRuntime() {
                return sGeckoRuntime;
            }

            @Override
            public void onOpenUrlInPortal(String url) {
                openUrlInPortalOrNewTab(url);
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingBrowserIntent(intent);
    }

    private void handleIncomingBrowserIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        Uri data = intent.getData();
        if (Intent.ACTION_VIEW.equals(action) && data != null) {
            String url = data.toString();
            if (url.startsWith("http://") || url.startsWith("https://")) {
                switchSection(2, false);
                openUrlInPortalOrNewTab(url);
            }
        }
    }

    public void toggleLanguageFromSettings() {
        isArabic = !isArabic;
        prefs.edit().putBoolean(KEY_LANG_AR, isArabic).apply();
        applyLanguageAndRender();
    }

    private void applyLanguageAndRender() {
        rootLayout.setLayoutDirection(isArabic ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        refreshBrandingHeader();
        langToggleBtn.setText(isArabic ? "English" : "العربية");
        if (navShieldTab != null && navShieldTab.getChildCount() >= 2) {
            ((TextView) navShieldTab.getChildAt(1)).setText(Strings.t(isArabic, "الحماية", "Shield"));
        }
        if (navSystemTab != null && navSystemTab.getChildCount() >= 2) {
            ((TextView) navSystemTab.getChildAt(1)).setText(Strings.t(isArabic, "النظام", "System"));
        }
        if (navOsintTab != null && navOsintTab.getChildCount() >= 2) {
            ((TextView) navOsintTab.getChildAt(1)).setText(Strings.t(isArabic, "استطلاع OSINT", "OSINT"));
        }
        if (navPortalTab != null && navPortalTab.getChildCount() >= 2) {
            ((TextView) navPortalTab.getChildAt(1)).setText(Strings.t(isArabic, "البوابة", "Portal"));
        }
        if (navVaultTab != null && navVaultTab.getChildCount() >= 2) {
            ((TextView) navVaultTab.getChildAt(1)).setText(Strings.t(isArabic, "الإعدادات", "Settings"));
        }

        if (toolSearchBox != null) {
            toolSearchBox.setHint(Strings.t(isArabic, "ابحث في أدوات وإعدادات النظام...", "Filter hidden settings & tools..."));
        }
        if (urlBarView != null) {
            urlBarView.setHint(Strings.t(isArabic, "ابحث أو اكتب رابطاً...", "Search or enter URL..."));
        }

        updateSectionButtons();
        cachedAllTools = DeviceToolsRegistry.buildAllTools(this, isArabic);
        renderCategoryStrip();
        renderFilteredTools(false);
        renderShieldSection();
        refreshSystemStatus();
        renderVaultSection();
        renderOsintSection();
        updateBrowserChrome();
    }

    private void updateSectionButtons() {
        com.agy.devhub.compose.ComposeBridge.updateSelectedDockTab(composeDockHolder, currentSection);
        UiKit.styleBottomNavTab(navShieldTab, currentSection == 0);
        UiKit.styleBottomNavTab(navSystemTab, currentSection == 1);
        UiKit.styleBottomNavTab(navOsintTab, currentSection == 4);
        UiKit.styleBottomNavTab(navPortalTab, currentSection == 2);
        UiKit.styleBottomNavTab(navVaultTab, currentSection == 3);
    }

    private void renderCategoryStrip() {
        if (toolCatsStrip == null) return;
        toolCatsStrip.removeAllViews();

        String[][] cats = {
                {DeviceToolsRegistry.CAT_ALL, Strings.t(isArabic, "الكل", "All")},
                {DeviceToolsRegistry.CAT_LABS, Strings.t(isArabic, "مختبرات مخفية", "Hidden Labs")},
                {DeviceToolsRegistry.CAT_NETWORK, Strings.t(isArabic, "شبكة وخصوصية", "Network & Privacy")},
                {DeviceToolsRegistry.CAT_BATTERY, Strings.t(isArabic, "بطارية وأداء", "Battery & Storage")},
                {DeviceToolsRegistry.CAT_ACCESS, Strings.t(isArabic, "صلاحيات وتطبيقات", "Apps & Access")},
                {DeviceToolsRegistry.CAT_DISPLAY, Strings.t(isArabic, "شاشة ونظام", "Display & System")}
        };

        for (String[] cat : cats) {
            String key = cat[0];
            String label = cat[1];
            int count = countToolsInCategory(key);
            if (!DeviceToolsRegistry.CAT_ALL.equals(key) && count == 0) continue;

            boolean active = selectedCategory.equals(key);
            TextView pill = UiKit.makePill(
                    this,
                    label + " (" + count + ")",
                    active ? UiKit.ACCENT_BLUE : UiKit.BG_CARD,
                    active ? Color.TRANSPARENT : UiKit.BORDER,
                    active ? Color.WHITE : UiKit.TEXT_SUB,
                    12f,
                    18
            );
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMarginEnd(dp(6));
            pill.setLayoutParams(lp);
            pill.setOnClickListener(v -> {
                selectedCategory = key;
                renderCategoryStrip();
                renderFilteredTools(true);
            });
            toolCatsStrip.addView(pill);
        }
    }

    private int countToolsInCategory(String cat) {
        if (DeviceToolsRegistry.CAT_ALL.equals(cat)) return cachedAllTools.size();
        int n = 0;
        for (DeviceToolsRegistry.ToolEntry e : cachedAllTools) {
            if (cat.equals(e.category)) n++;
        }
        return n;
    }

    private void renderFilteredTools(boolean animate) {
        if (toolsRecycler == null || toolsAdapter == null) return;
        visibleTools.clear();
        for (DeviceToolsRegistry.ToolEntry entry : cachedAllTools) {
            if (!DeviceToolsRegistry.CAT_ALL.equals(selectedCategory)
                    && !selectedCategory.equals(entry.category)) {
                continue;
            }
            if (!toolQuery.isEmpty()) {
                String hay = (entry.title + " " + entry.desc).toLowerCase(Locale.ROOT);
                if (!hay.contains(toolQuery)) continue;
            }
            visibleTools.add(entry);
        }
        toolsAdapter.notifyDataSetChanged();

        if (toolsEmptyView != null) {
            toolsEmptyView.setText(Strings.t(isArabic, "لا توجد نتائج مطابقة", "No matching tools found"));
            toolsEmptyView.setVisibility(visibleTools.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (animate) {
            UiKit.animateFadeSlide(toolsRecycler);
        }
        rebuildCommandGrid();
    }

    private void buildStatusCard(LinearLayout root) {
        LinearLayout card = UiKit.makeCard(this, false);
        if (!UiKit.SHOW_STATUS_CARD) card.setVisibility(View.GONE);
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(this);
        label.setText(Strings.t(isArabic, "قياس النظام الحي", "SYSTEM TELEMETRY"));
        label.setTextColor(UiKit.TEXT_MAIN);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        label.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        label.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(label);

        TextView refreshBtn = UiKit.makePill(this, Strings.t(isArabic, "تحديث", "SYNC"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10.5f, 8);
        refreshBtn.setOnClickListener(v -> {
            refreshSystemStatus();
            Toast.makeText(this, Strings.t(isArabic, "تم التحديث", "Telemetry synced"), Toast.LENGTH_SHORT).show();
        });
        topRow.addView(refreshBtn);
        card.addView(topRow);

        statusBodyView = new TextView(this);
        statusBodyView.setTextColor(UiKit.TEXT_SUB);
        statusBodyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        statusBodyView.setTypeface(Typeface.MONOSPACE);
        statusBodyView.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bodyLp.topMargin = dp(8);
        statusBodyView.setLayoutParams(bodyLp);
        card.addView(statusBodyView);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        aLp.topMargin = dp(10);
        actionRow.setLayoutParams(aLp);

        webViewFlagsBadge = UiKit.makePill(this, "", UiKit.BG_CARD_ALT,
                UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 8);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        wLp.setMarginEnd(dp(8));
        webViewFlagsBadge.setLayoutParams(wLp);
        webViewFlagsBadge.setOnClickListener(v -> showWebViewFlagsDialog());
        actionRow.addView(webViewFlagsBadge);

        hwInspectorBtn = UiKit.makePill(this, "", UiKit.BG_CARD_ALT,
                UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 8);
        hwInspectorBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        hwInspectorBtn.setOnClickListener(v -> showHardwareInspectorDialog());
        actionRow.addView(hwInspectorBtn);
        card.addView(actionRow);

        // Engineering Command Grid (Monochrome Obsidian 2-column modules)
        commandGridHost = new LinearLayout(this);
        commandGridHost.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cgLp.topMargin = dp(10);
        commandGridHost.setLayoutParams(cgLp);
        card.addView(commandGridHost);

        root.addView(card);
    }

    private void rebuildCommandGrid() {
        if (commandGridHost == null) return;
        commandGridHost.removeAllViews();

        boolean szReady = shizukuHelper != null && shizukuHelper.hasShizukuPermission();
        String dnsVal = readGlobal("private_dns_mode", "auto");
        boolean lockOn = SecurityBackupHelper.isLockEnabled(this);

        List<LinearLayout> tiles = new ArrayList<>();

        boolean guardRunning = PermissionMonitorService.isRunning;
        tiles.add(makeCommandTile(R.drawable.ic_vec_shield,
                Strings.t(isArabic, "مراقب الأذونات الحي", "Live Perm Monitor"),
                Strings.t(isArabic, "كاميرا، مايك، موقع و Timeline", "Camera, Mic, Loc & Timeline"),
                guardRunning ? "GUARD ON" : "MONITOR",
                guardRunning ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE,
                () -> PermissionMonitorDialog.show(this, shizukuHelper, isArabic, this::launchPermissionJsonExport)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_dns,
                Strings.t(isArabic, "Private DNS", "Private DNS"),
                Strings.t(isArabic, "تبديل مباشر من القائمة", "Instant resolver switch"),
                "hostname".equals(dnsVal) ? "CUSTOM" : dnsVal.toUpperCase(Locale.ROOT),
                "hostname".equals(dnsVal) ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                () -> SystemTweaksDialogs.showPrivateDnsDialog(this, shizukuHelper, isArabic, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_terminal,
                Strings.t(isArabic, "تشغيل Shizuku واللاسلكي ذاتياً", "1-Tap Auto-Start Shizuku"),
                Strings.t(isArabic, "تفعيل Wireless Debug وتشغيل Shizuku تلقائياً", "Self-enable Wi-Fi ADB & boot Shizuku"),
                (BuiltInAdbManager.get(this).isConnectedSafe() || szReady) ? "ACTIVE" : "AUTO-BOOT",
                (BuiltInAdbManager.get(this).isConnectedSafe() || szReady) ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE,
                () -> {
                    Toast.makeText(this, Strings.t(isArabic,
                            "جاري تفعيل تصحيح اللاسلكي وتشغيل Shizuku...",
                            "Auto-enabling Wireless Debug & booting Shizuku..."), Toast.LENGTH_SHORT).show();
                    java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
                        ShizukuHelper.ExecResult r = BuiltInAdbManager.get(this).autoStartWirelessAndShizukuBlocking(this);
                        runOnUiThread(() -> {
                            refreshSystemStatus();
                            renderShieldSection();
                            if (r.ok) {
                                Toast.makeText(this, "Shizuku READY -> " + r.output, Toast.LENGTH_LONG).show();
                            } else {
                                BuiltInAdbDialog.show(this, shizukuHelper, isArabic, this::refreshSystemStatus);
                            }
                        });
                    });
                }));

        tiles.add(makeCommandTile(R.drawable.ic_vec_terminal,
                Strings.t(isArabic, "تشغيل Shizuku المدمج", "Built-in Shizuku Panel"),
                Strings.t(isArabic, "اقتران لاسلكي mDNS وتشغيل من التطبيق", "In-app Wireless ADB pairing & setup"),
                BuiltInAdbManager.get(this).isConnectedSafe() ? "BUILT-IN ON" : (szReady ? "LINKED" : "ACTIVATE"),
                (BuiltInAdbManager.get(this).isConnectedSafe() || szReady) ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE,
                () -> BuiltInAdbDialog.show(this, shizukuHelper, isArabic, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_alert,
                Strings.t(isArabic, "مختبر البطارية والحرارة", "Battery HAL & Thermal"),
                Strings.t(isArabic, "صحة البطارية، التيار، وحرارة المعالج", "Voltage, mA, thermal & top CPU"),
                "HAL LIVE",
                UiKit.ACCENT_GREEN,
                () -> SystemDeepToolsDialog.show(this, shizukuHelper, isArabic, 0, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_sliders,
                Strings.t(isArabic, "FSTRIM وتسريع ART", "UFS FSTRIM & ART Turbo"),
                Strings.t(isArabic, "صيانة الذاكرة وترجمة التطبيقات", "NAND TRIM, ART compile & cache"),
                "TURBO",
                UiKit.ACCENT_ORANGE,
                () -> SystemDeepToolsDialog.show(this, shizukuHelper, isArabic, 1, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_sliders,
                Strings.t(isArabic, "تردد الشاشة Hz والعمليات", "Display Hz & Phantom Procs"),
                Strings.t(isArabic, "60/90/120Hz، WakeLocks وقتل الخلفية", "Refresh rate, anims & WakeLocks"),
                "TUNER",
                UiKit.ACCENT_PURPLE,
                () -> SystemDeepToolsDialog.show(this, shizukuHelper, isArabic, 2, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_terminal,
                Strings.t(isArabic, "لوحة Shizuku", "Shizuku Core"),
                Strings.t(isArabic, "البطارية، DPI، والطرفية", "Battery spoof, DPI & shell"),
                szReady ? "ACTIVE" : "STANDBY",
                szReady ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                () -> SystemTweaksDialogs.showShizukuPanelDialog(this, shizukuHelper, isArabic, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_apps,
                Strings.t(isArabic, "مدير التطبيقات", "App Manager"),
                Strings.t(isArabic, "إيقاف، تجميد، سحب APK", "Force-stop, freeze & APK"),
                "SHIZUKU",
                UiKit.TEXT_SUB,
                () -> AppManagerDialog.show(this, shizukuHelper, isArabic)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_sliders,
                Strings.t(isArabic, "أوضاع النظام", "Profiles"),
                Strings.t(isArabic, "أداء، بطارية، خصوصية", "Gaming, battery & privacy"),
                "PRESET",
                UiKit.TEXT_SUB,
                () -> SystemTweaksDialogs.showProfilesDialog(
                        this, shizukuHelper, isArabic,
                        () -> {
                            privateLinksMode = true;
                            etpStrictMode = true;
                            prefs.edit().putBoolean(KEY_PRIVATE_LINKS, true).putBoolean(KEY_ETP_STRICT, true).apply();
                            applyContentBlockingSettings();
                        },
                        this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_shield,
                Strings.t(isArabic, "الخصوصية والأنشطة", "Privacy & AppOps"),
                Strings.t(isArabic, "تقييد الحساسات والمخفي", "AppOps & activity launcher"),
                "AUDIT",
                UiKit.ACCENT_BLUE,
                () -> PrivacyAndAppOpsDialog.show(this, shizukuHelper, isArabic)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_network,
                Strings.t(isArabic, "Logcat و NetStat", "Logcat & TLS"),
                Strings.t(isArabic, "السجلات والمنافذ و DoH", "Logs, sockets & OkHttp TLS"),
                "LIVE",
                UiKit.ACCENT_BLUE,
                () -> LiveLogcatAndNetStatDialog.show(this, shizukuHelper, isArabic)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_shield,
                Strings.t(isArabic, "SHA-256 و Debloat", "Integrity & Debloat"),
                Strings.t(isArabic, "فحص التوقيع ونقطة استرجاع", "Cert hashes & bloat snapshot"),
                "VERIFY",
                UiKit.TEXT_SUB,
                () -> ApkIntegrityAndDebloatDialog.show(this, shizukuHelper, isArabic)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_network,
                Strings.t(isArabic, "مراقب الشبكة", "Net Monitor"),
                Strings.t(isArabic, "قياس حي، Ping و Port", "Telemetry, Ping & TCP"),
                "PROBE",
                UiKit.TEXT_SUB,
                () -> NetworkMonitorAndSettingsDialog.showNetworkMonitor(this, shizukuHelper, isArabic)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_vpn,
                Strings.t(isArabic, "جدار DNS و PCAP", "DNS Firewall & PCAP"),
                Strings.t(isArabic, "مراقبة التطبيقات وتصدير Wireshark", "Loopback VPN, PCAP & Sockets"),
                LocalDnsVpnService.isRunning ? "VPN FIREWALL" : "PCAP",
                LocalDnsVpnService.isRunning ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE,
                () -> TrafficMonitorDialog.show(this, shizukuHelper, isArabic, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_shield,
                Strings.t(isArabic, "فحص التراكرز في APK", "APK Tracker Scanner"),
                Strings.t(isArabic, "تحليل classes.dex و Manifest", "Exodus-style SDK & flaw scan"),
                "EXODUS",
                UiKit.ACCENT_FIREFOX,
                () -> ApkSecurityScannerDialog.show(this, isArabic)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_terminal,
                Strings.t(isArabic, "Shizuku Pro & Split APK", "Pro Shizuku Toolkit"),
                Strings.t(isArabic, "Canta Debloat وتثبيت وبقايا", "UAD Debloat, Split APK & Cache"),
                "PRO",
                UiKit.ACCENT_BLUE,
                () -> ProShizukuToolsDialog.show(this, shizukuHelper, isArabic, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_alert,
                Strings.t(isArabic, "فاحص التهديدات (Intel)", "Threat Intel Lookup"),
                Strings.t(isArabic, "فحص روابط و Hash ضد الفيروسات", "URLhaus, MalwareBazaar & CF"),
                "INTEL",
                UiKit.ACCENT_DANGER,
                () -> ThreatIntelHelper.showDialog(this, "", isArabic)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_sliders,
                Strings.t(isArabic, "مفاتيح النظام", "Settings Keys"),
                Strings.t(isArabic, "Global / Secure / System", "Explore & bookmark keys"),
                "SYS DB",
                UiKit.TEXT_SUB,
                () -> NetworkMonitorAndSettingsDialog.showSettingsExplorer(this, shizukuHelper, isArabic, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_bookmark,
                Strings.t(isArabic, "الأمان والنسخ", "Lock & Backup"),
                Strings.t(isArabic, "قفل البصمة ونسخة JSON", "Biometric lock & restore"),
                lockOn ? "LOCKED" : "OPEN",
                lockOn ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                () -> SecurityBackupHelper.showLockSetupDialog(this, isArabic)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_terminal,
                Strings.t(isArabic, "مركز القوة الشامل", "Power Center"),
                Strings.t(isArabic, "ART، جدار البيانات، والسبات", "ART, Firewall, Doze & DPI"),
                "NO-ROOT",
                UiKit.ACCENT_BLUE,
                () -> PowerTuningDialog.show(this, shizukuHelper, isArabic, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_apps,
                Strings.t(isArabic, "الماكرو والأتمتة", "Quick Macros"),
                Strings.t(isArabic, "تشغيل أوامر متسلسلة", "One-tap Shizuku chains"),
                "AUTO",
                UiKit.ACCENT_BLUE,
                () -> QuickMacrosDialog.show(this, shizukuHelper, isArabic, this::refreshSystemStatus)));

        int sysPlgCount = WorkshopManager.getInstalledForSection(this, WorkshopManager.SECTION_SYSTEM).size();
        tiles.add(makeCommandTile(R.drawable.ic_vec_apps,
                Strings.t(isArabic, "متجر النظام (Workshop)", "System Workshop"),
                Strings.t(isArabic, "تحميل إضافات النظام ومصادرها", "System plugins & private repos"),
                sysPlgCount > 0 ? (sysPlgCount + " ON") : "STORE",
                UiKit.ACCENT_PURPLE,
                () -> WorkshopDialog.show(this, shizukuHelper, sGeckoRuntime, isArabic,
                        WorkshopManager.SECTION_SYSTEM, this::refreshSystemStatus)));

        boolean vpnUp = VpnControlDialog.isAnyVpnTunnelActive(this);
        int vpnCount = VpnControlDialog.discoverInstalledVpns(this).size();
        tiles.add(makeCommandTile(R.drawable.ic_vec_network,
                Strings.t(isArabic, "مدير الـ VPN", "VPN Manager"),
                Strings.t(isArabic, "عرض وتشغيل VPNs الهاتف", "Control phone VPNs & killswitch"),
                vpnUp ? "VPN ON" : (vpnCount + " APPS"),
                vpnUp ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                () -> VpnControlDialog.show(this, shizukuHelper, isArabic, this::refreshSystemStatus)));

        tiles.add(makeCommandTile(R.drawable.ic_vec_shield,
                Strings.t(isArabic, "درع البصمة (Portal)", "Browser Shield"),
                Strings.t(isArabic, "تزييف WebRTC و Geo و TZ", "WebRTC, Geo & TZ spoofing"),
                PortalPrivacyShield.isWebRtcBlocked(this) ? "PROTECTED" : "STANDBY",
                PortalPrivacyShield.isWebRtcBlocked(this) ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                () -> PortalPrivacyShield.showDialog(this, sGeckoRuntime, isArabic,
                        url -> {
                            switchSection(2, false);
                            openUrlInPortalOrNewTab(url);
                        },
                        this::refreshSystemStatus)));

        tiles.removeIf(t -> t == null);
        int cols = Math.max(1, Math.min(3, UiKit.GRID_COLS));
        for (int i = 0; i < tiles.size(); i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i + cols < tiles.size()) rLp.bottomMargin = dp(8);
            row.setLayoutParams(rLp);

            for (int c = 0; c < cols; c++) {
                if (i + c < tiles.size()) {
                    LinearLayout item = tiles.get(i + c);
                    LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    if (c < cols - 1) iLp.setMarginEnd(dp(8));
                    item.setLayoutParams(iLp);
                    row.addView(item);
                } else if (cols > 1) {
                    View spacer = new View(this);
                    spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                    row.addView(spacer);
                }
            }
            commandGridHost.addView(row);
        }
    }

    private LinearLayout makeCommandTile(
            int iconRes, String title, String subtitle, String tag, int tagColor, Runnable onClick
    ) {
        if (toolQuery != null && !toolQuery.isEmpty()) {
            String hay = ((title != null ? title : "") + " " + (subtitle != null ? subtitle : "")
                    + " " + (tag != null ? tag : "")).toLowerCase(Locale.ROOT);
            if (!hay.contains(toolQuery)) return null;
        }
        LinearLayout tile = UiKit.makeModuleTile(this, iconRes, title,
                (UiKit.CLEAN_MODE || UiKit.GRID_COLS >= 3) ? "" : subtitle,
                UiKit.SHOW_TAGS ? tag : "", tagColor);
        tile.setOnClickListener(v -> onClick.run());
        return tile;
    }

    private void refreshSystemStatus() {
        if (statusBodyView == null) return;

        if (hwInspectorBtn != null) {
            hwInspectorBtn.setText(Strings.t(isArabic, "تفاصيل العتاد", "Hardware Specs"));
        }
        rebuildCommandGrid();

        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        String ramLine = Strings.t(isArabic, "الرام: غير متاح", "RAM: unavailable");
        if (am != null) {
            am.getMemoryInfo(mi);
            double availGb = mi.availMem / (1024.0 * 1024.0 * 1024.0);
            double totalGb = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
            ramLine = Strings.t(isArabic,
                    String.format(Locale.US, "الرام المتاحة: %.2f GB من %.2f GB", availGb, totalGb),
                    String.format(Locale.US, "Free RAM: %.2f GB / %.2f GB", availGb, totalGb));
        }

        String dnsMode = readGlobal("private_dns_mode", "default");
        String dnsHost = readGlobal("private_dns_specifier", "");
        String dnsText = "hostname".equals(dnsMode) && !dnsHost.isEmpty() ? dnsHost : dnsMode;

        String lowPower = "1".equals(readGlobal("low_power", "0"))
                ? Strings.t(isArabic, "مفعّل", "ON")
                : Strings.t(isArabic, "مطفأ", "OFF");
        String freezer = readGlobal("cached_apps_freezer", "default");
        String wifiScan = "1".equals(readGlobal("wifi_scan_always_enabled", "1"))
                ? Strings.t(isArabic, "مفعّل", "ON")
                : Strings.t(isArabic, "مطفأ", "OFF");
        String animScale = readGlobal("window_animation_scale", "1.0");
        String blurs = "1".equals(readGlobal("disable_window_blurs", "0"))
                ? Strings.t(isArabic, "معطّلة", "Disabled")
                : Strings.t(isArabic, "مفعّلة", "Enabled");

        PackageInfo wvPkg = WebView.getCurrentWebViewPackage();
        String wvInfo = wvPkg != null ? (wvPkg.packageName + " (" + wvPkg.versionName + ")") : "System WebView";

        StringBuilder sb = new StringBuilder();
        sb.append("• ").append(ramLine).append("\n");
        sb.append("• Private DNS: ").append(dnsText).append("\n");
        sb.append("• ").append(Strings.t(isArabic, "توفير الطاقة: ", "Battery Saver: ")).append(lowPower)
                .append(" | ").append(Strings.t(isArabic, "الرسوميات: ", "Anim: ")).append(animScale).append("x\n");
        sb.append("• ").append(Strings.t(isArabic, "تجميد الخلفية: ", "App Freezer: ")).append(freezer)
                .append(" | ").append(Strings.t(isArabic, "مسح Wi-Fi: ", "Wi-Fi Scan: ")).append(wifiScan).append("\n");
        sb.append("• ").append(Strings.t(isArabic, "ضبابية النوافذ: ", "Window Blurs: ")).append(blurs).append("\n");
        if (shizukuHelper != null) {
            sb.append("• Shizuku: ").append(shizukuHelper.getStatusSummary(isArabic)).append("\n");
        }
        sb.append("• WebView: ").append(wvInfo);
        statusBodyView.setText(sb.toString());

        loadWebViewFlags(wvPkg != null ? wvPkg.packageName : "com.google.android.webview");
        pushComposeSystemState();
    }

    private long prevCpuTotal = 0L;
    private long prevCpuIdle = 0L;
    private String sysCacheStatus = "";
    private boolean sysCacheCleaning = false;

    private Uri aiAttachedImageUri = null;
    private String aiAttachedFileLabel = "";
    private String aiAttachedFileText = "";
    private boolean aiIsSending = false;
    private String aiAgentStepText = "";
    private final java.util.List<String> aiAgentTraceLogs = new java.util.ArrayList<>();

    private void pushComposeAiState() {
        boolean shizukuOk = shizukuHelper != null && shizukuHelper.hasShizukuPermission();
        java.util.List<String> memFacts = AiAssistantManager.getMemoryFactsPublic(this);
        com.agy.devhub.compose.ComposeBridge.updateAiChatState(
                composeAiHolder,
                new com.agy.devhub.compose.AiChatUiState(
                        isArabic,
                        AiAssistantManager.getActiveProviderDisplayPublic(this),
                        AiAssistantManager.getModel(this),
                        AiAssistantManager.getTotalTokens(this),
                        aiIsSending,
                        aiAttachedFileLabel,
                        aiAttachedImageUri != null,
                        AiAssistantManager.getHistoryListPublic(this),
                        AiAssistantManager.isKeepMemoryEnabled(this),
                        memFacts.size(),
                        AiAssistantManager.isShizukuAgentEnabled(this),
                        shizukuOk,
                        AiAssistantManager.getActiveSessionIdPublic(this),
                        AiAssistantManager.getChatSessionsPublic(this),
                        AiAssistantManager.isShizukuAutoLoopEnabled(this),
                        aiAgentStepText,
                        new java.util.ArrayList<>(aiAgentTraceLogs),
                        AiAssistantManager.getActiveModelDisplayPublic(this),
                        AiAssistantManager.getUsageSummaryPublic(this),
                        aiOrbEnabled
                )
        );
    }

    private void sendPromptToAiFromTool(String prompt) {
        if (prompt == null || prompt.trim().isEmpty()) return;
        runOnUiThread(() -> {
            switchSection(5, false);
            if (aiChatView != null) {
                aiChatView.post(() -> createComposeAiActions().onSendPrompt(prompt));
            } else {
                createComposeAiActions().onSendPrompt(prompt);
            }
        });
    }

    private com.agy.devhub.compose.AiChatComposeActions createComposeAiActions() {
        return new com.agy.devhub.compose.AiChatComposeActions() {
            @Override public void onSendPrompt(String prompt) {
                aiIsSending = true;
                aiAgentStepText = "";
                aiAgentTraceLogs.clear();
                Uri img = aiAttachedImageUri;
                String lbl = aiAttachedFileLabel;
                String txt = aiAttachedFileText;
                aiAttachedImageUri = null;
                aiAttachedFileLabel = "";
                aiAttachedFileText = "";
                pushComposeAiState();
                AiAssistantManager.sendStandalonePromptAsync(
                        MainActivity.this, prompt, img, lbl, txt,
                        shizukuHelper,
                        stepTxt -> {
                            aiAgentStepText = stepTxt != null ? stepTxt : "";
                            if (aiAgentStepText.isEmpty()) aiIsSending = false;
                            pushComposeAiState();
                        },
                        traceMsg -> {
                            if (traceMsg != null && !traceMsg.trim().isEmpty()) {
                                aiAgentTraceLogs.add(traceMsg.trim());
                                if (aiAgentTraceLogs.size() > 12) aiAgentTraceLogs.remove(0);
                                pushComposeAiState();
                            }
                        },
                        () -> {
                            if (aiAgentStepText.isEmpty()) aiIsSending = false;
                            pushComposeAiState();
                        }
                );
            }
            @Override public void onGenerateImage(String prompt) {
                aiIsSending = true;
                pushComposeAiState();
                AiAssistantManager.generateImageAsync(MainActivity.this, prompt, () -> {
                    aiIsSending = false;
                    pushComposeAiState();
                });
            }
            @Override public void onAttachImage() {
                Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                startActivityForResult(pick, REQ_AI_CHAT_IMAGE);
            }
            @Override public void onAttachFile() {
                Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("*/*");
                startActivityForResult(pick, REQ_AI_CHAT_FILE);
            }
            @Override public void onClearAttachment() {
                aiAttachedImageUri = null;
                aiAttachedFileLabel = "";
                aiAttachedFileText = "";
                pushComposeAiState();
            }
            @Override public void onClearChat() {
                AiAssistantManager.clearHistoryPublic(MainActivity.this);
                pushComposeAiState();
            }
            @Override public void onOpenProvidersAndHealth() {
                AiAssistantManager.showDialog(MainActivity.this, "", "", isArabic, 1, null);
            }
            @Override public void onCopyText(String text) {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("AI", text));
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم النسخ", "Copied"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onSpeakText(String text) {
                AiAssistantManager.speakTextPublic(MainActivity.this, text, isArabic);
            }
            @Override public void onSaveAsFile(String text) {
                try {
                    String path = AiAssistantManager.exportReplyToFile(MainActivity.this, text);
                    Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم حفظ الملف: ", "Saved: ") + path, Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Toast.makeText(MainActivity.this, "Export Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
            @Override public void onOpenImageFile(String path) {
                Toast.makeText(MainActivity.this, path, Toast.LENGTH_LONG).show();
            }
            @Override public void onNewChat() {
                AiAssistantManager.createNewSessionPublic(MainActivity.this, isArabic ? "محادثة جديدة" : "New Chat");
                pushComposeAiState();
            }
            @Override public void onSwitchSession(String sessionId) {
                AiAssistantManager.switchSessionPublic(MainActivity.this, sessionId);
                pushComposeAiState();
            }
            @Override public void onDeleteSession(String sessionId) {
                AiAssistantManager.deleteSessionPublic(MainActivity.this, sessionId);
                pushComposeAiState();
            }
            @Override public void onSaveFullChat() {
                try {
                    String path = AiAssistantManager.exportActiveSessionToFile(MainActivity.this);
                    Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم حفظ المحادثة: ", "Chat saved: ") + path, Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Toast.makeText(MainActivity.this, "Save Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                }
            }
            @Override public void onToggleKeepMemory() {
                boolean next = !AiAssistantManager.isKeepMemoryEnabled(MainActivity.this);
                AiAssistantManager.setKeepMemoryEnabled(MainActivity.this, next);
                pushComposeAiState();
            }
            @Override public void onViewMemory() {
                java.util.List<String> facts = AiAssistantManager.getMemoryFactsPublic(MainActivity.this);
                StringBuilder sb = new StringBuilder();
                if (facts.isEmpty()) {
                    sb.append(Strings.t(isArabic, "لا توجد ذكريات محفوظة بعد.", "No saved memory facts yet."));
                } else {
                    for (int i = 0; i < facts.size(); i++) {
                        sb.append(i + 1).append(". ").append(facts.get(i)).append("\n");
                    }
                }
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(Strings.t(isArabic, "الذاكرة الدائمة (Keep Memory)", "Persistent AI Memory"))
                        .setMessage(sb.toString().trim())
                        .setPositiveButton(Strings.t(isArabic, "إغلاق", "Close"), null)
                        .setNeutralButton(Strings.t(isArabic, "مسح الكل", "Clear All"), (d, w) -> {
                            AiAssistantManager.clearMemoryFactsPublic(MainActivity.this);
                            pushComposeAiState();
                        })
                        .show();
            }
            @Override public void onToggleShizukuAgent() {
                boolean next = !AiAssistantManager.isShizukuAgentEnabled(MainActivity.this);
                if (next && (shizukuHelper == null || !shizukuHelper.hasShizukuPermission())) {
                    Toast.makeText(MainActivity.this, Strings.t(isArabic,
                            "تنبيه: Shizuku غير متصل حالياً — فعّله من تبويب System لتنفيذ الأوامر",
                            "Note: Shizuku is not connected — enable it in System tab to run commands"), Toast.LENGTH_LONG).show();
                }
                AiAssistantManager.setShizukuAgentEnabled(MainActivity.this, next);
                pushComposeAiState();
            }
            @Override public void onRunShizukuCmd(String cmd) {
                if (cmd == null || cmd.trim().isEmpty()) return;
                if (shizukuHelper == null || !shizukuHelper.hasShizukuPermission()) {
                    Toast.makeText(MainActivity.this, Strings.t(isArabic,
                            "صلاحية Shizuku غير مفعّلة", "Shizuku permission not granted"), Toast.LENGTH_SHORT).show();
                    return;
                }
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "جاري التنفيذ عبر Shizuku...", "Running via Shizuku..."), Toast.LENGTH_SHORT).show();
                shizukuHelper.runCommandAsync(cmd, res -> runOnUiThread(() -> {
                    AiAssistantManager.appendShizukuResultPublic(MainActivity.this, cmd, res.ok, res.exitCode, res.output);
                    pushComposeAiState();
                }));
            }
            @Override public void onToggleAutoPool() {
                boolean currentlyAuto = "auto".equalsIgnoreCase(AiAssistantManager.getModel(MainActivity.this));
                AiAssistantManager.setAutoPoolModePublic(MainActivity.this, !currentlyAuto);
                pushComposeAiState();
            }
            @Override public void onToggleAutoLoop() {
                boolean next = !AiAssistantManager.isShizukuAutoLoopEnabled(MainActivity.this);
                AiAssistantManager.setShizukuAutoLoopEnabled(MainActivity.this, next);
                pushComposeAiState();
            }
            @Override public void onStopAgent() {
                AiAssistantManager.requestStopAgentPublic();
                aiAgentStepText = "";
                aiAgentTraceLogs.clear();
                aiIsSending = false;
                pushComposeAiState();
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم إيقاف الوكيل", "Agent stopped"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onRunAppAction(String action) {
                if (action == null || action.trim().isEmpty()) return;
                AiAssistantManager.AppActionBridge bridge = createAppActionBridge();
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "جاري تنفيذ: ", "Running: ") + action, Toast.LENGTH_SHORT).show();
                bridge.executeWriteAction(action, result -> runOnUiThread(() -> {
                    AiAssistantManager.appendAppActionResultPublic(MainActivity.this, action, result);
                    pushComposeAiState();
                    pushComposeOrbState();
                }));
            }
            @Override public void onToggleFloatingOrb() {
                aiOrbEnabled = !aiOrbEnabled;
                if (!aiOrbEnabled) aiOrbIsOpen = false;
                if (prefs != null) {
                    prefs.edit().putBoolean("ai_floating_orb_enabled", aiOrbEnabled).apply();
                }
                pushComposeOrbState();
                pushComposeAiState();
            }
        };
    }

    private void pushComposeOrbState() {
        boolean locked = lockOverlayView != null && lockOverlayView.getParent() != null;
        boolean visible = aiOrbEnabled && !locked && currentSection != 5;
        if (composeOrbView != null) {
            composeOrbView.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
        String title;
        String summary;
        java.util.List<com.agy.devhub.compose.AiOrbQuickChip> chips = new java.util.ArrayList<>();
        if (currentSection == 0) {
            title = Strings.t(isArabic, "مساعد الدرع (Shield)", "Shield Specialist");
            boolean vpnOn = LocalDnsVpnService.isRunning || VpnControlDialog.isAnyVpnTunnelActive(this);
            summary = "VPN: " + (vpnOn ? "ON" : "OFF") + " · DNS: " + getDnsLabelSafe();
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip(Strings.t(isArabic, "فحص الحماية", "Inspect Shield"),
                    Strings.t(isArabic, "افحص حالة Shield والـ VPN والـ DNS الآن واقترح تحسيناً", "Inspect Shield, VPN & DNS status now")));
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip(vpnOn ? Strings.t(isArabic, "إيقاف VPN", "Stop VPN") : Strings.t(isArabic, "تشغيل VPN", "Start VPN"),
                    vpnOn ? Strings.t(isArabic, "أوقف الـ VPN الآن", "Turn off VPN now") : Strings.t(isArabic, "شغّل الـ VPN الآن", "Turn on VPN now")));
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip("AdGuard DNS",
                    Strings.t(isArabic, "حوّل DNS إلى AdGuard", "Switch DNS to AdGuard")));
        } else if (currentSection == 1) {
            title = Strings.t(isArabic, "مساعد النظام (System)", "System Specialist");
            summary = "Shizuku: " + ((shizukuHelper != null && shizukuHelper.hasShizukuPermission()) ? "ON" : "OFF")
                    + " · CPU: " + readCpuPct() + "%";
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip(Strings.t(isArabic, "تحليل الجهاز", "Inspect System"),
                    Strings.t(isArabic, "اقرأ حالة النظام والرام والمعالج الآن وحللها", "Read live system, RAM & CPU status and analyze it")));
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip(Strings.t(isArabic, "تفريغ الرام", "Purge RAM"),
                    Strings.t(isArabic, "فرّغ الرام الآن", "Purge RAM now")));
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip(Strings.t(isArabic, "تنظيف الكاش", "Clean Cache"),
                    Strings.t(isArabic, "نظّف كاش التطبيقات الآن", "Clean app caches now")));
        } else if (currentSection == 2) {
            title = Strings.t(isArabic, "مساعد المتصفح (Portal)", "Portal Specialist");
            String curUrl = getActiveTabUrlSafe();
            summary = curUrl.isEmpty() ? Strings.t(isArabic, "تبويبات: ", "Tabs: ") + openTabs.size() : curUrl;
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip(Strings.t(isArabic, "فحص VirusTotal", "Scan VT"),
                    Strings.t(isArabic, "افحص الرابط الحالي في المتصفح عبر VirusTotal", "Scan the current browser URL with VirusTotal")));
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip(Strings.t(isArabic, "أمان الصفحة", "Page Security"),
                    Strings.t(isArabic, "افحص أمان الرابط الحالي وحالة الحماية", "Check current page URL and security")));
        } else if (currentSection == 4) {
            title = Strings.t(isArabic, "مساعد OSINT & VT", "OSINT & VirusTotal");
            summary = "VT Key: " + (VirusTotalHelper.hasApiKey(this) ? "Ready" : "Not Set");
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip("VirusTotal",
                    Strings.t(isArabic, "كيف أفحص رابط أو Hash أو ملف عبر VirusTotal؟ أعطني مثالاً", "Ready for VirusTotal lookup — ask me for any URL, IP, domain, or hash")));
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip(Strings.t(isArabic, "فحص الشبكة", "Net Recon"),
                    Strings.t(isArabic, "افحص اتصال الشبكة والـ DNS الحالي عبر Shizuku", "Inspect current network and DNS via Shizuku")));
        } else {
            title = Strings.t(isArabic, "مساعد الإعدادات", "Settings Specialist");
            summary = "MSFVENOME v20.0";
            chips.add(new com.agy.devhub.compose.AiOrbQuickChip(Strings.t(isArabic, "فحص الحالة", "Status"),
                    Strings.t(isArabic, "اعرض ملخص حالة التطبيق والنظام الآن", "Show summary of app and system status")));
        }
        com.agy.devhub.compose.ComposeBridge.updateAiOrbState(
                composeOrbHolder,
                new com.agy.devhub.compose.AiOrbUiState(
                        visible, aiOrbIsOpen, currentSection, isArabic, title, summary, chips
                )
        );
    }

    private String getDnsLabelSafe() {
        String dnsVal = readGlobal("private_dns_mode", "auto");
        String dnsHost = readGlobal("private_dns_specifier", "");
        return ("hostname".equals(dnsVal) && !dnsHost.isEmpty()) ? dnsHost : dnsVal;
    }

    private String getActiveTabUrlSafe() {
        try {
            if (!openTabs.isEmpty()) {
                int idx = (activeTabIndex >= 0 && activeTabIndex < openTabs.size()) ? activeTabIndex : 0;
                String u = openTabs.get(idx).url;
                return u != null ? u : "";
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private AiAssistantManager.AppActionBridge createAppActionBridge() {
        return new AiAssistantManager.AppActionBridge() {
            @Override public String getScreenContext(int section) {
                if (section == 0) {
                    boolean vpn = LocalDnsVpnService.isRunning || VpnControlDialog.isAnyVpnTunnelActive(MainActivity.this);
                    return "Screen: Shield | VPN=" + (vpn ? "ON" : "OFF")
                            + " | DNS=" + getDnsLabelSafe()
                            + " | Strict=" + etpStrictMode;
                } else if (section == 1) {
                    return executeReadAction("system.status");
                } else if (section == 2) {
                    return "Screen: Portal Browser | OpenTabs=" + openTabs.size() + " | CurrentURL=" + getActiveTabUrlSafe();
                } else if (section == 4) {
                    return "Screen: OSINT | VirusTotalKeyConfigured=" + VirusTotalHelper.hasApiKey(MainActivity.this);
                }
                return "Screen: Settings & Vault | Version=19.0";
            }

            @Override public String executeReadAction(String action) {
                String low = action == null ? "" : action.trim().toLowerCase(java.util.Locale.ROOT);
                if ("system.status".equals(low)) {
                    ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    float usedGb = 0f, totalGb = 0f;
                    int freePct = 0;
                    if (am != null) {
                        am.getMemoryInfo(mi);
                        totalGb = (float) (mi.totalMem / (1024.0 * 1024.0 * 1024.0));
                        float availGb = (float) (mi.availMem / (1024.0 * 1024.0 * 1024.0));
                        usedGb = Math.max(0f, totalGb - availGb);
                        freePct = mi.totalMem > 0 ? Math.round((mi.availMem * 100f) / mi.totalMem) : 0;
                    }
                    boolean sz = shizukuHelper != null && shizukuHelper.hasShizukuPermission();
                    return String.format(java.util.Locale.US,
                            "RAM: %.2f / %.2f GB (%d%% free)\nCPU: %d%% @ %d MHz\nGPU: %d%%\nShizuku: %s\nDNS: %s\nOpenTabs: %d",
                            usedGb, totalGb, freePct, readCpuPct(), readCpuMhz(), readGpuPct(),
                            sz ? "CONNECTED" : "OFF",
                            getDnsLabelSafe(),
                            openTabs.size());
                } else if ("shield.status".equals(low)) {
                    boolean vpn = LocalDnsVpnService.isRunning || VpnControlDialog.isAnyVpnTunnelActive(MainActivity.this);
                    return "VPN Active: " + vpn
                            + "\nLocalDnsVpnService: " + LocalDnsVpnService.isRunning
                            + "\nDNS: " + getDnsLabelSafe()
                            + "\nStrict Tracking: " + etpStrictMode;
                } else if ("portal.current".equals(low)) {
                    return "Active Tab URL: " + getActiveTabUrlSafe() + "\nTotal Open Tabs: " + openTabs.size();
                } else if ("settings.list".equals(low)) {
                    String theme = getSharedPreferences("devhub_theme_studio", MODE_PRIVATE).getString("ui_theme_preset", "obsidian");
                    return "Language: " + (isArabic ? "ar" : "en")
                            + "\nTheme: " + theme
                            + "\nGhost Mode: " + PrivacySecuritySuite.isGhostMode(MainActivity.this)
                            + "\nCF Fix: " + PortalPrivacyShield.isCfBypassEnabled(MainActivity.this)
                            + "\nRaw Mode: " + PortalPrivacyShield.isRawBrowsingEnabled(MainActivity.this)
                            + "\nClean Links: " + PrivacySecuritySuite.isCleanLinksEnabled(MainActivity.this)
                            + "\nIsolated Containers: " + PrivacySecuritySuite.isIsolatedContainersEnabled(MainActivity.this)
                            + "\nETP Strict: " + etpStrictMode
                            + "\nPrivate Links: " + privateLinksMode
                            + "\nPrivacy Screen: " + PrivacySecuritySuite.isPrivacyScreenEnabled(MainActivity.this)
                            + "\nClipboard Wipe: " + PrivacySecuritySuite.isClipboardGuardEnabled(MainActivity.this)
                            + "\nDesktop UA: " + desktopUserAgent
                            + "\nDaily Mode: " + !PrivacySecuritySuite.isGhostMode(MainActivity.this)
                            + "\nLocal PCAP VPN: " + LocalDnsVpnService.isRunning;
                } else if (low.startsWith("osint.vt:")) {
                    String target = action.trim().substring("osint.vt:".length()).trim();
                    if (target.isEmpty()) target = getActiveTabUrlSafe();
                    return VirusTotalHelper.lookupAuto(MainActivity.this, target, isArabic);
                }
                return "Unknown read action: " + action;
            }

            @Override public void executeWriteAction(String action, java.util.function.Consumer<String> cb) {
                String trimmed = action == null ? "" : action.trim();
                String low = trimmed.toLowerCase(java.util.Locale.ROOT);
                if ("system.purge_ram".equals(low)) {
                    createComposeSystemActions().onPurgeRam();
                    cb.accept("Purge RAM executed.");
                } else if ("system.clean_cache".equals(low)) {
                    createComposeSystemActions().onFastCacheClean();
                    cb.accept("Fast Cache Clean executed.");
                } else if ("system.wipe_trace".equals(low)) {
                    createComposeSystemActions().onWipeTrace();
                    cb.accept("Traces wiped.");
                } else if ("system.shizuku_autostart".equals(low)) {
                    createComposeSystemActions().onAutoStartShizuku();
                    cb.accept("Shizuku 1-Tap Auto-Start triggered.");
                } else if ("shield.vpn_on".equals(low)) {
                    Intent prep = android.net.VpnService.prepare(MainActivity.this);
                    if (prep != null) {
                        startActivityForResult(prep, 9402);
                        cb.accept("Requested Android VPN permission dialog.");
                    } else {
                        Intent startIntent = new Intent(MainActivity.this, LocalDnsVpnService.class);
                        startIntent.setAction(LocalDnsVpnService.ACTION_START);
                        if (Build.VERSION.SDK_INT >= 26) startForegroundService(startIntent);
                        else startService(startIntent);
                        cb.accept("Shield VPN started.");
                    }
                } else if ("shield.vpn_off".equals(low)) {
                    Intent stopIntent = new Intent(MainActivity.this, LocalDnsVpnService.class);
                    stopIntent.setAction(LocalDnsVpnService.ACTION_STOP);
                    startService(stopIntent);
                    cb.accept("Shield VPN stopped.");
                } else if (low.startsWith("shield.dns:")) {
                    String provider = low.substring("shield.dns:".length()).trim();
                    String host = "adguard".equals(provider) ? "dns.adguard-dns.com"
                            : ("cloudflare".equals(provider) ? "one.one.one.one"
                            : ("quad9".equals(provider) ? "dns.quad9.net"
                            : ("off".equals(provider) || "auto".equals(provider) ? "" : provider)));
                    if (shizukuHelper != null && shizukuHelper.hasShizukuPermission()) {
                        String cmd = host.isEmpty()
                                ? "settings put global private_dns_mode " + ("auto".equals(provider) ? "opportunistic" : "off") + " && settings get global private_dns_mode"
                                : "settings put global private_dns_specifier " + host + " && settings put global private_dns_mode hostname && settings get global private_dns_mode && settings get global private_dns_specifier";
                        shizukuHelper.runCommandAsync(cmd, res -> runOnUiThread(() -> {
                            pushComposeShieldState();
                            pushComposeSystemState();
                            pushComposeOrbState();
                            cb.accept("DNS (" + provider + "): exit=" + res.exitCode + " -> " + (res.output != null ? res.output.trim() : ""));
                        }));
                    } else {
                        cb.accept("Shizuku required to change Private DNS automatically.");
                    }
                } else if (low.startsWith("portal.open:")) {
                    String url = trimmed.substring("portal.open:".length()).trim();
                    openUrlInPortalOrNewTab(url);
                    switchSection(2, true);
                    cb.accept("Opened in Portal: " + url);
                } else if (low.startsWith("nav.tab:")) {
                    String target = low.substring("nav.tab:".length()).trim();
                    int sec = "shield".equals(target) ? 0
                            : ("system".equals(target) ? 1
                            : ("portal".equals(target) || "browser".equals(target) ? 2
                            : ("settings".equals(target) || "vault".equals(target) ? 3
                            : ("osint".equals(target) ? 4
                            : ("ai".equals(target) ? 5 : -1)))));
                    if (sec >= 0) {
                        aiOrbIsOpen = false;
                        switchSection(sec, true);
                        cb.accept("Navigated to " + target);
                    } else {
                        cb.accept("Unknown tab: " + target);
                    }
                } else if (low.startsWith("nav.dialog:")) {
                    String dlg = low.substring("nav.dialog:".length()).trim();
                    aiOrbIsOpen = false;
                    pushComposeOrbState();
                    if ("themes".equals(dlg) || "theme".equals(dlg)) {
                        createComposeSettingsActions().onOpenThemeStudio();
                    } else if ("photo_look".equals(dlg)) {
                        createComposeSettingsActions().onOpenFullPhotoLook();
                    } else if ("whatsnew".equals(dlg)) {
                        openAppSettingsAbout(1);
                    } else if ("about".equals(dlg)) {
                        openAppSettingsAbout(2);
                    } else if ("app_settings".equals(dlg)) {
                        openAppSettingsAbout(0);
                    } else if ("plugins".equals(dlg)) {
                        createComposeShieldActions().onOpenPlugins();
                    } else if ("ai_health".equals(dlg)) {
                        AiAssistantManager.showDialog(MainActivity.this, "", "", isArabic, 1, null);
                    } else if ("vault".equals(dlg)) {
                        createComposeSettingsActions().onOpenPasswordVault();
                    } else if ("cookies".equals(dlg)) {
                        createComposeSettingsActions().onOpenCookieVault();
                    } else if ("totp".equals(dlg)) {
                        createComposeSettingsActions().onOpenTotpVault();
                    } else if ("zk_backup".equals(dlg)) {
                        createComposeSettingsActions().onOpenZkBackup();
                    } else if ("app_lock".equals(dlg)) {
                        createComposeSettingsActions().onOpenAppLock();
                    } else if ("tabs".equals(dlg)) {
                        if (!openTabs.isEmpty()) showTabSwitcherModal();
                    } else if ("history".equals(dlg)) {
                        showBrowserHistoryDialog();
                    } else if ("workspaces".equals(dlg)) {
                        openWorkspacesDialog();
                    } else if ("hardware".equals(dlg)) {
                        showHardwareInspectorDialog();
                    } else if ("permissions".equals(dlg)) {
                        PermissionsOnboardingDialog.show(MainActivity.this, shizukuHelper, isArabic, false);
                    } else if ("webview_flags".equals(dlg)) {
                        createComposeSystemActions().onOpenWebViewFlags();
                    } else if ("branding".equals(dlg)) {
                        showAppBrandingSettingsDialog();
                    } else if ("perm_monitor".equals(dlg)) {
                        createComposeShieldActions().onOpenPermMonitor();
                    } else if ("security_auditor".equals(dlg)) {
                        createComposeShieldActions().onOpenSecurityAuditor();
                    } else if ("threat_intel".equals(dlg)) {
                        createComposeShieldActions().onOpenThreatIntel();
                    } else if ("exif_shredder".equals(dlg)) {
                        createComposeShieldActions().onOpenExifShredder();
                    } else if ("lan_scanner".equals(dlg)) {
                        createComposeShieldActions().onOpenLanScanner();
                    } else if ("leak_auditor".equals(dlg)) {
                        createComposeShieldActions().onOpenNetworkLeakAuditor();
                    } else if ("wireless_radar".equals(dlg)) {
                        createComposeShieldActions().onOpenWirelessRadar();
                    } else if ("playbooks".equals(dlg)) {
                        createComposeShieldActions().onOpenSecurityPlaybooks();
                    } else if ("traffic_monitor".equals(dlg)) {
                        createComposeShieldActions().onOpenTrafficMonitor();
                    } else if ("vpn_controller".equals(dlg)) {
                        createComposeShieldActions().onOpenVpnController();
                    } else if ("portal_shield".equals(dlg)) {
                        createComposeShieldActions().onOpenPortalShield();
                    } else if ("private_dns".equals(dlg)) {
                        createComposeShieldActions().onOpenPrivateDns();
                    } else if ("shizuwall".equals(dlg)) {
                        createComposeShieldActions().onOpenShizuWall();
                    } else if ("sandbox_id".equals(dlg)) {
                        createComposeShieldActions().onOpenSandboxId();
                    } else if ("pro_shizuku".equals(dlg)) {
                        createComposeSystemActions().onOpenProShizuku();
                    } else if ("shizuku_panel".equals(dlg)) {
                        createComposeSystemActions().onOpenShizukuPanel();
                    } else if ("app_manager".equals(dlg)) {
                        createComposeSystemActions().onOpenAppManager();
                    } else if ("power_center".equals(dlg)) {
                        createComposeSystemActions().onOpenPowerCenter();
                    } else if ("battery_hal".equals(dlg)) {
                        createComposeSystemActions().onOpenBatteryHal();
                    } else if ("fstrim_art".equals(dlg)) {
                        createComposeSystemActions().onOpenFstrimArt();
                    } else if ("display_anims".equals(dlg)) {
                        createComposeSystemActions().onOpenDisplayAnims();
                    } else if ("quick_macros".equals(dlg)) {
                        createComposeSystemActions().onOpenQuickMacros();
                    } else if ("apk_integrity".equals(dlg)) {
                        createComposeShieldActions().onOpenApkIntegrity();
                    } else if ("work_sandbox".equals(dlg)) {
                        createComposeShieldActions().onOpenWorkSandbox();
                    } else if ("osint_center".equals(dlg)) {
                        createComposeShieldActions().onOpenOsintCenter();
                    } else {
                        cb.accept("Unknown dialog: " + dlg);
                        return;
                    }
                    cb.accept("Opened " + dlg);
                } else if (low.startsWith("settings.theme:")) {
                    String preset = low.substring("settings.theme:".length()).trim();
                    getSharedPreferences("devhub_theme_studio", MODE_PRIVATE)
                            .edit().putString("ui_theme_preset", preset).apply();
                    applyDynamicThemeNow();
                    cb.accept("Theme switched to " + preset);
                } else if (low.startsWith("settings.lang:")) {
                    String lang = low.substring("settings.lang:".length()).trim();
                    isArabic = "ar".equals(lang) || "arabic".equals(lang);
                    prefs.edit().putBoolean(KEY_LANG_AR, isArabic).apply();
                    applyLanguageAndRender();
                    pushComposeSystemState();
                    pushComposeShieldState();
                    pushComposeSettingsState();
                    pushComposeOsintState();
                    pushComposeAiState();
                    pushComposeOrbState();
                    cb.accept("Language switched to " + (isArabic ? "Arabic" : "English"));
                } else if (low.startsWith("settings.set:")) {
                    String kv = low.substring("settings.set:".length()).trim();
                    String[] parts = kv.split("=");
                    if (parts.length == 2) {
                        String k = parts[0].trim();
                        boolean val = "on".equals(parts[1].trim()) || "true".equals(parts[1].trim()) || "1".equals(parts[1].trim());
                        if ("ghost_mode".equals(k)) {
                            PrivacySecuritySuite.setGhostMode(MainActivity.this, val);
                            privateLinksMode = val;
                            prefs.edit().putBoolean(KEY_PRIVATE_LINKS, val).apply();
                            applyContentBlockingSettings();
                        } else if ("cf_fix".equals(k)) {
                            PortalPrivacyShield.setCfBypassEnabled(MainActivity.this, val);
                            applyContentBlockingSettings();
                        } else if ("raw_mode".equals(k)) {
                            PortalPrivacyShield.setRawBrowsingEnabled(MainActivity.this, val);
                            applyContentBlockingSettings();
                        } else if ("clean_links".equals(k)) {
                            PrivacySecuritySuite.setCleanLinksEnabled(MainActivity.this, val);
                        } else if ("isolated_tabs".equals(k)) {
                            PrivacySecuritySuite.setIsolatedContainersEnabled(MainActivity.this, val);
                        } else if ("etp_strict".equals(k)) {
                            etpStrictMode = val;
                            prefs.edit().putBoolean(KEY_ETP_STRICT, val).apply();
                            applyContentBlockingSettings();
                        } else if ("private_links".equals(k)) {
                            privateLinksMode = val;
                            prefs.edit().putBoolean(KEY_PRIVATE_LINKS, val).apply();
                        } else if ("privacy_screen".equals(k)) {
                            PrivacySecuritySuite.setPrivacyScreenEnabled(MainActivity.this, val);
                            PrivacySecuritySuite.applyPrivacyScreenFlag(MainActivity.this);
                        } else if ("clipboard_wipe".equals(k)) {
                            PrivacySecuritySuite.setClipboardGuardEnabled(MainActivity.this, val);
                        } else if ("desktop_ua".equals(k)) {
                            desktopUserAgent = val;
                            prefs.edit().putBoolean(KEY_DESKTOP_UA, val).apply();
                        } else if ("daily_mode".equals(k)) {
                            PrivacySecuritySuite.setGhostMode(MainActivity.this, !val);
                            privateLinksMode = !val;
                            prefs.edit().putBoolean(KEY_PRIVATE_LINKS, !val).apply();
                            applyContentBlockingSettings();
                        } else if ("local_pcap".equals(k)) {
                            boolean cur = LocalDnsVpnService.isRunning;
                            if (val != cur) createComposeShieldActions().onToggleLocalPcapVpn();
                        } else {
                            cb.accept("Unknown setting: " + k);
                            return;
                        }
                        pushComposeSettingsState();
                        pushComposeShieldState();
                        pushComposeSystemState();
                        cb.accept("Setting " + k + " = " + (val ? "ON" : "OFF"));
                    } else {
                        cb.accept("Invalid format. Use settings.set:key=on|off");
                    }
                } else if (low.startsWith("osint.vt:")) {
                    String target = trimmed.substring("osint.vt:".length()).trim();
                    java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
                        String res = VirusTotalHelper.lookupAuto(MainActivity.this, target, isArabic);
                        cb.accept(res);
                    });
                } else {
                    cb.accept("Unsupported action: " + action);
                }
            }
        };
    }

    private int readCpuPct() {
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader("/proc/stat"))) {
            String line = br.readLine();
            if (line != null && line.startsWith("cpu ")) {
                String[] tok = line.trim().split("\\s+");
                long idle = Long.parseLong(tok[4]);
                long total = 0;
                for (int i = 1; i < tok.length && i <= 8; i++) total += Long.parseLong(tok[i]);
                long dTotal = total - prevCpuTotal;
                long dIdle = idle - prevCpuIdle;
                prevCpuTotal = total;
                prevCpuIdle = idle;
                if (dTotal > 0) return (int) Math.max(0, Math.min(100, ((dTotal - dIdle) * 100L) / dTotal));
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private int readCpuMhz() {
        try (java.io.BufferedReader br = new java.io.BufferedReader(
                new java.io.FileReader("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq"))) {
            String s = br.readLine();
            if (s != null) return Integer.parseInt(s.trim()) / 1000;
        } catch (Throwable ignored) {}
        return 0;
    }

    private int readGpuPct() {
        String[] paths = {
                "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
                "/sys/class/misc/mali0/device/utilization"
        };
        for (String p : paths) {
            try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(p))) {
                String s = br.readLine();
                if (s != null) {
                    String num = s.replaceAll("[^0-9]", "");
                    if (!num.isEmpty()) return Math.max(0, Math.min(100, Integer.parseInt(num)));
                }
            } catch (Throwable ignored) {}
        }
        return -1;
    }

    private void pushComposeSystemState() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        float usedGb = 0f, totalGb = 0f;
        int freePct = 0;
        if (am != null) {
            am.getMemoryInfo(mi);
            totalGb = (float) (mi.totalMem / (1024.0 * 1024.0 * 1024.0));
            float availGb = (float) (mi.availMem / (1024.0 * 1024.0 * 1024.0));
            usedGb = Math.max(0f, totalGb - availGb);
            freePct = mi.totalMem > 0 ? Math.round((mi.availMem * 100f) / mi.totalMem) : 0;
        }
        StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
        float totalStorageGb = (float) ((stat.getBlockCountLong() * stat.getBlockSizeLong()) / (1024.0 * 1024.0 * 1024.0));
        float availStorageGb = (float) ((stat.getAvailableBlocksLong() * stat.getBlockSizeLong()) / (1024.0 * 1024.0 * 1024.0));
        float usedStorageGb = Math.max(0f, totalStorageGb - availStorageGb);
        int storageFreePct = totalStorageGb > 0f ? Math.round((availStorageGb * 100f) / totalStorageGb) : 0;

        int cpuPct = readCpuPct();
        int cpuMhz = readCpuMhz();
        int gpuPct = readGpuPct();
        String gpuStatus = gpuPct >= 0 ? (gpuPct + "% Load") : "Active (GLES)";

        boolean szReady = (shizukuHelper != null && shizukuHelper.hasShizukuPermission())
                || BuiltInAdbManager.get(this).isConnectedSafe();
        String dnsVal = readGlobal("private_dns_mode", "auto");
        String dnsHost = readGlobal("private_dns_specifier", "");
        boolean dnsCustom = "hostname".equals(dnsVal) && !dnsHost.isEmpty();
        String dnsLabel = dnsCustom ? dnsHost : dnsVal;
        boolean saverOn = "1".equals(readGlobal("low_power", "0"));
        String animScale = readGlobal("window_animation_scale", "1.0") + "x";
        boolean lockOn = SecurityBackupHelper.isLockEnabled(this);
        boolean privScreen = PrivacySecuritySuite.isPrivacyScreenEnabled(this);
        boolean clipWipe = PrivacySecuritySuite.isClipboardGuardEnabled(this);
        boolean vpnOn = VpnControlDialog.isAnyVpnTunnelActive(this) || LocalDnsVpnService.isRunning;
        String optBanner = !lockOn
                ? Strings.t(isArabic, "نصيحة: فعّل قفل البصمة أو الشاشة لحماية الخزنة", "Tip: Enable Entry Lock & Privacy Screen to secure your Vault")
                : "";

        com.agy.devhub.compose.ComposeBridge.updateSystemState(
                composeSysHolder,
                new com.agy.devhub.compose.SystemUiState(
                        isArabic,
                        "20.0",
                        usedGb,
                        totalGb,
                        freePct,
                        usedStorageGb,
                        totalStorageGb,
                        storageFreePct,
                        cpuPct,
                        cpuMhz,
                        gpuStatus,
                        gpuPct,
                        sysCacheStatus,
                        sysCacheCleaning,
                        szReady,
                        dnsLabel,
                        dnsCustom,
                        saverOn,
                        animScale,
                        lockOn,
                        privScreen,
                        clipWipe,
                        cachedWebViewFlags.size(),
                        openTabs.size(),
                        vpnOn,
                        optBanner
                )
        );
    }

    private com.agy.devhub.compose.SystemDashboardActions createComposeSystemActions() {
        return new com.agy.devhub.compose.SystemDashboardActions() {
            @Override public void onLiveTick() {
                if (activityResumed && currentSection == 1 && !isFinishing() && !isDestroyed()) {
                    pushComposeSystemState();
                }
            }
            @Override public void onPurgeRam() {
                ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo before = new ActivityManager.MemoryInfo();
                if (am != null) am.getMemoryInfo(before);
                System.gc();
                Runtime.getRuntime().gc();
                if (shizukuHelper != null && shizukuHelper.hasShizukuPermission()) {
                    shizukuHelper.runCommandAsync("am kill-all && echo PURGED", res -> {
                        ActivityManager.MemoryInfo after = new ActivityManager.MemoryInfo();
                        if (am != null) am.getMemoryInfo(after);
                        long freedMb = Math.max(0L, (after.availMem - before.availMem) / (1024L * 1024L));
                        sysCacheStatus = Strings.t(isArabic,
                                "تم تفريغ الرام وإغلاق التطبيقات بالخلفية (+" + freedMb + " MB متاحة)",
                                "RAM purged & background apps killed (+" + freedMb + " MB freed)");
                        pushComposeSystemState();
                    });
                } else {
                    sysCacheStatus = Strings.t(isArabic,
                            "تم تنظيف ذاكرة التطبيق (فعّل Shizuku لإغلاق كل الخلفية)",
                            "App GC executed (enable Shizuku for full am kill-all)");
                    pushComposeSystemState();
                }
            }
            @Override public void onFastCacheClean() {
                sysCacheCleaning = true;
                sysCacheStatus = Strings.t(isArabic, "جاري فحص جميع التطبيقات...", "Scanning all installed apps...");
                pushComposeSystemState();
                java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
                    int totalApps = 0;
                    try {
                        totalApps = getPackageManager().getInstalledApplications(0).size();
                    } catch (Throwable ignored) {}
                    final int appCount = totalApps;
                    if (shizukuHelper != null && shizukuHelper.hasShizukuPermission()) {
                        shizukuHelper.runCommandAsync("pm trim-caches 999G && echo TRIM_DONE", res -> {
                            sysCacheCleaning = false;
                            sysCacheStatus = Strings.t(isArabic,
                                    "تم فحص " + appCount + " تطبيق وحذف كاشاتها بسرعة عبر Shizuku",
                                    "Scanned " + appCount + " apps & trimmed caches via Shizuku");
                            pushComposeSystemState();
                        });
                    } else {
                        runOnUiThread(() -> {
                            sysCacheCleaning = false;
                            sysCacheStatus = Strings.t(isArabic,
                                    "تم فحص " + appCount + " تطبيق — شغّل Shizuku لتنظيف كاش جميع التطبيقات بضغطة واحدة",
                                    "Scanned " + appCount + " apps — enable Shizuku to wipe all app caches in 1 tap");
                            pushComposeSystemState();
                        });
                    }
                });
            }
            @Override public void onSyncTelemetry() {
                refreshSystemStatus();
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم تحديث القياسات", "Telemetry synced"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onOpenWebViewFlags() { showWebViewFlagsDialog(); }
            @Override public void onOpenHardwareSpecs() { showHardwareInspectorDialog(); }
            @Override public void onManageEntryLock() { SecurityBackupHelper.showLockSetupDialog(MainActivity.this, isArabic); }
            @Override public void onWipeTrace() {
                performZeroTracePortalWipe(true);
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "تم مسح أثر التصفح", "Trace wiped"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onOpenLivePermMonitor() { PermissionMonitorDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::launchPermissionJsonExport); }
            @Override public void onOpenPrivateDns() { SystemTweaksDialogs.showPrivateDnsDialog(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::refreshSystemStatus); }
            @Override public void onTogglePrivacyScreen() {
                boolean next = !PrivacySecuritySuite.isPrivacyScreenEnabled(MainActivity.this);
                PrivacySecuritySuite.setPrivacyScreenEnabled(MainActivity.this, next);
                PrivacySecuritySuite.applyPrivacyScreenFlag(MainActivity.this);
                pushComposeSystemState();
            }
            @Override public void onToggleClipboardWipe() {
                boolean next = !PrivacySecuritySuite.isClipboardGuardEnabled(MainActivity.this);
                PrivacySecuritySuite.setClipboardGuardEnabled(MainActivity.this, next);
                pushComposeSystemState();
            }
            @Override public void onAutoStartShizuku() {
                Toast.makeText(MainActivity.this, Strings.t(isArabic, "جاري تشغيل Shizuku...", "Booting Shizuku..."), Toast.LENGTH_SHORT).show();
                java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
                    ShizukuHelper.ExecResult r = BuiltInAdbManager.get(MainActivity.this).autoStartWirelessAndShizukuBlocking(MainActivity.this);
                    runOnUiThread(() -> {
                        refreshSystemStatus();
                        if (r.ok) Toast.makeText(MainActivity.this, "Shizuku READY -> " + r.output, Toast.LENGTH_LONG).show();
                        else BuiltInAdbDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::refreshSystemStatus);
                    });
                });
            }
            @Override public void onOpenShizukuPanel() { BuiltInAdbDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenShizukuCore() { SystemTweaksDialogs.showShizukuPanelDialog(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenAppManager() { AppManagerDialog.show(MainActivity.this, shizukuHelper, isArabic); }
            @Override public void onOpenProShizuku() { ProShizukuToolsDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenSettingsKeys() { NetworkMonitorAndSettingsDialog.showSettingsExplorer(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenBatteryHal() { SystemDeepToolsDialog.show(MainActivity.this, shizukuHelper, isArabic, 0, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenFstrimArt() { SystemDeepToolsDialog.show(MainActivity.this, shizukuHelper, isArabic, 1, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenDisplayAnims() { SystemDeepToolsDialog.show(MainActivity.this, shizukuHelper, isArabic, 2, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenPowerCenter() { PowerTuningDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenQuickMacros() { QuickMacrosDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenSystemWorkshop() { WorkshopDialog.show(MainActivity.this, shizukuHelper, sGeckoRuntime, isArabic, WorkshopManager.SECTION_SYSTEM, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenVpnManager() { VpnControlDialog.show(MainActivity.this, shizukuHelper, isArabic, MainActivity.this::refreshSystemStatus); }
            @Override public void onOpenThreatIntel() { ThreatIntelHelper.showDialog(MainActivity.this, "", isArabic); }
        };
    }

    private void showHardwareInspectorDialog() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float refreshHz = 60f;
        try {
            Display d = getWindowManager().getDefaultDisplay();
            if (d != null) refreshHz = d.getRefreshRate();
        } catch (Throwable ignored) {
        }

        StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
        double totalStorageGb = (stat.getBlockCountLong() * stat.getBlockSizeLong()) / (1024.0 * 1024.0 * 1024.0);
        double freeStorageGb = (stat.getAvailableBlocksLong() * stat.getBlockSizeLong()) / (1024.0 * 1024.0 * 1024.0);

        String abis = Build.SUPPORTED_ABIS != null ? TextUtils.join(", ", Build.SUPPORTED_ABIS) : "";
        String secPatch = Build.VERSION.SECURITY_PATCH != null ? Build.VERSION.SECURITY_PATCH : "";

        String info = Strings.t(isArabic,
                "• الجهاز: " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")\n"
                        + "• اللوحة / العتاد: " + Build.BOARD + " / " + Build.HARDWARE + "\n"
                        + "• المعمارية: " + abis + "\n"
                        + "• أندرويد: " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")\n"
                        + "• التحديث الأمني: " + secPatch + "\n"
                        + "• البناء: " + Build.DISPLAY + "\n"
                        + "• الشاشة: " + dm.widthPixels + "×" + dm.heightPixels + " (" + dm.densityDpi + " dpi)\n"
                        + String.format(Locale.US, "• معدل التحديث الحالي: %.1f Hz\n", refreshHz)
                        + String.format(Locale.US, "• التخزين المتاح: %.1f GB من %.1f GB\n", freeStorageGb, totalStorageGb)
                        + "• ADB مفعل: " + ("1".equals(readGlobal("adb_enabled", "0")) ? "نعم" : "لا"),
                "• Device: " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")\n"
                        + "• Board / Hardware: " + Build.BOARD + " / " + Build.HARDWARE + "\n"
                        + "• ABIs: " + abis + "\n"
                        + "• Android: " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")\n"
                        + "• Security Patch: " + secPatch + "\n"
                        + "• Build: " + Build.DISPLAY + "\n"
                        + "• Display: " + dm.widthPixels + "×" + dm.heightPixels + " (" + dm.densityDpi + " dpi)\n"
                        + String.format(Locale.US, "• Current Refresh Rate: %.1f Hz\n", refreshHz)
                        + String.format(Locale.US, "• Free Storage: %.1f GB / %.1f GB\n", freeStorageGb, totalStorageGb)
                        + "• ADB Enabled: " + ("1".equals(readGlobal("adb_enabled", "0")) ? "Yes" : "No")
        );

        TextView tv = new TextView(this);
        tv.setText(info);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setLineSpacing(dp(5), 1f);

        UiKit.showStyledModal(
                this,
                Strings.t(isArabic, "تفاصيل العتاد والنظام", "Hardware & System Inspector"),
                DeviceToolsRegistry.getBrandLabel(),
                tv,
                Strings.t(isArabic, "إغلاق", "Close")
        );
    }

    private void loadWebViewFlags(String wvPkgName) {
        cachedWebViewFlags.clear();
        try {
            ContentResolver cr = getContentResolver();
            Uri uri = Uri.parse("content://" + wvPkgName + ".DeveloperModeContentProvider/flag-overrides");
            try (Cursor cursor = cr.query(uri, null, null, null, null)) {
                if (cursor != null) {
                    int nameIdx = cursor.getColumnIndex("flagName");
                    int stateIdx = cursor.getColumnIndex("flagState");
                    while (cursor.moveToNext()) {
                        String name = nameIdx >= 0 ? cursor.getString(nameIdx) : "";
                        int state = stateIdx >= 0 ? cursor.getInt(stateIdx) : 1;
                        if (state == 1 && name != null && !name.isEmpty()) {
                            cachedWebViewFlags.add(name);
                        }
                    }
                }
            }
            webViewFlagsBadge.setText("WebView Flags: " + cachedWebViewFlags.size());
        } catch (Throwable t) {
            webViewFlagsBadge.setText("WebView DevTools");
        }
    }

    private void showWebViewFlagsDialog() {
        if (cachedWebViewFlags.isEmpty()) {
            launchWithFallback(new Intent("com.android.webview.SHOW_DEV_UI"), null, "com.google.android.webview", null);
            return;
        }
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cachedWebViewFlags.size(); i++) {
            sb.append(i + 1).append(". ").append(cachedWebViewFlags.get(i)).append("\n");
        }
        TextView tv = new TextView(this);
        tv.setText(sb.toString().trim());
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setLineSpacing(dp(4), 1f);
        body.addView(tv);

        TextView openBtn = UiKit.makePill(this,
                Strings.t(isArabic, "فتح WebView DevTools", "Open WebView DevTools"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 13f, 12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        openBtn.setLayoutParams(lp);
        body.addView(openBtn);

        AlertDialog d = UiKit.showStyledModal(
                this,
                Strings.t(isArabic, "أعلام WebView المفعّلة (" + cachedWebViewFlags.size() + ")",
                        "Active WebView Flags (" + cachedWebViewFlags.size() + ")"),
                null,
                body,
                Strings.t(isArabic, "إغلاق", "Close")
        );
        openBtn.setOnClickListener(v -> {
            d.dismiss();
            launchWithFallback(new Intent("com.android.webview.SHOW_DEV_UI"), null, "com.google.android.webview", null);
        });
    }

    // --- Firefox / GeckoView Server & Runtime ---

    private void ensurePortalServerAndRuntime() {
        if (portalServer == null) {
            try {
                portalServer = new LocalPortalServer(this);
                LocalPortalServer.setTabSnapshotProvider(() -> {
                    List<LocalPortalServer.TabPreview> out = new ArrayList<>();
                    for (int i = 0; i < openTabs.size(); i++) {
                        BrowserTab t = openTabs.get(i);
                        out.add(new LocalPortalServer.TabPreview(
                                i,
                                t.title != null && !t.title.isEmpty() ? t.title : t.displayLabel(isArabic),
                                t.url,
                                t.previewText,
                                i == activeTabIndex));
                    }
                    return out;
                });
                portalServer.start();
            } catch (IOException e) {
                Toast.makeText(this, Strings.t(isArabic,
                        "تعذر تشغيل خادم البوابة المحلي", "Failed to start local portal server"), Toast.LENGTH_LONG).show();
                return;
            }
        }

        if (sGeckoRuntime == null) {
            boolean gpcOn = !PortalPrivacyShield.isRawBrowsingEnabled(this)
                    && !PortalPrivacyShield.isCfBypassEnabled(this);
            GeckoRuntimeSettings runtimeSettings = new GeckoRuntimeSettings.Builder()
                    .javaScriptEnabled(true)
                    .webFontsEnabled(!PortalPrivacyShield.isWebFontsBlocked(this))
                    .globalPrivacyControlEnabled(gpcOn)
                    .consoleOutput(false)
                    .build();
            sGeckoRuntime = GeckoRuntime.create(getApplicationContext(), runtimeSettings);
            sGeckoRuntime.setActivityDelegate(pendingIntent -> {
                GeckoResult<Intent> result = new GeckoResult<>();
                if (pendingIntent == null) {
                    result.completeExceptionally(new IllegalArgumentException("Null PendingIntent"));
                    return result;
                }
                pendingRuntimeActivityResult = result;
                runOnUiThread(() -> {
                    try {
                        startIntentSenderForResult(
                                pendingIntent.getIntentSender(),
                                REQ_RUNTIME_ACTIVITY,
                                null, 0, 0, 0);
                    } catch (Throwable t) {
                        pendingRuntimeActivityResult = null;
                        result.completeExceptionally(t);
                    }
                });
                return result;
            });
            applyContentBlockingSettings();
            PortalPrivacyShield.applyRuntimeSettings(this, sGeckoRuntime);
            PortalPrivacyShield.installAndSyncExtension(this, sGeckoRuntime,
                    () -> runOnUiThread(this::updateBlockedPillBadge));
        }

        if (!portalInitialized) {
            portalInitialized = true;
            if (!restoreSavedPortalTabs()) {
                BrowserTab portalTab = createBrowserTab(true, privateLinksMode, true);
                portalTab.title = getSelectionDisplayName(selectedPortalFile);
                openTabs.add(portalTab);
                activeTabIndex = 0;
                geckoView.setSession(portalTab.session);
                updateBrowserChrome();
            } else {
                restoredTabsOnBoot = true;
            }
        }
    }

    private String resolvePortalStartUrl(String fileKey) {
        if ("home".equals(fileKey) || "standalone".equals(fileKey)) {
            return portalServer.getStartHubUrl();
        }
        return portalServer.resolveUrlForSelection(fileKey);
    }

    private void openSavedPortalSelectionInPlace() {
        ensurePortalServerAndRuntime();
        if (portalServer == null || openTabs.isEmpty()) return;

        if (restoredTabsOnBoot) {
            restoredTabsOnBoot = false;
            int targetIdx = (activeTabIndex >= 0 && activeTabIndex < openTabs.size()) ? activeTabIndex : 0;
            selectBrowserTab(targetIdx);
            return;
        }

        String url = resolvePortalStartUrl(selectedPortalFile);
        if (openExternalBrowser) {
            openUrlInExternalBrowser(url);
            return;
        }
        BrowserTab homeTab = openTabs.get(0);
        if (homeTab.url == null || homeTab.url.isEmpty()) {
            homeTab.title = getSelectionDisplayName(selectedPortalFile);
            homeTab.url = url;
            homeTab.session.loadUri(url);
        }
        int targetIdx = (activeTabIndex >= 0 && activeTabIndex < openTabs.size()) ? activeTabIndex : 0;
        selectBrowserTab(targetIdx);
    }

    private void selectAndLaunchPortalFile(String fileKey, boolean openInExternal) {
        selectedPortalFile = fileKey;
        prefs.edit().putString(KEY_SELECTED_FILE, fileKey).apply();

        ensurePortalServerAndRuntime();
        if (portalServer == null) return;
        String url = resolvePortalStartUrl(fileKey);

        if (openInExternal) {
            openUrlInExternalBrowser(url);
            return;
        }

        if (!openTabs.isEmpty()) {
            BrowserTab homeTab = openTabs.get(0);
            homeTab.title = getSelectionDisplayName(fileKey);
            homeTab.url = url;
            homeTab.session.loadUri(url);
            selectBrowserTab(0);
        }
    }

    private String getSelectionDisplayName(String fileKey) {
        if ("home".equals(fileKey) || "standalone".equals(fileKey)) {
            return Strings.t(isArabic, "نافذة البداية والأدوات (Home)", "MSFVENOME Start Hub");
        }
        if (fileKey != null && fileKey.startsWith("custom:")) {
            String id = fileKey.substring("custom:".length());
            for (LocalPortalServer.CustomHtmlEntry e : LocalPortalServer.listCustomHtml(this)) {
                if (e.id.equals(id)) return e.name;
            }
        }
        return LocalPortalServer.getPrimaryFileInfo(this, isArabic).name;
    }

    // --- Portal Entry File Chooser Popup ---

    private void showPortalFileChooserDialog() {
        if (activeChooserDialog != null && activeChooserDialog.isShowing()) {
            activeChooserDialog.dismiss();
        }

        ensurePortalServerAndRuntime();
        LocalPortalServer.PrimaryFileInfo primaryInfo = LocalPortalServer.getPrimaryFileInfo(this, isArabic);
        List<LocalPortalServer.CustomHtmlEntry> customFiles = LocalPortalServer.listCustomHtml(this);
        List<DeviceToolsRegistry.BrowserInfo> browsers = DeviceToolsRegistry.findInstalledBrowsers(this);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        final AlertDialog[] holder = new AlertDialog[1];

        // 1. Saved / Last Chosen Quick Launch Card
        String savedName = getSelectionDisplayName(selectedPortalFile);
        LinearLayout savedRow = UiKit.makeOptionRow(
                this,
                Strings.t(isArabic, "تشغيل المحفوظ: " + savedName, "Launch Saved: " + savedName),
                getOpenModeSummary(browsers),
                true,
                UiKit.ACCENT_FIREFOX
        );
        savedRow.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            selectAndLaunchPortalFile(selectedPortalFile, openExternalBrowser);
        });
        body.addView(savedRow);

        // Auto-open toggle pill
        TextView autoToggle = UiKit.makePill(
                this,
                Strings.t(isArabic,
                        autoOpenSavedPortal ? "فتح المحفوظ تلقائياً عند التحويل للبوابة (مفعّل)" : "إظهار هذه القائمة عند الدخول للبوابة (اضغط للتبديل)",
                        autoOpenSavedPortal ? "Auto-open saved file on entry (ON)" : "Show this list when entering Portal (Tap to toggle)"),
                UiKit.BG_CARD, UiKit.BORDER, UiKit.TEXT_SUB, 11.5f, 12
        );
        LinearLayout.LayoutParams atLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        atLp.bottomMargin = dp(12);
        autoToggle.setLayoutParams(atLp);
        autoToggle.setOnClickListener(v -> {
            autoOpenSavedPortal = !autoOpenSavedPortal;
            prefs.edit().putBoolean(KEY_AUTO_OPEN_SAVED, autoOpenSavedPortal).apply();
            if (holder[0] != null) holder[0].dismiss();
            showPortalFileChooserDialog();
        });
        body.addView(autoToggle);

        // Start Hub (Search + Built-in Tools Dashboard)
        boolean webSelected = "home".equals(selectedPortalFile) || "standalone".equals(selectedPortalFile);
        LinearLayout webRow = UiKit.makeOptionRow(
                this,
                Strings.t(isArabic, "نافذة البداية (بحث + جميع الأدوات المدمجة)", "MSFVENOME Start Hub (Search + Built-in Tools)"),
                Strings.t(isArabic, "نافذة متصفح مخصصة فيها شريط البحث والدخول السريع لكل الأدوات المدمجة", "Custom browser start window with web search & 1-tap built-in tools"),
                webSelected,
                UiKit.ACCENT_GREEN
        );
        webRow.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            selectAndLaunchPortalFile("home", openExternalBrowser);
        });
        body.addView(webRow);

        // 2. Primary File Card + Change Primary File button
        TextView primLbl = new TextView(this);
        primLbl.setText(Strings.t(isArabic, "الملف الأساسي:", "Primary File:"));
        primLbl.setTextColor(UiKit.TEXT_SUB);
        primLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        primLbl.setPadding(0, dp(2), 0, dp(6));
        body.addView(primLbl);

        boolean primSelected = "primary".equals(selectedPortalFile);
        LinearLayout primRow = UiKit.makeOptionRow(
                this,
                primaryInfo.name,
                primaryInfo.isCustomOverride
                        ? Strings.t(isArabic, "ملف أساسي مخصّص • اضغط للتشغيل والحفظ", "Custom Primary • Tap to launch & save")
                        : Strings.t(isArabic, "الملف الأساسي الافتراضي • اضغط للتشغيل والحفظ", "Default Primary • Tap to launch & save"),
                primSelected,
                UiKit.ACCENT_BLUE
        );
        primRow.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            selectAndLaunchPortalFile("primary", openExternalBrowser);
        });
        body.addView(primRow);

        // Change Primary / Restore Original row
        LinearLayout primActions = new LinearLayout(this);
        primActions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams paLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        paLp.bottomMargin = dp(12);
        primActions.setLayoutParams(paLp);

        TextView changePrimBtn = UiKit.makePill(this,
                Strings.t(isArabic, "تغيير الملف الأساسي", "Change Primary File"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, DeviceToolsRegistry.ACCENT_AMBER, 12f, 12);
        LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        changePrimBtn.setLayoutParams(cpLp);
        changePrimBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            launchHtmlFilePicker(REQ_PRIMARY_OVERRIDE);
        });
        primActions.addView(changePrimBtn);

        if (primaryInfo.isCustomOverride) {
            cpLp.setMarginEnd(dp(6));
            TextView resetPrimBtn = UiKit.makePill(this,
                    Strings.t(isArabic, "↺ استعادة الأصلي", "↺ Restore Default"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 12f, 12);
            resetPrimBtn.setOnClickListener(v -> {
                LocalPortalServer.clearPrimaryOverride(this);
                Toast.makeText(this, Strings.t(isArabic, "تمت استعادة الملف الأساسي الأصلي", "Default primary file restored"), Toast.LENGTH_SHORT).show();
                if (holder[0] != null) holder[0].dismiss();
                showPortalFileChooserDialog();
            });
            primActions.addView(resetPrimBtn);
        }
        body.addView(primActions);

        // 3. Saved Custom HTML Files List
        TextView filesLbl = new TextView(this);
        filesLbl.setText(Strings.t(isArabic,
                "الملفات المضافة المحفوظة (" + customFiles.size() + "):",
                "Saved Custom HTML Files (" + customFiles.size() + "):"));
        filesLbl.setTextColor(UiKit.TEXT_SUB);
        filesLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        filesLbl.setPadding(0, dp(2), 0, dp(6));
        body.addView(filesLbl);

        for (LocalPortalServer.CustomHtmlEntry entry : customFiles) {
            String key = "custom:" + entry.id;
            boolean sel = key.equals(selectedPortalFile);
            String kb = String.format(Locale.US, "%.1f KB", entry.sizeBytes / 1024.0);

            LinearLayout fileCard = UiKit.makeOptionRow(
                    this,
                    entry.name,
                    kb + " • " + Strings.t(isArabic, "اضغط للتشغيل والحفظ", "Tap to launch & save"),
                    sel,
                    UiKit.ACCENT_GREEN
            );
            fileCard.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                selectAndLaunchPortalFile(key, openExternalBrowser);
            });
            fileCard.setOnLongClickListener(v -> {
                LocalPortalServer.deleteCustomHtml(this, entry.id);
                if (key.equals(selectedPortalFile)) {
                    selectedPortalFile = "primary";
                    prefs.edit().putString(KEY_SELECTED_FILE, "primary").apply();
                }
                Toast.makeText(this, Strings.t(isArabic, "تم حذف الملف", "File deleted"), Toast.LENGTH_SHORT).show();
                if (holder[0] != null) holder[0].dismiss();
                showPortalFileChooserDialog();
                return true;
            });
            body.addView(fileCard);
        }

        // 4. Add New File + Open Settings buttons
        LinearLayout footerBtns = new LinearLayout(this);
        footerBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fbLp.topMargin = dp(6);
        footerBtns.setLayoutParams(fbLp);

        TextView addBtn = UiKit.makePill(this,
                Strings.t(isArabic, "إضافة ملف HTML", "Add HTML File"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12.5f, 12);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        addLp.setMarginEnd(dp(8));
        addBtn.setLayoutParams(addLp);
        addBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            launchHtmlFilePicker(REQ_HTML_IMPORT);
        });
        footerBtns.addView(addBtn);

        TextView settingsBtn = UiKit.makePill(this,
                Strings.t(isArabic, "اختيار المتصفح", "Browser"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 12.5f, 12);
        settingsBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            showPortalSettingsDialog();
        });
        footerBtns.addView(settingsBtn);
        body.addView(footerBtns);

        TextView hintDel = new TextView(this);
        hintDel.setText(Strings.t(isArabic,
                "تلميح: اضغط مطولاً على أي ملف مضاف لحذفه",
                "Tip: Long-press any added file to delete it"));
        hintDel.setTextColor(UiKit.TEXT_SUB);
        hintDel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hintDel.setPadding(0, dp(8), 0, 0);
        body.addView(hintDel);

        holder[0] = UiKit.showStyledModal(
                this,
                Strings.t(isArabic, "اختر الملف الذي سيعمل", "Choose Portal File to Run"),
                Strings.t(isArabic, "اختيارك يُحفظ تلقائياً لتشغيله في أي وقت", "Your choice stays saved for quick launch"),
                body,
                Strings.t(isArabic, "إغلاق", "Close")
        );
        activeChooserDialog = holder[0];
    }

    // --- App Branding & Appearance Settings (Name, Uploaded Photo, Launcher Icon) ---

    private void refreshBrandingHeader() {
        if (headerTitleView != null) {
            headerTitleView.setText(AppBrandingManager.getDisplayName(this));
        }
        if (headerAvatarView != null) {
            Bitmap custom = AppBrandingManager.loadCustomAvatar(this);
            if (custom != null) {
                headerAvatarView.setImageBitmap(custom);
            } else {
                headerAvatarView.setImageResource(R.drawable.ic_app_photo);
            }
        }
    }

    private void showAppBrandingSettingsDialog() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        final AlertDialog[] holder = new AlertDialog[1];

        // Preview Avatar + Custom Name Input
        TextView sec1 = new TextView(this);
        sec1.setText(Strings.t(isArabic, "1) الاسم والصورة (تُحفظ وتظهر بعد إعادة التشغيل):", "1) Custom Name & Uploaded Photo (persists after restart):"));
        sec1.setTextColor(UiKit.TEXT_SUB);
        sec1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sec1.setPadding(0, 0, 0, dp(6));
        body.addView(sec1);

        EditText nameInput = new EditText(this);
        nameInput.setTextColor(UiKit.TEXT_MAIN);
        nameInput.setHintTextColor(UiKit.TEXT_SUB);
        nameInput.setText(AppBrandingManager.getDisplayName(this));
        nameInput.setHint(AppBrandingManager.DEFAULT_NAME);
        GradientDrawable nBg = new GradientDrawable();
        nBg.setColor(UiKit.BG_CARD);
        nBg.setCornerRadius(dp(12));
        nBg.setStroke(dp(1), UiKit.BORDER);
        nameInput.setBackground(nBg);
        nameInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        body.addView(nameInput);

        // Upload & Reset Photo Buttons
        LinearLayout imgBtns = new LinearLayout(this);
        imgBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ibLp.topMargin = dp(8);
        imgBtns.setLayoutParams(ibLp);

        TextView uploadBtn = UiKit.makePill(this,
                Strings.t(isArabic, "رفع صورة من الهاتف", "Upload Photo"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, DeviceToolsRegistry.ACCENT_BLUE, 12f, 12);
        LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        upLp.setMarginEnd(dp(6));
        uploadBtn.setLayoutParams(upLp);
        uploadBtn.setOnClickListener(v -> {
            AppBrandingManager.setDisplayName(this, nameInput.getText().toString());
            if (holder[0] != null) holder[0].dismiss();
            launchImagePicker();
        });
        imgBtns.addView(uploadBtn);

        TextView resetImgBtn = UiKit.makePill(this,
                Strings.t(isArabic, "↺ استعادة الافتراضي", "↺ Reset Default"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 12f, 12);
        resetImgBtn.setOnClickListener(v -> {
            AppBrandingManager.clearCustomAvatar(this);
            AppBrandingManager.setDisplayName(this, AppBrandingManager.DEFAULT_NAME);
            refreshBrandingHeader();
            Toast.makeText(this, Strings.t(isArabic, "تمت استعادة الاسم والصورة الافتراضية", "Restored MSFVENOME icon"), Toast.LENGTH_SHORT).show();
            if (holder[0] != null) holder[0].dismiss();
        });
        imgBtns.addView(resetImgBtn);
        body.addView(imgBtns);

        // Save & Restart button
        TextView saveRestartBtn = UiKit.makePill(this,
                Strings.t(isArabic, "حفظ الاسم والصورة وإعادة تشغيل التطبيق", "Save & Restart App"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12.5f, 12);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = dp(8);
        srLp.bottomMargin = dp(10);
        saveRestartBtn.setLayoutParams(srLp);
        saveRestartBtn.setOnClickListener(v -> {
            AppBrandingManager.setDisplayName(this, nameInput.getText().toString());
            if (holder[0] != null) holder[0].dismiss();
            restartAppCleanly();
        });
        body.addView(saveRestartBtn);

        // Pin custom shortcut with uploaded photo & custom name
        TextView pinBtn = UiKit.makePill(this,
                Strings.t(isArabic, "وضع اختصار على الشاشة الرئيسية بالصورة والاسم المرفوعين", "Pin Home Shortcut with Custom Photo & Name"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 12f, 12);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pLp.bottomMargin = dp(14);
        pinBtn.setLayoutParams(pLp);
        pinBtn.setOnClickListener(v -> {
            String customLabel = nameInput.getText().toString().trim();
            AppBrandingManager.setDisplayName(this, customLabel);
            refreshBrandingHeader();
            boolean ok = AppBrandingManager.pinCustomShortcut(
                    this, customLabel, AppBrandingManager.loadCustomAvatar(this));
            Toast.makeText(this,
                    ok ? Strings.t(isArabic, "أُرسل طلب تثبيت الاختصار للشاشة الرئيسية", "Shortcut pin requested")
                       : Strings.t(isArabic, "اللانشر لا يدعم تثبيت الاختصارات تلقائياً", "Launcher does not support pinned shortcuts"),
                    Toast.LENGTH_LONG).show();
        });
        body.addView(pinBtn);

        // Security Lock & Backup / Restore Section
        LinearLayout secBackupRow = new LinearLayout(this);
        secBackupRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbLp.bottomMargin = dp(12);
        secBackupRow.setLayoutParams(sbLp);

        boolean lockOn = SecurityBackupHelper.isLockEnabled(this);
        TextView appLockBtn = UiKit.makePill(this,
                lockOn ? Strings.t(isArabic, "قفل التطبيق: مفعّل", "App Lock: ON")
                       : Strings.t(isArabic, "قفل التطبيق (بصمة/PIN)", "App Lock (PIN/Bio)"),
                UiKit.BG_CARD_ALT, lockOn ? UiKit.ACCENT_GREEN : UiKit.BORDER,
                lockOn ? UiKit.ACCENT_GREEN : UiKit.TEXT_MAIN, 11.5f, 12);
        LinearLayout.LayoutParams alLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        alLp.setMarginEnd(dp(6));
        appLockBtn.setLayoutParams(alLp);
        appLockBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            SecurityBackupHelper.showLockSetupDialog(this, isArabic);
        });
        secBackupRow.addView(appLockBtn);

        TextView exportBtn = UiKit.makePill(this,
                Strings.t(isArabic, "تصدير نسخة", "Backup"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 11.5f, 12);
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f);
        exLp.setMarginEnd(dp(6));
        exportBtn.setLayoutParams(exLp);
        exportBtn.setOnClickListener(v -> launchBackupExport());
        secBackupRow.addView(exportBtn);

        TextView importBtn = UiKit.makePill(this,
                Strings.t(isArabic, "استعادة", "Restore"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_GREEN, 11.5f, 12);
        importBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f));
        importBtn.setOnClickListener(v -> launchBackupImport());
        secBackupRow.addView(importBtn);

        body.addView(secBackupRow);

        // Section 2: Built-in Launcher Icon & Name Aliases
        TextView sec2 = new TextView(this);
        sec2.setText(Strings.t(isArabic,
                "2) تغيير أيقونة واسم التطبيق الأساسية في الشاشة الرئيسية (أنماط مدمجة):",
                "2) Change Main Home Screen App Icon & Name (Built-in Presets):"));
        sec2.setTextColor(UiKit.TEXT_SUB);
        sec2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sec2.setPadding(0, dp(2), 0, dp(6));
        body.addView(sec2);

        String activeAlias = AppBrandingManager.getActiveAlias(this);
        for (String[] preset : AppBrandingManager.PRESET_ALIASES) {
            String alias = preset[0];
            String label = Strings.t(isArabic, preset[1], preset[2]);
            boolean selected = alias.equals(activeAlias);
            LinearLayout row = UiKit.makeOptionRow(this, label, null, selected, UiKit.ACCENT_GREEN);
            row.setOnClickListener(v -> {
                AppBrandingManager.switchLauncherAlias(this, alias);
                Toast.makeText(this,
                        Strings.t(isArabic,
                                "تم تغيير أيقونة الشاشة الرئيسية إلى " + label + " (قد يستغرق اللانشر بضع ثوانٍ)",
                                "Launcher icon switched to " + label),
                        Toast.LENGTH_LONG).show();
                if (holder[0] != null) holder[0].dismiss();
            });
            body.addView(row);
        }

        TextView note = new TextView(this);
        note.setText(Strings.t(isArabic,
                "ملاحظة أندرويد: أيقونة قائمة التطبيقات الأساسية محمية بتوقيع الحزمة فتتبدّل بين الأنماط المدمجة، بينما الصورة والاسم المرفوعان يغيّران واجهة التطبيق عند إعادة التشغيل ويمكن تثبيتهما كاختصار على الشاشة الرئيسية.",
                "Android note: Main drawer icons switch among compiled presets, while uploaded photos & names update the app UI on restart and can be pinned as a custom Home Screen shortcut."));
        note.setTextColor(UiKit.TEXT_SUB);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        note.setPadding(0, dp(4), 0, 0);
        body.addView(note);

        holder[0] = UiKit.showStyledModal(
                this,
                Strings.t(isArabic, "إعدادات اسم وصورة التطبيق", "App Name & Icon Settings"),
                Strings.t(isArabic, "تخصيص المظهر والشاشة الرئيسية", "Customize branding & launcher icon"),
                body,
                Strings.t(isArabic, "إغلاق", "Close")
        );
    }

    private void applyDynamicThemeNow() {
        ThemeStudioManager.applyTheme(this);
        getWindow().setStatusBarColor(UiKit.BG_BAR);
        getWindow().setNavigationBarColor(UiKit.BG_BAR);
        if (rootLayout != null) {
            ThemeStudioManager.applyRootWallpaper(this, rootLayout);
        }
        if (appTopBar != null) appTopBar.setBackgroundColor(UiKit.BG_BAR);
        if (appBottomHairline != null) {
            appBottomHairline.setBackgroundColor(UiKit.BORDER);
            appBottomHairline.setVisibility(UiKit.SEAMLESS_BARS ? View.GONE : View.VISIBLE);
        }
        if (appBottomBar != null) {
            android.graphics.drawable.GradientDrawable dockBg = new android.graphics.drawable.GradientDrawable();
            dockBg.setColor(UiKit.BG_BAR);
            dockBg.setCornerRadius(dp(22));
            dockBg.setStroke(dp(1), UiKit.BORDER);
            appBottomBar.setBackground(dockBg);
        }
        if (headerTitleView != null) headerTitleView.setTextColor(UiKit.TEXT_MAIN);
        if (appSettingsBtn != null) {
            appSettingsBtn.setColorFilter(UiKit.TEXT_MAIN);
            appSettingsBtn.setBackground(UiKit.rippleRound(this, UiKit.BG_CARD, UiKit.BORDER, 999));
        }
        if (langToggleBtn != null) {
            langToggleBtn.setTextColor(UiKit.TEXT_MAIN);
            langToggleBtn.setBackground(UiKit.rippleRound(this, UiKit.BG_CARD, UiKit.BORDER, 999));
        }
        if (portalToolbar != null) portalToolbar.setBackgroundColor(UiKit.BG_CARD);
        if (portalQuickBar != null) portalQuickBar.setBackgroundColor(UiKit.BG_BAR);
        if (browserTabsScroll != null) browserTabsScroll.setBackgroundColor(UiKit.BG_BAR);
        com.agy.devhub.compose.ComposeBridge.notifyThemeChanged();
        pushComposeSystemState();
        pushComposeShieldState();
        pushComposeSettingsState();
        pushComposeOsintState();
        pushComposeAiState();
        pushComposeOrbState();
        applyLanguageAndRender();
    }

    @SuppressWarnings("deprecation")
    private void launchWallpaperPicker() {
        try {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            startActivityForResult(pick, REQ_THEME_WALLPAPER);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "تعذر فتح المعرض", "Cannot open image picker"), Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    private void launchExifImagePicker() {
        try {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            startActivityForResult(pick, REQ_EXIF_IMG);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "تعذر فتح منتقي الصور", "Cannot open image picker"), Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    private void launchShredFilePicker() {
        try {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("*/*");
            startActivityForResult(pick, REQ_SHRED_FILE);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "تعذر فتح منتقي الملفات", "Cannot open file picker"), Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    private void launchImagePicker() {
        try {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            startActivityForResult(pick, REQ_AVATAR_PICK);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "تعذر فتح المعرض", "Cannot open image picker"), Toast.LENGTH_SHORT).show();
        }
    }

    private void handleCustomAvatarPicked(Uri uri) {
        try {
            AppBrandingManager.saveCustomAvatar(this, uri);
            refreshBrandingHeader();
            Toast.makeText(this,
                    Strings.t(isArabic, "تم رفع وحفظ الصورة! أعد تشغيل التطبيق أو ثبّت الاختصار.", "Photo saved! Restart app or pin shortcut."),
                    Toast.LENGTH_LONG).show();
            showAppBrandingSettingsDialog();
        } catch (Throwable t) {
            Toast.makeText(this,
                    Strings.t(isArabic, "فشل حفظ الصورة: ", "Failed to save image: ") + t.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void restartAppCleanly() {
        Intent restart = new Intent(this, MainActivity.class);
        restart.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(restart);
        finish();
    }

    private void unlockAppOverlay() {
        if (lockOverlayView != null && outerShell != null) {
            outerShell.removeView(lockOverlayView);
            lockOverlayView = null;
        }
    }

    @SuppressWarnings("deprecation")
    private void launchPermissionJsonExport() {
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "MSFVENOME_Permission_Timeline.json");
            startActivityForResult(intent, REQ_PERM_JSON_EXPORT);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "تعذر فتح حفظ الملف", "Cannot open file saver"), Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    private void launchBackupExport() {
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "MSFVENOME_Backup.json");
            startActivityForResult(intent, REQ_BACKUP_EXPORT);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "تعذر فتح حفظ الملف", "Cannot open file saver"), Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    private void launchBackupImport() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, REQ_BACKUP_IMPORT);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "تعذر فتح منتقي الملفات", "Cannot open file picker"), Toast.LENGTH_SHORT).show();
        }
    }

    private void updateBlockedPillBadge() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastBadgeUiMs < 240L) return;
        lastBadgeUiMs = now;
        updatePortalStatusPills();
    }

    private void togglePortalFocusMode(boolean enable) {
        portalFocusMode = enable;
        int outerVis = enable ? View.GONE : View.VISIBLE;
        if (appTopBar != null) appTopBar.setVisibility(View.GONE);
        if (appBottomBar != null) appBottomBar.setVisibility(View.GONE);
        if (composeDockView != null) composeDockView.setVisibility(outerVis);
        if (appBottomHairline != null) {
            appBottomHairline.setVisibility((enable || UiKit.SEAMLESS_BARS) ? View.GONE : View.VISIBLE);
        }
        if (portalToolbar != null) portalToolbar.setVisibility(outerVis);
        if (immersiveExitFab != null) immersiveExitFab.setVisibility(enable ? View.VISIBLE : View.GONE);
    }

    private void showTabSwitcherModal() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        LinearLayout topBtns = new LinearLayout(this);
        topBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = dp(10);

        TextView newBtn = UiKit.makePill(this, Strings.t(isArabic, "+ تبويب", "+ Tab"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        newBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams n1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        n1.setMarginEnd(dp(4));
        topBtns.addView(newBtn, n1);

        TextView privBtn = UiKit.makePill(this, Strings.t(isArabic, "+ خاص", "+ Private"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        privBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams n2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        n2.setMarginEnd(dp(4));
        topBtns.addView(privBtn, n2);

        TextView restoreBtn = UiKit.makePill(this, Strings.t(isArabic, "استعادة", "Restore"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_GREEN, 11f, 9);
        restoreBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams n3 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f);
        n3.setMarginEnd(dp(4));
        topBtns.addView(restoreBtn, n3);

        TextView closeAllBtn = UiKit.makePill(this, Strings.t(isArabic, "إغلاق الكل", "Close All"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11f, 9);
        closeAllBtn.setGravity(Gravity.CENTER);
        topBtns.addView(closeAllBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f));
        body.addView(topBtns, tLp);

        LinearLayout extraTabRow = new LinearLayout(this);
        extraTabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        etLp.bottomMargin = dp(8);
        TextView dedupBtn = UiKit.makePill(this, Strings.t(isArabic, "إغلاق المكررة", "Close Duplicates"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_ORANGE, 10f, 8);
        dedupBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams d1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        d1.setMarginEnd(dp(5));
        extraTabRow.addView(dedupBtn, d1);
        TextView wsBtn = UiKit.makePill(this, Strings.t(isArabic, "مساحات العمل", "Workspaces"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_GREEN, 10f, 8);
        wsBtn.setGravity(Gravity.CENTER);
        extraTabRow.addView(wsBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(extraTabRow, etLp);

        dedupBtn.setOnClickListener(v -> {
            java.util.Set<String> seen = new java.util.HashSet<>();
            int removed = 0;
            for (int k = openTabs.size() - 1; k >= 1; k--) {
                BrowserTab bt = openTabs.get(k);
                if (bt.pinned) continue;
                String u = bt.url != null ? bt.url : "";
                if (!u.isEmpty() && !seen.add(u)) {
                    closeBrowserTab(k);
                    removed++;
                }
            }
            Toast.makeText(this, Strings.t(isArabic, "تم إغلاق " + removed + " تبويب مكرر", "Closed " + removed + " duplicate tabs"), Toast.LENGTH_SHORT).show();
            if (holder[0] != null) holder[0].dismiss();
            if (!openTabs.isEmpty()) showTabSwitcherModal();
        });
        wsBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            openWorkspacesDialog();
        });

        EditText tabSearch = new EditText(this);
        tabSearch.setHint(Strings.t(isArabic, "ابحث في التبويبات المفتوحة...", "Search open tabs..."));
        tabSearch.setTextColor(UiKit.TEXT_MAIN);
        tabSearch.setHintTextColor(UiKit.TEXT_SUB);
        tabSearch.setBackground(UiKit.rippleRound(this, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
        tabSearch.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tsLp.bottomMargin = dp(8);
        body.addView(tabSearch, tsLp);

        privBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            ensurePortalServerAndRuntime();
            String homeUrl = portalServer != null ? portalServer.getStartHubUrl() : "https://duckduckgo.com";
            BrowserTab pTab = createBrowserTab(false, true, true);
            pTab.group = "Private";
            pTab.url = homeUrl;
            pTab.title = Strings.t(isArabic, "تبويب خاص", "Private Tab");
            openTabs.add(pTab);
            selectBrowserTab(openTabs.size() - 1);
            pTab.session.loadUri(homeUrl);
        });
        restoreBtn.setOnClickListener(v -> {
            if (closedTabsHistory.isEmpty()) {
                Toast.makeText(this, Strings.t(isArabic, "لا توجد تبويبات مغلقة مؤخراً", "No closed tabs to restore"), Toast.LENGTH_SHORT).show();
                return;
            }
            String[] last = closedTabsHistory.remove(0);
            if (holder[0] != null) holder[0].dismiss();
            BrowserTab rt = createBrowserTab(false, "1".equals(last[2]), true);
            rt.title = last[0];
            rt.url = last[1];
            openTabs.add(rt);
            selectBrowserTab(openTabs.size() - 1);
            rt.session.loadUri(last[1]);
        });

        newBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            ensurePortalServerAndRuntime();
            String homeUrl = portalServer != null ? portalServer.getStartHubUrl() : "https://www.google.com";
            BrowserTab newTab = createBrowserTab(false, privateLinksMode, true);
            newTab.url = homeUrl;
            newTab.title = Strings.t(isArabic, "تبويب جديد", "New Tab");
            openTabs.add(newTab);
            selectBrowserTab(openTabs.size() - 1);
            newTab.session.loadUri(homeUrl);
        });
        closeAllBtn.setOnClickListener(v -> {
            closeAllSiteTabs();
            if (holder[0] != null) holder[0].dismiss();
        });

        for (int i = 0; i < openTabs.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = dp(10);
            row.setLayoutParams(rLp);

            for (int c = 0; c < 2; c++) {
                final int idx = i + c;
                if (idx >= openTabs.size()) {
                    View spacer = new View(this);
                    row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
                    continue;
                }
                BrowserTab t = openTabs.get(idx);
                boolean active = (idx == activeTabIndex);
                LinearLayout card = UiKit.makeCard(this, true);
                card.setMinimumHeight(dp(165));
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (c == 0) cLp.setMarginEnd(dp(8));
                card.setLayoutParams(cLp);

                LinearLayout top = new LinearLayout(this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);

                String host = extractHostLower(t.url);
                TextView hostTv = new TextView(this);
                hostTv.setText((active ? "● " : "") + (host.isEmpty() ? "MSFVENOME" : host));
                hostTv.setTextColor(active ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE);
                hostTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                hostTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                hostTv.setSingleLine(true);
                hostTv.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                top.addView(hostTv);

                if (idx > 0) {
                    TextView xBtn = UiKit.makePill(this, "✕", UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 10f, 8);
                    xBtn.setPadding(dp(7), dp(2), dp(7), dp(2));
                    xBtn.setOnClickListener(v -> {
                        closeBrowserTab(idx);
                        if (holder[0] != null) holder[0].dismiss();
                        if (!openTabs.isEmpty()) showTabSwitcherModal();
                    });
                    top.addView(xBtn);
                }
                card.addView(top);

                TextView titleTv = new TextView(this);
                String tabLabel = (t.title != null && !t.title.isEmpty())
                        ? t.title
                        : (t.isPortal ? Strings.t(isArabic, "الرئيسية / البوابة", "Home / Portal") : Strings.t(isArabic, "تبويب", "Tab"));
                titleTv.setText(tabLabel);
                titleTv.setTextColor(UiKit.TEXT_MAIN);
                titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                titleTv.setMaxLines(2);
                titleTv.setPadding(0, dp(6), 0, dp(6));
                card.addView(titleTv);

                LinearLayout previewBox = new LinearLayout(this);
                previewBox.setOrientation(LinearLayout.VERTICAL);
                GradientDrawable pBg = new GradientDrawable();
                pBg.setColor(UiKit.BG_CANVAS);
                pBg.setCornerRadius(dp(10));
                pBg.setStroke(dp(1), active ? UiKit.ACCENT_GREEN : UiKit.BORDER);
                previewBox.setBackground(pBg);
                previewBox.setPadding(dp(8), dp(8), dp(8), dp(8));
                previewBox.setMinimumHeight(dp(78));

                TextView prevTv = new TextView(this);
                String innerTxt = (t.previewText != null && !t.previewText.isEmpty())
                        ? t.previewText
                        : (t.url != null && !t.url.isEmpty() ? t.url : "about:blank");
                prevTv.setText(innerTxt);
                prevTv.setTextColor(UiKit.TEXT_SUB);
                prevTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                prevTv.setMaxLines(4);
                previewBox.addView(prevTv);
                card.addView(previewBox);

                card.setOnClickListener(v -> {
                    selectBrowserTab(idx);
                    if (holder[0] != null) holder[0].dismiss();
                });
                row.addView(card);
            }
            body.addView(row);
        }

        holder[0] = UiKit.showStyledModal(
                this,
                Strings.t(isArabic, "التبويبات المفتوحة (" + openTabs.size() + ")", "Open Browser Tabs (" + openTabs.size() + ")"),
                Strings.t(isArabic, "التبديل السريع بدون استهلاك مساحة الشاشة", "Quick tab switching without sacrificing viewport space"),
                body,
                Strings.t(isArabic, "إغلاق", "Close")
        );
    }

    private void updatePortalStatusPills() {
        boolean rawMode = PortalPrivacyShield.isRawBrowsingEnabled(this);
        boolean cfOn = !rawMode && PortalPrivacyShield.isCfBypassEnabled(this);
        if (btnPortalShield != null) {
            int shieldColor = rawMode ? UiKit.ACCENT_DANGER : (cfOn ? UiKit.ACCENT_ORANGE : UiKit.ACCENT_GREEN);
            int bgFill = rawMode ? Color.parseColor("#2A1215") : (cfOn ? Color.parseColor("#261D0D") : Color.parseColor("#112622"));
            btnPortalShield.setColorFilter(shieldColor);
            btnPortalShield.setBackground(UiKit.rippleRound(this, bgFill, shieldColor, 999));
        }
        if (tabCountPill != null) {
            tabCountPill.setText(String.valueOf(Math.max(1, openTabs.size())));
        }
        if (shieldQuickPill != null) {
            if (rawMode) {
                shieldQuickPill.setText(Strings.t(isArabic, "التحكم (Raw)", "Hub (RAW)"));
                shieldQuickPill.setBackground(UiKit.rippleRound(this, UiKit.BG_CARD, UiKit.ACCENT_DANGER, 999));
                shieldQuickPill.setTextColor(UiKit.ACCENT_DANGER);
            } else {
                long cnt = FilterListManager.get(this).getTotalBlockedCount();
                int rules = FilterListManager.get(this).getActiveDomainCount();
                shieldQuickPill.setText(cnt > 0
                        ? Strings.t(isArabic, "الأدوات (" + cnt + ")", "Hub (" + cnt + ")")
                        : Strings.t(isArabic, "الأدوات (" + (rules / 1000) + "k)", "Hub (" + (rules / 1000) + "k)"));
                shieldQuickPill.setBackground(UiKit.rippleRound(this, UiKit.BG_CARD, UiKit.ACCENT_BLUE, 999));
                shieldQuickPill.setTextColor(UiKit.TEXT_MAIN);
            }
        }
        if (modeQuickPill != null) {
            boolean ghost = PrivacySecuritySuite.isGhostMode(this);
            modeQuickPill.setText(ghost ? "Ghost" : "Daily");
            int border = ghost ? UiKit.ACCENT_PURPLE : UiKit.ACCENT_BLUE;
            modeQuickPill.setBackground(UiKit.rippleRound(this, ghost ? Color.parseColor("#1F1E38") : UiKit.BG_CARD, border, 999));
            modeQuickPill.setTextColor(border);
        }
        if (vpnQuickPill != null) {
            boolean vpnOn = VpnControlDialog.isAnyVpnTunnelActive(this);
            vpnQuickPill.setText(vpnOn ? "VPN ON" : "VPN OFF");
            vpnQuickPill.setBackground(UiKit.rippleRound(
                    this,
                    vpnOn ? Color.parseColor("#132A29") : UiKit.BG_CARD,
                    vpnOn ? UiKit.ACCENT_GREEN : Color.parseColor("#7F1D1D"),
                    999));
            vpnQuickPill.setTextColor(vpnOn ? UiKit.ACCENT_GREEN : Color.parseColor("#FCA5A5"));
        }
        if (dohQuickPill != null) {
            String doh = PortalPrivacyShield.getDohMode(this);
            boolean dohActive = !rawMode && !"off".equals(doh);
            String label = "DoH: OFF";
            if (dohActive) {
                if ("mullvad_adblock".equals(doh)) label = "DoH: Mullvad";
                else if ("adguard".equals(doh)) label = "DoH: AdGuard";
                else if ("quad9".equals(doh)) label = "DoH: Quad9";
                else label = "DoH: CF";
            }
            dohQuickPill.setText(label);
            dohQuickPill.setBackground(UiKit.rippleRound(
                    this, UiKit.BG_CARD, dohActive ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB, 8));
            dohQuickPill.setTextColor(dohActive ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB);
        }
        if (cfQuickPill != null) {
            cfQuickPill.setText(cfOn ? "CF Fix: ON" : "CF Fix");
            cfQuickPill.setBackground(UiKit.rippleRound(
                    this,
                    cfOn ? Color.parseColor("#132A29") : UiKit.BG_CARD,
                    cfOn ? UiKit.ACCENT_GREEN : UiKit.BORDER,
                    999));
            cfQuickPill.setTextColor(cfOn ? UiKit.ACCENT_GREEN : UiKit.TEXT_MAIN);
        }
        if (rawQuickPill != null) {
            rawQuickPill.setText(rawMode ? "RAW: ALL OFF" : "Raw: OFF");
            rawQuickPill.setBackground(UiKit.rippleRound(
                    this,
                    rawMode ? Color.parseColor("#7F1D1D") : UiKit.BG_CARD,
                    rawMode ? UiKit.ACCENT_DANGER : UiKit.BORDER,
                    8));
            rawQuickPill.setTextColor(rawMode ? Color.WHITE : UiKit.TEXT_SUB);
        }
    }

    private void applyContentBlockingSettings() {
        if (sGeckoRuntime != null) {
            PortalPrivacyShield.applyRuntimeSettings(this, sGeckoRuntime);
        }
        boolean rawMode = PortalPrivacyShield.isRawBrowsingEnabled(this);
        boolean cfBypass = PortalPrivacyShield.isCfBypassEnabled(this);
        for (BrowserTab tab : openTabs) {
            try {
                tab.session.getSettings().setUseTrackingProtection(!rawMode && !cfBypass);
                PortalExtrasHelper.applyUaProfileToSettings(this, tab.session.getSettings());
            } catch (Throwable ignored) {
            }
        }
        updatePortalStatusPills();
    }

    public void openUrlFromWorkshop(String targetUrl) {
        switchSection(2, true);
        openUrlInPortalOrNewTab(targetUrl);
    }

    private void openUrlInPortalOrNewTab(String targetUrl) {
        if (targetUrl == null || targetUrl.trim().isEmpty()) return;
        ensurePortalServerAndRuntime();
        BrowserTab active = getActiveTab();
        if (active != null && !active.isPortal) {
            active.session.loadUri(targetUrl);
        } else {
            BrowserTab newTab = createBrowserTab(false, privateLinksMode, true);
            openTabs.add(newTab);
            selectBrowserTab(openTabs.size() - 1);
            newTab.session.loadUri(targetUrl);
        }
    }

    private void showPortalSettingsDialog() {
        List<DeviceToolsRegistry.BrowserInfo> browsers = DeviceToolsRegistry.findInstalledBrowsers(this);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        final AlertDialog[] holder = new AlertDialog[1];

        TextView modeHeader = new TextView(this);
        modeHeader.setText(Strings.t(isArabic,
                "أين يُفتح الملف الأساسي والروابط؟",
                "Where should the first file & links open?"));
        modeHeader.setTextColor(UiKit.TEXT_SUB);
        modeHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        modeHeader.setPadding(0, 0, 0, dp(8));
        body.addView(modeHeader);

        // Built-in Firefox Engine
        LinearLayout builtinRow = UiKit.makeOptionRow(
                this,
                Strings.t(isArabic, "المحرك المدمج (Firefox GeckoView — الافتراضي)", "Built-in Firefox Engine (Default)"),
                Strings.t(isArabic, "يفتح الملف والروابط داخل تبويبات Firefox المدمجة", "Runs HTML files & websites inside built-in Firefox tabs"),
                !openExternalBrowser,
                UiKit.ACCENT_FIREFOX
        );
        builtinRow.setOnClickListener(v -> {
            openExternalBrowser = false;
            prefs.edit().putBoolean(KEY_OPEN_EXTERNAL, false).apply();
            updateBrowserChrome();
            if (holder[0] != null) holder[0].dismiss();
            Toast.makeText(this, Strings.t(isArabic,
                    "الآن يفتح داخل محرك Firefox المدمج",
                    "Now opens in built-in Firefox"), Toast.LENGTH_SHORT).show();
        });
        body.addView(builtinRow);

        // Ask Every Time / System Chooser
        boolean isChooserSelected = openExternalBrowser && (externalBrowserPkg == null || externalBrowserPkg.isEmpty());
        LinearLayout askRow = UiKit.makeOptionRow(
                this,
                Strings.t(isArabic, "متصفحات الهاتف (اسألني عند الفتح)", "Phone Browsers (Ask every time)"),
                Strings.t(isArabic, "يعرض قائمة متصفحات هاتفك لتختار منها", "Opens Android browser chooser"),
                isChooserSelected,
                UiKit.ACCENT_BLUE
        );
        askRow.setOnClickListener(v -> {
            openExternalBrowser = true;
            externalBrowserPkg = "";
            prefs.edit().putBoolean(KEY_OPEN_EXTERNAL, true).putString(KEY_EXTERNAL_PKG, "").apply();
            updateBrowserChrome();
            if (holder[0] != null) holder[0].dismiss();
        });
        body.addView(askRow);

        // Installed Browsers on Phone
        if (!browsers.isEmpty()) {
            TextView brTitle = new TextView(this);
            brTitle.setText(Strings.t(isArabic, "أو اختر متصفحاً محدداً من هاتفك:", "Or pick a specific browser on your phone:"));
            brTitle.setTextColor(UiKit.TEXT_SUB);
            brTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            brTitle.setPadding(0, dp(6), 0, dp(6));
            body.addView(brTitle);

            for (DeviceToolsRegistry.BrowserInfo b : browsers) {
                boolean selected = openExternalBrowser && b.packageName.equals(externalBrowserPkg);
                LinearLayout brow = UiKit.makeOptionRow(
                        this,
                        "" + b.label,
                        b.packageName,
                        selected,
                        UiKit.ACCENT_BLUE
                );
                brow.setOnClickListener(v -> {
                    openExternalBrowser = true;
                    externalBrowserPkg = b.packageName;
                    prefs.edit().putBoolean(KEY_OPEN_EXTERNAL, true)
                            .putString(KEY_EXTERNAL_PKG, b.packageName).apply();
                    updateBrowserChrome();
                    if (holder[0] != null) holder[0].dismiss();
                    Toast.makeText(this,
                            Strings.t(isArabic, "تم التعيين: ", "Selected: ") + b.label,
                            Toast.LENGTH_SHORT).show();
                });
                body.addView(brow);
            }
        }

        // Desktop vs Mobile User-Agent Toggle
        LinearLayout uaRow = UiKit.makeOptionRow(
                this,
                Strings.t(isArabic,
                        desktopUserAgent ? "هوية المتصفح: وضع الكمبيوتر (Desktop)" : "هوية المتصفح: وضع الهاتف (Mobile)",
                        desktopUserAgent ? "Browser Identity: Desktop Site" : "Browser Identity: Mobile Site"),
                Strings.t(isArabic, "اضغط للتبديل بين عرض المواقع ككمبيوتر أو هاتف", "Tap to switch Desktop vs Mobile User-Agent"),
                desktopUserAgent,
                UiKit.ACCENT_BLUE
        );
        uaRow.setOnClickListener(v -> {
            desktopUserAgent = !desktopUserAgent;
            prefs.edit().putBoolean(KEY_DESKTOP_UA, desktopUserAgent).apply();
            int mode = desktopUserAgent
                    ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                    : GeckoSessionSettings.USER_AGENT_MODE_MOBILE;
            for (BrowserTab tab : openTabs) {
                tab.session.getSettings().setUserAgentMode(mode);
            }
            BrowserTab active = getActiveTab();
            if (active != null) active.session.reload();
            if (holder[0] != null) holder[0].dismiss();
            showPortalSettingsDialog();
        });
        body.addView(uaRow);

        // Strict Ad/Tracker Blocking Toggle
        LinearLayout etpRow = UiKit.makeOptionRow(
                this,
                Strings.t(isArabic,
                        etpStrictMode ? "حظر المتتبعات والإعلانات: صارم (Strict)" : "حظر المتتبعات: قياسي (Standard)",
                        etpStrictMode ? "Tracker & Ad Blocking: Strict" : "Tracker Blocking: Standard"),
                Strings.t(isArabic, "تفعيل أقصى حماية لـ Firefox ضد المتتبعات وروابط التتبع", "Strict GeckoView ETP + query tracking strip"),
                etpStrictMode,
                UiKit.ACCENT_GREEN
        );
        etpRow.setOnClickListener(v -> {
            etpStrictMode = !etpStrictMode;
            prefs.edit().putBoolean(KEY_ETP_STRICT, etpStrictMode).apply();
            applyContentBlockingSettings();
            if (holder[0] != null) holder[0].dismiss();
            showPortalSettingsDialog();
        });
        body.addView(etpRow);

        // Ghost vs Daily Persistent Browsing Toggle
        boolean isGhost = PrivacySecuritySuite.isGhostMode(this);
        LinearLayout privRow = UiKit.makeOptionRow(
                this,
                Strings.t(isArabic,
                        isGhost ? "وضع الشبح (Ghost Mode — يمسح الأثر عند الخروج)" : "الوضع اليومي (Daily — يحفظ تسجيل الدخول)",
                        isGhost ? "Ghost Mode (Default — Wipes on Exit)" : "Daily Persistent Mode (Keeps Logins)"),
                Strings.t(isArabic, "الشبح يمسح الكوكيز والكاش فور الخروج؛ اليومي يحفظ جلساتك مع إبقاء الدروع 55k و DoH", "Ghost wipes on exit; Daily preserves logins with Shield & DoH ON"),
                isGhost,
                UiKit.ACCENT_PURPLE
        );
        privRow.setOnClickListener(v -> {
            boolean nextGhost = !PrivacySecuritySuite.isGhostMode(this);
            PrivacySecuritySuite.setGhostMode(this, nextGhost);
            privateLinksMode = nextGhost;
            prefs.edit().putBoolean(KEY_PRIVATE_LINKS, nextGhost).apply();
            updateBrowserChrome();
            if (holder[0] != null) holder[0].dismiss();
            showPortalSettingsDialog();
        });
        body.addView(privRow);

        // Raw / Unfiltered Browsing Toggle
        boolean rawMode = PortalPrivacyShield.isRawBrowsingEnabled(this);
        LinearLayout rawRow = UiKit.makeOptionRow(
                this,
                Strings.t(isArabic,
                        rawMode ? "وضع التصفح العادي: مفعّل (بدون دروع)" : "إلغاء كل الحماية مؤقتاً (تصفح عادي)",
                        rawMode ? "Unfiltered Raw Mode: ON (All Shields OFF)" : "Disable All Shields (Normal Browsing)"),
                Strings.t(isArabic, "يوقف جميع دروع البصمة والـ DoH وحظر التراكرز لتصفح طبيعي 100%", "Turns off all shields, DoH & fingerprint masking (reversible)"),
                rawMode,
                UiKit.ACCENT_DANGER
        );
        rawRow.setOnClickListener(v -> {
            PortalPrivacyShield.setRawBrowsingEnabled(this, !rawMode);
            applyContentBlockingSettings();
            BrowserTab active = getActiveTab();
            if (active != null) active.session.reload();
            if (holder[0] != null) holder[0].dismiss();
            showPortalSettingsDialog();
        });
        body.addView(rawRow);

        TextView clearBtn = UiKit.makePill(this,
                Strings.t(isArabic, "مسح كاش وكوكيز Firefox المدمج", "Clear Built-in Firefox Data"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, DeviceToolsRegistry.ACCENT_ORANGE, 12.5f, 12);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(4);
        clearBtn.setLayoutParams(clp);
        clearBtn.setOnClickListener(v -> {
            if (sGeckoRuntime != null) {
                sGeckoRuntime.getStorageController().clearData(0L);
                Toast.makeText(this, Strings.t(isArabic, "تم مسح بيانات التصفح", "Browser data cleared"), Toast.LENGTH_SHORT).show();
            }
            if (holder[0] != null) holder[0].dismiss();
        });
        body.addView(clearBtn);

        holder[0] = UiKit.showStyledModal(
                this,
                Strings.t(isArabic, "إعدادات البوابة والمتصفح", "Portal & Browser Settings"),
                getOpenModeSummary(browsers),
                body,
                Strings.t(isArabic, "إغلاق", "Close")
        );
    }

    private String getOpenModeSummary(List<DeviceToolsRegistry.BrowserInfo> browsers) {
        if (!openExternalBrowser) {
            return Strings.t(isArabic,
                    "المشغّل الحالي: محرك Firefox المدمج",
                    "Engine: Built-in Firefox GeckoView");
        }
        if (externalBrowserPkg != null && !externalBrowserPkg.isEmpty()) {
            for (DeviceToolsRegistry.BrowserInfo b : browsers) {
                if (b.packageName.equals(externalBrowserPkg)) {
                    return Strings.t(isArabic, "المشغّل الحالي: " + b.label, "Browser: " + b.label);
                }
            }
        }
        return Strings.t(isArabic, "المشغّل الحالي: متصفح الهاتف (اسألني)", "Browser: Phone Chooser");
    }

    @SuppressWarnings("deprecation")
    private void launchHtmlFilePicker(int reqCode) {
        try {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("*/*");
            pick.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/html", "application/xhtml+xml", "text/plain"});
            startActivityForResult(pick, reqCode);
        } catch (Throwable t) {
            Toast.makeText(this, Strings.t(isArabic, "تعذر فتح منتقي الملفات", "Cannot open file picker"), Toast.LENGTH_SHORT).show();
        }
    }

    private void handleCustomHtmlPicked(Uri uri) {
        try {
            LocalPortalServer.CustomHtmlEntry entry = LocalPortalServer.importCustomHtml(this, uri);
            String key = "custom:" + entry.id;
            selectAndLaunchPortalFile(key, openExternalBrowser);
            Toast.makeText(this,
                    Strings.t(isArabic, "تم حفظ وتشغيل: ", "Saved & launched: ") + entry.name,
                    Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this,
                    Strings.t(isArabic, "فشل استيراد الملف: ", "Failed to import file: ") + t.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void handlePrimaryOverridePicked(Uri uri) {
        try {
            LocalPortalServer.PrimaryFileInfo info = LocalPortalServer.setPrimaryOverride(this, uri);
            selectAndLaunchPortalFile("primary", openExternalBrowser);
            Toast.makeText(this,
                    Strings.t(isArabic, "تم تغيير الملف الأساسي إلى: ", "Primary file updated to: ") + info.name,
                    Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this,
                    Strings.t(isArabic, "تعذر تغيير الملف الأساسي: ", "Failed to update primary file: ") + t.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    // --- Multi-tab GeckoView Implementation ---

    private boolean isLocalLoopbackUrl(String uri) {
        return uri != null && (uri.startsWith("http://127.0.0.1:") || uri.startsWith("http://localhost:"));
    }

    private String describeWebRequestError(int cat, int code) {
        switch (code) {
            case WebRequestError.ERROR_UNKNOWN_HOST: return "DNS_UNKNOWN_HOST";
            case WebRequestError.ERROR_CONNECTION_REFUSED: return "CONNECTION_REFUSED";
            case WebRequestError.ERROR_NET_TIMEOUT: return "NET_TIMEOUT";
            case WebRequestError.ERROR_NET_RESET: return "NET_RESET";
            case WebRequestError.ERROR_NET_INTERRUPT: return "NET_INTERRUPT";
            case WebRequestError.ERROR_OFFLINE: return "OFFLINE";
            case WebRequestError.ERROR_PROXY_CONNECTION_REFUSED: return "PROXY_REFUSED";
            case WebRequestError.ERROR_UNKNOWN_PROXY_HOST: return "PROXY_HOST";
            case WebRequestError.ERROR_REDIRECT_LOOP: return "REDIRECT_LOOP";
            case WebRequestError.ERROR_HTTPS_ONLY: return "HTTPS_ONLY";
            default: break;
        }
        switch (cat) {
            case WebRequestError.ERROR_CATEGORY_PROXY: return "PROXY_ERROR";
            case WebRequestError.ERROR_CATEGORY_SECURITY: return "TLS_SECURITY";
            case WebRequestError.ERROR_CATEGORY_NETWORK: return "NETWORK_ERROR";
            case WebRequestError.ERROR_CATEGORY_CONTENT: return "CONTENT_ERROR";
            case WebRequestError.ERROR_CATEGORY_URI: return "URI_ERROR";
            default: return "ERR_" + cat + "_" + code;
        }
    }

    private String escapeHtmlBasic(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private String buildLoadErrorHtml(String failedUri, int cat, int code, String errLabel) {
        boolean proxyOn = PortalPrivacyShield.isProxyEnabled(this);
        String dohMode = PortalPrivacyShield.getDohMode(this);
        boolean strictDoh = NetworkLeakAuditorDialog.isStrictDohOnly(this);
        boolean rawMode = PortalPrivacyShield.isRawBrowsingEnabled(this);
        boolean cfBypass = PortalPrivacyShield.isCfBypassEnabled(this);
        boolean vpnOn = LocalDnsVpnService.isRunning;

        String modeLabel = rawMode ? "Raw" : (cfBypass ? "CF Bypass" : "Strict");
        String encUrl = Uri.encode(failedUri);
        String safeUrl = escapeHtmlBasic(failedUri);
        String title = isArabic ? "تعذر تحميل الموقع" : "Failed to Load Page";
        String sub = isArabic
                ? "تم رصد خطأ أثناء الاتصال. يمكنك رؤية السبب الدقيق وإصلاح الإعدادات بنقرة واحدة:"
                : "Connection failed. Inspect the exact error and apply a 1-tap fix below:";
        String retryTxt = isArabic ? "إعادة المحاولة" : "Retry";
        String fixNetTxt = isArabic ? "تعطيل البروكسي وDoH + إعادة المحاولة" : "Disable Proxy & DoH + Retry";
        String rawTxt = isArabic ? "تفعيل الوضع الخام (Raw) + إعادة المحاولة" : "Enable Raw Mode + Retry";
        String extTxt = isArabic ? "فتح في متصفح الهاتف" : "Open in External Browser";

        return "<!DOCTYPE html><html dir=\"" + (isArabic ? "rtl" : "ltr") + "\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{margin:0;padding:24px;background:#0f1219;color:#eef2ff;font-family:system-ui,sans-serif;line-height:1.5}"
                + ".card{max-width:520px;margin:20px auto;background:#171c28;border:1px solid #2b344a;border-radius:16px;padding:20px}"
                + "h2{margin:0 0 8px;color:#ff6b7a;font-size:20px}p{margin:0 0 12px;color:#9aa7c2;font-size:14px}"
                + ".url{background:#0b0e14;border:1px solid #262f44;border-radius:10px;padding:10px;font-family:monospace;font-size:12px;word-break:break-all;color:#cbd5e1;margin-bottom:12px}"
                + ".diag{background:#121722;border:1px solid #253047;border-radius:10px;padding:10px;font-size:12px;color:#cbd5e1;margin-bottom:16px}"
                + ".btn{display:block;text-align:center;text-decoration:none;padding:12px 14px;border-radius:12px;font-weight:600;font-size:14px;margin-bottom:8px}"
                + ".primary{background:#3b82f6;color:#fff}.warn{background:#f59e0b;color:#111827}.raw{background:#10b981;color:#052e16}.sec{background:#232a3b;color:#e2e8f0;border:1px solid #334155}"
                + "</style></head><body><div class=\"card\">"
                + "<h2>" + title + "</h2>"
                + "<p>" + sub + "</p>"
                + "<div class=\"url\">" + safeUrl + "</div>"
                + "<div class=\"diag\">"
                + "<b>Error:</b> " + escapeHtmlBasic(errLabel) + " (cat=" + cat + ", code=" + code + ")<br>"
                + "<b>Mode:</b> " + modeLabel + " | <b>Proxy:</b> " + (proxyOn ? PortalPrivacyShield.getProxySummary(this) : "OFF") + "<br>"
                + "<b>DoH:</b> " + escapeHtmlBasic(dohMode) + (strictDoh ? " (STRICT)" : "") + " | <b>DNS VPN:</b> " + (vpnOn ? "ON" : "OFF")
                + "</div>"
                + "<a class=\"btn primary\" href=\"" + safeUrl + "\">" + retryTxt + "</a>"
                + "<a class=\"btn warn\" href=\"msf://recover?action=net&url=" + encUrl + "\">" + fixNetTxt + "</a>"
                + "<a class=\"btn raw\" href=\"msf://recover?action=raw&url=" + encUrl + "\">" + rawTxt + "</a>"
                + "<a class=\"btn sec\" href=\"msf://recover?action=ext&url=" + encUrl + "\">" + extTxt + "</a>"
                + "</div></body></html>";
    }

    private void handlePortalLoadRecovery(GeckoSession session, String recoverUri) {
        try {
            Uri u = Uri.parse(recoverUri);
            String action = u.getQueryParameter("action");
            String target = u.getQueryParameter("url");
            if (target == null || target.isEmpty()) return;
            if ("ext".equals(action)) {
                runOnUiThread(() -> openUrlInExternalBrowser(target));
                return;
            }
            if ("net".equals(action)) {
                PortalPrivacyShield.resetNetworkOverrides(this);
                NetworkLeakAuditorDialog.setStrictDohOnly(this, false);
            } else if ("raw".equals(action)) {
                PortalPrivacyShield.resetNetworkOverrides(this);
                NetworkLeakAuditorDialog.setStrictDohOnly(this, false);
                PortalPrivacyShield.setRawBrowsingEnabled(this, true);
            }
            runOnUiThread(() -> {
                applyContentBlockingSettings();
                if (session != null && session.isOpen()) {
                    session.loadUri(target);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private BrowserTab createBrowserTab(boolean isPortal, boolean isPrivate, boolean openNow) {
        return createBrowserTab(isPortal, isPrivate, openNow, null);
    }

    private BrowserTab createBrowserTab(boolean isPortal, boolean isPrivate, boolean openNow, String explicitContextId) {
        boolean rawMode = PortalPrivacyShield.isRawBrowsingEnabled(this);
        boolean cfBypass = PortalPrivacyShield.isCfBypassEnabled(this);
        GeckoSessionSettings.Builder sb = new GeckoSessionSettings.Builder()
                .usePrivateMode(isPrivate)
                .useTrackingProtection(!rawMode && !cfBypass)
                .suspendMediaWhenInactive(true)
                .userAgentMode(desktopUserAgent
                        ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                        : GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
        if (explicitContextId != null && !explicitContextId.isEmpty()) {
            sb.contextId(explicitContextId);
        } else {
            String activeProf = PortalExtrasHelper.getActiveContainerId(this);
            if (!"default".equals(activeProf)) {
                sb.contextId("msf_profile_" + activeProf);
            } else if (!isPortal && !cfBypass && !rawMode && PrivacySecuritySuite.isIsolatedContainersEnabled(this)) {
                sb.contextId("msf_tab_" + (++containerCounter));
            }
        }
        GeckoSessionSettings settings = sb.build();
        PortalExtrasHelper.applyUaProfileToSettings(this, settings);

        GeckoSession session = new GeckoSession(settings);
        BrowserTab tab = new BrowserTab(session, isPortal, isPrivate);

        session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public void onLocationChange(GeckoSession s, String url,
                                         List<GeckoSession.PermissionDelegate.ContentPermission> perms,
                                         Boolean hasUserGesture) {
                tab.url = url != null ? url : "";
                tab.previewText = tab.url;
                recordBrowserHistory(tab.title, tab.url);
                checkHomographPhishingAlert(tab.url);
                runOnUiThread(() -> {
                    if (tab == getActiveTab() && tab.session.isOpen() && geckoView.getSession() != tab.session) {
                        geckoView.setSession(tab.session);
                    }
                    // Auto-expand viewport when browsing external sites by slimming toolbar padding
                    if (portalToolbar != null) {
                        boolean isExternalSite = tab.url.startsWith("http") && !isLocalLoopbackUrl(tab.url);
                        portalToolbar.setPadding(dp(isExternalSite ? 4 : 6), dp(isExternalSite ? 3 : 5),
                                dp(isExternalSite ? 4 : 6), dp(isExternalSite ? 3 : 5));
                    }
                    updateBrowserChrome();
                });
            }

            @Override
            public void onCanGoBack(GeckoSession s, boolean value) {
                tab.canGoBack = value;
                if (tab == getActiveTab()) {
                    runOnUiThread(() -> updateBrowserChrome());
                }
            }

            @Override
            public void onCanGoForward(GeckoSession s, boolean value) {
                tab.canGoForward = value;
                if (tab == getActiveTab()) {
                    runOnUiThread(() -> updateBrowserChrome());
                }
            }

            @Override
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s, LoadRequest request) {
                String uri = request != null ? request.uri : null;
                if (uri != null && uri.startsWith("msf://tab/switch")) {
                    try {
                        int idx = Integer.parseInt(Uri.parse(uri).getQueryParameter("i"));
                        runOnUiThread(() -> selectBrowserTab(idx));
                    } catch (Throwable ignored) {}
                    return GeckoResult.fromValue(AllowOrDeny.DENY);
                }
                if (uri != null && uri.startsWith("msf://tab/close")) {
                    try {
                        int idx = Integer.parseInt(Uri.parse(uri).getQueryParameter("i"));
                        runOnUiThread(() -> {
                            closeBrowserTab(idx);
                            if (getActiveTab() != null && portalServer != null) {
                                getActiveTab().session.loadUri(portalServer.getStartHubUrl());
                            }
                        });
                    } catch (Throwable ignored) {}
                    return GeckoResult.fromValue(AllowOrDeny.DENY);
                }
                if (uri != null && uri.startsWith("msf://recover")) {
                    handlePortalLoadRecovery(s, uri);
                    return GeckoResult.fromValue(AllowOrDeny.DENY);
                }
                if (uri != null && (uri.endsWith(".xpi") || uri.contains(".xpi?")) && sGeckoRuntime != null) {
                    runOnUiThread(() -> {
                        Toast.makeText(MainActivity.this,
                                Strings.t(isArabic, "جاري تثبيت إضافة فايرفوكس...", "Installing Firefox add-on (.xpi)..."),
                                Toast.LENGTH_SHORT).show();
                        sGeckoRuntime.getWebExtensionController().install(uri).accept(
                                ext -> runOnUiThread(() -> Toast.makeText(MainActivity.this,
                                        Strings.t(isArabic, "تم تثبيت إضافة فايرفوكس بنجاح", "Firefox add-on installed"),
                                        Toast.LENGTH_LONG).show()),
                                err -> runOnUiThread(() -> Toast.makeText(MainActivity.this,
                                        Strings.t(isArabic, "تعذر تثبيت الإضافة: ", "Install failed: ") + err.getMessage(),
                                        Toast.LENGTH_LONG).show())
                        );
                    });
                    return GeckoResult.fromValue(AllowOrDeny.DENY);
                }
                if (uri != null && uri.startsWith("intent://")) {
                    handleIntentUri(uri);
                    return GeckoResult.fromValue(AllowOrDeny.DENY);
                }
                boolean rawMode = PortalPrivacyShield.isRawBrowsingEnabled(MainActivity.this);
                if (uri != null && (uri.startsWith("http://") || uri.startsWith("https://"))
                        && !isLocalLoopbackUrl(uri)) {
                    String cleaned = rawMode ? uri : PrivacySecuritySuite.cleanTrackingParams(MainActivity.this, uri);
                    if (openExternalBrowser && (tab.isPortal || request.target == TARGET_WINDOW_NEW)) {
                        runOnUiThread(() -> openUrlInExternalBrowser(cleaned));
                        return GeckoResult.fromValue(AllowOrDeny.DENY);
                    }
                    if (!rawMode && !cleaned.equals(uri) && request.target != TARGET_WINDOW_NEW) {
                        FilterListManager.get(MainActivity.this).recordBlockedHit(
                                String.valueOf(Uri.parse(uri).getHost()), "QUERY_STRIP");
                        runOnUiThread(() -> {
                            updateBlockedPillBadge();
                            s.loadUri(cleaned);
                        });
                        return GeckoResult.fromValue(AllowOrDeny.DENY);
                    }
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW);
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession s, String uri) {
                boolean rawMode = PortalPrivacyShield.isRawBrowsingEnabled(MainActivity.this);
                String cleanUri = rawMode ? uri : PrivacySecuritySuite.cleanTrackingParams(MainActivity.this, uri);
                if (openExternalBrowser && cleanUri != null && !isLocalLoopbackUrl(cleanUri)
                        && (cleanUri.startsWith("http://") || cleanUri.startsWith("https://"))) {
                    runOnUiThread(() -> openUrlInExternalBrowser(cleanUri));
                    return null;
                }

                // Must return an UNOPENED GeckoSession; GeckoView opens it internally with newSessionId.
                BrowserTab newTab = createBrowserTab(false, privateLinksMode, false);
                newTab.url = cleanUri != null ? cleanUri : "";
                openTabs.add(newTab);
                activeTabIndex = openTabs.size() - 1;

                geckoView.post(() -> {
                    if (newTab.session.isOpen() && getActiveTab() == newTab && geckoView.getSession() != newTab.session) {
                        geckoView.setSession(newTab.session);
                    }
                    updateBrowserChrome();
                });

                return GeckoResult.fromValue(newTab.session);
            }

            @Override
            public GeckoResult<String> onLoadError(GeckoSession s, String uri, WebRequestError error) {
                String safeUri = uri != null ? uri : "";
                int cat = error != null ? error.category : -1;
                int code = error != null ? error.code : -1;
                String errLabel = describeWebRequestError(cat, code);
                runOnUiThread(() -> Toast.makeText(
                        MainActivity.this,
                        Strings.t(isArabic, "تعذر تحميل الصفحة (" + errLabel + "): ", "Failed to load (" + errLabel + "): ") + safeUri,
                        Toast.LENGTH_SHORT
                ).show());
                String html = buildLoadErrorHtml(safeUri, cat, code, errLabel);
                return GeckoResult.fromValue("data:text/html;charset=utf-8," + Uri.encode(html));
            }
        });

        session.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override
            public void onPageStart(GeckoSession s, String url) {
                tab.loading = true;
                tab.progress = 15;
                if (tab == getActiveTab()) {
                    runOnUiThread(() -> {
                        if (tab.session.isOpen() && geckoView.getSession() != tab.session) {
                            geckoView.setSession(tab.session);
                        }
                        updateProgressFromTab(tab);
                    });
                }
                if (url != null && !url.startsWith("javascript:")) {
                    runOnUiThread(() -> PortalPrivacyShield.injectSpoofScript(MainActivity.this, s));
                }
            }

            @Override
            public void onProgressChange(GeckoSession s, int progress) {
                tab.progress = progress;
                tab.loading = progress < 100;
                if (tab == getActiveTab()) {
                    long now = android.os.SystemClock.uptimeMillis();
                    if (progress == 0 || progress == 100 || (now - lastProgressUiMs >= 180L)) {
                        lastProgressUiMs = now;
                        runOnUiThread(() -> updateProgressFromTab(tab));
                    }
                }
            }

            @Override
            public void onPageStop(GeckoSession s, boolean success) {
                tab.loading = false;
                tab.progress = 100;
                if (tab == getActiveTab()) {
                    runOnUiThread(() -> updateProgressFromTab(tab));
                }
                if (success) {
                    runOnUiThread(() -> {
                        PortalPrivacyShield.injectSpoofScript(MainActivity.this, s);
                        PortalExtrasHelper.applyMatchingScripts(MainActivity.this, s, tab.url);
                        if (portalDarkPageMode) {
                            PortalExtrasHelper.injectDarkReaderCss(s);
                        }
                    });
                }
            }
        });

        session.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override
            public void onTitleChange(GeckoSession s, String title) {
                if (title != null && !title.trim().isEmpty()) {
                    tab.title = title.trim();
                    runOnUiThread(() -> rebuildTabsStrip());
                }
            }

            @Override
            public void onCrash(GeckoSession s) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                        Strings.t(isArabic, "توقف التبويب مؤقتاً، أعد التحميل ", "Tab stopped, tap Reload "),
                        Toast.LENGTH_SHORT).show());
            }

            @Override
            public void onKill(GeckoSession s) {
                runOnUiThread(() -> {
                    if (!s.isOpen() && sGeckoRuntime != null) {
                        s.open(sGeckoRuntime);
                        if (!tab.url.isEmpty()) s.loadUri(tab.url);
                    }
                });
            }

            @Override
            public void onCloseRequest(GeckoSession s) {
                runOnUiThread(() -> {
                    int idx = openTabs.indexOf(tab);
                    if (idx > 0) {
                        closeBrowserTab(idx);
                    }
                });
            }

            @Override
            public void onFullScreen(GeckoSession s, boolean fullScreen) {
                runOnUiThread(() -> togglePortalFocusMode(fullScreen));
            }

            @Override
            public void onExternalResponse(GeckoSession s, WebResponse response) {
                if (response != null && response.uri != null) {
                    String ct = response.headers != null ? response.headers.get("content-type") : null;
                    runOnUiThread(() -> PortalExtrasHelper.enqueueDownload(MainActivity.this, response.uri, ct, isArabic));
                }
            }
        });

        session.setPromptDelegate(new GeckoSession.PromptDelegate() {
            @Override
            public GeckoResult<PromptResponse> onAlertPrompt(GeckoSession s, AlertPrompt prompt) {
                GeckoResult<PromptResponse> res = new GeckoResult<>();
                runOnUiThread(() -> new AlertDialog.Builder(MainActivity.this)
                        .setTitle(prompt.title != null && !prompt.title.isEmpty() ? prompt.title : "Firefox")
                        .setMessage(prompt.message != null ? prompt.message : "")
                        .setPositiveButton(android.R.string.ok, (d, w) -> res.complete(prompt.dismiss()))
                        .setOnCancelListener(d -> res.complete(prompt.dismiss()))
                        .show());
                return res;
            }

            @Override
            public GeckoResult<PromptResponse> onButtonPrompt(GeckoSession s, ButtonPrompt prompt) {
                GeckoResult<PromptResponse> res = new GeckoResult<>();
                runOnUiThread(() -> new AlertDialog.Builder(MainActivity.this)
                        .setTitle(prompt.title != null && !prompt.title.isEmpty()
                                ? prompt.title
                                : Strings.t(isArabic, "تأكيد", "Confirm"))
                        .setMessage(prompt.message != null ? prompt.message : "")
                        .setPositiveButton(Strings.t(isArabic, "نعم", "OK"),
                                (d, w) -> res.complete(prompt.confirm(ButtonPrompt.Type.POSITIVE)))
                        .setNegativeButton(Strings.t(isArabic, "إلغاء", "Cancel"),
                                (d, w) -> res.complete(prompt.confirm(ButtonPrompt.Type.NEGATIVE)))
                        .setOnCancelListener(d -> res.complete(prompt.dismiss()))
                        .show());
                return res;
            }

            @Override
            public GeckoResult<PromptResponse> onTextPrompt(GeckoSession s, TextPrompt prompt) {
                GeckoResult<PromptResponse> res = new GeckoResult<>();
                runOnUiThread(() -> {
                    EditText input = new EditText(MainActivity.this);
                    input.setText(prompt.defaultValue != null ? prompt.defaultValue : "");
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle(prompt.title != null ? prompt.title : "")
                            .setMessage(prompt.message != null ? prompt.message : "")
                            .setView(input)
                            .setPositiveButton(android.R.string.ok,
                                    (d, w) -> res.complete(prompt.confirm(input.getText().toString())))
                            .setNegativeButton(android.R.string.cancel,
                                    (d, w) -> res.complete(prompt.dismiss()))
                            .setOnCancelListener(d -> res.complete(prompt.dismiss()))
                            .show();
                });
                return res;
            }

            @Override
            public GeckoResult<PromptResponse> onWebAuthnRelatedOriginPrompt(
                    GeckoSession s, WebAuthnRelatedOriginPrompt prompt) {
                GeckoResult<PromptResponse> res = new GeckoResult<>();
                runOnUiThread(() -> new AlertDialog.Builder(MainActivity.this)
                        .setTitle(Strings.t(isArabic, "طلب مفتاح المرور (Passkey)", "Passkey Sign-In Request"))
                        .setMessage(Strings.t(isArabic,
                                "السماح للموقع " + prompt.origin + " باستخدام مفتاح مرور " + prompt.rpId + "؟",
                                "Allow " + prompt.origin + " to use passkey for " + prompt.rpId + "?"))
                        .setPositiveButton(Strings.t(isArabic, "سماح", "Allow"),
                                (d, w) -> res.complete(prompt.confirm(org.mozilla.geckoview.AllowOrDeny.ALLOW)))
                        .setNegativeButton(Strings.t(isArabic, "رفض", "Deny"),
                                (d, w) -> res.complete(prompt.confirm(org.mozilla.geckoview.AllowOrDeny.DENY)))
                        .setOnCancelListener(d -> res.complete(prompt.dismiss()))
                        .show());
                return res;
            }

            @SuppressWarnings("deprecation")
            @Override
            public GeckoResult<PromptResponse> onFilePrompt(GeckoSession s, FilePrompt prompt) {
                GeckoResult<PromptResponse> res = new GeckoResult<>();
                pendingFileResult = res;
                pendingFilePrompt = prompt;
                runOnUiThread(() -> {
                    try {
                        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                        pick.addCategory(Intent.CATEGORY_OPENABLE);
                        pick.setType(prompt.mimeTypes != null && prompt.mimeTypes.length > 0
                                ? prompt.mimeTypes[0] : "*/*");
                        startActivityForResult(Intent.createChooser(pick,
                                Strings.t(isArabic, "اختر ملفاً", "Choose file")), REQ_FILE_PICK);
                    } catch (Throwable t) {
                        pendingFileResult = null;
                        pendingFilePrompt = null;
                        res.complete(prompt.dismiss());
                    }
                });
                return res;
            }
        });

        session.setPermissionDelegate(new GeckoSession.PermissionDelegate() {
            @Override
            public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s, ContentPermission perm) {
                if (perm == null) return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                String host = extractHostLower(perm.uri);
                String key = perm.permission == PERMISSION_GEOLOCATION ? "location"
                        : (perm.permission == PERMISSION_DESKTOP_NOTIFICATION ? "notifications" : "clipboard");
                if ("location".equals(key) && !"real".equals(PortalPrivacyShield.getGeoMode(MainActivity.this))) {
                    return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                }
                if (perm.permission == PERMISSION_LOCAL_DEVICE_ACCESS
                        || perm.permission == PERMISSION_LOCAL_NETWORK_ACCESS
                        || perm.permission == PERMISSION_MEDIA_KEY_SYSTEM_ACCESS) {
                    return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                }
                String saved = BrowserFeatureSuite.getSitePermission(MainActivity.this, host, key);
                if ("allow".equals(saved)) return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW);
                if ("block".equals(saved)) return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                GeckoResult<Integer> res = new GeckoResult<>();
                runOnUiThread(() -> new AlertDialog.Builder(MainActivity.this)
                        .setTitle(Strings.t(isArabic, "طلب إذن من الموقع", "Site Permission Request"))
                        .setMessage((host.isEmpty() ? perm.uri : host) + " → " + key)
                        .setPositiveButton(Strings.t(isArabic, "سماح", "Allow"), (d, w) -> {
                            BrowserFeatureSuite.setSitePermission(MainActivity.this, host, key, "allow");
                            res.complete(ContentPermission.VALUE_ALLOW);
                        })
                        .setNegativeButton(Strings.t(isArabic, "حظر", "Block"), (d, w) -> {
                            BrowserFeatureSuite.setSitePermission(MainActivity.this, host, key, "block");
                            res.complete(ContentPermission.VALUE_DENY);
                        })
                        .setOnCancelListener(d -> res.complete(ContentPermission.VALUE_DENY))
                        .show());
                return res;
            }

            @Override
            public void onMediaPermissionRequest(GeckoSession s, String uri,
                                                 MediaSource[] video, MediaSource[] audio, MediaCallback callback) {
                if (PortalPrivacyShield.isWebRtcBlocked(MainActivity.this)) {
                    callback.reject();
                    return;
                }
                String host = extractHostLower(uri);
                String key = (video != null && video.length > 0) ? "camera" : "microphone";
                String saved = BrowserFeatureSuite.getSitePermission(MainActivity.this, host, key);
                if ("block".equals(saved)) {
                    callback.reject();
                    return;
                }
                if ("allow".equals(saved)) {
                    callback.grant(video != null && video.length > 0 ? video[0] : null,
                            audio != null && audio.length > 0 ? audio[0] : null);
                    return;
                }
                runOnUiThread(() -> new AlertDialog.Builder(MainActivity.this)
                        .setTitle(Strings.t(isArabic, "طلب الكاميرا / المايك", "Camera / Mic Request"))
                        .setMessage((host.isEmpty() ? uri : host))
                        .setPositiveButton(Strings.t(isArabic, "سماح", "Allow"), (d, w) -> {
                            BrowserFeatureSuite.setSitePermission(MainActivity.this, host, key, "allow");
                            callback.grant(video != null && video.length > 0 ? video[0] : null,
                                    audio != null && audio.length > 0 ? audio[0] : null);
                        })
                        .setNegativeButton(Strings.t(isArabic, "رفض", "Deny"), (d, w) -> {
                            BrowserFeatureSuite.setSitePermission(MainActivity.this, host, key, "block");
                            callback.reject();
                        })
                        .setOnCancelListener(d -> callback.reject())
                        .show());
            }
        });

        if (openNow && sGeckoRuntime != null && !session.isOpen()) {
            session.open(sGeckoRuntime);
        }
        return tab;
    }

    private void openUrlInExternalBrowser(String uri) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (externalBrowserPkg != null && !externalBrowserPkg.isEmpty()) {
                intent.setPackage(externalBrowserPkg);
                try {
                    startActivity(intent);
                    return;
                } catch (Throwable ignored) {
                    intent.setPackage(null);
                }
            }
            startActivity(Intent.createChooser(intent,
                    Strings.t(isArabic, "اختر المتصفح", "Choose Browser")));
        } catch (Throwable t) {
            Toast.makeText(this,
                    Strings.t(isArabic, "تعذر فتح الرابط في متصفح خارجي", "Cannot open in external browser"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private BrowserTab getActiveTab() {
        if (activeTabIndex >= 0 && activeTabIndex < openTabs.size()) {
            return openTabs.get(activeTabIndex);
        }
        return null;
    }

    private void selectBrowserTab(int index) {
        if (index < 0 || index >= openTabs.size()) return;
        for (int i = 0; i < openTabs.size(); i++) {
            BrowserTab t = openTabs.get(i);
            try {
                t.sleeping = (i != index);
                t.session.setActive(i == index);
            } catch (Throwable ignored) {}
        }
        BrowserTab target = openTabs.get(index);
        if (target.session.isOpen() && geckoView.getSession() != target.session) {
            geckoView.setSession(target.session);
        }
        activeTabIndex = index;
        updateBrowserChrome();
    }

    private void closeBrowserTab(int index) {
        if (index <= 0 || index >= openTabs.size()) return;
        BrowserTab removing = openTabs.get(index);
        boolean wasActive = (index == activeTabIndex);

        if (removing.url != null && removing.url.startsWith("http") && !isLocalLoopbackUrl(removing.url)) {
            closedTabsHistory.add(0, new String[]{
                    removing.title != null ? removing.title : removing.url,
                    removing.url,
                    removing.isPrivate ? "1" : "0"
            });
            if (closedTabsHistory.size() > 20) closedTabsHistory.remove(closedTabsHistory.size() - 1);
        }
        wipeForgetHostDataIfNeeded(removing.url);

        if (wasActive) {
            geckoView.releaseSession();
        }
        removing.session.close();
        openTabs.remove(index);

        if (activeTabIndex >= openTabs.size()) {
            activeTabIndex = openTabs.size() - 1;
        } else if (index < activeTabIndex) {
            activeTabIndex--;
        }

        if (wasActive) {
            BrowserTab next = getActiveTab();
            if (next != null) {
                geckoView.setSession(next.session);
            }
        }
        updateBrowserChrome();
    }

    private void closeAllSiteTabs() {
        if (openTabs.size() <= 1) return;
        geckoView.releaseSession();
        for (int i = openTabs.size() - 1; i >= 1; i--) {
            openTabs.get(i).session.close();
            openTabs.remove(i);
        }
        activeTabIndex = 0;
        geckoView.setSession(openTabs.get(0).session);
        updateBrowserChrome();
    }

    private void updateProgressFromTab(BrowserTab tab) {
        if (progressBar == null) return;
        progressBar.setVisibility(tab.loading ? View.VISIBLE : View.GONE);
        progressBar.setProgress(tab.progress);
    }

    private void updateBrowserChrome() {
        if (urlBarView == null) return;

        BrowserTab active = getActiveTab();
        if (active == null) {
            if (!urlBarView.isFocused()) urlBarView.setText("Firefox GeckoView");
            btnBack.setAlpha(0.4f);
            btnForward.setAlpha(0.4f);
        } else {
            if (!urlBarView.isFocused()) {
                if (active.url != null && active.url.endsWith("/home") && isLocalLoopbackUrl(active.url)) {
                    urlBarView.setText("");
                } else if (active.isPortal && !"home".equals(selectedPortalFile) && !"standalone".equals(selectedPortalFile) && isLocalLoopbackUrl(active.url)) {
                    urlBarView.setText(getSelectionDisplayName(selectedPortalFile));
                } else if (!active.url.isEmpty()) {
                    urlBarView.setText(active.url);
                } else {
                    urlBarView.setText("");
                }
            }
            btnBack.setAlpha((active.canGoBack || !active.isPortal) ? 1.0f : 0.4f);
            btnForward.setAlpha(active.canGoForward ? 1.0f : 0.4f);
            updateProgressFromTab(active);
        }

        updatePortalStatusPills();
        if (siteSecurityBadge != null) {
            BrowserTab act = getActiveTab();
            String u = act != null && act.url != null ? act.url : "";
            if (u.startsWith("https://")) {
                siteSecurityBadge.setImageResource(R.drawable.ic_vec_lock);
                siteSecurityBadge.setColorFilter(UiKit.ACCENT_GREEN);
            } else if (u.startsWith("http://") && !isLocalLoopbackUrl(u)) {
                siteSecurityBadge.setImageResource(R.drawable.ic_vec_alert);
                siteSecurityBadge.setColorFilter(UiKit.ACCENT_ORANGE);
            } else {
                siteSecurityBadge.setImageResource(R.drawable.ic_vec_home);
                siteSecurityBadge.setColorFilter(UiKit.ACCENT_PURPLE);
            }
        }
        rebuildTabsStrip();
        saveSessionState();
    }

    private void saveSessionState() {
        if (prefs == null || !AppSettingsAboutDialog.isKeepSessionStateEnabled(this)) return;
        final int sec = currentSection;
        final boolean hasTabs = portalInitialized && !openTabs.isEmpty() && !PrivacySecuritySuite.isGhostMode(this);
        final int actIdx = activeTabIndex;
        final java.util.List<String[]> snapshot = new java.util.ArrayList<>();
        if (hasTabs) {
            for (BrowserTab tab : openTabs) {
                if (tab == null) continue;
                String u = tab.url != null ? tab.url : "";
                if (u.startsWith("http://127.0.0.1:")) {
                    if (u.endsWith("/home")) u = "__PORTAL_HOME__";
                    else if (tab.isPortal) u = "__PORTAL_SELECTED__";
                }
                snapshot.add(new String[]{
                        u,
                        tab.title != null ? tab.title : "",
                        tab.isPortal ? "1" : "0",
                        tab.isPrivate ? "1" : "0"
                });
            }
        }
        bgPerfExec.execute(() -> {
            try {
                SharedPreferences.Editor ed = prefs.edit();
                ed.putInt(KEY_LAST_SECTION, sec);
                if (hasTabs) {
                    JSONArray arr = new JSONArray();
                    for (String[] row : snapshot) {
                        JSONObject o = new JSONObject();
                        o.put("url", row[0]);
                        o.put("title", row[1]);
                        o.put("isPortal", "1".equals(row[2]));
                        o.put("isPrivate", "1".equals(row[3]));
                        arr.put(o);
                    }
                    ed.putString(KEY_OPEN_TABS, arr.toString());
                    ed.putInt(KEY_ACTIVE_TAB_IDX, Math.max(0, Math.min(actIdx, Math.max(0, snapshot.size() - 1))));
                }
                ed.apply();
            } catch (Throwable ignored) {}
        });
    }

    private boolean restoreSavedPortalTabs() {
        if (prefs == null || portalServer == null || PrivacySecuritySuite.isGhostMode(this)
                || !AppSettingsAboutDialog.isKeepSessionStateEnabled(this)) {
            return false;
        }
        String raw = prefs.getString(KEY_OPEN_TABS, "");
        if (raw == null || raw.isEmpty()) return false;
        try {
            JSONArray arr = new JSONArray(raw);
            if (arr.length() == 0) return false;
            int savedIdx = prefs.getInt(KEY_ACTIVE_TAB_IDX, 0);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String u = o.optString("url", "");
                String t = o.optString("title", "");
                boolean isP = o.optBoolean("isPortal", i == 0);
                boolean isPriv = o.optBoolean("isPrivate", privateLinksMode);
                if ("__PORTAL_HOME__".equals(u) || u.isEmpty()) {
                    u = portalServer.getStartHubUrl();
                } else if ("__PORTAL_SELECTED__".equals(u)) {
                    u = resolvePortalStartUrl(selectedPortalFile);
                } else if (u.startsWith("http://127.0.0.1:")) {
                    int slash = u.indexOf('/', "http://127.0.0.1:".length());
                    String path = slash >= 0 ? u.substring(slash) : "/home";
                    String base = portalServer.getStartHubUrl();
                    int hIdx = base.indexOf("/home");
                    if (hIdx > 0) base = base.substring(0, hIdx);
                    u = base + path;
                }
                BrowserTab tab = createBrowserTab(isP, isPriv, true);
                tab.url = u;
                tab.title = t;
                openTabs.add(tab);
                tab.session.loadUri(u);
            }
            if (openTabs.isEmpty()) return false;
            activeTabIndex = Math.max(0, Math.min(savedIdx, openTabs.size() - 1));
            geckoView.setSession(openTabs.get(activeTabIndex).session);
            updateBrowserChrome();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private String lastWarnedHomographHost = "";

    private void checkHomographPhishingAlert(String rawUrl) {
        if (rawUrl == null || !rawUrl.startsWith("http")
                || isLocalLoopbackUrl(rawUrl)
                || !AppSettingsAboutDialog.isHomographGuardEnabled(this)) {
            return;
        }
        try {
            String host = Uri.parse(rawUrl).getHost();
            if (host == null) return;
            String lower = host.toLowerCase(Locale.ROOT);
            if (lower.contains("xn--") && !lower.equals(lastWarnedHomographHost)) {
                lastWarnedHomographHost = lower;
                runOnUiThread(() -> Toast.makeText(this,
                        Strings.t(isArabic,
                                "تحذير أمني: النطاق يستخدم أحرف Punycode مقلدة (" + lower + ") — تحقق قبل إدخال كلمة مرور!",
                                "Phishing Guard: Lookalike Punycode domain detected (" + lower + ")"),
                        Toast.LENGTH_LONG).show());
            }
        } catch (Throwable ignored) {
        }
    }

    private void navigateFromAddressBar(String rawInput) {
        if (urlBarView != null) {
            urlBarView.clearFocus();
            try {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(urlBarView.getWindowToken(), 0);
            } catch (Throwable ignored) {
            }
        }
        String raw = rawInput != null ? rawInput.trim() : "";
        if (raw.isEmpty()) return;
        String targetUrl = normalizeAddressOrSearch(raw);
        recordBrowserHistory("🔍 " + raw, targetUrl);
        if (openExternalBrowser) {
            openUrlInExternalBrowser(targetUrl);
            return;
        }
        BrowserTab active = getActiveTab();
        boolean isOnStartHub = active != null && active.url != null && active.url.endsWith("/home") && isLocalLoopbackUrl(active.url);
        if (active == null || (active.isPortal && !isOnStartHub && !"home".equals(selectedPortalFile) && !"standalone".equals(selectedPortalFile))) {
            BrowserTab newTab = createBrowserTab(false, privateLinksMode, true);
            newTab.url = targetUrl;
            openTabs.add(newTab);
            selectBrowserTab(openTabs.size() - 1);
            newTab.session.loadUri(targetUrl);
        } else {
            active.url = targetUrl;
            active.session.loadUri(targetUrl);
        }
    }

    private void rebuildTabsStrip() {
        if (browserTabsStrip == null) return;
        browserTabsStrip.removeAllViews();

        for (int i = 0; i < openTabs.size(); i++) {
            final int idx = i;
            BrowserTab tab = openTabs.get(i);
            boolean active = (i == activeTabIndex);

            LinearLayout pill = new LinearLayout(this);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            int fill = active
                    ? (tab.isPortal ? UiKit.ACCENT_FIREFOX : (tab.isPrivate ? UiKit.ACCENT_PURPLE : UiKit.ACCENT_BLUE))
                    : UiKit.BG_CARD;
            int stroke = active ? Color.TRANSPARENT : UiKit.BORDER;
            pill.setBackground(UiKit.rippleRound(this, fill, stroke, 16));
            pill.setPadding(dp(11), dp(6), dp(11), dp(6));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMarginEnd(dp(6));
            pill.setLayoutParams(lp);

            TextView titleTv = new TextView(this);
            titleTv.setText(tab.displayLabel(isArabic));
            titleTv.setTextColor(active ? Color.WHITE : UiKit.TEXT_MAIN);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            if (active) titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            titleTv.setSingleLine(true);
            pill.addView(titleTv);

            if (!tab.isPortal) {
                TextView closeTv = new TextView(this);
                closeTv.setText(" x");
                closeTv.setTextColor(active ? Color.WHITE : UiKit.TEXT_SUB);
                closeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                closeTv.setPadding(dp(4), 0, 0, 0);
                closeTv.setOnClickListener(v -> closeBrowserTab(idx));
                pill.addView(closeTv);
            }

            pill.setOnClickListener(v -> selectBrowserTab(idx));
            browserTabsStrip.addView(pill);
        }

        TextView newTabBtn = UiKit.makePill(this, "+", UiKit.BG_CARD, UiKit.BORDER, UiKit.TEXT_MAIN, 13f, 16);
        newTabBtn.setPadding(dp(12), dp(5), dp(12), dp(5));
        LinearLayout.LayoutParams plusLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        plusLp.setMarginEnd(dp(6));
        newTabBtn.setLayoutParams(plusLp);
        newTabBtn.setOnClickListener(v -> {
            ensurePortalServerAndRuntime();
            String homeUrl = portalServer != null ? portalServer.getStartHubUrl() : "https://www.google.com";
            BrowserTab newTab = createBrowserTab(false, privateLinksMode, true);
            newTab.url = homeUrl;
            newTab.title = Strings.t(isArabic, "تبويب البداية", "Start Hub");
            openTabs.add(newTab);
            selectBrowserTab(openTabs.size() - 1);
            newTab.session.loadUri(homeUrl);
            if (urlBarView != null) {
                urlBarView.setText("");
            }
        });
        browserTabsStrip.addView(newTabBtn);

        if (openTabs.size() > 1) {
            TextView clearTabsBtn = UiKit.makePill(
                    this,
                    Strings.t(isArabic, "إغلاق الكل (" + (openTabs.size() - 1) + ")", "Close all (" + (openTabs.size() - 1) + ")"),
                    Color.parseColor("#7F1D1D"),
                    Color.TRANSPARENT,
                    Color.WHITE,
                    11.5f,
                    16
            );
            clearTabsBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
            clearTabsBtn.setOnClickListener(v -> closeAllSiteTabs());
            browserTabsStrip.addView(clearTabsBtn);
        }
    }

    private void showNavigateDialog(boolean forceNewTab) {
        BrowserTab active = getActiveTab();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText input = new EditText(this);
        input.setTextColor(UiKit.TEXT_MAIN);
        input.setHintTextColor(UiKit.TEXT_SUB);
        input.setHint(Strings.t(isArabic, "رابط أو كلمة للبحث (example.com)", "URL or search query"));
        GradientDrawable inBg = new GradientDrawable();
        inBg.setColor(UiKit.BG_CARD);
        inBg.setCornerRadius(dp(12));
        inBg.setStroke(dp(1), UiKit.BORDER);
        input.setBackground(inBg);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (!forceNewTab && active != null && !active.isPortal && active.url != null) {
            input.setText(active.url);
        }
        body.addView(input);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(12);
        btns.setLayoutParams(bLp);

        TextView goBtn = UiKit.makePill(this, Strings.t(isArabic, "انتقال", "Go"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 13f, 12);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        gLp.setMarginEnd(dp(8));
        goBtn.setLayoutParams(gLp);
        btns.addView(goBtn);

        TextView cfgBtn = UiKit.makePill(this, Strings.t(isArabic, "المتصفح", "Browser"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 13f, 12);
        btns.addView(cfgBtn);
        body.addView(btns);

        AlertDialog d = UiKit.showStyledModal(
                this,
                Strings.t(isArabic, forceNewTab ? "تبويب جديد" : "انتقال / بحث", forceNewTab ? "New Tab" : "Navigate / Search"),
                null,
                body,
                Strings.t(isArabic, "إلغاء", "Cancel")
        );

        goBtn.setOnClickListener(v -> {
            String raw = input.getText().toString().trim();
            if (raw.isEmpty()) return;
            d.dismiss();
            String targetUrl = normalizeAddressOrSearch(raw);
            if (openExternalBrowser) {
                openUrlInExternalBrowser(targetUrl);
                return;
            }
            if (forceNewTab || active == null || (active.isPortal && !"standalone".equals(selectedPortalFile))) {
                BrowserTab newTab = createBrowserTab(false, privateLinksMode, true);
                newTab.url = targetUrl;
                openTabs.add(newTab);
                selectBrowserTab(openTabs.size() - 1);
                newTab.session.loadUri(targetUrl);
            } else {
                active.session.loadUri(targetUrl);
            }
        });
        cfgBtn.setOnClickListener(v -> {
            d.dismiss();
            showPortalSettingsDialog();
        });
    }

    private String normalizeAddressOrSearch(String raw) {
        String out;
        if (raw.startsWith("http://") || raw.startsWith("https://") || raw.startsWith("about:")) {
            out = raw;
        } else if (!raw.contains(" ") && raw.contains(".")) {
            out = "https://" + raw;
        } else {
            try {
                out = "https://duckduckgo.com/?q=" + URLEncoder.encode(raw, StandardCharsets.UTF_8.name());
            } catch (Throwable t) {
                out = "https://duckduckgo.com/?q=" + Uri.encode(raw);
            }
        }
        return PrivacySecuritySuite.cleanTrackingParams(this, out);
    }

    private void handleIntentUri(String intentUri) {
        try {
            Intent parsed = Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME);
            parsed.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (DeviceToolsRegistry.canResolve(getPackageManager(), parsed)) {
                startActivity(parsed);
                return;
            }
            String fallbackUrl = parsed.getStringExtra("browser_fallback_url");
            if (fallbackUrl != null && !fallbackUrl.isEmpty()) {
                if (openExternalBrowser) {
                    openUrlInExternalBrowser(fallbackUrl);
                } else {
                    BrowserTab newTab = createBrowserTab(false, privateLinksMode, true);
                    newTab.url = fallbackUrl;
                    openTabs.add(newTab);
                    selectBrowserTab(openTabs.size() - 1);
                    newTab.session.loadUri(fallbackUrl);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // --- UI Builders & Launch Helpers ---

    private final class ToolsRecyclerAdapter extends RecyclerView.Adapter<ToolsRecyclerAdapter.ToolVH> {

        final class ToolVH extends RecyclerView.ViewHolder {
            final LinearLayout card;
            final TextView title;
            final TextView desc;
            final TextView btn;

            ToolVH(LinearLayout card, TextView title, TextView desc, TextView btn) {
                super(card);
                this.card = card;
                this.title = title;
                this.desc = desc;
                this.btn = btn;
            }
        }

        @Override
        public ToolVH onCreateViewHolder(android.view.ViewGroup parent, int viewType) {
            LinearLayout card = UiKit.makeCard(MainActivity.this, true);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout info = new LinearLayout(MainActivity.this);
            info.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            infoLp.setMarginEnd(dp(10));
            info.setLayoutParams(infoLp);

            TextView t = new TextView(MainActivity.this);
            t.setTextColor(UiKit.TEXT_MAIN);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            info.addView(t);

            TextView d = new TextView(MainActivity.this);
            d.setTextColor(UiKit.TEXT_SUB);
            d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dLp.topMargin = dp(3);
            d.setLayoutParams(dLp);
            info.addView(d);

            row.addView(info);

            TextView btn = UiKit.makePill(MainActivity.this, "",
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
            row.addView(btn);
            card.addView(row);
            return new ToolVH(card, t, d, btn);
        }

        @Override
        public void onBindViewHolder(ToolVH holder, int position) {
            DeviceToolsRegistry.ToolEntry entry = visibleTools.get(position);
            holder.title.setText(entry.title);
            holder.desc.setText(entry.desc);
            holder.btn.setText(Strings.t(isArabic, "فتح", "Open"));
            Runnable action = () -> launchWithFallback(entry.primary, entry.secondary, entry.fallbackPkg, entry.tip);
            holder.btn.setOnClickListener(v -> action.run());
            holder.card.setOnClickListener(v -> action.run());
        }

        @Override
        public int getItemCount() {
            return visibleTools.size();
        }
    }

    private void launchWithFallback(Intent primary, Intent secondary, String pkg, String tipMessage) {
        if (primary != null) {
            try {
                primary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(primary);
                if (tipMessage != null) Toast.makeText(this, tipMessage, Toast.LENGTH_LONG).show();
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
            } catch (Throwable ignored) {
            }
        }

        if (secondary != null) {
            try {
                secondary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(secondary);
                if (tipMessage != null) Toast.makeText(this, tipMessage, Toast.LENGTH_LONG).show();
                return;
            } catch (Throwable ignored) {
            }
        }

        if (pkg != null) {
            try {
                Intent launcher = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launcher != null) {
                    launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(launcher);
                    if (tipMessage != null) Toast.makeText(this, tipMessage, Toast.LENGTH_LONG).show();
                    return;
                }
            } catch (Throwable ignored) {
            }

            try {
                Toast.makeText(this,
                        tipMessage != null ? tipMessage : Strings.t(isArabic, "فتح تفاصيل التطبيق", "Opening app details"),
                        Toast.LENGTH_LONG).show();
                Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                details.setData(Uri.parse("package:" + pkg));
                details.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(details);
                return;
            } catch (Throwable ignored) {
            }
        }

        Toast.makeText(this,
                Strings.t(isArabic, "غير متاح على هذا الهاتف", "Not available on this device"),
                Toast.LENGTH_SHORT).show();
    }

    private String readGlobal(String key, String fallback) {
        try {
            String val = Settings.Global.getString(getContentResolver(), key);
            return val != null ? val : fallback;
        } catch (Throwable t) {
            return fallback;
        }
    }

    private void openWorkspacesDialog() {
        WorkspaceManager.showDialog(this, isArabic, new WorkspaceManager.HostBridge() {
            @Override
            public List<WorkspaceManager.TabSpec> exportCurrentNormalTabs() {
                List<WorkspaceManager.TabSpec> out = new ArrayList<>();
                for (BrowserTab t : openTabs) {
                    if (t.isPrivate || t.isPortal) continue;
                    if (t.url != null && !t.url.isEmpty()) {
                        out.add(new WorkspaceManager.TabSpec(t.title != null ? t.title : "Tab", t.url));
                    }
                }
                return out;
            }

            @Override
            public void restoreWorkspaceTabs(List<WorkspaceManager.TabSpec> tabs, String protectionMode) {
                if ("raw".equals(protectionMode)) PortalPrivacyShield.setRawBrowsingEnabled(MainActivity.this, true);
                else if ("strict".equals(protectionMode)) {
                    PortalPrivacyShield.setRawBrowsingEnabled(MainActivity.this, false);
                    PortalPrivacyShield.setCfBypassEnabled(MainActivity.this, false);
                } else {
                    PortalPrivacyShield.setRawBrowsingEnabled(MainActivity.this, false);
                    PortalPrivacyShield.setCfBypassEnabled(MainActivity.this, true);
                }
                applyContentBlockingSettings();
                if (tabs == null || tabs.isEmpty()) return;
                ensurePortalServerAndRuntime();
                for (WorkspaceManager.TabSpec sp : tabs) {
                    BrowserTab nt = createBrowserTab(false, false, true);
                    nt.title = sp.title;
                    nt.url = sp.url;
                    openTabs.add(nt);
                    nt.session.loadUri(sp.url);
                }
                selectBrowserTab(openTabs.size() - 1);
                switchSection(2, false);
            }
        });
    }

    private void openCommandPalette() {
        BrowserTab active = getActiveTab();
        String curUrl = (active != null && active.url != null) ? active.url : "";
        String curTitle = (active != null && active.title != null) ? active.title : "";
        List<CommandPaletteDialog.PaletteItem> items = new ArrayList<>();

        items.add(new CommandPaletteDialog.PaletteItem("cmd_new_tab", "BROWSER",
                Strings.t(isArabic, "تبويب جديد", "New Tab"), "Open a new browser tab",
                R.drawable.ic_vec_plus, UiKit.ACCENT_BLUE, () -> {
                    ensurePortalServerAndRuntime();
                    String homeUrl = portalServer != null ? portalServer.getStartHubUrl() : "https://www.google.com";
                    BrowserTab nt = createBrowserTab(false, privateLinksMode, true);
                    nt.url = homeUrl;
                    nt.title = Strings.t(isArabic, "تبويب جديد", "New Tab");
                    openTabs.add(nt);
                    selectBrowserTab(openTabs.size() - 1);
                    nt.session.loadUri(homeUrl);
                }));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_priv_tab", "BROWSER",
                Strings.t(isArabic, "تبويب خاص (Private Tab)", "New Private Tab"), "Isolated ephemeral session",
                R.drawable.ic_vec_lock, UiKit.ACCENT_PURPLE, () -> {
                    ensurePortalServerAndRuntime();
                    String homeUrl = portalServer != null ? portalServer.getStartHubUrl() : "https://duckduckgo.com";
                    BrowserTab pt = createBrowserTab(false, true, true);
                    pt.group = "Private";
                    pt.url = homeUrl;
                    pt.title = Strings.t(isArabic, "تبويب خاص", "Private Tab");
                    openTabs.add(pt);
                    selectBrowserTab(openTabs.size() - 1);
                    pt.session.loadUri(homeUrl);
                }));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_close_all", "BROWSER",
                Strings.t(isArabic, "إغلاق جميع التبويبات", "Close All Tabs"), "Close all site tabs",
                R.drawable.ic_vec_trash, UiKit.ACCENT_DANGER, this::closeAllSiteTabs));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_clear_data", "PRIVACY",
                Strings.t(isArabic, "مسح بيانات التصفح", "Clear Browsing Data"), "Wipe cookies, cache & storage",
                R.drawable.ic_vec_trash, UiKit.ACCENT_DANGER, () -> performZeroTracePortalWipe(true)));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_downloads", "BROWSER",
                Strings.t(isArabic, "فتح التنزيلات", "Open Downloads"), "Download Center",
                R.drawable.ic_vec_download, UiKit.ACCENT_GREEN, () -> BrowserFeatureSuite.showDownloadCenter(this, isArabic)));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_bookmarks", "BROWSER",
                Strings.t(isArabic, "فتح الإشارات المرجعية", "Open Bookmarks"), "Bookmark Manager",
                R.drawable.ic_vec_bookmark, UiKit.ACCENT_ORANGE, () -> BrowserFeatureSuite.showBookmarkManager(this, curUrl, curTitle, isArabic, this::openUrlInPortalOrNewTab)));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_strict", "PRIVACY",
                Strings.t(isArabic, "تفعيل الحماية المشددة", "Enable Strict Protection"), "Max ETP & Tracker Blocking",
                R.drawable.ic_vec_shield, UiKit.ACCENT_GREEN, () -> {
                    PortalPrivacyShield.setRawBrowsingEnabled(this, false);
                    PortalPrivacyShield.setCfBypassEnabled(this, false);
                    applyContentBlockingSettings();
                    if (active != null) active.session.reload();
                }));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_priv_dash", "PRIVACY",
                Strings.t(isArabic, "لوحة الخصوصية الحية", "Open Privacy Dashboard"), "Real-time blocking metrics",
                R.drawable.ic_vec_chart, UiKit.ACCENT_GREEN, () -> BrowserFeatureSuite.showPrivacyDashboard(this, isArabic)));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_timeline", "PRIVACY",
                Strings.t(isArabic, "الخط الزمني للأحداث الأمنية", "Security Event Timeline"), "Trackers, DNS, cookies & permissions",
                R.drawable.ic_vec_shield, UiKit.ACCENT_ORANGE, () -> SecurityTimelineManager.showDialog(this, isArabic)));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_dns", "NETWORK",
                Strings.t(isArabic, "إعدادات DNS المشفر", "Open DNS & Shield Settings"), "DoH / Proxy / WebRTC",
                R.drawable.ic_vec_dns, UiKit.ACCENT_BLUE, () -> PortalPrivacyShield.showDialog(this, sGeckoRuntime, isArabic, this::openUrlInPortalOrNewTab, this::applyContentBlockingSettings)));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_ws", "WORKSPACES",
                Strings.t(isArabic, "إدارة مساحات العمل", "Open Workspaces"), "Research, OSINT, Dev & Personal",
                R.drawable.ic_vec_layers, UiKit.ACCENT_GREEN, this::openWorkspacesDialog));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_ai", "AI ENGINE",
                Strings.t(isArabic, "فتح مساعد الذكاء الاصطناعي", "Open AI Assistant"), "Multi-Model Failover Chat",
                R.drawable.ic_vec_ai, UiKit.ACCENT_PURPLE, () -> AiAssistantManager.showDialog(this, curUrl, curTitle, isArabic)));
        items.add(new CommandPaletteDialog.PaletteItem("cmd_ai_health", "AI ENGINE",
                Strings.t(isArabic, "مراقب صحة مزودي الذكاء الاصطناعي", "AI Provider Health Monitor"), "Latency, HTTP codes & failover status",
                R.drawable.ic_vec_chart, UiKit.ACCENT_GREEN, () -> AiAssistantManager.showDialog(this, curUrl, curTitle, isArabic, 1, null)));
        if (curUrl.startsWith("http")) {
            items.add(new CommandPaletteDialog.PaletteItem("cmd_ai_sum", "AI ENGINE",
                    Strings.t(isArabic, "تلخيص الصفحة الحالية", "Summarize Current Page"), curUrl,
                    R.drawable.ic_vec_ai, UiKit.ACCENT_GREEN, () -> AiAssistantManager.confirmAndRunPageTask(this, curUrl,
                            Strings.t(isArabic, "لخّص محتوى هذه الصفحة بنقاط واضحة:", "Summarize this webpage concisely:"), isArabic, () -> {})));
            items.add(new CommandPaletteDialog.PaletteItem("cmd_ai_tr", "AI ENGINE",
                    Strings.t(isArabic, "ترجمة الصفحة الحالية", "Translate Current Page"), curUrl,
                    R.drawable.ic_vec_ai, UiKit.ACCENT_BLUE, () -> AiAssistantManager.confirmAndRunPageTask(this, curUrl,
                            Strings.t(isArabic, "ترجم المحتوى الأساسي لهذه الصفحة إلى العربية بدقة:", "Translate the main content of this webpage into Arabic:"), isArabic, () -> {})));
        }
        items.add(new CommandPaletteDialog.PaletteItem("cmd_devtools", "DEVELOPER",
                Strings.t(isArabic, "أدوات المطور (DevTools)", "Open Developer Tools"), "Headers, DOM & overrides",
                R.drawable.ic_vec_terminal, UiKit.ACCENT_BLUE, () -> MiniDevToolsDialog.showDialog(this, curUrl, isArabic, this::applyContentBlockingSettings)));

        for (int i = 0; i < openTabs.size(); i++) {
            final int idx = i;
            BrowserTab t = openTabs.get(i);
            items.add(new CommandPaletteDialog.PaletteItem("tab_" + i, "OPEN TABS",
                    (t.isPrivate ? "[Private] " : "") + (t.title != null && !t.title.isEmpty() ? t.title : "Tab " + (i + 1)),
                    t.url != null ? t.url.replaceAll("([?&](token|code|auth|key|password|secret)=)[^&]+", "$1***") : "",
                    R.drawable.ic_vec_globe, UiKit.ACCENT_BLUE, () -> {
                        selectBrowserTab(idx);
                        switchSection(2, false);
                    }));
        }

        for (PortalExtrasHelper.BookmarkItem bm : PortalExtrasHelper.getBookmarks(this)) {
            items.add(new CommandPaletteDialog.PaletteItem("bm_" + bm.url, "BOOKMARKS",
                    bm.title, bm.url, R.drawable.ic_vec_bookmark, UiKit.ACCENT_ORANGE,
                    () -> openUrlInPortalOrNewTab(bm.url)));
        }

        CommandPaletteDialog.show(this, isArabic, items);
    }

    private int dp(int value) {
        return UiKit.dp(this, value);
    }
}
