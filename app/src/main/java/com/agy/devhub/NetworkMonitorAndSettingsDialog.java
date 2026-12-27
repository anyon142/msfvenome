package com.agy.devhub;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * Provides:
 * 1) Live Network & Hardware Performance Monitor + DNS/Ping/Port/Public-IP probe.
 * 2) Android Settings Explorer (Global/Secure/System) with Search, Inline Edit, and Pinned Favorites.
 */
public final class NetworkMonitorAndSettingsDialog {

    private static final String PREFS = "devhub_prefs";
    private static final String KEY_FAV_SETTINGS = "favorite_setting_keys";

    private NetworkMonitorAndSettingsDialog() {
    }

    // ==================== 1. Live Monitor + Network Probe ====================

    public static void showNetworkMonitor(Activity activity, ShizukuHelper shizuku, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        LinearLayout liveCard = UiKit.makeCard(activity, false);
        TextView liveTitle = makeHeader(activity,
                Strings.t(ar, "● مراقب الأداء والبطارية والشبكة المباشر", "● Live RAM, Thermal & Network Monitor"),
                UiKit.ACCENT_GREEN);
        liveCard.addView(liveTitle);

        TextView liveText = new TextView(activity);
        liveText.setTextColor(UiKit.TEXT_MAIN);
        liveText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        liveText.setLineSpacing(UiKit.dp(activity, 5), 1f);
        liveCard.addView(liveText);

        TextView pubIpText = new TextView(activity);
        pubIpText.setTextColor(UiKit.ACCENT_BLUE);
        pubIpText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pubIpText.setPadding(0, UiKit.dp(activity, 6), 0, 0);
        pubIpText.setText(Strings.t(ar, "Public IP: اضغط زر الفحص...", "Public IP: Tap Check below..."));
        liveCard.addView(pubIpText);
        body.addView(liveCard);

        // Network Probe Tool Card (Ping / DNS Resolve / Port Check)
        LinearLayout probeCard = UiKit.makeCard(activity, false);
        probeCard.addView(makeHeader(activity,
                Strings.t(ar, "فحص DNS، Ping، والبورت والـ IP العام", "DNS Latency, Ping, Port & Public IP Probe"),
                UiKit.ACCENT_FIREFOX));

        EditText targetInput = makeInput(activity,
                Strings.t(ar, "دومين أو IP (مثال: cloudflare.com أو 1.1.1.1)", "Host or IP (e.g. cloudflare.com)"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        targetInput.setText("cloudflare.com");
        probeCard.addView(targetInput);

        EditText portInput = makeInput(activity,
                Strings.t(ar, "بورت اختياري للفحص (مثال: 443)", "Optional TCP port (e.g. 443)"),
                InputType.TYPE_CLASS_NUMBER);
        portInput.setText("443");
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = UiKit.dp(activity, 6);
        portInput.setLayoutParams(pLp);
        probeCard.addView(portInput);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = UiKit.dp(activity, 8);
        bLp.bottomMargin = UiKit.dp(activity, 8);
        btnRow.setLayoutParams(bLp);

        TextView runProbeBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص Host/DNS/Port", "Run Host Probe"),
                UiKit.ACCENT_FIREFOX, Color.TRANSPARENT, Color.WHITE, 12f, 12);
        LinearLayout.LayoutParams rpLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rpLp.setMarginEnd(UiKit.dp(activity, 6));
        runProbeBtn.setLayoutParams(rpLp);
        btnRow.addView(runProbeBtn);

        TextView pubIpBtn = UiKit.makePill(activity,
                Strings.t(ar, "جلب Public IP", "Fetch Public IP"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 12);
        btnRow.addView(pubIpBtn);
        probeCard.addView(btnRow);

        TextView probeOut = new TextView(activity);
        probeOut.setTextColor(UiKit.ACCENT_GREEN);
        probeOut.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        probeOut.setTypeface(Typeface.MONOSPACE);
        GradientDrawable ob = new GradientDrawable();
        ob.setColor(Color.parseColor("#080D16"));
        ob.setCornerRadius(UiKit.dp(activity, 12));
        ob.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        probeOut.setBackground(ob);
        int pad = UiKit.dp(activity, 10);
        probeOut.setPadding(pad, pad, pad, pad);
        probeOut.setText(Strings.t(ar, "> جاهز لفحص الاتصال والاستجابة...", "> Ready to probe DNS, TCP & latency..."));
        probeCard.addView(probeOut);
        body.addView(probeCard);

        Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] alive = {true};

        Runnable updateLiveStats = new Runnable() {
            @Override
            public void run() {
                if (!alive[0]) return;
                ActivityManager am = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                String ram = "-";
                if (am != null) {
                    am.getMemoryInfo(mi);
                    double free = mi.availMem / (1024.0 * 1024.0 * 1024.0);
                    double total = mi.totalMem / (1024.0 * 1024.0 * 1024.0);
                    double used = total - free;
                    int pct = total > 0 ? (int) Math.round((used / total) * 100.0) : 0;
                    ram = String.format(Locale.US, "%.2f / %.2f GB (%d%%)", used, total, pct);
                }

                Intent bi = activity.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                int level = bi != null ? bi.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) : -1;
                int tempTenths = bi != null ? bi.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) : 0;
                int voltage = bi != null ? bi.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) : 0;
                String localIp = readLocalIpv4();
                String dnsMode = readSetting(activity, "global", "private_dns_mode", "opportunistic");
                String dnsHost = readSetting(activity, "global", "private_dns_specifier", "");
                String dnsShow = "hostname".equals(dnsMode) && !dnsHost.isEmpty() ? dnsHost : dnsMode;

                StringBuilder sb = new StringBuilder();
                sb.append("• ").append(Strings.t(ar, "استهلاك الرام: ", "RAM Used: ")).append(ram).append("\n");
                sb.append("• ").append(Strings.t(ar, "البطارية: ", "Battery: ")).append(level).append("%  |  ")
                        .append(String.format(Locale.US, "%.1f°C  |  %d mV\n", tempTenths / 10.0f, voltage));
                sb.append("• ").append(Strings.t(ar, "أنوية المعالج: ", "CPU Cores: "))
                        .append(Runtime.getRuntime().availableProcessors()).append(" (").append(Build.HARDWARE).append(")\n");
                sb.append("• ").append(Strings.t(ar, "الـ IP المحلي: ", "Local IP: ")).append(localIp).append("\n");
                sb.append("• Private DNS: ").append(dnsShow);
                liveText.setText(sb.toString());

                handler.postDelayed(this, 2000);
            }
        };
        updateLiveStats.run();

        pubIpBtn.setOnClickListener(v -> {
            pubIpText.setText(Strings.t(ar, "جاري جلب الـ IP العام...", "Fetching Public IP..."));
            Executors.newSingleThreadExecutor().execute(() -> {
                String res = fetchPublicIp();
                handler.post(() -> pubIpText.setText("Public IP: " + res));
            });
        });

        runProbeBtn.setOnClickListener(v -> {
            String host = targetInput.getText() != null ? targetInput.getText().toString().trim() : "";
            String portStr = portInput.getText() != null ? portInput.getText().toString().trim() : "443";
            if (host.isEmpty()) {
                Toast.makeText(activity, Strings.t(ar, "أدخل الدومين أو IP", "Enter host or IP"), Toast.LENGTH_SHORT).show();
                return;
            }
            int port = 443;
            try {
                if (!portStr.isEmpty()) port = Integer.parseInt(portStr);
            } catch (Throwable ignored) {
            }
            int finalPort = port;
            probeOut.setText("Probing " + host + ":" + finalPort + " ...");
            Executors.newSingleThreadExecutor().execute(() -> {
                StringBuilder out = new StringBuilder();
                try {
                    long t0 = System.nanoTime();
                    InetAddress[] addrs = InetAddress.getAllByName(host);
                    long dnsMs = (System.nanoTime() - t0) / 1_000_000L;
                    out.append("DNS Resolve: ").append(dnsMs).append(" ms\n");
                    for (InetAddress a : addrs) {
                        out.append("  -> ").append(a.getHostAddress()).append("\n");
                    }
                    if (finalPort > 0 && finalPort <= 65535 && addrs.length > 0) {
                        long t1 = System.nanoTime();
                        try (Socket sock = new Socket()) {
                            sock.connect(new InetSocketAddress(addrs[0], finalPort), 3500);
                            long tcpMs = (System.nanoTime() - t1) / 1_000_000L;
                            out.append("TCP Port ").append(finalPort).append(": OPEN (").append(tcpMs).append(" ms)");
                        } catch (Throwable se) {
                            out.append("TCP Port ").append(finalPort).append(": CLOSED/TIMEOUT (").append(se.getMessage()).append(")");
                        }
                    }
                } catch (Throwable t) {
                    out.append("Error: ").append(t.getMessage());
                }
                String txt = out.toString();
                handler.post(() -> probeOut.setText(txt));
            });

            if (shizuku.hasShizukuPermission()) {
                shizuku.runCommandAsync("ping -c 2 -W 2 " + ShizukuHelper.shellQuote(host), pr -> {
                    if (pr.ok && !pr.output.isEmpty()) {
                        probeOut.append("\n\n" + pr.output);
                    }
                });
            }
        });

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "مراقب النظام وأدوات الشبكة", "System Monitor & Network Probe"),
                Strings.t(ar, "إحصائيات حية كل ثانيتين + فحص DNS وPort", "Real-time metrics + DNS/TCP latency probe"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        d.setOnDismissListener(dialog -> alive[0] = false);
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    // ==================== 2. Settings Explorer & Favorites ====================

    public static void showSettingsExplorer(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onRefresh) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> favs = new HashSet<>(prefs.getStringSet(KEY_FAV_SETTINGS, Collections.emptySet()));

        final String[] currentNs = {"global"}; // "global", "secure", "system", "favs"
        final String[] currentQuery = {""};
        final List<String[]> entries = new ArrayList<>(); // [ns, key, val]

        EditText search = makeInput(activity,
                Strings.t(ar, "ابحث عن مفتاح (مثل dns, anim, refresh...)", "Search key (e.g. dns, anim, refresh...)"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(activity, 8);
        search.setLayoutParams(sLp);
        body.addView(search);

        LinearLayout nsStrip = new LinearLayout(activity);
        nsStrip.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nLp.bottomMargin = UiKit.dp(activity, 8);
        nsStrip.setLayoutParams(nLp);
        body.addView(nsStrip);

        TextView infoTxt = new TextView(activity);
        infoTxt.setTextColor(UiKit.TEXT_SUB);
        infoTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        infoTxt.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        body.addView(infoTxt);

        LinearLayout rowsHost = new LinearLayout(activity);
        rowsHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(rowsHost);

        final Runnable[] renderRows = new Runnable[1];
        final Runnable[] loadNs = new Runnable[1];

        Runnable buildNsTabs = new Runnable() {
            @Override
            public void run() {
                nsStrip.removeAllViews();
                String[][] defs = {
                        {"global", "Global"},
                        {"secure", "Secure"},
                        {"system", "System"},
                        {"favs", Strings.t(ar, "المفضلة", "Favorites")}
                };
                for (int i = 0; i < defs.length; i++) {
                    String k = defs[i][0];
                    boolean sel = k.equals(currentNs[0]);
                    TextView p = UiKit.makePill(activity, defs[i][1],
                            sel ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                            sel ? Color.TRANSPARENT : UiKit.BORDER,
                            sel ? Color.WHITE : UiKit.TEXT_SUB,
                            11.5f, 10);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    if (i < defs.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
                    p.setLayoutParams(lp);
                    p.setOnClickListener(v -> {
                        currentNs[0] = k;
                        this.run();
                        if (loadNs[0] != null) loadNs[0].run();
                    });
                    nsStrip.addView(p);
                }
            }
        };

        renderRows[0] = () -> {
            rowsHost.removeAllViews();
            String q = currentQuery[0].toLowerCase(Locale.ROOT);
            int count = 0;
            for (String[] e : entries) {
                String ns = e[0];
                String k = e[1];
                String v = e[2];
                if (!q.isEmpty() && !k.toLowerCase(Locale.ROOT).contains(q) && !v.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                if (count >= 75) break;
                count++;
                boolean isFav = favs.contains(ns + ":" + k);
                String title = (isFav ? "" : "") + k;
                String sub = "[" + ns + "] = " + (v.isEmpty() ? "(empty)" : v);
                LinearLayout row = UiKit.makeOptionRow(activity, title, sub, isFav, UiKit.ACCENT_PURPLE);
                row.setOnClickListener(view -> showEditSettingModal(activity, shizuku, ar, ns, k, v, favs, prefs, () -> {
                    if (loadNs[0] != null) loadNs[0].run();
                    if (onRefresh != null) onRefresh.run();
                }));
                rowsHost.addView(row);
            }
            if (count == 0) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar, "لا توجد مفاتيح مطابقة", "No matching setting keys"));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setPadding(UiKit.dp(activity, 8), UiKit.dp(activity, 10), UiKit.dp(activity, 8), UiKit.dp(activity, 10));
                rowsHost.addView(empty);
            }
        };

        loadNs[0] = () -> {
            entries.clear();
            if ("favs".equals(currentNs[0])) {
                for (String fk : favs) {
                    int sep = fk.indexOf(':');
                    if (sep > 0) {
                        String ns = fk.substring(0, sep);
                        String key = fk.substring(sep + 1);
                        entries.add(new String[]{ns, key, readSetting(activity, ns, key, "")});
                    }
                }
                infoTxt.setText(Strings.t(ar, "المفاتيح المحفوظة في المفضلة: " + entries.size(), "Saved favorite keys: " + entries.size()));
                renderRows[0].run();
                return;
            }

            if (shizuku.hasShizukuPermission()) {
                infoTxt.setText(Strings.t(ar, "جاري قراءة مفاتيح " + currentNs[0] + "...", "Reading " + currentNs[0] + " keys..."));
                shizuku.runCommandAsync("settings list " + currentNs[0] + " | sort", res -> {
                    entries.clear();
                    if (res.ok && res.output != null) {
                        for (String line : res.output.split("\\r?\\n")) {
                            int eq = line.indexOf('=');
                            if (eq > 0) {
                                entries.add(new String[]{currentNs[0], line.substring(0, eq), line.substring(eq + 1)});
                            }
                        }
                    }
                    infoTxt.setText(Strings.t(ar, "عدد المفاتيح: " + entries.size() + " (اضغط أي مفتاح للتعديل أو إضافته للمفضلة)",
                            "Loaded " + entries.size() + " keys (tap any key to edit or star)"));
                    renderRows[0].run();
                });
            } else {
                // Curated fallback keys when Shizuku isn't active
                String[][] fallback = {
                        {"global", "private_dns_mode"},
                        {"global", "private_dns_specifier"},
                        {"global", "window_animation_scale"},
                        {"global", "transition_animation_scale"},
                        {"global", "animator_duration_scale"},
                        {"global", "cached_apps_freezer"},
                        {"global", "low_power"},
                        {"global", "wifi_scan_always_enabled"},
                        {"global", "disable_window_blurs"},
                        {"global", "adb_enabled"},
                        {"secure", "ui_night_mode"},
                        {"system", "screen_off_timeout"},
                        {"system", "peak_refresh_rate"},
                        {"system", "min_refresh_rate"}
                };
                for (String[] pair : fallback) {
                    if (pair[0].equals(currentNs[0])) {
                        entries.add(new String[]{pair[0], pair[1], readSetting(activity, pair[0], pair[1], "")});
                    }
                }
                infoTxt.setText(Strings.t(ar, "عرض المفاتيح الشائعة (شغّل Shizuku لعرض مئات المفاتيح وتعديلها)",
                        "Showing common keys (authorize Shizuku for full list & editing)"));
                renderRows[0].run();
            }
        };

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery[0] = s != null ? s.toString().trim() : "";
                renderRows[0].run();
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        buildNsTabs.run();
        loadNs[0].run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "محرر مفاتيح النظام والمفضلة", "System Settings Explorer"),
                Strings.t(ar, "استكشف مفاتيح Global / Secure / System وعدّلها أو احفظها", "Search, edit & bookmark Android settings keys"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void showEditSettingModal(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            String ns,
            String key,
            String currentVal,
            Set<String> favs,
            SharedPreferences prefs,
            Runnable onUpdated
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final AlertDialog[] holder = new AlertDialog[1];
        EditText valInput = makeInput(activity, Strings.t(ar, "القيمة الجديدة...", "New value..."),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        valInput.setText(currentVal);
        body.addView(valInput);

        TextView saveBtn = UiKit.makePill(activity,
                Strings.t(ar, "حفظ القيمة عبر Shizuku / النظام", "Save Value"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 13f, 12);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = UiKit.dp(activity, 10);
        saveBtn.setLayoutParams(sLp);
        saveBtn.setOnClickListener(v -> {
            String newVal = valInput.getText() != null ? valInput.getText().toString().trim() : "";
            String cmd = "settings put " + ShizukuHelper.shellQuote(ns) + " " + ShizukuHelper.shellQuote(key)
                    + " " + ShizukuHelper.shellQuote(newVal);
            shizuku.runCommandAsync(cmd, r -> {
                if (r.ok) {
                    Toast.makeText(activity, "" + key + " = " + newVal, Toast.LENGTH_SHORT).show();
                    if (holder[0] != null) holder[0].dismiss();
                    if (onUpdated != null) onUpdated.run();
                } else {
                    Toast.makeText(activity, Strings.t(ar, "يتطلب Shizuku للتعديل", "Requires Shizuku: ") + r.output, Toast.LENGTH_LONG).show();
                }
            });
        });
        body.addView(saveBtn);

        String favKey = ns + ":" + key;
        boolean starred = favs.contains(favKey);
        TextView favBtn = UiKit.makePill(activity,
                starred ? Strings.t(ar, "إزالة من المفضلة", "Remove Favorite") : Strings.t(ar, "إضافة إلى المفضلة", "Add to Favorites"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_PURPLE, 12.5f, 12);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = UiKit.dp(activity, 8);
        favBtn.setLayoutParams(fLp);
        favBtn.setOnClickListener(v -> {
            Set<String> updated = new HashSet<>(favs);
            if (starred) updated.remove(favKey); else updated.add(favKey);
            favs.clear();
            favs.addAll(updated);
            prefs.edit().putStringSet(KEY_FAV_SETTINGS, updated).apply();
            if (holder[0] != null) holder[0].dismiss();
            if (onUpdated != null) onUpdated.run();
        });
        body.addView(favBtn);

        holder[0] = UiKit.showStyledModal(activity, key, "[" + ns + "]", body, Strings.t(ar, "إلغاء", "Cancel"));
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static String readLocalIpv4() {
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress() + " (" + ni.getName() + ")";
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "Unavailable";
    }

    private static String fetchPublicIp() {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL("https://api.ipify.org").openConnection();
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(4500);
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                String line = br.readLine();
                return line != null ? line.trim() : "Unknown";
            }
        } catch (Throwable t) {
            return "Offline / Error (" + t.getMessage() + ")";
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readSetting(Context ctx, String ns, String key, String fallback) {
        try {
            String val;
            if ("secure".equals(ns)) {
                val = Settings.Secure.getString(ctx.getContentResolver(), key);
            } else if ("system".equals(ns)) {
                val = Settings.System.getString(ctx.getContentResolver(), key);
            } else {
                val = Settings.Global.getString(ctx.getContentResolver(), key);
            }
            return val != null ? val : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static TextView makeHeader(Context ctx, String text, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(0, 0, 0, UiKit.dp(ctx, 6));
        return tv;
    }

    private static EditText makeInput(Context ctx, String hint, int type) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setInputType(type);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(ctx, 12));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(ctx, 11);
        et.setPadding(p, p, p, p);
        return et;
    }
}
