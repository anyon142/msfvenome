package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Integrated Multi-Model AI Engine for MSFVENOME v18.0:
 * - Multi-Provider Failover System (HTTP 503, 429, timeouts, unavailable models, invalid responses)
 * - Exponential backoff retries + bounded fallback chain + user-controlled permissions
 * - AI Health Monitor Dashboard (real verified availability, latency, HTTP codes, success rate, rate limits)
 * - Organized Multi-Turn Chat with TTS, Copy, Summarize/Translate/Analyze/Extract/Compare/Writing Assistant
 * - Local-only mode & Excluded websites list + strict never-send-secrets filtering
 */
public final class AiAssistantManager {

    private static final String PREFS = "devhub_ai_prefs";
    private static final String KEY_ENABLED = "ai_enabled";
    private static final String KEY_PROVIDER = "ai_provider";
    private static final String KEY_MODEL = "ai_model";
    private static final String KEY_BASE_URL = "ai_custom_base_url";
    private static final String KEY_API_KEY_PREFIX = "ai_key_";
    private static final String KEY_TOKENS_USED = "ai_tokens_total";
    private static final String KEY_HISTORY = "ai_chat_messages_v2_json";
    private static final String KEY_AUTO_FAILOVER = "ai_auto_failover";
    private static final String KEY_FALLBACK_ORDER = "ai_fallback_order";
    private static final String KEY_LOCAL_ONLY = "ai_local_only";
    private static final String KEY_EXCLUDED_HOSTS = "ai_excluded_hosts";
    private static final String KEY_PROV_PERMIT_PREFIX = "ai_permit_";
    private static final String KEY_SESSIONS_JSON = "ai_sessions_v3_json";
    private static final String KEY_ACTIVE_SESSION = "ai_active_session_id";
    private static final String KEY_KEEP_MEMORY = "ai_keep_memory";
    private static final String KEY_MEMORY_FACTS = "ai_memory_facts_json";
    private static final String KEY_SHIZUKU_AGENT = "ai_shizuku_agent";
    private static final String KEY_SHIZUKU_AUTO_LOOP = "ai_shizuku_auto_loop";
    private static volatile String sLastUsedProvider = "";
    private static volatile String sLastUsedModel = "";
    private static final int MAX_AGENT_STEPS = 6;
    private static volatile boolean sAgentStopRequested = false;

    public interface AppActionBridge {
        String getScreenContext(int section);
        String executeReadAction(String action);
        void executeWriteAction(String action, java.util.function.Consumer<String> cb);
    }

    private static volatile AppActionBridge sAppBridge = null;
    private static volatile int sCurrentSection = 0;

    public static void setAppActionBridge(AppActionBridge bridge) {
        sAppBridge = bridge;
    }

    public static void setCurrentSection(int section) {
        sCurrentSection = section;
    }

    private static final String[] ALL_PROVIDERS = {"openrouter", "groq", "google", "freellmapi", "custom"};

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(55, TimeUnit.SECONDS)
            .build();
    private static TextToSpeech sTts;

    public static final class ProviderHealth {
        public String status = "UNTESTED"; // VERIFIED | DEGRADED | OFFLINE | UNTESTED
        public long latencyMs = 0L;
        public int lastHttpCode = 0;
        public String lastSuccessAt = "—";
        public String lastError = "";
        public int successCount = 0;
        public int totalCount = 0;
        public String rateLimitInfo = "";
        public String verifiedModel = "";
    }

    private static final Map<String, ProviderHealth> HEALTH_MAP = new ConcurrentHashMap<>();

    static {
        for (String p : ALL_PROVIDERS) {
            HEALTH_MAP.put(p, new ProviderHealth());
        }
    }

    private AiAssistantManager() {}

    public static boolean isEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context ctx, boolean on) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, on).apply();
    }

    public static String getProvider(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PROVIDER, "openrouter");
    }

    public static String getModel(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MODEL, "auto");
    }

    public static void setAutoPoolModePublic(Context ctx, boolean autoOn) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (autoOn) {
            sp.edit().putString(KEY_MODEL, "auto").apply();
        } else {
            String prov = getProvider(ctx);
            String fixed = "groq".equals(prov) ? "llama-3.3-70b-versatile"
                    : ("google".equals(prov) ? "gemini-2.5-flash"
                    : ("openrouter".equals(prov) ? "meta-llama/llama-3.3-70b-instruct:free" : "auto"));
            sp.edit().putString(KEY_MODEL, fixed).apply();
        }
    }

    public static boolean isKeepMemoryEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_KEEP_MEMORY, true);
    }

    public static void setKeepMemoryEnabled(Context ctx, boolean on) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_KEEP_MEMORY, on).apply();
    }

    public static boolean isShizukuAgentEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SHIZUKU_AGENT, false);
    }

    public static void setShizukuAgentEnabled(Context ctx, boolean on) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHIZUKU_AGENT, on).apply();
    }

    public static boolean isShizukuAutoLoopEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SHIZUKU_AUTO_LOOP, true);
    }

    public static void setShizukuAutoLoopEnabled(Context ctx, boolean on) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHIZUKU_AUTO_LOOP, on).apply();
    }

    public static String getActiveModelDisplayPublic(Context ctx) {
        if (sLastUsedModel != null && !sLastUsedModel.isEmpty()) {
            return sLastUsedModel;
        }
        String prov = getProvider(ctx);
        ProviderHealth h = HEALTH_MAP.get(prov);
        if (h != null && h.verifiedModel != null && !h.verifiedModel.isEmpty()) {
            return h.verifiedModel;
        }
        return resolveModelForProvider(ctx, prov);
    }

    public static String getActiveProviderDisplayPublic(Context ctx) {
        if (sLastUsedProvider != null && !sLastUsedProvider.isEmpty()) {
            return sLastUsedProvider;
        }
        return getProvider(ctx);
    }

    public static String getUsageSummaryPublic(Context ctx) {
        String prov = getActiveProviderDisplayPublic(ctx);
        ProviderHealth h = HEALTH_MAP.get(prov);
        if (h == null) return "";
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(h.rateLimitInfo)) {
            sb.append(h.rateLimitInfo);
        }
        if (h.latencyMs > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(h.latencyMs).append("ms");
        }
        if (h.totalCount > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(h.successCount).append("/").append(h.totalCount).append(" OK");
        }
        return sb.toString();
    }

    public static void requestStopAgentPublic() {
        sAgentStopRequested = true;
    }

    public static List<String> getMemoryFactsPublic(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MEMORY_FACTS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "").trim();
                if (!s.isEmpty()) out.add(s);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static void addMemoryFactPublic(Context ctx, String fact) {
        if (fact == null || fact.trim().isEmpty()) return;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_MEMORY_FACTS, "[]"));
            String clean = fact.trim();
            for (int i = 0; i < arr.length(); i++) {
                if (clean.equalsIgnoreCase(arr.optString(i, "").trim())) return;
            }
            arr.put(clean);
            JSONArray trimmed = new JSONArray();
            int start = Math.max(0, arr.length() - 25);
            for (int i = start; i < arr.length(); i++) trimmed.put(arr.get(i));
            sp.edit().putString(KEY_MEMORY_FACTS, trimmed.toString()).apply();
        } catch (Throwable ignored) {}
    }

    public static void clearMemoryFactsPublic(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MEMORY_FACTS, "[]").apply();
    }

    public static long getTotalTokens(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_TOKENS_USED, 0L);
    }

    public static boolean isAutoFailoverEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_FAILOVER, true);
    }

    public static boolean isLocalOnlyMode(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LOCAL_ONLY, false);
    }

    public static boolean isProviderPermitted(Context ctx, String prov) {
        if (isLocalOnlyMode(ctx) && !"freellmapi".equals(prov)) return false;
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PROV_PERMIT_PREFIX + prov, true);
    }

    public static List<String> getFallbackOrder(Context ctx) {
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_FALLBACK_ORDER, "openrouter,groq,google,freellmapi,custom");
        List<String> out = new ArrayList<>();
        for (String s : raw.split(",")) {
            String t = s.trim().toLowerCase(Locale.ROOT);
            if (!t.isEmpty() && Arrays.asList(ALL_PROVIDERS).contains(t) && !out.contains(t)) {
                out.add(t);
            }
        }
        for (String p : ALL_PROVIDERS) {
            if (!out.contains(p)) out.add(p);
        }
        return out;
    }

    public static boolean isHostExcluded(Context ctx, String url) {
        String host = extractHost(url);
        if (host.isEmpty()) return false;
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EXCLUDED_HOSTS, "");
        for (String line : raw.split("[,\\n]")) {
            String ex = line.trim().toLowerCase(Locale.ROOT);
            if (!ex.isEmpty() && (host.equals(ex) || host.endsWith("." + ex))) return true;
        }
        return false;
    }

    public static void showDialog(Activity activity, String pageUrl, String pageTitle, boolean ar) {
        showDialog(activity, pageUrl, pageTitle, ar, 0, null);
    }

    public static void showDialog(Activity activity, String pageUrl, String pageTitle, boolean ar, int initialTab, String prefillInstruction) {
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {Math.max(0, Math.min(2, initialTab))}; // 0=Chat, 1=Health Monitor, 2=Providers & Keys

        LinearLayout topBar = new LinearLayout(activity);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbLp.bottomMargin = UiKit.dp(activity, 10);
        topBar.setLayoutParams(tbLp);

        TextView t0 = UiKit.makePill(activity, Strings.t(ar, "المحادثة", "Chat"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 10.5f, 10);
        TextView t1 = UiKit.makePill(activity, Strings.t(ar, "صحة المزودين", "Health"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10.5f, 10);
        TextView t2 = UiKit.makePill(activity, Strings.t(ar, "المفاتيح", "Providers"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10.5f, 10);
        TextView[] tabs = {t0, t1, t2};
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < tabs.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
            topBar.addView(tabs[i], lp);
        }

        ImageView clearBtn = UiKit.makeToolbarVectorIcon(activity, R.drawable.ic_vec_trash);
        clearBtn.setColorFilter(UiKit.ACCENT_DANGER);
        clearBtn.setPadding(UiKit.dp(activity, 6), UiKit.dp(activity, 6), UiKit.dp(activity, 6), UiKit.dp(activity, 6));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 32), UiKit.dp(activity, 32));
        cLp.setMarginStart(UiKit.dp(activity, 5));
        topBar.addView(clearBtn, cLp);
        root.addView(topBar);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            for (int i = 0; i < tabs.length; i++) {
                boolean active = tab[0] == i;
                int col = i == 0 ? UiKit.ACCENT_PURPLE : (i == 1 ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE);
                tabs[i].setBackground(UiKit.rippleRound(activity, active ? col : UiKit.BG_CARD_ALT,
                        active ? Color.TRANSPARENT : UiKit.BORDER, 10));
                tabs[i].setTextColor(active ? Color.WHITE : UiKit.TEXT_SUB);
            }
            clearBtn.setVisibility(tab[0] == 0 ? View.VISIBLE : View.GONE);

            host.removeAllViews();
            if (tab[0] == 0) {
                renderChatTab(activity, host, sp, pageUrl, pageTitle, ar, prefillInstruction, render[0]);
            } else if (tab[0] == 1) {
                renderHealthMonitorTab(activity, host, sp, ar, render[0]);
            } else {
                renderSettingsTab(activity, host, sp, ar, render[0]);
            }
        };

        clearBtn.setOnClickListener(v -> {
            sp.edit().putString(KEY_HISTORY, "[]").apply();
            Toast.makeText(activity, Strings.t(ar, "تم مسح المحادثة", "Chat cleared"), Toast.LENGTH_SHORT).show();
            render[0].run();
        });
        t0.setOnClickListener(v -> { tab[0] = 0; render[0].run(); });
        t1.setOnClickListener(v -> { tab[0] = 1; render[0].run(); });
        t2.setOnClickListener(v -> { tab[0] = 2; render[0].run(); });
        render[0].run();

        UiKit.showStyledModal(activity,
                Strings.t(ar, "محرك الذكاء الاصطناعي (AI Hub)", "AI Multi-Model Engine"),
                getProvider(activity).toUpperCase(Locale.ROOT) + "  •  " + getModel(activity)
                        + "  •  " + getTotalTokens(activity) + " tok"
                        + (isAutoFailoverEnabled(activity) ? "  •  Failover ON" : ""),
                root, Strings.t(ar, "إغلاق", "Close"));
    }

    private static void renderChatTab(
            Activity activity,
            LinearLayout host,
            SharedPreferences sp,
            String pageUrl,
            String pageTitle,
            boolean ar,
            String prefillInstruction,
            Runnable refresh
    ) {
        if (!isEnabled(activity)) {
            LinearLayout disCard = UiKit.makeCard(activity, 14, 14);
            TextView dis = new TextView(activity);
            dis.setText(Strings.t(ar, "المساعد الذكي معطّل حالياً. يمكنك تفعيله من تبويب المزود والمفاتيح.",
                    "AI Assistant is currently disabled. Enable it in Providers."));
            dis.setTextColor(UiKit.ACCENT_ORANGE);
            dis.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            disCard.addView(dis);
            host.addView(disCard);
            return;
        }

        ScrollView chatScroll = new ScrollView(activity);
        GradientDrawable chatBg = new GradientDrawable();
        chatBg.setColor(UiKit.BG_CANVAS);
        chatBg.setCornerRadius(UiKit.dp(activity, 16));
        chatBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        chatScroll.setBackground(chatBg);
        chatScroll.setPadding(UiKit.dp(activity, 10), UiKit.dp(activity, 10), UiKit.dp(activity, 10), UiKit.dp(activity, 10));
        LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(activity, 310));
        csLp.bottomMargin = UiKit.dp(activity, 8);
        chatScroll.setLayoutParams(csLp);

        LinearLayout messagesCol = new LinearLayout(activity);
        messagesCol.setOrientation(LinearLayout.VERTICAL);
        chatScroll.addView(messagesCol);
        host.addView(chatScroll);

        // Quick Page Actions Row 1 & 2 (Summarize, Translate, Analyze, Extract JSON, Writing Assist)
        if (pageUrl != null && pageUrl.startsWith("http")) {
            LinearLayout acts = new LinearLayout(activity);
            acts.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            aLp.bottomMargin = UiKit.dp(activity, 6);
            acts.setLayoutParams(aLp);

            TextView sumBtn = UiKit.makePill(activity, Strings.t(ar, "تلخيص", "Summarize"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_GREEN, 10f, 10);
            TextView trBtn = UiKit.makePill(activity, Strings.t(ar, "ترجمة", "Translate"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 10f, 10);
            TextView anaBtn = UiKit.makePill(activity, Strings.t(ar, "تحليل", "Analyze"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_PURPLE, 10f, 10);
            TextView extBtn = UiKit.makePill(activity, Strings.t(ar, "استخراج بيانات", "Extract"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_ORANGE, 10f, 10);
            TextView[] arr = {sumBtn, trBtn, anaBtn, extBtn};
            for (int i = 0; i < arr.length; i++) {
                arr[i].setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < arr.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
                acts.addView(arr[i], lp);
            }
            host.addView(acts);

            sumBtn.setOnClickListener(v -> confirmAndRunPageTask(activity, pageUrl,
                    Strings.t(ar, "لخّص محتوى هذه الصفحة بنقاط واضحة:", "Summarize this webpage concisely:"), ar, refresh));
            trBtn.setOnClickListener(v -> confirmAndRunPageTask(activity, pageUrl,
                    Strings.t(ar, "ترجم المحتوى الأساسي لهذه الصفحة إلى العربية بدقة:", "Translate the main content of this webpage into Arabic:"), ar, refresh));
            anaBtn.setOnClickListener(v -> confirmAndRunPageTask(activity, pageUrl,
                    Strings.t(ar, "حلل محتوى هذه الصفحة واشرح أهم الأفكار والتفاصيل التقنية:", "Analyze and explain the key points of this webpage:"), ar, refresh));
            extBtn.setOnClickListener(v -> confirmAndRunPageTask(activity, pageUrl,
                    Strings.t(ar, "استخرج المعلومات المنظمة (العناوين، الروابط المهمة، الحقائق، الأرقام) من هذه الصفحة:", "Extract structured key facts, entities, and highlights from this page:"), ar, refresh));
        }

        Runnable renderBubbles = () -> {
            messagesCol.removeAllViews();
            JSONArray msgs = loadMessages(sp);
            if (msgs.length() == 0) {
                LinearLayout emptyBox = new LinearLayout(activity);
                emptyBox.setOrientation(LinearLayout.VERTICAL);
                emptyBox.setGravity(Gravity.CENTER);
                emptyBox.setPadding(UiKit.dp(activity, 16), UiKit.dp(activity, 40), UiKit.dp(activity, 16), UiKit.dp(activity, 24));
                emptyBox.addView(UiKit.makeIconBadge(activity, R.drawable.ic_vec_ai, UiKit.ACCENT_PURPLE, 48, 24));

                TextView wTitle = new TextView(activity);
                wTitle.setText(Strings.t(ar, "مرحباً! المساعد الذكي جاهز", "Hello! AI Engine Ready"));
                wTitle.setTextColor(UiKit.TEXT_MAIN);
                wTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                wTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                wTitle.setGravity(Gravity.CENTER);
                wTitle.setPadding(0, UiKit.dp(activity, 10), 0, UiKit.dp(activity, 4));
                emptyBox.addView(wTitle);

                TextView wSub = new TextView(activity);
                wSub.setText(Strings.t(ar, "يدعم التبديل التلقائي عند الأعطال (503/429) وحفظ سياق المحادثة.",
                        "Supports automatic failover (503/429) while preserving conversation context."));
                wSub.setTextColor(UiKit.TEXT_SUB);
                wSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                wSub.setGravity(Gravity.CENTER);
                emptyBox.addView(wSub);
                messagesCol.addView(emptyBox);
            } else {
                for (int i = 0; i < msgs.length(); i++) {
                    JSONObject m = msgs.optJSONObject(i);
                    if (m == null) continue;
                    addChatBubble(activity, messagesCol, "user".equals(m.optString("role", "user")),
                            m.optString("text", ""), m.optString("time", ""), m.optString("model", ""), ar);
                }
            }
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        };
        renderBubbles.run();

        LinearLayout composer = new LinearLayout(activity);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable compBg = new GradientDrawable();
        compBg.setColor(UiKit.BG_CARD_ALT);
        compBg.setCornerRadius(UiKit.dp(activity, 18));
        compBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER_STRONG);
        composer.setBackground(compBg);
        composer.setPadding(UiKit.dp(activity, 10), UiKit.dp(activity, 5), UiKit.dp(activity, 6), UiKit.dp(activity, 5));

        EditText promptIn = new EditText(activity);
        promptIn.setHint(Strings.t(ar, "اكتب رسالتك أو اطلب صياغة/شرح...", "Message AI or ask to write/explain..."));
        if (!TextUtils.isEmpty(prefillInstruction)) promptIn.setText(prefillInstruction);
        promptIn.setTextColor(UiKit.TEXT_MAIN);
        promptIn.setHintTextColor(UiKit.TEXT_SUB);
        promptIn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        promptIn.setBackgroundColor(Color.TRANSPARENT);
        promptIn.setMaxLines(4);
        promptIn.setPadding(UiKit.dp(activity, 4), UiKit.dp(activity, 6), UiKit.dp(activity, 6), UiKit.dp(activity, 6));
        composer.addView(promptIn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout imgBtn = new FrameLayout(activity);
        imgBtn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD, UiKit.BORDER, 12));
        ImageView imgIv = new ImageView(activity);
        imgIv.setImageResource(R.drawable.ic_vec_layers);
        imgIv.setColorFilter(UiKit.ACCENT_GREEN);
        imgBtn.addView(imgIv, new FrameLayout.LayoutParams(UiKit.dp(activity, 16), UiKit.dp(activity, 16), Gravity.CENTER));
        LinearLayout.LayoutParams imLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 34), UiKit.dp(activity, 34));
        imLp.setMarginEnd(UiKit.dp(activity, 6));
        composer.addView(imgBtn, imLp);
        imgBtn.setOnClickListener(v -> {
            android.content.Intent pick = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            activity.startActivityForResult(pick, 9307);
            Toast.makeText(activity, Strings.t(ar, "اختر صورة لتحليلها بالذكاء الاصطناعي", "Pick an image for AI Vision analysis"), Toast.LENGTH_SHORT).show();
        });

        FrameLayout sendBtn = new FrameLayout(activity);
        sendBtn.setBackground(UiKit.rippleRound(activity, UiKit.ACCENT_PURPLE, Color.TRANSPARENT, 14));
        ImageView sendIv = new ImageView(activity);
        sendIv.setImageResource(R.drawable.ic_vec_forward);
        sendIv.setColorFilter(Color.WHITE);
        sendBtn.addView(sendIv, new FrameLayout.LayoutParams(UiKit.dp(activity, 18), UiKit.dp(activity, 18), Gravity.CENTER));
        composer.addView(sendBtn, new LinearLayout.LayoutParams(UiKit.dp(activity, 36), UiKit.dp(activity, 36)));
        host.addView(composer);

        sendBtn.setOnClickListener(v -> {
            String q = promptIn.getText().toString().trim();
            if (q.isEmpty()) return;
            promptIn.setText("");
            appendMessage(sp, "user", q, "");
            renderBubbles.run();

            LinearLayout thinkingBubble = addChatBubble(activity, messagesCol, false,
                    Strings.t(ar, "جاري الاتصال بالمزود...", "Contacting AI provider..."), "", getProvider(activity), ar);
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
            sendBtn.setEnabled(false);

            askAiWithFailoverAsync(activity, sp, q, (ok, reply, providerUsed, modelUsed, tokens) -> {
                sendBtn.setEnabled(true);
                messagesCol.removeView(thinkingBubble);
                String tag = providerUsed.toUpperCase(Locale.ROOT) + " · " + modelUsed;
                appendMessage(sp, "assistant", ok ? reply : ("Error (" + tag + "): " + reply), tag);
                renderBubbles.run();
            });
        });
    }

    private static LinearLayout addChatBubble(
            Activity activity, LinearLayout parent, boolean isUser,
            String text, String time, String modelTag, boolean ar
    ) {
        LinearLayout wrapper = new LinearLayout(activity);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setGravity(isUser ? Gravity.END : Gravity.START);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wLp.bottomMargin = UiKit.dp(activity, 8);
        wrapper.setLayoutParams(wLp);

        LinearLayout bubble = new LinearLayout(activity);
        bubble.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        if (isUser) {
            bg.setColor(UiKit.ACCENT_PURPLE);
            bg.setCornerRadii(new float[]{
                    UiKit.dp(activity, 16), UiKit.dp(activity, 16),
                    UiKit.dp(activity, 16), UiKit.dp(activity, 16),
                    UiKit.dp(activity, 4), UiKit.dp(activity, 4),
                    UiKit.dp(activity, 16), UiKit.dp(activity, 16)
            });
        } else {
            bg.setColor(UiKit.BG_CARD);
            bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
            bg.setCornerRadii(new float[]{
                    UiKit.dp(activity, 16), UiKit.dp(activity, 16),
                    UiKit.dp(activity, 16), UiKit.dp(activity, 16),
                    UiKit.dp(activity, 16), UiKit.dp(activity, 16),
                    UiKit.dp(activity, 4), UiKit.dp(activity, 4)
            });
        }
        bubble.setBackground(bg);
        bubble.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 9), UiKit.dp(activity, 12), UiKit.dp(activity, 9));

        if (!isUser) {
            LinearLayout meta = new LinearLayout(activity);
            meta.setOrientation(LinearLayout.HORIZONTAL);
            meta.setGravity(Gravity.CENTER_VERTICAL);
            ImageView aiIc = new ImageView(activity);
            aiIc.setImageResource(R.drawable.ic_vec_ai);
            aiIc.setColorFilter(UiKit.ACCENT_PURPLE);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 13), UiKit.dp(activity, 13));
            iLp.setMarginEnd(UiKit.dp(activity, 5));
            meta.addView(aiIc, iLp);

            TextView mTv = new TextView(activity);
            mTv.setText(!TextUtils.isEmpty(modelTag) ? modelTag : "AI");
            mTv.setTextColor(UiKit.ACCENT_PURPLE);
            mTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            mTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            meta.addView(mTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView ttsBtn = new TextView(activity);
            ttsBtn.setText(Strings.t(ar, "استماع", "Speak"));
            ttsBtn.setTextColor(UiKit.ACCENT_GREEN);
            ttsBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            ttsBtn.setPadding(UiKit.dp(activity, 8), 0, UiKit.dp(activity, 8), 0);
            ttsBtn.setOnClickListener(v -> speakText(activity, text, ar));
            meta.addView(ttsBtn);

            TextView copyBtn = new TextView(activity);
            copyBtn.setText(Strings.t(ar, "نسخ", "Copy"));
            copyBtn.setTextColor(UiKit.TEXT_SUB);
            copyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            copyBtn.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("AI Reply", text));
                Toast.makeText(activity, Strings.t(ar, "تم النسخ", "Copied"), Toast.LENGTH_SHORT).show();
            });
            meta.addView(copyBtn);
            meta.setPadding(0, 0, 0, UiKit.dp(activity, 4));
            bubble.addView(meta);
        }

        TextView msgTv = new TextView(activity);
        msgTv.setText(text);
        msgTv.setTextColor(isUser ? Color.WHITE : UiKit.TEXT_MAIN);
        msgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        msgTv.setTextIsSelectable(true);
        msgTv.setLineSpacing(UiKit.dp(activity, 2), 1.0f);
        bubble.addView(msgTv);

        if (!TextUtils.isEmpty(time)) {
            TextView tTv = new TextView(activity);
            tTv.setText(time);
            tTv.setTextColor(isUser ? Color.argb(180, 255, 255, 255) : UiKit.TEXT_SUB);
            tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            tTv.setGravity(Gravity.END);
            tTv.setPadding(0, UiKit.dp(activity, 4), 0, 0);
            bubble.addView(tTv);
        }

        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (isUser) bLp.setMarginStart(UiKit.dp(activity, 42));
        else bLp.setMarginEnd(UiKit.dp(activity, 24));
        wrapper.addView(bubble, bLp);
        parent.addView(wrapper);
        return wrapper;
    }

    // ==================== 2. AI HEALTH MONITOR DASHBOARD ====================

    private static void renderHealthMonitorTab(Activity activity, LinearLayout host, SharedPreferences sp, boolean ar, Runnable refresh) {
        String activeProv = getProvider(activity);
        List<String> order = getFallbackOrder(activity);
        String fallbackProv = "—";
        for (String p : order) {
            if (!p.equals(activeProv) && isProviderPermitted(activity, p) && hasKeyOrLocal(sp, p)) {
                fallbackProv = p.toUpperCase(Locale.ROOT);
                break;
            }
        }

        LinearLayout sumCard = UiKit.makeCard(activity, 16, 12);
        TextView sumTv = new TextView(activity);
        sumTv.setText(Strings.t(ar,
                "المزود النشط: " + activeProv.toUpperCase(Locale.ROOT)
                        + "   |   الاحتياطي: " + fallbackProv
                        + "\nإجمالي التوكنز: " + getTotalTokens(activity)
                        + "   |   التبديل التلقائي: " + (isAutoFailoverEnabled(activity) ? "ON" : "OFF"),
                "Active: " + activeProv.toUpperCase(Locale.ROOT)
                        + "   |   Fallback: " + fallbackProv
                        + "\nTotal Tokens: " + getTotalTokens(activity)
                        + "   |   Auto-Failover: " + (isAutoFailoverEnabled(activity) ? "ON" : "OFF")));
        sumTv.setTextColor(UiKit.TEXT_MAIN);
        sumTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        sumCard.addView(sumTv);
        host.addView(sumCard);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brLp.bottomMargin = UiKit.dp(activity, 8);
        btnRow.setLayoutParams(brLp);

        TextView testAllBtn = UiKit.makePill(activity, Strings.t(ar, "فحص جميع المزودين", "Test & Verify All"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        testAllBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams t1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        t1Lp.setMarginEnd(UiKit.dp(activity, 6));
        testAllBtn.setOnClickListener(v -> {
            Toast.makeText(activity, Strings.t(ar, "جاري فحص الاتصال الفعلي بالمزودين...", "Verifying provider endpoints..."), Toast.LENGTH_SHORT).show();
            for (String p : ALL_PROVIDERS) {
                if (hasKeyOrLocal(sp, p) && isProviderPermitted(activity, p)) {
                    testProviderConnectionAsync(activity, sp, p, refresh);
                }
            }
        });
        btnRow.addView(testAllBtn, t1Lp);

        TextView refBtn = UiKit.makePill(activity, Strings.t(ar, "تحديث", "Refresh"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 10);
        refBtn.setGravity(Gravity.CENTER);
        refBtn.setOnClickListener(v -> refresh.run());
        btnRow.addView(refBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.55f));
        host.addView(btnRow);

        for (String p : ALL_PROVIDERS) {
            ProviderHealth h = HEALTH_MAP.get(p);
            if (h == null) continue;
            boolean hasKey = hasKeyOrLocal(sp, p);
            boolean permitted = isProviderPermitted(activity, p);
            int statusCol = "VERIFIED".equals(h.status) ? UiKit.ACCENT_GREEN
                    : ("DEGRADED".equals(h.status) ? UiKit.ACCENT_ORANGE
                    : ("OFFLINE".equals(h.status) ? UiKit.ACCENT_DANGER : UiKit.TEXT_SUB));

            LinearLayout card = UiKit.makeCard(activity, 14, 12);
            LinearLayout top = new LinearLayout(activity);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            TextView name = new TextView(activity);
            name.setText(p.toUpperCase(Locale.ROOT) + (p.equals(activeProv) ? "  [ACTIVE]" : ""));
            name.setTextColor(UiKit.TEXT_MAIN);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            top.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView badge = UiKit.makePill(activity, h.status,
                    UiKit.withAlpha(statusCol, 36), statusCol, statusCol, 9.5f, 8);
            top.addView(badge);
            card.addView(top);

            int rate = h.totalCount > 0 ? Math.round((h.successCount * 100f) / h.totalCount) : 0;
            String maskedKey = maskApiKey(sp.getString(KEY_API_KEY_PREFIX + p, ""));
            String info = "Key: " + (hasKey ? maskedKey : "NOT SET")
                    + "  •  Permitted: " + (permitted ? "YES" : "NO")
                    + "\nLatency: " + (h.latencyMs > 0 ? (h.latencyMs + " ms") : "—")
                    + "  •  HTTP: " + (h.lastHttpCode > 0 ? h.lastHttpCode : "—")
                    + "  •  Success: " + (h.totalCount > 0 ? (rate + "% (" + h.successCount + "/" + h.totalCount + ")") : "—")
                    + "\nLast OK: " + h.lastSuccessAt
                    + (TextUtils.isEmpty(h.verifiedModel) ? "" : "  •  Model: " + h.verifiedModel)
                    + (TextUtils.isEmpty(h.rateLimitInfo) ? "" : "\nLimits: " + h.rateLimitInfo)
                    + (TextUtils.isEmpty(h.lastError) ? "" : "\nLast Err: " + h.lastError);

            TextView det = new TextView(activity);
            det.setText(info);
            det.setTextColor(UiKit.TEXT_SUB);
            det.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            det.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 6));
            card.addView(det);

            TextView testOne = UiKit.makePill(activity,
                    Strings.t(ar, "اختبار الاتصال وتوافق المودل", "Test Connection & Model Check"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 10f, 8);
            testOne.setGravity(Gravity.CENTER);
            testOne.setOnClickListener(v -> {
                Toast.makeText(activity, "Testing " + p + "...", Toast.LENGTH_SHORT).show();
                testProviderConnectionAsync(activity, sp, p, refresh);
            });
            card.addView(testOne);
            host.addView(card);
        }
    }

    // ==================== 3. PROVIDERS, FAILOVER & KEYS TAB ====================

    private static void renderSettingsTab(Activity activity, LinearLayout host, SharedPreferences sp, boolean ar, Runnable refresh) {
        boolean on = isEnabled(activity);
        host.addView(UiKit.makeModernToggleRow(activity, R.drawable.ic_vec_ai, UiKit.ACCENT_GREEN,
                Strings.t(ar, "تفعيل المساعد الذكي", "Enable AI Assistant"),
                Strings.t(ar, "تشغيل أو إيقاف محرك الذكاء الاصطناعي", "Toggle AI assistant features"),
                on, () -> { setEnabled(activity, !on); refresh.run(); }));

        boolean autoFail = isAutoFailoverEnabled(activity);
        host.addView(UiKit.makeModernToggleRow(activity, R.drawable.ic_vec_bolt, UiKit.ACCENT_PURPLE,
                Strings.t(ar, "التبديل التلقائي عند الأعطال (Failover)", "Automatic Provider Failover"),
                Strings.t(ar, "تبديل عند 503 / 429 / Timeout مع حفظ السياق", "Switch on 503/429/timeout keeping context"),
                autoFail, () -> { sp.edit().putBoolean(KEY_AUTO_FAILOVER, !autoFail).apply(); refresh.run(); }));

        boolean localOnly = isLocalOnlyMode(activity);
        host.addView(UiKit.makeModernToggleRow(activity, R.drawable.ic_vec_lock, UiKit.ACCENT_ORANGE,
                Strings.t(ar, "الوضع المحلي فقط (FreeLLMAPI)", "Local-Only AI Mode"),
                Strings.t(ar, "منع إرسال أي طلب لمزودات السحابة", "Restrict AI to local endpoint only"),
                localOnly, () -> { sp.edit().putBoolean(KEY_LOCAL_ONLY, !localOnly).apply(); refresh.run(); }));

        String curProv = getProvider(activity);
        String[][] provs = {
                {"openrouter", "OpenRouter", "https://openrouter.ai/api/v1/chat/completions"},
                {"groq", "Groq (Ultra Fast)", "https://api.groq.com/openai/v1/chat/completions"},
                {"google", "Google AI Studio (Gemini)", "Gemini REST API"},
                {"freellmapi", "FreeLLMAPI (Local/PC)", "http://localhost:31415/v1/chat/completions"},
                {"custom", "Custom OpenAI Endpoint", sp.getString(KEY_BASE_URL, "https://api.openai.com/v1/chat/completions")}
        };
        for (String[] p : provs) {
            boolean sel = p[0].equals(curProv);
            host.addView(UiKit.makeModernToggleRow(activity, R.drawable.ic_vec_network,
                    sel ? UiKit.ACCENT_PURPLE : UiKit.TEXT_SUB,
                    p[1], p[2], sel, () -> {
                        sp.edit().putString(KEY_PROVIDER, p[0]).apply();
                        refresh.run();
                    }));
        }

        boolean perm = sp.getBoolean(KEY_PROV_PERMIT_PREFIX + curProv, true);
        host.addView(UiKit.makeModernToggleRow(activity, R.drawable.ic_vec_shield, UiKit.ACCENT_BLUE,
                Strings.t(ar, "السماح بالتحويل إلى " + curProv, "Allow Failover to " + curProv),
                Strings.t(ar, "تحكم بصلاحية استخدام هذا المزود", "Permit automatic failover to this provider"),
                perm, () -> { sp.edit().putBoolean(KEY_PROV_PERMIT_PREFIX + curProv, !perm).apply(); refresh.run(); }));

        EditText baseIn = new EditText(activity);
        if ("custom".equals(curProv) || "freellmapi".equals(curProv)) {
            baseIn.setHint("Endpoint URL (.../v1/chat/completions)");
            baseIn.setText("freellmapi".equals(curProv)
                    ? sp.getString("ai_freellmapi_url", "http://localhost:31415/v1/chat/completions")
                    : sp.getString(KEY_BASE_URL, "https://api.openai.com/v1/chat/completions"));
            baseIn.setTextColor(UiKit.TEXT_MAIN);
            baseIn.setHintTextColor(UiKit.TEXT_SUB);
            baseIn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
            baseIn.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 9), UiKit.dp(activity, 12), UiKit.dp(activity, 9));
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            bLp.topMargin = UiKit.dp(activity, 6);
            host.addView(baseIn, bLp);
        }

        EditText modelIn = new EditText(activity);
        modelIn.setHint(Strings.t(ar, "المودل (اكتب auto للاختيار التلقائي)", "Model ID (or 'auto')"));
        modelIn.setText(getModel(activity));
        modelIn.setTextColor(UiKit.TEXT_MAIN);
        modelIn.setHintTextColor(UiKit.TEXT_SUB);
        modelIn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
        modelIn.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 9), UiKit.dp(activity, 12), UiKit.dp(activity, 9));
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mLp.topMargin = UiKit.dp(activity, 6);
        mLp.bottomMargin = UiKit.dp(activity, 6);
        host.addView(modelIn, mLp);

        EditText keyIn = new EditText(activity);
        keyIn.setHint(Strings.t(ar, "مفتاح API للمزود الحالي (" + curProv + ")", "API Key for " + curProv));
        keyIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyIn.setText(sp.getString(KEY_API_KEY_PREFIX + curProv, ""));
        keyIn.setTextColor(UiKit.TEXT_MAIN);
        keyIn.setHintTextColor(UiKit.TEXT_SUB);
        keyIn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
        keyIn.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 9), UiKit.dp(activity, 12), UiKit.dp(activity, 9));
        host.addView(keyIn, mLp);

        EditText orderIn = new EditText(activity);
        orderIn.setHint(Strings.t(ar, "ترتيب الأولوية عند العطل (مثال: openrouter,groq,google)", "Fallback order (e.g. openrouter,groq,google)"));
        orderIn.setText(sp.getString(KEY_FALLBACK_ORDER, "openrouter,groq,google,freellmapi,custom"));
        orderIn.setTextColor(UiKit.TEXT_MAIN);
        orderIn.setHintTextColor(UiKit.TEXT_SUB);
        orderIn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
        orderIn.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 9), UiKit.dp(activity, 12), UiKit.dp(activity, 9));
        host.addView(orderIn, mLp);

        EditText exclIn = new EditText(activity);
        exclIn.setHint(Strings.t(ar, "مواقع مستثناة من الذكاء (مثال: bank.com, mail.google.com)", "Excluded domains (comma separated)"));
        exclIn.setText(sp.getString(KEY_EXCLUDED_HOSTS, ""));
        exclIn.setTextColor(UiKit.TEXT_MAIN);
        exclIn.setHintTextColor(UiKit.TEXT_SUB);
        exclIn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
        exclIn.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 9), UiKit.dp(activity, 12), UiKit.dp(activity, 9));
        host.addView(exclIn, mLp);

        TextView save = UiKit.makePill(activity, Strings.t(ar, "حفظ إعدادات AI", "Save AI Config"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 12);
        save.setGravity(Gravity.CENTER);
        save.setOnClickListener(v -> {
            String mdl = modelIn.getText().toString().trim();
            SharedPreferences.Editor ed = sp.edit()
                    .putString(KEY_MODEL, mdl.isEmpty() ? "auto" : mdl)
                    .putString(KEY_API_KEY_PREFIX + curProv, keyIn.getText().toString().trim())
                    .putString(KEY_FALLBACK_ORDER, orderIn.getText().toString().trim())
                    .putString(KEY_EXCLUDED_HOSTS, exclIn.getText().toString().trim());
            if ("custom".equals(curProv)) ed.putString(KEY_BASE_URL, baseIn.getText().toString().trim());
            else if ("freellmapi".equals(curProv)) ed.putString("ai_freellmapi_url", baseIn.getText().toString().trim());
            ed.apply();
            Toast.makeText(activity, Strings.t(ar, "تم حفظ إعدادات الذكاء الاصطناعي", "AI config saved"), Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        host.addView(save);
    }

    // ==================== 4. FAILOVER ENGINE & PAGE TASKS ====================

    public static void confirmAndRunPageTask(Activity activity, String url, String instruction, boolean ar, Runnable refresh) {
        if (isHostExcluded(activity, url)) {
            Toast.makeText(activity, Strings.t(ar, "هذا الموقع مستثنى من الإرسال للذكاء الاصطناعي", "This domain is excluded from AI"), Toast.LENGTH_LONG).show();
            return;
        }
        String prov = getProvider(activity);
        if (isLocalOnlyMode(activity) && !"freellmapi".equals(prov)) {
            Toast.makeText(activity, Strings.t(ar, "الوضع المحلي فقط مفعّل — اختر FreeLLMAPI", "Local-Only mode active — select FreeLLMAPI"), Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(Strings.t(ar, "موافقة إرسال محتوى الصفحة", "Confirm Sending Page Data"))
                .setMessage(Strings.t(ar,
                        "هل توافق على استخراج نص الصفحة الحالية (مع حذف أي حقول حساسة) وإرساله إلى (" + prov + ")؟",
                        "Send sanitized text from this page to (" + prov + ")?"))
                .setPositiveButton(Strings.t(ar, "نعم، أرسل", "Send"), (d, w) -> {
                    Toast.makeText(activity, Strings.t(ar, "جاري تحليل الصفحة...", "Analyzing page..."), Toast.LENGTH_SHORT).show();
                    Executors.newSingleThreadExecutor().execute(() -> {
                        try {
                            String html;
                            try (Response r = HTTP.newCall(new Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()).execute()) {
                                html = r.body() != null ? r.body().string() : "";
                            }
                            String txt = html.replaceAll("(?is)<(script|style|input|form)[^>]*>.*?</\\1>", " ")
                                    .replaceAll("<[^>]+>", " ")
                                    .replaceAll("\\s+", " ").trim();
                            if (txt.length() > 8000) txt = txt.substring(0, 8000);
                            String safeUrl = sanitizeUrlForAi(url);
                            String fullPrompt = instruction + "\n\nURL: " + safeUrl + "\nContent:\n" + txt;
                            SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                            MAIN.post(() -> {
                                appendMessage(sp, "user", instruction + "\n" + safeUrl, "");
                                askAiWithFailoverAsync(activity, sp, fullPrompt, (ok, reply, pUsed, mdl, tokens) -> {
                                    String tag = pUsed.toUpperCase(Locale.ROOT) + " · " + mdl;
                                    appendMessage(sp, "assistant", ok ? reply : ("Error: " + reply), tag);
                                    refresh.run();
                                });
                            });
                        } catch (Throwable t) {
                            MAIN.post(() -> Toast.makeText(activity, t.getMessage(), Toast.LENGTH_SHORT).show());
                        }
                    });
                })
                .setNegativeButton(Strings.t(ar, "إلغاء", "Cancel"), null)
                .show();
    }

    public static void analyzeImageFromUri(Activity activity, Uri uri, boolean ar) {
        if (activity == null || uri == null) return;
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String prov = getProvider(activity);
        String apiKey = sp.getString(KEY_API_KEY_PREFIX + prov, "").trim();
        if (apiKey.isEmpty() && !"freellmapi".equals(prov)) {
            Toast.makeText(activity, Strings.t(ar, "أضف مفتاح API أولاً في تبويب المزودين", "Set API key in Providers first"), Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(activity, Strings.t(ar, "جاري تحليل الصورة بالذكاء الاصطناعي...", "Analyzing image with AI Vision..."), Toast.LENGTH_SHORT).show();
        Executors.newSingleThreadExecutor().execute(() -> {
            try (java.io.InputStream is = activity.getContentResolver().openInputStream(uri)) {
                android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(is);
                if (bmp == null) throw new Exception("Cannot decode image");
                int max = 1024;
                if (bmp.getWidth() > max || bmp.getHeight() > max) {
                    float s = Math.min((float) max / bmp.getWidth(), (float) max / bmp.getHeight());
                    bmp = android.graphics.Bitmap.createScaledBitmap(bmp, Math.round(bmp.getWidth() * s), Math.round(bmp.getHeight() * s), true);
                }
                java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, bos);
                String b64 = android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP);
                String promptText = ar ? "حلل هذه الصورة بالتفصيل واستخرج أي نصوص أو روابط أو عناصر مهمة فيها." : "Analyze this image in detail and extract any visible text, URLs, or key findings.";

                String reply;
                if ("google".equals(prov)) {
                    String model = "auto".equalsIgnoreCase(getModel(activity)) ? "gemini-2.5-flash" : getModel(activity);
                    String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey;
                    JSONObject reqJson = new JSONObject().put("contents", new JSONArray()
                            .put(new JSONObject().put("parts", new JSONArray()
                                    .put(new JSONObject().put("text", promptText))
                                    .put(new JSONObject().put("inlineData", new JSONObject()
                                            .put("mimeType", "image/jpeg")
                                            .put("data", b64))))));
                    Request r = new Request.Builder().url(url)
                            .post(RequestBody.create(reqJson.toString(), MediaType.parse("application/json"))).build();
                    try (Response resp = HTTP.newCall(r).execute()) {
                        String bodyStr = resp.body() != null ? resp.body().string() : "";
                        if (!resp.isSuccessful()) throw new Exception("HTTP " + resp.code() + ": " + trimErr(bodyStr));
                        JSONObject res = new JSONObject(bodyStr);
                        reply = res.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                    }
                } else {
                    String endpoint = "openrouter".equals(prov) ? "https://openrouter.ai/api/v1/chat/completions"
                            : ("groq".equals(prov) ? "https://api.groq.com/openai/v1/chat/completions"
                            : ("freellmapi".equals(prov) ? sp.getString("ai_freellmapi_url", "http://localhost:31415/v1/chat/completions")
                            : sp.getString(KEY_BASE_URL, "https://api.openai.com/v1/chat/completions")));
                    String model = resolveModelForProvider(activity, prov);
                    JSONArray contentArr = new JSONArray()
                            .put(new JSONObject().put("type", "text").put("text", promptText))
                            .put(new JSONObject().put("type", "image_url").put("image_url",
                                    new JSONObject().put("url", "data:image/jpeg;base64," + b64)));
                    JSONObject reqJson = new JSONObject().put("model", model)
                            .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", contentArr)));
                    Request.Builder rb = new Request.Builder().url(endpoint)
                            .post(RequestBody.create(reqJson.toString(), MediaType.parse("application/json")));
                    if (!apiKey.isEmpty()) rb.header("Authorization", "Bearer " + apiKey);
                    try (Response resp = HTTP.newCall(rb.build()).execute()) {
                        String bodyStr = resp.body() != null ? resp.body().string() : "";
                        if (!resp.isSuccessful()) throw new Exception("HTTP " + resp.code() + ": " + trimErr(bodyStr));
                        JSONObject res = new JSONObject(bodyStr);
                        reply = res.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
                    }
                }
                appendMessage(sp, "user", "[Image Analysis]", "");
                appendMessage(sp, "assistant", reply, prov.toUpperCase(Locale.ROOT) + " · Vision");
                MAIN.post(() -> showDialog(activity, "", "", ar));
            } catch (Throwable t) {
                MAIN.post(() -> Toast.makeText(activity, "Vision Error: " + t.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    public interface AiFailoverCallback {
        void onDone(boolean ok, String reply, String providerUsed, String modelUsed, long tokensUsed);
    }

    private static void askAiWithFailoverAsync(Context ctx, SharedPreferences sp, String prompt, AiFailoverCallback cb) {
        askAiWithFailoverAsync(ctx, sp, prompt, null, cb);
    }

    private static void askAiWithFailoverAsync(
            Context ctx,
            SharedPreferences sp,
            String prompt,
            java.util.function.Consumer<String> onTraceLog,
            AiFailoverCallback cb
    ) {
        String primary = getProvider(ctx);
        List<String> candidates = new ArrayList<>();
        if (isProviderPermitted(ctx, primary)) candidates.add(primary);
        if (isAutoFailoverEnabled(ctx)) {
            for (String p : getFallbackOrder(ctx)) {
                if (!candidates.contains(p) && isProviderPermitted(ctx, p) && hasKeyOrLocal(sp, p)) {
                    candidates.add(p);
                }
            }
        }
        if (candidates.isEmpty()) {
            cb.onDone(false, "No permitted AI provider available (check Local-Only mode or API keys).", primary, "none", 0);
            return;
        }

        JSONArray history = loadMessages(sp);
        String systemContext = buildSystemContext(ctx, prompt);
        String requestedModel = getModel(ctx);
        boolean isAutoPool = "auto".equalsIgnoreCase(requestedModel) || requestedModel.trim().isEmpty();

        List<String[]> modelPool = new ArrayList<>();
        for (String prov : candidates) {
            if (isAutoPool) {
                for (String m : getAutoModelsForProvider(sp, prov)) {
                    modelPool.add(new String[]{prov, m});
                }
            } else {
                modelPool.add(new String[]{prov, requestedModel});
            }
        }

        Executors.newSingleThreadExecutor().execute(() -> {
            String lastError = "All providers failed";
            for (String[] pair : modelPool) {
                String prov = pair[0];
                String model = pair[1];
                String apiKey = sp.getString(KEY_API_KEY_PREFIX + prov, "").trim();
                if (apiKey.isEmpty() && !"freellmapi".equals(prov)) {
                    lastError = prov + ": API key not configured";
                    continue;
                }
                // Bounded exponential backoff: max 2 attempts per (provider, model)
                for (int attempt = 0; attempt < 2; attempt++) {
                    if (sAgentStopRequested) {
                        MAIN.post(() -> cb.onDone(false, "Stopped by user", prov, model, 0));
                        return;
                    }
                    if (onTraceLog != null) {
                        final String tryMsg = "Thinking via " + prov.toUpperCase(Locale.ROOT) + " (" + model + ")" + (attempt > 0 ? " [retry]" : "") + "...";
                        MAIN.post(() -> onTraceLog.accept(tryMsg));
                    }
                    ProviderHealth h = HEALTH_MAP.get(prov);
                    if (h != null) h.totalCount++;
                    long t0 = System.currentTimeMillis();
                    try {
                        CallResult res = executeSingleCall(sp, prov, model, apiKey, history, prompt, systemContext);
                        long lat = System.currentTimeMillis() - t0;
                        if (onTraceLog != null) {
                            MAIN.post(() -> onTraceLog.accept("Reply from " + prov.toUpperCase(Locale.ROOT) + " in " + lat + "ms"));
                        }
                        if (h != null) {
                            h.status = "VERIFIED";
                            h.latencyMs = lat;
                            h.lastHttpCode = res.httpCode;
                            h.lastSuccessAt = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
                            h.lastError = "";
                            h.successCount++;
                            h.verifiedModel = model;
                            if (!TextUtils.isEmpty(res.rateLimitInfo)) h.rateLimitInfo = res.rateLimitInfo;
                        }
                        sp.edit().putLong(KEY_TOKENS_USED, sp.getLong(KEY_TOKENS_USED, 0L) + res.tokens).apply();
                        sLastUsedProvider = prov;
                        sLastUsedModel = model;
                        MAIN.post(() -> cb.onDone(true, res.text, prov, model, res.tokens));
                        return;
                    } catch (ProviderCallException ex) {
                        long lat = System.currentTimeMillis() - t0;
                        lastError = prov + " (" + model + "): " + ex.getMessage();
                        if (onTraceLog != null) {
                            final String errTrace = prov.toUpperCase(Locale.ROOT) + " failed: " + ex.getMessage();
                            MAIN.post(() -> onTraceLog.accept(errTrace));
                        }
                        if (h != null) {
                            h.latencyMs = lat;
                            h.lastHttpCode = ex.httpCode;
                            h.lastError = ex.getMessage();
                            h.status = (ex.httpCode == 429 || ex.httpCode == 503) ? "DEGRADED" : "OFFLINE";
                        }
                        if (ex.retryable && attempt == 0) {
                            try { Thread.sleep(500L * (1L << attempt)); } catch (InterruptedException ignored) { break; }
                        } else {
                            break; // move to next (provider, model) in Auto pool
                        }
                    } catch (Throwable t) {
                        lastError = prov + " (" + model + "): " + t.getMessage();
                        if (h != null) {
                            h.status = "OFFLINE";
                            h.lastError = String.valueOf(t.getMessage());
                        }
                        break;
                    }
                }
            }
            final String errOut = lastError;
            MAIN.post(() -> cb.onDone(false, errOut, primary, getModel(ctx), 0));
        });
    }

    private static void testProviderConnectionAsync(Activity activity, SharedPreferences sp, String prov, Runnable refresh) {
        Executors.newSingleThreadExecutor().execute(() -> {
            ProviderHealth h = HEALTH_MAP.get(prov);
            if (h != null) h.totalCount++;
            String apiKey = sp.getString(KEY_API_KEY_PREFIX + prov, "").trim();
            String model = resolveModelForProvider(activity, prov);
            long t0 = System.currentTimeMillis();
            try {
                if (apiKey.isEmpty() && !"freellmapi".equals(prov)) {
                    throw new ProviderCallException(401, "Missing API Key", false);
                }
                CallResult res = executeSingleCall(sp, prov, model, apiKey, new JSONArray(), "Reply with OK", "");
                long lat = System.currentTimeMillis() - t0;
                if (h != null) {
                    h.status = "VERIFIED";
                    h.latencyMs = lat;
                    h.lastHttpCode = res.httpCode;
                    h.lastSuccessAt = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
                    h.lastError = "";
                    h.successCount++;
                    h.verifiedModel = model;
                    if (!TextUtils.isEmpty(res.rateLimitInfo)) h.rateLimitInfo = res.rateLimitInfo;
                }
            } catch (ProviderCallException ex) {
                if (h != null) {
                    h.latencyMs = System.currentTimeMillis() - t0;
                    h.lastHttpCode = ex.httpCode;
                    h.lastError = ex.getMessage();
                    h.status = (ex.httpCode == 429 || ex.httpCode == 503) ? "DEGRADED" : "OFFLINE";
                }
            } catch (Throwable t) {
                if (h != null) {
                    h.status = "OFFLINE";
                    h.lastError = String.valueOf(t.getMessage());
                }
            }
            MAIN.post(refresh);
        });
    }

    private static final class CallResult {
        final String text;
        final long tokens;
        final int httpCode;
        final String rateLimitInfo;
        CallResult(String text, long tokens, int httpCode, String rateLimitInfo) {
            this.text = text;
            this.tokens = tokens;
            this.httpCode = httpCode;
            this.rateLimitInfo = rateLimitInfo;
        }
    }

    private static final class ProviderCallException extends Exception {
        final int httpCode;
        final boolean retryable;
        ProviderCallException(int httpCode, String msg, boolean retryable) {
            super(msg);
            this.httpCode = httpCode;
            this.retryable = retryable;
        }
    }

    private static CallResult executeSingleCall(
            SharedPreferences sp, String prov, String model, String apiKey, JSONArray history, String prompt, String systemContext
    ) throws Exception {
        try {
            if ("google".equals(prov)) {
                String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey;
                JSONArray contents = new JSONArray();
                int start = Math.max(0, history.length() - 8);
                for (int i = start; i < history.length(); i++) {
                    JSONObject m = history.optJSONObject(i);
                    if (m == null) continue;
                    String r = "assistant".equals(m.optString("role")) ? "model" : "user";
                    contents.put(new JSONObject().put("role", r).put("parts", new JSONArray()
                            .put(new JSONObject().put("text", m.optString("text")))));
                }
                if (contents.length() == 0) {
                    contents.put(new JSONObject().put("role", "user").put("parts", new JSONArray()
                            .put(new JSONObject().put("text", prompt))));
                }
                JSONObject reqJson = new JSONObject().put("contents", contents);
                if (systemContext != null && !systemContext.isEmpty()) {
                    reqJson.put("systemInstruction", new JSONObject().put("parts", new JSONArray()
                            .put(new JSONObject().put("text", systemContext))));
                }
                Request r = new Request.Builder().url(url)
                        .post(RequestBody.create(reqJson.toString(), MediaType.parse("application/json"))).build();
                try (Response resp = HTTP.newCall(r).execute()) {
                    int code = resp.code();
                    String bodyStr = resp.body() != null ? resp.body().string() : "";
                    if (code == 503 || code == 429) {
                        throw new ProviderCallException(code, "HTTP " + code + " temporary limit/unavailable", true);
                    }
                    if (!resp.isSuccessful()) {
                        throw new ProviderCallException(code, "HTTP " + code + ": " + trimErr(bodyStr), false);
                    }
                    JSONObject res = new JSONObject(bodyStr);
                    String text = res.getJSONArray("candidates").getJSONObject(0)
                            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                    long tok = res.has("usageMetadata") ? res.getJSONObject("usageMetadata").optLong("totalTokenCount", 0) : 0;
                    return new CallResult(text, tok, code, "");
                }
            } else {
                String endpoint = "openrouter".equals(prov) ? "https://openrouter.ai/api/v1/chat/completions"
                        : ("groq".equals(prov) ? "https://api.groq.com/openai/v1/chat/completions"
                        : ("freellmapi".equals(prov) ? sp.getString("ai_freellmapi_url", "http://localhost:31415/v1/chat/completions")
                        : sp.getString(KEY_BASE_URL, "https://api.openai.com/v1/chat/completions")));
                JSONArray messages = new JSONArray();
                if (systemContext != null && !systemContext.isEmpty()) {
                    messages.put(new JSONObject().put("role", "system").put("content", systemContext));
                }
                int start = Math.max(0, history.length() - 10);
                for (int i = start; i < history.length(); i++) {
                    JSONObject m = history.optJSONObject(i);
                    if (m == null) continue;
                    messages.put(new JSONObject()
                            .put("role", m.optString("role", "user"))
                            .put("content", m.optString("text", "")));
                }
                if (messages.length() == 0) {
                    messages.put(new JSONObject().put("role", "user").put("content", prompt));
                }
                JSONObject reqJson = new JSONObject().put("model", model).put("messages", messages);
                Request.Builder rb = new Request.Builder().url(endpoint)
                        .post(RequestBody.create(reqJson.toString(), MediaType.parse("application/json")));
                if (!apiKey.isEmpty()) rb.header("Authorization", "Bearer " + apiKey);
                try (Response resp = HTTP.newCall(rb.build()).execute()) {
                    int code = resp.code();
                    String bodyStr = resp.body() != null ? resp.body().string() : "";
                    String remReq = resp.header("x-ratelimit-remaining-requests", "");
                    String remTok = resp.header("x-ratelimit-remaining-tokens", "");
                    String rl = (!remReq.isEmpty() || !remTok.isEmpty())
                            ? ("Req left: " + remReq + "  Tok left: " + remTok).trim() : "";
                    if (code == 503 || code == 429) {
                        throw new ProviderCallException(code, "HTTP " + code + " rate limit/unavailable", true);
                    }
                    if (!resp.isSuccessful()) {
                        throw new ProviderCallException(code, "HTTP " + code + ": " + trimErr(bodyStr), false);
                    }
                    JSONObject res = new JSONObject(bodyStr);
                    String text = res.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
                    long tok = res.has("usage") ? res.getJSONObject("usage").optLong("total_tokens", 0) : 0;
                    return new CallResult(text, tok, code, rl);
                }
            }
        } catch (SocketTimeoutException | ConnectException | UnknownHostException netEx) {
            throw new ProviderCallException(0, "Network timeout/unreachable", true);
        }
    }

    private static String[] getAutoModelsForProvider(SharedPreferences sp, String prov) {
        if ("openrouter".equals(prov)) {
            return new String[]{
                    "openrouter/free",
                    "meta-llama/llama-3.3-70b-instruct:free",
                    "google/gemini-2.0-flash-exp:free",
                    "qwen/qwen-2.5-72b-instruct:free"
            };
        }
        if ("groq".equals(prov)) {
            return new String[]{
                    "llama-3.3-70b-versatile",
                    "llama-3.1-8b-instant",
                    "mixtral-8x7b-32768"
            };
        }
        if ("google".equals(prov)) {
            return new String[]{
                    "gemini-2.5-flash",
                    "gemini-2.0-flash"
            };
        }
        if ("custom".equals(prov)) {
            String cm = sp.getString("ai_custom_model", "auto").trim();
            return new String[]{cm.isEmpty() ? "auto" : cm};
        }
        return new String[]{"auto"};
    }

    private static boolean isPromptAboutApp(String prompt) {
        if (prompt == null || prompt.trim().isEmpty()) return false;
        String p = prompt.toLowerCase(Locale.ROOT);
        String[] triggers = {
                "msfvenome", "تطبيق", "التطبيق", "ثيم", "المظهر", "theme", "dns", "vpn",
                "shizuwall", "shield", "system", "portal", "osint", "vault", "virustotal",
                "رام", "ram", "كاش", "cache", "تبويب", "صفحة", "شاشة", "إعداد", "اعداد",
                "setting", "ghost", "etp", "cf_fix", "raw", "language", "لغة", "اللغة",
                "انقلني", "حولني", "افتح", "شغل", "أوقف", "اوقف", "غير", "غيّر", "فرغ", "نظف",
                "app action", "nav.", "settings."
        };
        for (String t : triggers) {
            if (p.contains(t)) return true;
        }
        return false;
    }

    private static String buildSystemContext(Context ctx, String userPrompt) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are MSFVENOME AI Assistant.\n");
        if (sAppBridge != null && (sCurrentSection != 5 || isPromptAboutApp(userPrompt))) {
            try {
                String ctxInfo = sAppBridge.getScreenContext(sCurrentSection);
                if (ctxInfo != null && !ctxInfo.trim().isEmpty()) {
                    sb.append("\n[CURRENT SCREEN CONTEXT]\n").append(ctxInfo.trim()).append("\n");
                }
            } catch (Throwable ignored) {}
            if (isPromptAboutApp(userPrompt)) {
                sb.append("\n[APP ACTION BRIDGE — ONLY BECAUSE USER ASKED ABOUT THE APP]\n")
                  .append("Execute the user's requested MSFVENOME action using [APP_ACTION]action[/APP_ACTION]:\n")
                  .append("- Read: system.status | shield.status | portal.current | settings.list | osint.vt:<target>\n")
                  .append("- Navigate: nav.tab:<shield|system|portal|settings|osint|ai> | nav.dialog:<themes|photo_look|whatsnew|about|app_settings|plugins|ai_health|vault|cookies|totp|zk_backup|app_lock|tabs|history|workspaces|hardware|webview_flags|branding|perm_monitor|security_auditor|threat_intel|exif_shredder|lan_scanner|leak_auditor|wireless_radar|playbooks|traffic_monitor|vpn_controller|portal_shield|private_dns|shizuwall|sandbox_id|pro_shizuku|shizuku_panel|app_manager|power_center|battery_hal|fstrim_art|display_anims|quick_macros|apk_integrity|work_sandbox|osint_center>\n")
                  .append("- Settings: settings.theme:<amoled|obsidian|cyber_neon|nordic_slate|crimson_ops|material_you|liquid_glass|frosted_glass|full_gray|minimal_light> | settings.lang:<ar|en> | settings.set:<ghost_mode|cf_fix|raw_mode|clean_links|isolated_tabs|etp_strict|private_links|privacy_screen|clipboard_wipe|desktop_ua|daily_mode|local_pcap>=<on|off>\n")
                  .append("- Controls: system.purge_ram | system.clean_cache | system.wipe_trace | system.shizuku_autostart | shield.vpn_on | shield.vpn_off | shield.dns:<adguard|cloudflare|quad9|auto|off> | portal.open:<url>\n");
            }
        }
        if (isKeepMemoryEnabled(ctx)) {
            List<String> facts = getMemoryFactsPublic(ctx);
            if (!facts.isEmpty()) {
                sb.append("\n[PERSISTENT USER MEMORY]\n");
                for (String f : facts) sb.append("- ").append(f).append("\n");
            }
            sb.append("\nIf the user shares an important personal preference, device detail, or ongoing goal to remember across future chats, add a concise tag [MEMORY]fact here[/MEMORY] at the end of your reply.\n");
        }
        if (isShizukuAgentEnabled(ctx)) {
            sb.append("\n[SHIZUKU AGENT MODE ENABLED]\n")
              .append("You ARE connected to the device's Android ADB shell via Shizuku (uid=2000).\n")
              .append("CAPABILITIES (uid=2000 CAN do all of these without root):\n")
              .append("- Inspect device, storage, RAM, battery, processes, logs, packages (`pm list packages --user 0`).\n")
              .append("- Uninstall apps for the main user (`pm uninstall --user 0 <package>`), disable bloatware (`pm disable-user --user 0 <package>`), force-stop (`am force-stop <package>`), clear cache/data (`pm clear --user 0 <package>`), grant/revoke permissions (`pm grant` / `pm revoke`), change settings (`settings put ...`), launch apps (`am start ...`).\n")
              .append("CRITICAL RULES:\n")
              .append("- NEVER start commands with 'adb shell', 'adb ', 'rish -c', or 'su'. Write the command directly inside [SHIZUKU_CMD]...[/SHIZUKU_CMD].\n")
              .append("- NEVER say you cannot uninstall apps or control the phone! For uninstalling, ALWAYS use `pm uninstall --user 0 <package>` (without '-y'). If you don't know the exact package name, first run `[SHIZUKU_CMD]pm list packages --user 0 | grep -i <keyword>[/SHIZUKU_CMD]`.\n")
              .append("- Only if `pm uninstall --user 0 <package>` itself fails for a secondary profile (like user 150 Work/Private Space), explain that specific profile restriction.\n");
            if (isShizukuAutoLoopEnabled(ctx)) {
                sb.append("Auto-Loop is ON: safe read-only commands (ls, cat, df, free, ps, getprop, dumpsys, pm list, settings get, ip, logcat -d, uname, id) run automatically and return output to you so you can continue step-by-step. When finished, give your final answer WITHOUT [SHIZUKU_CMD] and end with [AGENT_DONE]. Write/uninstall commands show an approval button to the user.\n");
            }
        }
        return sb.toString().trim();
    }

    private static String resolveModelForProvider(Context ctx, String prov) {
        String model = getModel(ctx);
        if (!"auto".equalsIgnoreCase(model) && !model.isEmpty()) return model;
        if ("openrouter".equals(prov)) return "openrouter/free";
        if ("groq".equals(prov)) return "llama-3.3-70b-versatile";
        if ("google".equals(prov)) return "gemini-2.5-flash";
        return "auto";
    }

    private static boolean hasKeyOrLocal(SharedPreferences sp, String prov) {
        if ("freellmapi".equals(prov)) return true;
        return !sp.getString(KEY_API_KEY_PREFIX + prov, "").trim().isEmpty();
    }

    private static String maskApiKey(String key) {
        if (key == null || key.trim().isEmpty()) return "NONE";
        String k = key.trim();
        if (k.length() <= 8) return "****";
        return k.substring(0, 4) + "..." + k.substring(k.length() - 4);
    }

    private static String trimErr(String s) {
        if (s == null) return "";
        String c = s.replaceAll("\\s+", " ").trim();
        return c.length() > 140 ? c.substring(0, 140) + "..." : c;
    }

    private static String sanitizeUrlForAi(String url) {
        try {
            Uri u = Uri.parse(url);
            return u.getScheme() + "://" + u.getHost() + (u.getPath() != null ? u.getPath() : "");
        } catch (Throwable ignored) {
            return url;
        }
    }

    private static String extractHost(String url) {
        try {
            String h = Uri.parse(url).getHost();
            return h == null ? "" : h.toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static void speakText(Activity activity, String text, boolean ar) {
        if (TextUtils.isEmpty(text)) return;
        if (sTts != null) {
            sTts.stop();
        }
        sTts = new TextToSpeech(activity.getApplicationContext(), status -> {
            if (status == TextToSpeech.SUCCESS && sTts != null) {
                sTts.setLanguage(ar ? new Locale("ar") : Locale.US);
                String chunk = text.length() > 3500 ? text.substring(0, 3500) : text;
                sTts.speak(chunk, TextToSpeech.QUEUE_FLUSH, null, "ai_tts");
            }
        });
    }

    private static JSONArray loadSessionsArray(SharedPreferences sp) {
        try {
            String raw = sp.getString(KEY_SESSIONS_JSON, "");
            if (raw.isEmpty()) {
                JSONArray arr = new JSONArray();
                JSONArray legacy = new JSONArray(sp.getString(KEY_HISTORY, "[]"));
                JSONObject def = new JSONObject()
                        .put("id", "default")
                        .put("title", "Main Chat")
                        .put("updatedAt", System.currentTimeMillis())
                        .put("messages", legacy);
                arr.put(def);
                sp.edit().putString(KEY_SESSIONS_JSON, arr.toString())
                        .putString(KEY_ACTIVE_SESSION, "default").apply();
                return arr;
            }
            JSONArray arr = new JSONArray(raw);
            if (arr.length() == 0) {
                arr.put(new JSONObject().put("id", "default").put("title", "Main Chat")
                        .put("updatedAt", System.currentTimeMillis()).put("messages", new JSONArray()));
                sp.edit().putString(KEY_SESSIONS_JSON, arr.toString())
                        .putString(KEY_ACTIVE_SESSION, "default").apply();
            }
            return arr;
        } catch (Throwable ignored) {
            JSONArray fallback = new JSONArray();
            try {
                fallback.put(new JSONObject().put("id", "default").put("title", "Main Chat")
                        .put("updatedAt", System.currentTimeMillis()).put("messages", new JSONArray()));
            } catch (Throwable ignored2) {}
            return fallback;
        }
    }

    public static String getActiveSessionIdPublic(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray sessions = loadSessionsArray(sp);
        String active = sp.getString(KEY_ACTIVE_SESSION, "default");
        for (int i = 0; i < sessions.length(); i++) {
            JSONObject s = sessions.optJSONObject(i);
            if (s != null && active.equals(s.optString("id"))) return active;
        }
        String firstId = sessions.optJSONObject(0) != null ? sessions.optJSONObject(0).optString("id", "default") : "default";
        sp.edit().putString(KEY_ACTIVE_SESSION, firstId).apply();
        return firstId;
    }

    public static List<com.agy.devhub.compose.AiSessionSummary> getChatSessionsPublic(Context ctx) {
        List<com.agy.devhub.compose.AiSessionSummary> out = new ArrayList<>();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray sessions = loadSessionsArray(sp);
        for (int i = 0; i < sessions.length(); i++) {
            JSONObject s = sessions.optJSONObject(i);
            if (s == null) continue;
            JSONArray msgs = s.optJSONArray("messages");
            out.add(new com.agy.devhub.compose.AiSessionSummary(
                    s.optString("id", "default"),
                    s.optString("title", "Chat"),
                    msgs != null ? msgs.length() : 0
            ));
        }
        return out;
    }

    public static String createNewSessionPublic(Context ctx, String title) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray sessions = loadSessionsArray(sp);
        String id = "sess_" + System.currentTimeMillis();
        try {
            JSONObject obj = new JSONObject()
                    .put("id", id)
                    .put("title", (title == null || title.trim().isEmpty()) ? "New Chat" : title.trim())
                    .put("updatedAt", System.currentTimeMillis())
                    .put("messages", new JSONArray());
            JSONArray next = new JSONArray();
            next.put(obj);
            for (int i = 0; i < sessions.length() && i < 19; i++) {
                next.put(sessions.get(i));
            }
            sp.edit().putString(KEY_SESSIONS_JSON, next.toString())
                    .putString(KEY_ACTIVE_SESSION, id).apply();
        } catch (Throwable ignored) {}
        return id;
    }

    public static void switchSessionPublic(Context ctx, String sessionId) {
        if (sessionId == null || sessionId.isEmpty()) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ACTIVE_SESSION, sessionId).apply();
    }

    public static void deleteSessionPublic(Context ctx, String sessionId) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray sessions = loadSessionsArray(sp);
        JSONArray next = new JSONArray();
        for (int i = 0; i < sessions.length(); i++) {
            JSONObject s = sessions.optJSONObject(i);
            if (s != null && !sessionId.equals(s.optString("id"))) next.put(s);
        }
        try {
            if (next.length() == 0) {
                next.put(new JSONObject().put("id", "default").put("title", "Main Chat")
                        .put("updatedAt", System.currentTimeMillis()).put("messages", new JSONArray()));
            }
            String active = sp.getString(KEY_ACTIVE_SESSION, "default");
            if (sessionId.equals(active)) {
                active = next.getJSONObject(0).optString("id", "default");
            }
            sp.edit().putString(KEY_SESSIONS_JSON, next.toString())
                    .putString(KEY_ACTIVE_SESSION, active).apply();
        } catch (Throwable ignored) {}
    }

    public static String exportActiveSessionToFile(Context ctx) throws Exception {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray arr = loadMessages(sp);
        StringBuilder sb = new StringBuilder();
        sb.append("# MSFVENOME AI Chat Export\n\n");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String role = "user".equals(o.optString("role")) ? "USER" : ("AI (" + o.optString("model", "") + ")");
            sb.append("### ").append(role).append(" [").append(o.optString("time", "")).append("]\n");
            sb.append(o.optString("text", "")).append("\n");
            String cmd = o.optString("shizukuCmd", "");
            if (!cmd.isEmpty()) sb.append("\n```sh\n").append(cmd).append("\n```\n");
            sb.append("\n---\n\n");
        }
        return exportReplyToFile(ctx, sb.toString());
    }

    public static void appendShizukuResultPublic(Context ctx, String cmd, boolean ok, int exitCode, String output) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String trimmed = output == null ? "" : output.trim();
        if (trimmed.length() > 1600) trimmed = trimmed.substring(0, 1600) + "\n...(truncated)";
        String msg = "$ " + cmd + "\n[exit " + exitCode + (ok ? " OK]" : " ERR]") + "\n" + trimmed;
        appendMessage(sp, "assistant", msg, "SHIZUKU · uid=2000", "", "", "");
    }

    public static List<com.agy.devhub.compose.AiChatBubbleItem> getHistoryListPublic(Context ctx) {
        List<com.agy.devhub.compose.AiChatBubbleItem> out = new ArrayList<>();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray arr = loadMessages(sp);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            out.add(new com.agy.devhub.compose.AiChatBubbleItem(
                    "msg_" + i + "_" + o.optString("time", ""),
                    "user".equals(o.optString("role", "user")),
                    o.optString("text", ""),
                    o.optString("time", ""),
                    o.optString("model", ""),
                    o.optString("img", ""),
                    o.optString("att", ""),
                    o.optString("shizukuCmd", ""),
                    o.optString("appAction", "")
            ));
        }
        return out;
    }

    public static void clearHistoryPublic(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            String activeId = getActiveSessionIdPublic(ctx);
            JSONArray sessions = loadSessionsArray(sp);
            for (int i = 0; i < sessions.length(); i++) {
                JSONObject s = sessions.optJSONObject(i);
                if (s != null && activeId.equals(s.optString("id"))) {
                    s.put("messages", new JSONArray());
                    break;
                }
            }
            sp.edit().putString(KEY_SESSIONS_JSON, sessions.toString()).putString(KEY_HISTORY, "[]").apply();
        } catch (Throwable ignored) {}
    }

    public static void speakTextPublic(Activity a, String text, boolean ar) {
        speakText(a, text, ar);
    }

    public static String exportReplyToFile(Context ctx, String text) throws Exception {
        java.io.File dir = new java.io.File(
                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
                "MSFVENOME_AI");
        if (!dir.exists() && !dir.mkdirs()) {
            dir = new java.io.File(ctx.getExternalFilesDir(null), "MSFVENOME_AI");
            if (!dir.exists()) dir.mkdirs();
        }
        String ext = (text != null && text.trim().startsWith("{")) ? ".json" : ".md";
        java.io.File out = new java.io.File(dir, "ai_output_" + System.currentTimeMillis() + ext);
        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
            fos.write((text != null ? text : "").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return out.getAbsolutePath();
    }

    public static void sendStandalonePromptAsync(
            Activity activity,
            String prompt,
            Uri imageUri,
            String fileLabel,
            String fileText,
            Runnable onUpdated
    ) {
        sendStandalonePromptAsync(activity, prompt, imageUri, fileLabel, fileText, null, null, onUpdated);
    }

    public static void sendStandalonePromptAsync(
            Activity activity,
            String prompt,
            Uri imageUri,
            String fileLabel,
            String fileText,
            ShizukuHelper shizukuHelper,
            java.util.function.Consumer<String> onStepStatus,
            Runnable onUpdated
    ) {
        sendStandalonePromptAsync(activity, prompt, imageUri, fileLabel, fileText, shizukuHelper, onStepStatus, null, onUpdated);
    }

    public static void sendStandalonePromptAsync(
            Activity activity,
            String prompt,
            Uri imageUri,
            String fileLabel,
            String fileText,
            ShizukuHelper shizukuHelper,
            java.util.function.Consumer<String> onStepStatus,
            java.util.function.Consumer<String> onTraceLog,
            Runnable onUpdated
    ) {
        sAgentStopRequested = false;
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String attLabel = imageUri != null ? "Image Attached" : (fileLabel != null ? fileLabel : "");
        appendMessage(sp, "user", prompt.isEmpty() ? ("Analyze " + attLabel) : prompt, "", "", attLabel);
        MAIN.post(onUpdated);

        if (imageUri != null) {
            Executors.newSingleThreadExecutor().execute(() -> {
                try (java.io.InputStream is = activity.getContentResolver().openInputStream(imageUri)) {
                    android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeStream(is);
                    if (bmp == null) throw new Exception("Cannot decode image");
                    int max = 1024;
                    if (bmp.getWidth() > max || bmp.getHeight() > max) {
                        float s = Math.min((float) max / bmp.getWidth(), (float) max / bmp.getHeight());
                        bmp = android.graphics.Bitmap.createScaledBitmap(bmp, Math.round(bmp.getWidth() * s), Math.round(bmp.getHeight() * s), true);
                    }
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, bos);
                    String b64 = android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP);

                    String prov = getProvider(activity);
                    String apiKey = sp.getString(KEY_API_KEY_PREFIX + prov, "").trim();
                    if (apiKey.isEmpty() && !"freellmapi".equals(prov)) throw new Exception("Missing API Key for " + prov);
                    String q = prompt.isEmpty() ? "Analyze this image in detail." : prompt;
                    String reply;
                    if ("google".equals(prov)) {
                        String model = "auto".equalsIgnoreCase(getModel(activity)) ? "gemini-2.5-flash" : getModel(activity);
                        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey;
                        JSONObject reqJson = new JSONObject().put("contents", new JSONArray()
                                .put(new JSONObject().put("parts", new JSONArray()
                                        .put(new JSONObject().put("text", q))
                                        .put(new JSONObject().put("inlineData", new JSONObject()
                                                .put("mimeType", "image/jpeg")
                                                .put("data", b64))))));
                        Request r = new Request.Builder().url(url)
                                .post(RequestBody.create(reqJson.toString(), MediaType.parse("application/json"))).build();
                        try (Response resp = HTTP.newCall(r).execute()) {
                            String bodyStr = resp.body() != null ? resp.body().string() : "";
                            if (!resp.isSuccessful()) throw new Exception("HTTP " + resp.code() + ": " + trimErr(bodyStr));
                            JSONObject res = new JSONObject(bodyStr);
                            reply = res.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                        }
                    } else {
                        String endpoint = "openrouter".equals(prov) ? "https://openrouter.ai/api/v1/chat/completions"
                                : ("groq".equals(prov) ? "https://api.groq.com/openai/v1/chat/completions"
                                : ("freellmapi".equals(prov) ? sp.getString("ai_freellmapi_url", "http://localhost:31415/v1/chat/completions")
                                : sp.getString(KEY_BASE_URL, "https://api.openai.com/v1/chat/completions")));
                        String model = resolveModelForProvider(activity, prov);
                        JSONArray contentArr = new JSONArray()
                                .put(new JSONObject().put("type", "text").put("text", q))
                                .put(new JSONObject().put("type", "image_url").put("image_url",
                                        new JSONObject().put("url", "data:image/jpeg;base64," + b64)));
                        JSONObject reqJson = new JSONObject().put("model", model)
                                .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", contentArr)));
                        Request.Builder rb = new Request.Builder().url(endpoint)
                                .post(RequestBody.create(reqJson.toString(), MediaType.parse("application/json")));
                        if (!apiKey.isEmpty()) rb.header("Authorization", "Bearer " + apiKey);
                        try (Response resp = HTTP.newCall(rb.build()).execute()) {
                            String bodyStr = resp.body() != null ? resp.body().string() : "";
                            if (!resp.isSuccessful()) throw new Exception("HTTP " + resp.code() + ": " + trimErr(bodyStr));
                            JSONObject res = new JSONObject(bodyStr);
                            reply = res.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
                        }
                    }
                    appendMessage(sp, "assistant", reply, prov.toUpperCase(Locale.ROOT) + " · Vision", "", "");
                } catch (Throwable t) {
                    appendMessage(sp, "assistant", "Vision Error: " + t.getMessage(), "ERROR", "", "");
                }
                MAIN.post(onUpdated);
            });
            return;
        }

        String combinedPrompt = (fileText != null && !fileText.isEmpty())
                ? (prompt + "\n\n[Attached File: " + fileLabel + "]\n" + fileText)
                : prompt;

        runAgentTurnAsync(activity, sp, combinedPrompt, shizukuHelper, 1, MAX_AGENT_STEPS, onStepStatus, onTraceLog, onUpdated);
    }

    private static void runAgentTurnAsync(
            Activity activity,
            SharedPreferences sp,
            String prompt,
            ShizukuHelper shizukuHelper,
            int step,
            int maxSteps,
            java.util.function.Consumer<String> onStepStatus,
            java.util.function.Consumer<String> onTraceLog,
            Runnable onDone
    ) {
        if (sAgentStopRequested) {
            if (onStepStatus != null) MAIN.post(() -> onStepStatus.accept(""));
            MAIN.post(onDone);
            return;
        }
        if (onStepStatus != null && isShizukuAgentEnabled(activity) && isShizukuAutoLoopEnabled(activity)) {
            MAIN.post(() -> onStepStatus.accept("Agent Step " + step + "/" + maxSteps + "..."));
        }
        if (onTraceLog != null) {
            MAIN.post(() -> onTraceLog.accept("Step " + step + "/" + maxSteps + ": analyzing request..."));
        }
        askAiWithFailoverAsync(activity, sp, prompt, onTraceLog, (ok, reply, pUsed, mdl, tok) -> {
            String tag = pUsed.toUpperCase(Locale.ROOT) + " · " + mdl;
            String cleanText = ok ? reply : ("Error (" + tag + "): " + reply);
            String shizukuCmd = "";
            String appAction = "";
            boolean agentDone = false;
            if (ok && cleanText != null) {
                java.util.regex.Matcher memM = java.util.regex.Pattern
                        .compile("\\[\\s*MEMORY\\s*\\](.*?)\\[\\s*/\\s*MEMORY\\s*\\]", java.util.regex.Pattern.DOTALL | java.util.regex.Pattern.CASE_INSENSITIVE)
                        .matcher(cleanText);
                while (memM.find()) {
                    addMemoryFactPublic(activity, memM.group(1));
                }
                cleanText = memM.replaceAll("").trim();

                if (cleanText.contains("[AGENT_DONE]")) {
                    agentDone = true;
                    cleanText = cleanText.replace("[AGENT_DONE]", "").trim();
                }

                List<String> allActions = extractAllAppActions(cleanText);
                List<String> autoApply = new ArrayList<>();
                for (String a : allActions) {
                    if (!isReadOnlyAppAction(a) && isPromptAboutApp(prompt)) {
                        autoApply.add(a);
                    } else if (appAction.isEmpty()) {
                        appAction = a;
                    }
                }
                cleanText = cleanText.replaceAll("(?is)\\[\\s*APP_ACTION\\s*\\].*?\\[\\s*/\\s*APP_ACTION\\s*\\]", "").trim();
                cleanText = cleanText.replaceAll("(?is)\\[\\s*APP_ACTION\\s*\\][^\\r\\n]*", "").trim();

                shizukuCmd = extractShizukuCommand(cleanText, isShizukuAgentEnabled(activity));
                cleanText = cleanText.replaceAll("(?is)\\[\\s*SHIZUKU_CMD\\s*\\].*?\\[\\s*/\\s*SHIZUKU_CMD\\s*\\]", "").trim();
                cleanText = cleanText.replaceAll("(?is)\\[\\s*SHIZUKU_CMD\\s*\\][^\\r\\n]*", "").trim();
                cleanText = cleanText.replaceAll("(?is)\\[\\s*/\\s*SHIZUKU_CMD\\s*\\]", "").trim();
            }
            appendMessage(sp, "assistant", cleanText, tag, "", "", shizukuCmd, appAction);

            if (ok && sAppBridge != null && isPromptAboutApp(prompt)) {
                List<String> execNow = extractAllAppActions(reply);
                for (String act : execNow) {
                    if (!isReadOnlyAppAction(act)) {
                        if (onTraceLog != null) {
                            MAIN.post(() -> onTraceLog.accept("Applying: " + act));
                        }
                        MAIN.post(() -> sAppBridge.executeWriteAction(act, res -> {
                            appendAppActionResultPublic(activity, act, res);
                            MAIN.post(onDone);
                        }));
                    }
                }
            }

            boolean canAutoAppRead = ok && !agentDone && !sAgentStopRequested
                    && !appAction.isEmpty()
                    && step < maxSteps
                    && sAppBridge != null
                    && isReadOnlyAppAction(appAction);

            if (canAutoAppRead) {
                final String actToRun = appAction;
                if (onStepStatus != null) {
                    MAIN.post(() -> onStepStatus.accept("Step " + step + "/" + maxSteps + ": " + actToRun));
                }
                if (onTraceLog != null) {
                    MAIN.post(() -> onTraceLog.accept("Running App Action: " + actToRun));
                }
                MAIN.post(onDone);
                Executors.newSingleThreadExecutor().execute(() -> {
                    String out = "";
                    try {
                        out = sAppBridge.executeReadAction(actToRun);
                    } catch (Throwable t) {
                        out = "Action error: " + t.getMessage();
                    }
                    final String safeOut = out == null ? "" : out.trim();
                    appendAppActionResultPublic(activity, actToRun, safeOut);
                    if (onTraceLog != null) {
                        MAIN.post(() -> onTraceLog.accept("App Action done -> analyzing result..."));
                    }
                    if (sAgentStopRequested) {
                        if (onStepStatus != null) MAIN.post(() -> onStepStatus.accept(""));
                        MAIN.post(onDone);
                        return;
                    }
                    String snippet = safeOut.length() > 2000 ? safeOut.substring(0, 2000) + "\n...(truncated)" : safeOut;
                    String nextPrompt = "App action executed: `" + actToRun + "`.\nOutput:\n" + snippet
                            + "\nAnalyze this output and either propose the next [APP_ACTION] / [SHIZUKU_CMD] or give the final answer with [AGENT_DONE].";
                    runAgentTurnAsync(activity, sp, nextPrompt, shizukuHelper, step + 1, maxSteps, onStepStatus, onTraceLog, onDone);
                });
                return;
            }

            boolean canAutoRun = ok && !agentDone && !sAgentStopRequested
                    && isShizukuAgentEnabled(activity)
                    && isShizukuAutoLoopEnabled(activity)
                    && !shizukuCmd.isEmpty()
                    && step < maxSteps
                    && shizukuHelper != null && shizukuHelper.hasShizukuPermission()
                    && isSafeReadOnlyShizukuCommand(shizukuCmd);

            if (canAutoRun) {
                final String cmdToRun = shizukuCmd;
                if (onStepStatus != null) {
                    MAIN.post(() -> onStepStatus.accept("Step " + step + "/" + maxSteps + ": " + cmdToRun));
                }
                if (onTraceLog != null) {
                    MAIN.post(() -> onTraceLog.accept("Running Shizuku: " + cmdToRun));
                }
                MAIN.post(onDone);
                shizukuHelper.runCommandAsync(cmdToRun, res -> {
                    appendShizukuResultPublic(activity, cmdToRun, res.ok, res.exitCode, res.output);
                    if (onTraceLog != null) {
                        MAIN.post(() -> onTraceLog.accept("Shizuku exit=" + res.exitCode + " -> feeding output to AI..."));
                    }
                    if (sAgentStopRequested) {
                        if (onStepStatus != null) MAIN.post(() -> onStepStatus.accept(""));
                        MAIN.post(onDone);
                        return;
                    }
                    String outSnippet = res.output == null ? "" : res.output.trim();
                    if (outSnippet.length() > 1800) outSnippet = outSnippet.substring(0, 1800) + "\n...(truncated)";
                    String nextPrompt = "Shizuku command executed: `" + cmdToRun + "` (exit=" + res.exitCode + ").\nOutput:\n"
                            + outSnippet + "\nAnalyze the output and either propose the next [SHIZUKU_CMD] or give the final answer with [AGENT_DONE].";
                    runAgentTurnAsync(activity, sp, nextPrompt, shizukuHelper, step + 1, maxSteps, onStepStatus, onTraceLog, onDone);
                });
            } else {
                if (onStepStatus != null) MAIN.post(() -> onStepStatus.accept(""));
                MAIN.post(onDone);
            }
        });
    }

    private static List<String> extractAllAppActions(String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\[\\s*APP_ACTION\\s*\\](.*?)\\[\\s*/\\s*APP_ACTION\\s*\\]", java.util.regex.Pattern.DOTALL | java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(text);
        while (m.find()) {
            String v = m.group(1).trim();
            if (!v.isEmpty()) out.add(v);
        }
        if (out.isEmpty()) {
            java.util.regex.Matcher u = java.util.regex.Pattern
                    .compile("\\[\\s*APP_ACTION\\s*\\]([^\\r\\n]+)", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(text);
            while (u.find()) {
                String v = u.group(1).trim();
                if (!v.isEmpty()) out.add(v);
            }
        }
        return out;
    }

    private static boolean isInstantUiOrSettingAction(String action) {
        if (action == null) return false;
        String low = action.trim().toLowerCase(Locale.ROOT);
        return !low.isEmpty() && !isReadOnlyAppAction(low);
    }

    private static boolean isReadOnlyAppAction(String action) {
        if (action == null) return false;
        String low = action.trim().toLowerCase(Locale.ROOT);
        return low.equals("system.status")
                || low.equals("shield.status")
                || low.equals("portal.current")
                || low.equals("settings.list")
                || low.startsWith("osint.vt:");
    }

    public static void appendAppActionResultPublic(Context ctx, String action, String output) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String trimmed = output == null ? "" : output.trim();
        if (trimmed.length() > 1800) trimmed = trimmed.substring(0, 1800) + "\n...(truncated)";
        appendMessage(sp, "assistant", "[App Action: " + action + "]\n" + trimmed, "APP BRIDGE", "", "", "", "");
    }

    private static String extractShizukuCommand(String text, boolean shizukuAgentOn) {
        if (text == null || text.isEmpty()) return "";
        String cmd = "";
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\[\\s*SHIZUKU_CMD\\s*\\](.*?)\\[\\s*/\\s*SHIZUKU_CMD\\s*\\]", java.util.regex.Pattern.DOTALL | java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(text);
        if (m.find()) {
            cmd = m.group(1).trim();
        } else {
            java.util.regex.Matcher unclosed = java.util.regex.Pattern
                    .compile("\\[\\s*SHIZUKU_CMD\\s*\\]([^\\r\\n]+)", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(text);
            if (unclosed.find()) {
                cmd = unclosed.group(1).trim();
            } else if (shizukuAgentOn) {
                java.util.regex.Matcher codeBlock = java.util.regex.Pattern
                        .compile("```(?:sh|bash|shell)\\s*\\n([^\\r\\n`]+)\\s*\\n```", java.util.regex.Pattern.CASE_INSENSITIVE)
                        .matcher(text);
                if (codeBlock.find()) cmd = codeBlock.group(1).trim();
            }
        }
        cmd = cmd.replaceAll("(?is)\\[\\s*/?\\s*SHIZUKU_CMD\\s*\\]", "").trim();
        if (cmd.toLowerCase(Locale.ROOT).startsWith("adb shell ")) {
            cmd = cmd.substring("adb shell ".length()).trim();
        } else if (cmd.toLowerCase(Locale.ROOT).startsWith("rish -c ")) {
            cmd = cmd.substring("rish -c ".length()).trim();
            if ((cmd.startsWith("\"") && cmd.endsWith("\"")) || (cmd.startsWith("'") && cmd.endsWith("'"))) {
                cmd = cmd.substring(1, cmd.length() - 1).trim();
            }
        }
        if (cmd.toLowerCase(Locale.ROOT).startsWith("pm uninstall ")) {
            cmd = cmd.replaceAll("\\s+-y\\b", "").replaceAll("\\s+--yes\\b", "").trim();
            if (!cmd.contains("--user")) {
                cmd = cmd.replaceFirst("(?i)^pm\\s+uninstall\\s+", "pm uninstall --user 0 ");
            }
        }
        return cmd;
    }

    private static boolean isSafeReadOnlyShizukuCommand(String cmd) {
        if (cmd == null) return false;
        String c = cmd.trim();
        if (c.isEmpty() || c.contains("\n") || c.contains(";") || c.contains("&&") || c.contains("||")
                || c.contains(">") || c.contains("`") || c.contains("$(")) {
            return false;
        }
        String low = c.toLowerCase(Locale.ROOT);
        String[] blocked = {"rm ", "rm\t", "mv ", "cp ", "chmod ", "chown ", "kill", "reboot",
                "pm uninstall", "pm clear", "pm disable", "pm hide", "settings put", "settings delete",
                "am force-stop", "dd ", "mkfs", "su ", "mount ", "umount "};
        for (String b : blocked) {
            if (low.contains(b)) return false;
        }
        if (low.contains("|")) {
            String[] parts = low.split("\\|");
            if (parts.length > 2) return false;
            String rhs = parts[1].trim();
            if (!rhs.startsWith("grep") && !rhs.startsWith("head") && !rhs.startsWith("tail") && !rhs.startsWith("wc")) {
                return false;
            }
            low = parts[0].trim();
        }
        String[] allowed = {"ls", "cat ", "df", "du ", "free", "ps", "top -n 1", "getprop",
                "dumpsys", "pm list", "pm path", "settings get", "ip ", "ifconfig", "netstat",
                "ss ", "ping -c", "logcat -d", "uname", "whoami", "id", "uptime", "date", "pwd",
                "which ", "wm size", "wm density"};
        for (String a : allowed) {
            if (low.equals(a.trim()) || low.startsWith(a)) return true;
        }
        return false;
    }

    public static void generateImageAsync(Activity activity, String prompt, Runnable onUpdated) {
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        appendMessage(sp, "user", prompt, "", "", "Image Generation");
        MAIN.post(onUpdated);

        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                java.io.File outDir = new java.io.File(activity.getFilesDir(), "ai_generated_images");
                if (!outDir.exists()) outDir.mkdirs();
                java.io.File outFile = new java.io.File(outDir, "gen_" + System.currentTimeMillis() + ".jpg");

                String encoded = android.net.Uri.encode(prompt);
                String url = "https://image.pollinations.ai/prompt/" + encoded + "?width=768&height=768&nologo=true";
                Request r = new Request.Builder().url(url).header("User-Agent", "MSFVENOME/19.0").build();
                try (Response resp = HTTP.newCall(r).execute()) {
                    if (!resp.isSuccessful() || resp.body() == null) {
                        throw new Exception("Image Gen HTTP " + resp.code());
                    }
                    byte[] bytes = resp.body().bytes();
                    if (bytes.length < 512) throw new Exception("Invalid image response");
                    try (java.io.FileOutputStream fos = new java.io.FileOutputStream(outFile)) {
                        fos.write(bytes);
                    }
                }
                appendMessage(sp, "assistant",
                        "Generated image saved: " + outFile.getName(),
                        "AI Image Gen", outFile.getAbsolutePath(), "");
            } catch (Throwable t) {
                appendMessage(sp, "assistant", "Image Gen Error: " + t.getMessage(), "ERROR", "", "");
            }
            MAIN.post(onUpdated);
        });
    }

    private static void appendMessage(SharedPreferences sp, String role, String text, String modelTag) {
        appendMessage(sp, role, text, modelTag, "", "", "", "");
    }

    private static void appendMessage(SharedPreferences sp, String role, String text, String modelTag, String imgPath, String attLabel) {
        appendMessage(sp, role, text, modelTag, imgPath, attLabel, "", "");
    }

    private static void appendMessage(SharedPreferences sp, String role, String text, String modelTag, String imgPath, String attLabel, String shizukuCmd) {
        appendMessage(sp, role, text, modelTag, imgPath, attLabel, shizukuCmd, "");
    }

    private static void appendMessage(SharedPreferences sp, String role, String text, String modelTag, String imgPath, String attLabel, String shizukuCmd, String appAction) {
        try {
            JSONArray sessions = loadSessionsArray(sp);
            String activeId = sp.getString(KEY_ACTIVE_SESSION, "default");
            JSONObject targetSess = null;
            for (int i = 0; i < sessions.length(); i++) {
                JSONObject s = sessions.optJSONObject(i);
                if (s != null && activeId.equals(s.optString("id"))) {
                    targetSess = s;
                    break;
                }
            }
            if (targetSess == null && sessions.length() > 0) targetSess = sessions.getJSONObject(0);
            if (targetSess == null) return;

            JSONArray arr = targetSess.optJSONArray("messages");
            if (arr == null) arr = new JSONArray();
            String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
            JSONObject item = new JSONObject()
                    .put("role", role)
                    .put("text", text)
                    .put("model", modelTag)
                    .put("img", imgPath != null ? imgPath : "")
                    .put("att", attLabel != null ? attLabel : "")
                    .put("shizukuCmd", shizukuCmd != null ? shizukuCmd : "")
                    .put("appAction", appAction != null ? appAction : "")
                    .put("time", time);
            arr.put(item);
            JSONArray trimmed = new JSONArray();
            int start = Math.max(0, arr.length() - 50);
            for (int i = start; i < arr.length(); i++) trimmed.put(arr.get(i));
            targetSess.put("messages", trimmed);
            targetSess.put("updatedAt", System.currentTimeMillis());

            String curTitle = targetSess.optString("title", "");
            if ("user".equals(role) && ("New Chat".equals(curTitle) || "Main Chat".equals(curTitle)) && text != null && !text.trim().isEmpty()) {
                String clean = text.trim().replaceAll("\\s+", " ");
                targetSess.put("title", clean.length() > 24 ? clean.substring(0, 24) + "..." : clean);
            }
            sp.edit().putString(KEY_SESSIONS_JSON, sessions.toString())
                    .putString(KEY_HISTORY, trimmed.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private static JSONArray loadMessages(SharedPreferences sp) {
        try {
            JSONArray sessions = loadSessionsArray(sp);
            String activeId = sp.getString(KEY_ACTIVE_SESSION, "default");
            for (int i = 0; i < sessions.length(); i++) {
                JSONObject s = sessions.optJSONObject(i);
                if (s != null && activeId.equals(s.optString("id"))) {
                    JSONArray m = s.optJSONArray("messages");
                    return m != null ? m : new JSONArray();
                }
            }
            if (sessions.length() > 0) {
                JSONArray m = sessions.getJSONObject(0).optJSONArray("messages");
                return m != null ? m : new JSONArray();
            }
        } catch (Throwable ignored) {}
        return new JSONArray();
    }
}
