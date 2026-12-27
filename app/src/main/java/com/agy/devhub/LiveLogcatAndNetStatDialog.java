package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.Handshake;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Engineering Module:
 * 1) Live Logcat Console (filtered Errors/Warnings/Package, Copy & Save to MSFVENOME/Logs).
 * 2) NetStat & OkHttp Inspector (interfaces, open TCP/UDP sockets, HTTP headers, TLS Cert, DoH latency).
 */
public final class LiveLogcatAndNetStatDialog {

    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .followRedirects(true)
            .build();

    private LiveLogcatAndNetStatDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final int[] activeTab = {0}; // 0 = Logcat, 1 = NetStat + OkHttp TLS/DoH
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(tLp);
        body.addView(tabRow);

        LinearLayout contentHost = new LinearLayout(activity);
        contentHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(contentHost);

        Runnable[] renderTabs = new Runnable[1];
        Runnable[] renderBody = new Runnable[1];

        renderTabs[0] = () -> {
            tabRow.removeAllViews();
            String[] labels = {
                    Strings.t(ar, "سجلات النظام (Logcat)", "Live Logcat"),
                    Strings.t(ar, "الشبكة والمنافذ و TLS", "NetStat & TLS/DoH")
            };
            for (int i = 0; i < 2; i++) {
                int idx = i;
                boolean sel = activeTab[0] == idx;
                TextView p = UiKit.makePill(activity, labels[i],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        12f, 10);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i == 0) lp.setMarginEnd(UiKit.dp(activity, 6));
                p.setLayoutParams(lp);
                p.setOnClickListener(v -> {
                    activeTab[0] = idx;
                    renderTabs[0].run();
                    renderBody[0].run();
                });
                tabRow.addView(p);
            }
        };

        renderBody[0] = () -> {
            contentHost.removeAllViews();
            if (activeTab[0] == 0) {
                buildLogcatView(activity, shizuku, ar, contentHost);
            } else {
                buildNetStatView(activity, shizuku, ar, contentHost);
            }
        };

        renderTabs[0].run();
        renderBody[0].run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "مراقب السجلات والشبكة المتقدم", "Logcat & NetStat Telemetry"),
                Strings.t(ar, "قراءة Logcat الحية وفحص المقابس والشهادات عبر OkHttp", "Live system logs, socket states & TLS/DoH probes"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void buildLogcatView(
            Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host
    ) {
        final String[] level = {"*:W"}; // "*:V", "*:W", "*:E"
        EditText filterInput = makeInput(activity,
                Strings.t(ar, "تصفية بكلمة أو حزمة (اختياري)...", "Keyword or package filter (optional)..."),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        host.addView(filterInput);

        LinearLayout levelRow = new LinearLayout(activity);
        levelRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lLp.bottomMargin = UiKit.dp(activity, 8);
        levelRow.setLayoutParams(lLp);
        host.addView(levelRow);

        LinearLayout actRow = new LinearLayout(activity);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        aLp.bottomMargin = UiKit.dp(activity, 8);
        actRow.setLayoutParams(aLp);
        host.addView(actRow);

        TextView console = makeTerminalBox(activity, Strings.t(ar, "> جاري قراءة Logcat...", "> Reading logcat..."));
        host.addView(console);

        Runnable loadLogs = () -> {
            String kw = filterInput.getText() != null ? filterInput.getText().toString().trim() : "";
            String baseCmd = "logcat -d -t 200 -v time " + level[0];
            if (!kw.isEmpty()) {
                baseCmd += " | grep -iF " + ShizukuHelper.shellQuote(kw) + " | tail -n 120";
            } else {
                baseCmd += " | tail -n 120";
            }
            console.setText("> Loading...");
            shizuku.runCommandAsync(baseCmd, res -> {
                if (res.ok) {
                    console.setText(res.output.isEmpty() ? "(No matching log lines)" : res.output);
                } else {
                    console.setText(Strings.t(ar, "يتطلب Shizuku لقراءة السجلات الكاملة:\n", "Requires Shizuku for system logcat:\n") + res.output);
                }
            });
        };

        String[][] lvls = {
                {"*:V", Strings.t(ar, "الكل (V)", "All (V)")},
                {"*:W", Strings.t(ar, "تحذير+خطأ (W/E)", "Warn/Err")},
                {"*:E", Strings.t(ar, "أخطاء فقط (E)", "Errors (E)")}
        };
        Runnable[] buildLvls = new Runnable[1];
        buildLvls[0] = () -> {
            levelRow.removeAllViews();
            for (int i = 0; i < lvls.length; i++) {
                String k = lvls[i][0];
                boolean sel = k.equals(level[0]);
                TextView p = UiKit.makePill(activity, lvls[i][1],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        11f, 9);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < lvls.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
                p.setLayoutParams(lp);
                p.setOnClickListener(v -> {
                    level[0] = k;
                    buildLvls[0].run();
                    loadLogs.run();
                });
                levelRow.addView(p);
            }
        };

        TextView refBtn = UiKit.makePill(activity, Strings.t(ar, "تحديث", "Refresh"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rLp.setMarginEnd(UiKit.dp(activity, 5));
        refBtn.setLayoutParams(rLp);
        refBtn.setOnClickListener(v -> loadLogs.run());
        actRow.addView(refBtn);

        TextView copyBtn = UiKit.makePill(activity, Strings.t(ar, "نسخ", "Copy"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f);
        cLp.setMarginEnd(UiKit.dp(activity, 5));
        copyBtn.setLayoutParams(cLp);
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("logcat", console.getText()));
            Toast.makeText(activity, Strings.t(ar, "تم نسخ السجل", "Copied logs"), Toast.LENGTH_SHORT).show();
        });
        actRow.addView(copyBtn);

        TextView saveBtn = UiKit.makePill(activity, Strings.t(ar, "حفظ", "Save"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f);
        sLp.setMarginEnd(UiKit.dp(activity, 5));
        saveBtn.setLayoutParams(sLp);
        saveBtn.setOnClickListener(v -> {
            String ts = String.valueOf(System.currentTimeMillis());
            String path = "/storage/emulated/0/MSFVENOME/Logs/logcat_" + ts + ".txt";
            shizuku.runCommandAsync(
                    "mkdir -p /storage/emulated/0/MSFVENOME/Logs && logcat -d -t 500 > " + ShizukuHelper.shellQuote(path) + " && echo SAVED",
                    r -> Toast.makeText(activity,
                            r.ok ? ("Saved: " + path) : r.output, Toast.LENGTH_LONG).show());
        });
        actRow.addView(saveBtn);

        TextView clrBtn = UiKit.makePill(activity, Strings.t(ar, "مسح", "Clear"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 11.5f, 9);
        clrBtn.setOnClickListener(v -> shizuku.runCommandAsync("logcat -c && echo CLEARED", r -> loadLogs.run()));
        actRow.addView(clrBtn);

        buildLvls[0].run();
        loadLogs.run();
    }

    private static void buildNetStatView(
            Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host
    ) {
        EditText urlInput = makeInput(activity,
                "https://cloudflare.com",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlInput.setText("https://cloudflare.com");
        host.addView(urlInput);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.bottomMargin = UiKit.dp(activity, 8);
        btnRow.setLayoutParams(bLp);
        host.addView(btnRow);

        TextView tlsBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص TLS / Headers / DoH", "Inspect TLS & Headers"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        LinearLayout.LayoutParams tlLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlLp.setMarginEnd(UiKit.dp(activity, 6));
        tlsBtn.setLayoutParams(tlLp);
        btnRow.addView(tlsBtn);

        TextView sockBtn = UiKit.makePill(activity,
                Strings.t(ar, "الواجهات والمقابس (NetStat)", "Interfaces & Sockets"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        sockBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnRow.addView(sockBtn);

        TextView outBox = makeTerminalBox(activity,
                Strings.t(ar, "> جاهز لفحص TLS، الترويسات، ومقابس TCP/UDP...", "> Ready for OkHttp TLS/Headers & socket audit..."));
        host.addView(outBox);

        Handler h = new Handler(Looper.getMainLooper());

        tlsBtn.setOnClickListener(v -> {
            String raw = urlInput.getText() != null ? urlInput.getText().toString().trim() : "";
            if (raw.isEmpty()) return;
            String url = (raw.startsWith("http://") || raw.startsWith("https://")) ? raw : ("https://" + raw);
            outBox.setText("> Inspecting " + url + " via OkHttp...");
            Executors.newSingleThreadExecutor().execute(() -> {
                StringBuilder sb = new StringBuilder();
                try {
                    long t0 = System.nanoTime();
                    Request req = new Request.Builder().url(url).head().build();
                    try (Response resp = HTTP_CLIENT.newCall(req).execute()) {
                        long ms = (System.nanoTime() - t0) / 1_000_000L;
                        sb.append("HTTP ").append(resp.code()).append(" ").append(resp.message())
                                .append("  (").append(ms).append(" ms)\n");
                        sb.append("Protocol: ").append(resp.protocol()).append("\n");
                        Handshake hs = resp.handshake();
                        if (hs != null) {
                            sb.append("TLS: ").append(hs.tlsVersion()).append("\n");
                            sb.append("Cipher: ").append(hs.cipherSuite()).append("\n");
                            for (Certificate cert : hs.peerCertificates()) {
                                if (cert instanceof X509Certificate) {
                                    X509Certificate xc = (X509Certificate) cert;
                                    sb.append("Cert Subject: ").append(xc.getSubjectX500Principal().getName()).append("\n");
                                    sb.append("Cert Issuer: ").append(xc.getIssuerX500Principal().getName()).append("\n");
                                    sb.append("Expires: ").append(xc.getNotAfter()).append("\n");
                                    break;
                                }
                            }
                        }
                        sb.append("\n--- Response Headers ---\n");
                        for (int i = 0; i < resp.headers().size(); i++) {
                            sb.append(resp.headers().name(i)).append(": ").append(resp.headers().value(i)).append("\n");
                        }
                    }
                    // Also check DoH latency
                    String hostOnly = android.net.Uri.parse(url).getHost();
                    if (hostOnly != null) {
                        long d0 = System.nanoTime();
                        Request dohReq = new Request.Builder()
                                .url("https://cloudflare-dns.com/dns-query?name=" + hostOnly + "&type=A")
                                .header("Accept", "application/dns-json")
                                .build();
                        try (Response dohResp = HTTP_CLIENT.newCall(dohReq).execute()) {
                            long dMs = (System.nanoTime() - d0) / 1_000_000L;
                            String bodyJson = dohResp.body() != null ? dohResp.body().string() : "";
                            sb.append("\n--- DoH Query (").append(dMs).append(" ms) ---\n");
                            sb.append(bodyJson.length() > 380 ? bodyJson.substring(0, 380) + "..." : bodyJson);
                        }
                    }
                } catch (Throwable t) {
                    sb.append("Error: ").append(t.getMessage());
                }
                String txt = sb.toString();
                h.post(() -> outBox.setText(txt));
            });
        });

        sockBtn.setOnClickListener(v -> {
            outBox.setText("> Querying network interfaces & open sockets...");
            String cmd = "echo '=== INTERFACES ==='; ip -brief addr 2>/dev/null || ifconfig 2>/dev/null | head -n 30; "
                    + "echo '\n=== OPEN SOCKETS (TCP/UDP) ==='; "
                    + "(ss -tuln 2>/dev/null || netstat -tuln 2>/dev/null || cat /proc/net/tcp) | head -n 35";
            shizuku.runCommandAsync(cmd, res -> {
                if (res.ok) {
                    outBox.setText(res.output);
                } else {
                    outBox.setText(Strings.t(ar, "يتطلب Shizuku لقراءة واجهات ومقابس النظام:\n", "Requires Shizuku for ss/ip output:\n") + res.output);
                }
            });
        });
    }

    private static EditText makeInput(Activity activity, String hint, int type) {
        EditText et = new EditText(activity);
        et.setHint(hint);
        et.setInputType(type);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD);
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        et.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(activity, 8);
        et.setLayoutParams(lp);
        return et;
    }

    private static TextView makeTerminalBox(Context ctx, String initial) {
        TextView tv = new TextView(ctx);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setLineSpacing(UiKit.dp(ctx, 3), 1f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#07090D"));
        bg.setCornerRadius(UiKit.dp(ctx, 10));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        tv.setBackground(bg);
        int p = UiKit.dp(ctx, 10);
        tv.setPadding(p, p, p, p);
        tv.setText(initial);
        return tv;
    }
}
