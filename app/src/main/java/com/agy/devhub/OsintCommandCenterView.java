package com.agy.devhub;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.InetAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;

/**
 * Dedicated Main-UI OSINT Command Center (no WebPortal needed).
 * Tabs:
 * 0 = Deep Recon (DoH DNS, Geo/ASN, RDAP WHOIS, Live TLS X.509 Cert + SPKI Pin, crt.sh Subdomains, Headers)
 * 1 = IOC Extractor & Hash/MAC Tool (Auto-extract IP/Domain/URL/Email/MD5/SHA256/MAC from raw logs)
 * 2 = Threat Intel & VirusTotal (Direct querySync + VT API key manager)
 * 3 = Forensic File Lab (Magic Bytes, Entropy, SHA-256/MD5, VT Upload/Lookup)
 * 4 = Saved Dossiers (Local scan history + export/copy)
 */
public final class OsintCommandCenterView {

    public interface Callbacks {
        boolean isArabic();
        void onPickForensicFile();
        void onOpenInPortal(String url);
    }

    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String PREF_DOSSIERS = "msf_osint_dossiers_v1";

    private static int activeSubTab = 0;
    private static String lastTargetInput = "cloudflare.com";
    private static String lastReconOutput = "";
    private static String lastIntelInput = "";
    private static String lastIntelOutput = "";
    private static String lastIocRawText = "";
    private static String lastIocReport = "";

    private OsintCommandCenterView() {
    }

    public static void render(Activity activity, LinearLayout host, Callbacks cb) {
        if (host == null) return;
        host.removeAllViews();
        final boolean ar = cb.isArabic();

        // Hero Banner
        LinearLayout hero = UiKit.makeCard(activity, 16, 14);
        TextView title = new TextView(activity);
        title.setText(Strings.t(ar, "مركز استخبارات المصادر المفتوحة (OSINT Command Center)", "OSINT & Threat Recon Command Center"));
        title.setTextColor(UiKit.TEXT_MAIN);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        hero.addView(title);

        TextView sub = new TextView(activity);
        sub.setText(Strings.t(ar,
                "واجهة OSINT مستقلة بالكامل بدون الحاجة لفتح البورتل — استعلامات DNS وRDAP وشهادات TLS واستخراج IOCs وفحص VirusTotal والملفات.",
                "Standalone native OSINT suite (no Portal needed): DoH DNS, RDAP/WHOIS, TLS X.509 Pinning, crt.sh Subdomains, IOC Extractor & File Forensics."));
        sub.setTextColor(UiKit.TEXT_SUB);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        sub.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        hero.addView(sub);

        int osintPlg = WorkshopManager.getInstalledForSection(activity, WorkshopManager.SECTION_OSINT).size();
        TextView osintShopBtn = UiKit.makePill(activity,
                Strings.t(ar, "متجر إضافات OSINT ومصادره (" + osintPlg + ")", "OSINT Workshop & Sources (" + osintPlg + ")"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        osintShopBtn.setOnClickListener(v -> WorkshopDialog.show(activity, null, null, ar,
                WorkshopManager.SECTION_OSINT, () -> render(activity, host, cb)));
        hero.addView(osintShopBtn);

        host.addView(hero);

        // Sub-Tab Pill Strip
        HorizontalScrollView stripScroll = new HorizontalScrollView(activity);
        stripScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = new LinearLayout(activity);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(activity, 10);
        stripScroll.setLayoutParams(sLp);
        stripScroll.addView(strip);
        host.addView(stripScroll);

        LinearLayout contentBox = new LinearLayout(activity);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        host.addView(contentBox);

        String[] labels = {
                Strings.t(ar, "استطلاع النطاق/IP", "Recon"),
                Strings.t(ar, "مستخرج IOCs", "IOC Lab"),
                Strings.t(ar, "التهديدات و VT", "Threat & VT"),
                Strings.t(ar, "مختبر الملفات", "File Lab"),
                Strings.t(ar, "السجل المحفوظ", "Dossiers")
        };

        Runnable[] renderTabs = new Runnable[1];
        Runnable[] renderBody = new Runnable[1];

        renderTabs[0] = () -> {
            strip.removeAllViews();
            for (int i = 0; i < labels.length; i++) {
                int idx = i;
                boolean sel = activeSubTab == idx;
                TextView pill = UiKit.makePill(activity, labels[i],
                        sel ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        11.5f, 12);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (i > 0) lp.setMarginStart(UiKit.dp(activity, 6));
                pill.setLayoutParams(lp);
                pill.setOnClickListener(v -> {
                    activeSubTab = idx;
                    renderTabs[0].run();
                    renderBody[0].run();
                });
                strip.addView(pill);
            }
        };

        renderBody[0] = () -> {
            contentBox.removeAllViews();
            switch (activeSubTab) {
                case 0:
                    buildReconTab(activity, contentBox, ar, cb, () -> {
                        activeSubTab = 2;
                        renderTabs[0].run();
                        renderBody[0].run();
                    });
                    break;
                case 1:
                    buildIocTab(activity, contentBox, ar, target -> {
                        lastTargetInput = target;
                        activeSubTab = 0;
                        renderTabs[0].run();
                        renderBody[0].run();
                    }, target -> {
                        lastIntelInput = target;
                        activeSubTab = 2;
                        renderTabs[0].run();
                        renderBody[0].run();
                    });
                    break;
                case 2:
                    buildThreatVtTab(activity, contentBox, ar);
                    break;
                case 3:
                    buildFileLabTab(activity, contentBox, ar, cb);
                    break;
                case 4:
                    buildDossiersTab(activity, contentBox, ar);
                    break;
            }
        };

        renderTabs[0].run();
        renderBody[0].run();
    }

    private static void buildReconTab(
            Activity activity,
            LinearLayout host,
            boolean ar,
            Callbacks cb,
            Runnable onSendToVt
    ) {
        LinearLayout card = UiKit.makeCard(activity, 14, 13);

        EditText targetEt = makeInputBox(activity, "domain.com or 1.1.1.1", lastTargetInput);
        card.addView(targetEt);

        // Quick Mode Check Pills: Deep (DoH + Geo + RDAP + TLS + crt.sh + Headers)
        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = UiKit.dp(activity, 8);

        TextView runBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص OSINT شامل", "Deep Recon Scan"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        runBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f);
        b1.setMarginEnd(UiKit.dp(activity, 6));
        btnRow.addView(runBtn, b1);

        TextView vtBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص VT", "VT Intel"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_ORANGE, UiKit.ACCENT_ORANGE, 11f, 10);
        vtBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f);
        b2.setMarginEnd(UiKit.dp(activity, 6));
        btnRow.addView(vtBtn, b2);

        TextView copyBtn = UiKit.makePill(activity,
                Strings.t(ar, "نسخ", "Copy"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11f, 10);
        copyBtn.setGravity(Gravity.CENTER);
        btnRow.addView(copyBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f));
        card.addView(btnRow, brLp);

        TextView outTv = makeTerminalView(activity, lastReconOutput.isEmpty()
                ? Strings.t(ar,
                "أدخل دومين أو عنوان IP ثم اضغط (فحص OSINT شامل) لاستخراج:\n• سجلات DNS (DoH 1.1.1.1)\n• الموقع الجغرافي و ASN\n• بيانات المسجل RDAP/WHOIS\n• شهادة TLS وبصمة Pin + النطاقات الفرعية crt.sh\n• ترويسات الأمان HTTP + سمعة VirusTotal",
                "Enter domain or IP and tap Deep Recon Scan:\n• DoH DNS Records (A/MX/NS/TXT)\n• IP Geo & ASN\n• RDAP/WHOIS Registration\n• Live TLS X.509 Cert + SPKI Pin & crt.sh Subdomains\n• HTTP Security Headers + VirusTotal")
                : lastReconOutput);
        card.addView(outTv, topMarginLp(activity, 10));

        LinearLayout extraRow = new LinearLayout(activity);
        extraRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView saveDossierBtn = UiKit.makePill(activity,
                Strings.t(ar, "حفظ في السجل", "Save Dossier"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_PURPLE, UiKit.ACCENT_PURPLE, 11f, 9);
        saveDossierBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams e1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        e1.setMarginEnd(UiKit.dp(activity, 6));
        extraRow.addView(saveDossierBtn, e1);

        TextView openBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص MITM (مسار مزدوج)", "Dual-Path TLS"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_ORANGE, UiKit.ACCENT_ORANGE, 11f, 9);
        openBtn.setGravity(Gravity.CENTER);
        extraRow.addView(openBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f));
        card.addView(extraRow, topMarginLp(activity, 8));

        copyBtn.setOnClickListener(v -> copyText(activity, outTv.getText().toString(), ar));
        vtBtn.setOnClickListener(v -> {
            String t = cleanHostInput(targetEt.getText().toString());
            if (!t.isEmpty()) {
                lastTargetInput = t;
                lastIntelInput = t;
            }
            onSendToVt.run();
        });
        saveDossierBtn.setOnClickListener(v -> {
            String body = outTv.getText().toString();
            String tgt = cleanHostInput(targetEt.getText().toString());
            if (body.isEmpty() || tgt.isEmpty()) return;
            saveDossier(activity, tgt, body);
            Toast.makeText(activity, Strings.t(ar, "تم حفظ التقرير في السجل", "Saved to OSINT Dossiers"), Toast.LENGTH_SHORT).show();
        });
        openBtn.setOnClickListener(v -> {
            String t = cleanHostInput(targetEt.getText().toString());
            DualPathTlsAttestor.showDialog(activity, t.isEmpty() ? "cloudflare.com" : t, ar);
        });

        runBtn.setOnClickListener(v -> {
            String target = cleanHostInput(targetEt.getText().toString());
            if (target.isEmpty()) return;
            lastTargetInput = target;
            outTv.setText(Strings.t(ar, "جاري المسح العميق (DNS + Geo + RDAP + TLS + crt.sh)...",
                    "Running Deep Recon (DNS + Geo + RDAP + TLS Cert + crt.sh)..."));
            IO.execute(() -> {
                String res = performExtendedRecon(activity, target);
                lastReconOutput = res;
                MAIN.post(() -> outTv.setText(res));
            });
        });

        host.addView(card);
    }

    private static void buildIocTab(
            Activity activity,
            LinearLayout host,
            boolean ar,
            java.util.function.Consumer<String> onReconTarget,
            java.util.function.Consumer<String> onVtTarget
    ) {
        LinearLayout card = UiKit.makeCard(activity, 14, 13);
        TextView h = new TextView(activity);
        h.setText(Strings.t(ar, "مستخرج المؤشرات الأمنية (IOC Extractor + OUI)", "IOC Extractor, Hash Classifier & MAC OUI"));
        h.setTextColor(UiKit.ACCENT_PURPLE);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(h);

        EditText rawEt = new EditText(activity);
        rawEt.setHint(Strings.t(ar,
                "الصق هنا أي نص أو لوق أو رسالة أو ترويسات بريد لاستخراج IP / Domains / URLs / Hashes / MACs...",
                "Paste raw logs, headers, alerts or text to extract IPs, Domains, URLs, Emails, Hashes & MACs..."));
        rawEt.setText(lastIocRawText);
        rawEt.setMinLines(4);
        rawEt.setMaxLines(8);
        rawEt.setGravity(Gravity.TOP | Gravity.START);
        rawEt.setTextColor(UiKit.TEXT_MAIN);
        rawEt.setHintTextColor(UiKit.TEXT_SUB);
        rawEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(activity, 9));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        rawEt.setBackground(bg);
        int p = UiKit.dp(activity, 9);
        rawEt.setPadding(p, p, p, p);
        card.addView(rawEt, topMarginLp(activity, 8));

        LinearLayout chipsBox = new LinearLayout(activity);
        chipsBox.setOrientation(LinearLayout.VERTICAL);

        TextView outTv = makeTerminalView(activity, lastIocReport.isEmpty()
                ? Strings.t(ar, "النتائج المستخرجة ستظهر هنا محلياً بدون إرسال النص لأي خادم.", "Extracted IOCs appear here locally (100% offline).")
                : lastIocReport);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView extractBtn = UiKit.makePill(activity, Strings.t(ar, "استخراج وتحليل", "Extract IOCs"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        extractBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams r1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f);
        r1.setMarginEnd(UiKit.dp(activity, 6));
        row.addView(extractBtn, r1);

        TextView pasteBtn = UiKit.makePill(activity, Strings.t(ar, "لصق", "Paste"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        pasteBtn.setGravity(Gravity.CENTER);
        pasteBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(activity);
                rawEt.setText(cs);
            }
        });
        row.addView(pasteBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f));
        card.addView(row, topMarginLp(activity, 8));

        extractBtn.setOnClickListener(v -> {
            String src = rawEt.getText().toString();
            lastIocRawText = src;
            IocResult res = extractIocs(src);
            lastIocReport = res.summary;
            outTv.setText(res.summary);
            chipsBox.removeAllViews();
            List<String> actionable = new ArrayList<>();
            actionable.addAll(res.ips);
            actionable.addAll(res.domains);
            actionable.addAll(res.hashes);
            int cap = Math.min(actionable.size(), 10);
            for (int i = 0; i < cap; i++) {
                String tok = actionable.get(i);
                LinearLayout actionRow = new LinearLayout(activity);
                actionRow.setOrientation(LinearLayout.HORIZONTAL);
                actionRow.setGravity(Gravity.CENTER_VERTICAL);
                actionRow.setPadding(0, UiKit.dp(activity, 4), 0, 0);

                TextView lbl = new TextView(activity);
                lbl.setText(tok);
                lbl.setTextColor(UiKit.TEXT_MAIN);
                lbl.setTypeface(Typeface.MONOSPACE);
                lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                lbl.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                actionRow.addView(lbl);

                if (!res.hashes.contains(tok)) {
                    TextView goRecon = UiKit.makePill(activity, "Recon",
                            UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.ACCENT_BLUE, 10f, 7);
                    goRecon.setOnClickListener(x -> onReconTarget.accept(tok));
                    LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    gLp.setMarginEnd(UiKit.dp(activity, 5));
                    actionRow.addView(goRecon, gLp);
                }

                TextView goVt = UiKit.makePill(activity, "VT",
                        UiKit.BG_CARD_ALT, UiKit.ACCENT_ORANGE, UiKit.ACCENT_ORANGE, 10f, 7);
                goVt.setOnClickListener(x -> onVtTarget.accept(tok));
                actionRow.addView(goVt);
                chipsBox.addView(actionRow);
            }
        });

        card.addView(outTv, topMarginLp(activity, 10));
        card.addView(chipsBox, topMarginLp(activity, 6));
        host.addView(card);
    }

    private static void buildThreatVtTab(Activity activity, LinearLayout host, boolean ar) {
        LinearLayout card = UiKit.makeCard(activity, 14, 13);
        EditText qEt = makeInputBox(activity, Strings.t(ar, "رابط URL أو دومين أو IP أو Hash SHA-256...", "URL, domain, IP or SHA-256 hash..."), lastIntelInput);
        card.addView(qEt);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView scanBtn = UiKit.makePill(activity, Strings.t(ar, "فحص VirusTotal + Threat Intel", "Scan VT + Abuse.ch"),
                UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        scanBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f);
        sLp.setMarginEnd(UiKit.dp(activity, 6));
        row.addView(scanBtn, sLp);

        boolean vtReady = VirusTotalHelper.hasApiKey(activity);
        TextView keyBtn = UiKit.makePill(activity, vtReady ? "VT Key: ON" : Strings.t(ar, "ضبط مفتاح VT", "Set VT Key"),
                UiKit.BG_CARD_ALT, vtReady ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE,
                vtReady ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE, 11f, 9);
        keyBtn.setGravity(Gravity.CENTER);
        keyBtn.setOnClickListener(v -> VirusTotalHelper.showApiKeySetupDialog(activity, ar, () -> {
            boolean ready = VirusTotalHelper.hasApiKey(activity);
            keyBtn.setText(ready ? "VT Key: ON" : Strings.t(ar, "ضبط مفتاح VT", "Set VT Key"));
            keyBtn.setTextColor(ready ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE);
        }));
        row.addView(keyBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f));
        card.addView(row, topMarginLp(activity, 8));

        TextView outTv = makeTerminalView(activity, lastIntelOutput.isEmpty()
                ? Strings.t(ar, "جاهز للاستعلام المباشر عبر VirusTotal v3 و URLhaus و MalwareBazaar.", "Ready to query VirusTotal v3, URLhaus & MalwareBazaar.")
                : lastIntelOutput);
        card.addView(outTv, topMarginLp(activity, 10));

        scanBtn.setOnClickListener(v -> {
            String q = qEt.getText().toString().trim();
            if (q.isEmpty()) return;
            lastIntelInput = q;
            outTv.setText(Strings.t(ar, "جاري الاستعلام عن التهديدات...", "Querying Threat Intel & VirusTotal..."));
            IO.execute(() -> {
                String res = ThreatIntelHelper.querySync(activity, q, ar);
                lastIntelOutput = res;
                MAIN.post(() -> outTv.setText(res));
            });
        });

        host.addView(card);
    }

    private static void buildFileLabTab(Activity activity, LinearLayout host, boolean ar, Callbacks cb) {
        LinearLayout card = UiKit.makeCard(activity, 14, 13);
        TextView h = new TextView(activity);
        h.setText(Strings.t(ar, "المختبر الجنائي للملفات (Magic Bytes + Entropy + VT)", "Forensic File Analyzer (Magic Bytes, Entropy & VT)"));
        h.setTextColor(UiKit.ACCENT_GREEN);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(h);

        TextView pickBtn = UiKit.makePill(activity, Strings.t(ar, "اختر ملفاً للفحص الجنائي", "Pick Any File to Analyze"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        pickBtn.setGravity(Gravity.CENTER);
        pickBtn.setOnClickListener(v -> cb.onPickForensicFile());
        card.addView(pickBtn, topMarginLp(activity, 8));

        TextView outTv = makeTerminalView(activity, Strings.t(ar,
                "يفحص البايتات الحقيقية للملف، الامتداد المزوّر، الانتروبي، و SHA-256 / MD5.",
                "Pick any file to inspect Magic Bytes, spoofed extension, Entropy & SHA-256/MD5."));
        OsintAndFileLabDialog.setEmbeddedFileOutputView(outTv);
        card.addView(outTv, topMarginLp(activity, 10));

        LinearLayout vtRow = new LinearLayout(activity);
        vtRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView hashBtn = UiKit.makePill(activity, Strings.t(ar, "فحص SHA-256 في VT", "VT Hash Lookup"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11f, 9);
        hashBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams h1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        h1.setMarginEnd(UiKit.dp(activity, 6));
        vtRow.addView(hashBtn, h1);

        TextView upBtn = UiKit.makePill(activity, Strings.t(ar, "رفع الملف لـ VT (<32MB)", "Upload to VT (<32MB)"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_PURPLE, UiKit.ACCENT_PURPLE, 11f, 9);
        upBtn.setGravity(Gravity.CENTER);
        vtRow.addView(upBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(vtRow, topMarginLp(activity, 8));

        hashBtn.setOnClickListener(v -> {
            if (OsintAndFileLabDialog.lastAnalyzedSha256.isEmpty()) {
                Toast.makeText(activity, Strings.t(ar, "اختر ملفاً أولاً", "Analyze a file first"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (!VirusTotalHelper.hasApiKey(activity)) {
                VirusTotalHelper.showApiKeySetupDialog(activity, ar, null);
                return;
            }
            outTv.setText("Querying VirusTotal v3 for " + OsintAndFileLabDialog.lastAnalyzedSha256 + "...");
            IO.execute(() -> {
                String r = VirusTotalHelper.lookupAuto(activity, OsintAndFileLabDialog.lastAnalyzedSha256, ar);
                MAIN.post(() -> outTv.setText(r));
            });
        });

        upBtn.setOnClickListener(v -> {
            if (OsintAndFileLabDialog.lastAnalyzedUri == null) {
                Toast.makeText(activity, Strings.t(ar, "اختر ملفاً أولاً", "Analyze a file first"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (!VirusTotalHelper.hasApiKey(activity)) {
                VirusTotalHelper.showApiKeySetupDialog(activity, ar, null);
                return;
            }
            outTv.setText("Uploading file to VirusTotal v3...");
            IO.execute(() -> {
                String r = VirusTotalHelper.uploadUriToVt(activity, OsintAndFileLabDialog.lastAnalyzedUri, ar);
                MAIN.post(() -> outTv.setText(r));
            });
        });

        host.addView(card);
    }

    private static void buildDossiersTab(Activity activity, LinearLayout host, boolean ar) {
        SharedPreferences sp = activity.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);
        JSONArray arr;
        try {
            arr = new JSONArray(sp.getString(PREF_DOSSIERS, "[]"));
        } catch (Throwable t) {
            arr = new JSONArray();
        }
        if (arr.length() == 0) {
            LinearLayout empty = UiKit.makeCard(activity, 14, 14);
            TextView tv = new TextView(activity);
            tv.setText(Strings.t(ar, "لا توجد تقارير OSINT محفوظة بعد. استخدم زر (حفظ في السجل) بعد أي فحص.", "No saved OSINT dossiers yet. Tap (Save Dossier) after any Recon scan."));
            tv.setTextColor(UiKit.TEXT_SUB);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            empty.addView(tv);
            host.addView(empty);
            return;
        }

        TextView clearBtn = UiKit.makePill(activity, Strings.t(ar, "مسح كل السجل المحفوظ", "Clear All Dossiers"),
                UiKit.BG_CARD, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11.5f, 10);
        clearBtn.setGravity(Gravity.CENTER);
        clearBtn.setOnClickListener(v -> {
            sp.edit().remove(PREF_DOSSIERS).apply();
            buildDossiersTab(activity, host, ar);
            Toast.makeText(activity, Strings.t(ar, "تم المسح", "Cleared"), Toast.LENGTH_SHORT).show();
        });
        host.addView(clearBtn, topMarginLp(activity, 0));

        for (int i = arr.length() - 1; i >= 0; i--) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            LinearLayout item = UiKit.makeCard(activity, 13, 12);
            TextView head = new TextView(activity);
            head.setText(o.optString("target") + "  [" + o.optString("time") + "]");
            head.setTextColor(UiKit.ACCENT_BLUE);
            head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            head.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            item.addView(head);

            String body = o.optString("body");
            TextView prev = makeTerminalView(activity, body);
            item.addView(prev, topMarginLp(activity, 6));

            TextView cp = UiKit.makePill(activity, Strings.t(ar, "نسخ التقرير", "Copy Dossier"),
                    UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 10.5f, 8);
            cp.setOnClickListener(v -> copyText(activity, body, ar));
            item.addView(cp, topMarginLp(activity, 6));
            host.addView(item);
        }
    }

    private static String performExtendedRecon(Context ctx, String target) {
        StringBuilder sb = new StringBuilder();
        sb.append(OsintAndFileLabDialog.performOsintRecon(ctx, target));

        boolean isDomain = target.matches(".*[a-zA-Z].*");
        // RDAP / WHOIS
        try {
            String rdapUrl = isDomain
                    ? "https://rdap.org/domain/" + URLEncoder.encode(target, "UTF-8")
                    : "https://rdap.org/ip/" + URLEncoder.encode(target, "UTF-8");
            JSONObject rdap = new JSONObject(OsintAndFileLabDialog.httpGet(rdapUrl));
            sb.append("\n\n[RDAP / WHOIS]");
            if (rdap.has("ldhName")) sb.append("\n  Name   : ").append(rdap.optString("ldhName"));
            if (rdap.has("handle")) sb.append("\n  Handle : ").append(rdap.optString("handle"));
            if (rdap.has("name")) sb.append("\n  NetName: ").append(rdap.optString("name"));
            JSONArray evs = rdap.optJSONArray("events");
            if (evs != null) {
                for (int i = 0; i < evs.length(); i++) {
                    JSONObject ev = evs.optJSONObject(i);
                    if (ev == null) continue;
                    String act = ev.optString("eventAction");
                    if ("registration".equals(act) || "expiration".equals(act) || "last changed".equals(act)) {
                        sb.append("\n  ").append(act).append(": ").append(ev.optString("eventDate"));
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        // Live TLS X.509 Certificate + SPKI Pin + crt.sh Subdomains
        if (isDomain) {
            try {
                HttpsURLConnection conn = (HttpsURLConnection) new URL("https://" + target + "/").openConnection();
                conn.setConnectTimeout(4500);
                conn.setReadTimeout(4500);
                conn.connect();
                Certificate[] certs = conn.getServerCertificates();
                if (certs != null && certs.length > 0 && certs[0] instanceof X509Certificate) {
                    X509Certificate x = (X509Certificate) certs[0];
                    byte[] spki = x.getPublicKey().getEncoded();
                    String pin = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(spki), Base64.NO_WRAP);
                    sb.append("\n\n[TLS X.509 CERTIFICATE]");
                    sb.append("\n  Subject : ").append(x.getSubjectX500Principal().getName());
                    sb.append("\n  Issuer  : ").append(x.getIssuerX500Principal().getName());
                    sb.append("\n  ValidTo : ").append(x.getNotAfter());
                    sb.append("\n  SPKI Pin: sha256/").append(pin);
                    Collection<List<?>> sans = x.getSubjectAlternativeNames();
                    if (sans != null && !sans.isEmpty()) {
                        StringBuilder sanLine = new StringBuilder();
                        int cnt = 0;
                        for (List<?> entry : sans) {
                            if (entry.size() >= 2 && cnt < 8) {
                                if (cnt > 0) sanLine.append(", ");
                                sanLine.append(entry.get(1));
                                cnt++;
                            }
                        }
                        sb.append("\n  SANs    : ").append(sanLine);
                    }
                }
                conn.disconnect();
            } catch (Throwable ignored) {
            }

            try {
                String ctRaw = OsintAndFileLabDialog.httpGet(
                        "https://crt.sh/?q=%25." + URLEncoder.encode(target, "UTF-8") + "&output=json");
                JSONArray ct = new JSONArray(ctRaw);
                Set<String> subs = new LinkedHashSet<>();
                for (int i = 0; i < ct.length() && subs.size() < 20; i++) {
                    JSONObject item = ct.optJSONObject(i);
                    if (item == null) continue;
                    String nv = item.optString("name_value", "");
                    for (String line : nv.split("\\n")) {
                        String clean = line.trim().toLowerCase(Locale.ROOT).replace("*.", "");
                        if (!clean.isEmpty() && clean.endsWith(target)) subs.add(clean);
                    }
                }
                if (!subs.isEmpty()) {
                    sb.append("\n\n[CT LOG SUBDOMAINS (crt.sh, top ").append(subs.size()).append(")]");
                    for (String s : subs) sb.append("\n  • ").append(s);
                }
            } catch (Throwable ignored) {
            }
        }
        return sb.toString().trim();
    }

    private static final class IocResult {
        final List<String> ips = new ArrayList<>();
        final List<String> domains = new ArrayList<>();
        final List<String> hashes = new ArrayList<>();
        final String summary;

        IocResult(String summary) {
            this.summary = summary;
        }
    }

    private static IocResult extractIocs(String raw) {
        if (raw == null) raw = "";
        Set<String> ips = new LinkedHashSet<>();
        Set<String> urls = new LinkedHashSet<>();
        Set<String> domains = new LinkedHashSet<>();
        Set<String> emails = new LinkedHashSet<>();
        Set<String> sha256 = new LinkedHashSet<>();
        Set<String> md5 = new LinkedHashSet<>();
        Set<String> macs = new LinkedHashSet<>();

        Matcher mIp = Pattern.compile("\\b(?:(?:25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(?:25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\b").matcher(raw);
        while (mIp.find()) ips.add(mIp.group());

        Matcher mUrl = Pattern.compile("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+").matcher(raw);
        while (mUrl.find()) urls.add(mUrl.group());

        Matcher mEmail = Pattern.compile("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}").matcher(raw);
        while (mEmail.find()) emails.add(mEmail.group().toLowerCase(Locale.ROOT));

        Matcher mDom = Pattern.compile("\\b(?:[a-zA-Z0-9\\-]+\\.)+(?:com|net|org|io|dev|app|ru|cn|info|xyz|top|me|sa|ae|eg|uk|de|fr|gov|edu)\\b", Pattern.CASE_INSENSITIVE).matcher(raw);
        while (mDom.find()) domains.add(mDom.group().toLowerCase(Locale.ROOT));

        Matcher mSha = Pattern.compile("\\b[a-fA-F0-9]{64}\\b").matcher(raw);
        while (mSha.find()) sha256.add(mSha.group().toLowerCase(Locale.ROOT));

        Matcher mMd5 = Pattern.compile("\\b[a-fA-F0-9]{32}\\b").matcher(raw);
        while (mMd5.find()) md5.add(mMd5.group().toLowerCase(Locale.ROOT));

        Matcher mMac = Pattern.compile("\\b(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\\b").matcher(raw);
        while (mMac.find()) macs.add(mMac.group().toUpperCase(Locale.ROOT));

        StringBuilder sb = new StringBuilder();
        appendSection(sb, "IPv4 (" + ips.size() + ")", ips);
        appendSection(sb, "URLs (" + urls.size() + ")", urls);
        appendSection(sb, "Domains (" + domains.size() + ")", domains);
        appendSection(sb, "Emails (" + emails.size() + ")", emails);
        appendSection(sb, "SHA-256 (" + sha256.size() + ")", sha256);
        appendSection(sb, "MD5 (" + md5.size() + ")", md5);
        appendSection(sb, "MAC Addresses (" + macs.size() + ")", macs);

        if (sb.length() == 0) sb.append("No IOCs detected in pasted text.");
        IocResult res = new IocResult(sb.toString().trim());
        res.ips.addAll(ips);
        res.domains.addAll(domains);
        res.hashes.addAll(sha256);
        res.hashes.addAll(md5);
        return res;
    }

    private static void appendSection(StringBuilder sb, String header, Set<String> items) {
        if (items.isEmpty()) return;
        sb.append("[").append(header).append("]\n");
        for (String s : items) sb.append("  • ").append(s).append("\n");
        sb.append("\n");
    }

    public static String runExtendedReconPublic(Context ctx, String target) {
        return performExtendedRecon(ctx, target);
    }

    public static String extractIocsPublic(String rawText) {
        return extractIocs(rawText).summary;
    }

    public static void saveDossierPublic(Context ctx, String target, String body) {
        saveDossier(ctx, target, body);
    }

    public static int getDossiersCountPublic(Context ctx) {
        try {
            String raw = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                    .getString(PREF_DOSSIERS, "[]");
            return new JSONArray(raw).length();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void saveDossier(Context ctx, String target, String body) {
        SharedPreferences sp = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(sp.getString(PREF_DOSSIERS, "[]"));
            JSONObject o = new JSONObject();
            o.put("target", target);
            o.put("time", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()));
            o.put("body", body);
            arr.put(o);
            while (arr.length() > 15) arr.remove(0);
            sp.edit().putString(PREF_DOSSIERS, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static EditText makeInputBox(Activity activity, String hint, String prefill) {
        EditText et = new EditText(activity);
        et.setHint(hint);
        et.setText(prefill != null ? prefill : "");
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        et.setPadding(p, p, p, p);
        return et;
    }

    private static TextView makeTerminalView(Activity activity, String initialText) {
        TextView tv = new TextView(activity);
        tv.setText(initialText);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setLineSpacing(UiKit.dp(activity, 2), 1f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#07090D"));
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        tv.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        tv.setPadding(p, p, p, p);
        return tv;
    }

    private static LinearLayout.LayoutParams topMarginLp(Activity a, int dpTop) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiKit.dp(a, dpTop);
        return lp;
    }

    private static String cleanHostInput(String raw) {
        if (raw == null) return "";
        String t = raw.trim().replace("https://", "").replace("http://", "");
        int sl = t.indexOf('/');
        if (sl > 0) t = t.substring(0, sl);
        return t;
    }

    private static void copyText(Context ctx, String text, boolean ar) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("msf_osint", text));
            Toast.makeText(ctx, Strings.t(ar, "تم النسخ", "Copied"), Toast.LENGTH_SHORT).show();
        }
    }
}
