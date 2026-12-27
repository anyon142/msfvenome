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
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * In-Browser Mini DevTools, Per-Site Privacy Rules, and Per-Browser Proxy/Tor Router.
 */
public final class MiniDevToolsDialog {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Consumer<JSONObject>> PENDING = new ConcurrentHashMap<>();

    private MiniDevToolsDialog() {
    }

    public static void handleBridgeMessage(JSONObject obj) {
        if (obj == null) return;
        String reqId = obj.optString("requestId", "");
        Consumer<JSONObject> cb = PENDING.remove(reqId);
        if (cb != null) {
            MAIN.post(() -> cb.accept(obj));
        }
    }

    public static void showDialog(
            Activity activity,
            String activeUrl,
            boolean ar,
            Runnable onRulesChanged
    ) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {0}; // 0=Inspector & DOM, 1=Per-Site Rules, 2=Proxy / Tor
        final AlertDialog[] holder = new AlertDialog[1];

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(trLp);

        TextView t0 = UiKit.makePill(activity, Strings.t(ar, "الشبكة و DOM", "Net & DOM"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        TextView t1 = UiKit.makePill(activity, Strings.t(ar, "قواعد الموقع", "Site Rules"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11f, 10);
        TextView t2 = UiKit.makePill(activity, Strings.t(ar, "بروكسي / Tor", "Proxy / Tor"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11f, 10);

        LinearLayout.LayoutParams lp0 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp0.setMarginEnd(UiKit.dp(activity, 5));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiKit.dp(activity, 5));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tabRow.addView(t0, lp0);
        tabRow.addView(t1, lp1);
        tabRow.addView(t2, lp2);
        root.addView(tabRow);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            TextView[] tabs = {t0, t1, t2};
            for (int i = 0; i < tabs.length; i++) {
                boolean active = tab[0] == i;
                tabs[i].setBackground(UiKit.rippleRound(activity,
                        active ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        active ? Color.TRANSPARENT : UiKit.BORDER, 10));
                tabs[i].setTextColor(active ? Color.WHITE : UiKit.TEXT_SUB);
            }
            host.removeAllViews();
            if (tab[0] == 0) {
                buildInspectorTab(activity, host, ar);
            } else if (tab[0] == 1) {
                buildSiteRulesTab(activity, host, activeUrl, ar, () -> {
                    if (onRulesChanged != null) onRulesChanged.run();
                    render[0].run();
                });
            } else {
                buildProxyTab(activity, host, ar, () -> {
                    if (onRulesChanged != null) onRulesChanged.run();
                    render[0].run();
                });
            }
        };

        t0.setOnClickListener(v -> {
            tab[0] = 0;
            render[0].run();
        });
        t1.setOnClickListener(v -> {
            tab[0] = 1;
            render[0].run();
        });
        t2.setOnClickListener(v -> {
            tab[0] = 2;
            render[0].run();
        });

        render[0].run();

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "أدوات المطور والبروكسي (Mini DevTools)", "Mini DevTools & Proxy Router"),
                Strings.t(ar, "فحص ترويسات HTTP و DOM، قواعد حماية مخصصة لكل موقع، وتوجيه SOCKS5 / Tor",
                        "Inspect live HTTP headers & DOM storage, per-site rules, and SOCKS5 / Tor routing"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().clearFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void buildInspectorTab(Activity activity, LinearLayout host, boolean ar) {
        TextView statusTv = new TextView(activity);
        statusTv.setText(Strings.t(ar, "جاري سحب ترويسات الشبكة و DOM من المتصفح...", "Fetching HTTP headers & DOM snapshot..."));
        statusTv.setTextColor(UiKit.ACCENT_BLUE);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        host.addView(statusTv);

        LinearLayout outBox = new LinearLayout(activity);
        outBox.setOrientation(LinearLayout.VERTICAL);
        host.addView(outBox);

        Runnable fetch = () -> {
            if (!PortalPrivacyShield.hasActivePort()) {
                statusTv.setText(Strings.t(ar, "افتح موقعاً داخل المتصفح أولاً ثم أعد المحاولة.", "Open a webpage inside Portal first, then refresh."));
                return;
            }
            statusTv.setText(Strings.t(ar, "جاري التحديث...", "Refreshing..."));
            String reqId = "dt_" + System.currentTimeMillis();
            PENDING.put(reqId, resp -> {
                outBox.removeAllViews();
                JSONArray netLogs = resp.optJSONArray("netLogs");
                JSONObject dom = resp.optJSONObject("dom");
                statusTv.setText(Strings.t(ar,
                        "تم السحب: " + (netLogs != null ? netLogs.length() : 0) + " طلب HTTP",
                        "Captured: " + (netLogs != null ? netLogs.length() : 0) + " HTTP responses"));

                StringBuilder dumpTxt = new StringBuilder();

                if (dom != null) {
                    LinearLayout domCard = UiKit.makeCard(activity, 12, 12);
                    TextView dh = new TextView(activity);
                    dh.setText(Strings.t(ar, "حالة الصفحة و Storage", "DOM & Client Storage"));
                    dh.setTextColor(UiKit.ACCENT_GREEN);
                    dh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                    dh.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    domCard.addView(dh);

                    String url = dom.optString("url", "-");
                    String cookie = dom.optString("cookie", "");
                    JSONArray lKeys = dom.optJSONArray("localKeys");
                    JSONArray sKeys = dom.optJSONArray("sessionKeys");
                    JSONArray scripts = dom.optJSONArray("scripts");

                    StringBuilder dInfo = new StringBuilder();
                    dInfo.append("URL: ").append(url).append("\n");
                    dInfo.append("localStorage keys (").append(lKeys != null ? lKeys.length() : 0).append("): ")
                            .append(joinArr(lKeys, 8)).append("\n");
                    dInfo.append("sessionStorage keys (").append(sKeys != null ? sKeys.length() : 0).append("): ")
                            .append(joinArr(sKeys, 8)).append("\n");
                    dInfo.append("document.cookie: ").append(cookie.isEmpty() ? "(empty / HttpOnly)" : cookie).append("\n");
                    dInfo.append("Scripts (").append(scripts != null ? scripts.length() : 0).append("): ")
                            .append(joinArr(scripts, 6));

                    TextView dt = new TextView(activity);
                    dt.setText(dInfo.toString());
                    dt.setTextColor(UiKit.TEXT_MAIN);
                    dt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                    dt.setTypeface(Typeface.MONOSPACE);
                    dt.setPadding(0, UiKit.dp(activity, 6), 0, 0);
                    domCard.addView(dt);
                    outBox.addView(domCard);
                    dumpTxt.append(dInfo).append("\n\n");
                }

                LinearLayout netCard = UiKit.makeCard(activity, 12, 12);
                TextView nh = new TextView(activity);
                nh.setText(Strings.t(ar, "آخر ترويسات استجابة الشبكة (HTTP Headers)", "Recent HTTP Response Headers"));
                nh.setTextColor(UiKit.ACCENT_BLUE);
                nh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                nh.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                netCard.addView(nh);

                StringBuilder nb = new StringBuilder();
                if (netLogs == null || netLogs.length() == 0) {
                    nb.append(Strings.t(ar, "لا توجد طلبات مسجلة بعد — تصفح أي رابط وسيظهر هنا.", "No HTTP responses logged yet — load a site in Portal."));
                } else {
                    for (int i = 0; i < netLogs.length(); i++) {
                        JSONObject item = netLogs.optJSONObject(i);
                        if (item == null) continue;
                        nb.append("[").append(item.optString("status", "")).append("] ")
                                .append(item.optString("type", "")).append(" ")
                                .append(item.optString("url", "")).append("\n");
                        JSONArray hdrs = item.optJSONArray("headers");
                        if (hdrs != null && hdrs.length() > 0) {
                            nb.append("   ");
                            for (int h = 0; h < Math.min(4, hdrs.length()); h++) {
                                nb.append(hdrs.optString(h)).append(h + 1 < hdrs.length() ? " | " : "");
                            }
                            nb.append("\n");
                        }
                    }
                }
                dumpTxt.append(nb);

                TextView nt = new TextView(activity);
                nt.setText(nb.toString().trim());
                nt.setTextColor(UiKit.TEXT_SUB);
                nt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                nt.setTypeface(Typeface.MONOSPACE);
                nt.setPadding(0, UiKit.dp(activity, 6), 0, 0);
                netCard.addView(nt);
                outBox.addView(netCard);

                TextView copyAll = UiKit.makePill(activity, Strings.t(ar, "نسخ تقرير DevTools", "Copy Snapshot"),
                        UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 11.5f, 10);
                copyAll.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("msf_devtools", dumpTxt.toString()));
                        Toast.makeText(activity, Strings.t(ar, "تم النسخ", "Copied"), Toast.LENGTH_SHORT).show();
                    }
                });
                outBox.addView(copyAll);
            });

            try {
                JSONObject req = new JSONObject();
                req.put("type", "get_devtools_dump");
                req.put("requestId", reqId);
                PortalPrivacyShield.sendBridgeMessage(req);
            } catch (Throwable ignored) {
            }

            MAIN.postDelayed(() -> {
                if (PENDING.remove(reqId) != null) {
                    statusTv.setText(Strings.t(ar, "انتهت المهلة — تأكد من فتح صفحة ويب.", "Timed out — ensure a page is open."));
                }
            }, 3500);
        };

        TextView refBtn = UiKit.makePill(activity, Strings.t(ar, "تحديث اللقطة", "Refresh Snapshot"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 999);
        LinearLayout.LayoutParams rfLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rfLp.topMargin = UiKit.dp(activity, 6);
        rfLp.bottomMargin = UiKit.dp(activity, 8);
        refBtn.setOnClickListener(v -> fetch.run());
        host.addView(refBtn, rfLp);

        fetch.run();
    }

    private static void buildSiteRulesTab(
            Activity activity, LinearLayout host, String activeUrl, boolean ar, Runnable refresh
    ) {
        String currentHost = extractHost(activeUrl);
        LinearLayout curCard = UiKit.makeCard(activity, 12, 12);
        TextView hdr = new TextView(activity);
        hdr.setText(Strings.t(ar,
                currentHost.isEmpty() ? "لا يوجد موقع نشط حالياً" : "الدومين الحالي: " + currentHost,
                currentHost.isEmpty() ? "No active site opened" : "Current Host: " + currentHost));
        hdr.setTextColor(UiKit.TEXT_MAIN);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        curCard.addView(hdr);

        TextView sub = new TextView(activity);
        String curMode = currentHost.isEmpty() ? "" : PortalPrivacyShield.getSiteRule(activity, currentHost);
        sub.setText(Strings.t(ar,
                "القاعدة المطبقة الآن: " + (curMode.isEmpty() ? "الافتراضي العام" : curMode.toUpperCase(Locale.ROOT)),
                "Active override: " + (curMode.isEmpty() ? "Global Default" : curMode.toUpperCase(Locale.ROOT))));
        sub.setTextColor(UiKit.ACCENT_BLUE);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        sub.setPadding(0, UiKit.dp(activity, 3), 0, UiKit.dp(activity, 8));
        curCard.addView(sub);

        EditText hostInput = makeInput(activity, "example.com");
        if (!currentHost.isEmpty()) hostInput.setText(currentHost);
        curCard.addView(hostInput);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = UiKit.dp(activity, 8);
        btnRow.setLayoutParams(brLp);

        String[][] modes = {
                {"", Strings.t(ar, "افتراضي", "Default"), String.valueOf(UiKit.TEXT_SUB)},
                {"cf_fix", "CF Fix", String.valueOf(UiKit.ACCENT_ORANGE)},
                {"strict", "Strict", String.valueOf(UiKit.ACCENT_GREEN)},
                {"raw", "Raw", String.valueOf(UiKit.ACCENT_DANGER)}
        };
        for (int i = 0; i < modes.length; i++) {
            final String modeVal = modes[i][0];
            int color = Integer.parseInt(modes[i][2]);
            boolean selected = curMode.equals(modeVal);
            TextView b = UiKit.makePill(activity, modes[i][1],
                    selected ? color : UiKit.BG_CARD_ALT,
                    selected ? Color.TRANSPARENT : UiKit.BORDER,
                    selected ? Color.WHITE : color, 10.5f, 8);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < modes.length - 1) bLp.setMarginEnd(UiKit.dp(activity, 5));
            b.setGravity(Gravity.CENTER);
            b.setOnClickListener(v -> {
                String h = hostInput.getText().toString().trim().toLowerCase(Locale.ROOT);
                if (h.isEmpty()) {
                    Toast.makeText(activity, Strings.t(ar, "أدخل اسم النطاق أولاً", "Enter domain first"), Toast.LENGTH_SHORT).show();
                    return;
                }
                PortalPrivacyShield.setSiteRule(activity, h, modeVal);
                Toast.makeText(activity, Strings.t(ar, "تم حفظ قاعدة: " + h, "Saved rule for: " + h), Toast.LENGTH_SHORT).show();
                refresh.run();
            });
            btnRow.addView(b, bLp);
        }
        curCard.addView(btnRow);
        host.addView(curCard);

        JSONObject all = PortalPrivacyShield.getSiteRulesJson(activity);
        if (all.length() > 0) {
            TextView listHdr = new TextView(activity);
            listHdr.setText(Strings.t(ar, "القواعد المحفوظة (" + all.length() + ")", "Saved Per-Site Rules (" + all.length() + ")"));
            listHdr.setTextColor(UiKit.TEXT_MAIN);
            listHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            listHdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            listHdr.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 6));
            host.addView(listHdr);

            Iterator<String> keys = all.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                String v = all.optString(k, "");
                LinearLayout row = UiKit.makeCard(activity, 10, 6);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);

                TextView tv = new TextView(activity);
                tv.setText(k + "  ->  " + v.toUpperCase(Locale.ROOT));
                tv.setTextColor(UiKit.TEXT_MAIN);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                row.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView del = UiKit.makePill(activity, Strings.t(ar, "حذف", "Del"),
                        UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 10.5f, 999);
                del.setOnClickListener(view -> {
                    PortalPrivacyShield.setSiteRule(activity, k, "");
                    refresh.run();
                });
                row.addView(del);
                host.addView(row);
            }
        }
    }

    private static void buildProxyTab(
            Activity activity, LinearLayout host, boolean ar, Runnable refresh
    ) {
        SharedPreferences sp = activity.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);
        boolean enabled = PortalPrivacyShield.isProxyEnabled(activity);
        String curType = sp.getString("shield_proxy_type", "socks");
        String curHost = sp.getString("shield_proxy_host", "127.0.0.1");
        int curPort = sp.getInt("shield_proxy_port", 9050);

        LinearLayout tog = UiKit.makeOptionRow(
                activity,
                Strings.t(ar, enabled ? "توجيه البروكسي مفعّل (SOCKS5 / HTTP)" : "تفعيل بروكسي مستقل للمتصفح",
                        enabled ? "Per-Browser Proxy: ACTIVE" : "Enable Per-Browser Proxy"),
                Strings.t(ar, "يدعم Orbot (Tor 127.0.0.1:9050) أو أي بروكسي SOCKS5/HTTP مع منع تسرب DNS",
                        "Routes only Portal traffic via SOCKS5/HTTP with proxyDNS (bypasses localhost)"),
                enabled,
                UiKit.ACCENT_GREEN
        );

        EditText hostEt = makeInput(activity, "127.0.0.1");
        hostEt.setText(curHost);

        EditText portEt = makeInput(activity, "9050");
        portEt.setInputType(InputType.TYPE_CLASS_NUMBER);
        portEt.setText(String.valueOf(curPort));

        final String[] selType = {curType};
        tog.setOnClickListener(v -> {
            int p = parsePort(portEt.getText().toString(), 9050);
            PortalPrivacyShield.setProxyConfig(activity, !enabled, selType[0], hostEt.getText().toString(), p);
            PortalPrivacyShield.syncExtensionState(activity);
            refresh.run();
        });
        host.addView(tog);

        LinearLayout card = UiKit.makeCard(activity, 12, 12);
        TextView lbl = new TextView(activity);
        lbl.setText(Strings.t(ar, "إعدادات المضيف والمنفذ", "Proxy Type, Host & Port"));
        lbl.setTextColor(UiKit.TEXT_MAIN);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        lbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        lbl.setPadding(0, 0, 0, UiKit.dp(activity, 6));
        card.addView(lbl);

        LinearLayout typeRow = new LinearLayout(activity);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView bSocks = UiKit.makePill(activity, "SOCKS5 (Tor / SSH)",
                "socks".equals(selType[0]) ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                "socks".equals(selType[0]) ? Color.TRANSPARENT : UiKit.BORDER,
                "socks".equals(selType[0]) ? Color.WHITE : UiKit.TEXT_SUB, 11f, 9);
        TextView bHttp = UiKit.makePill(activity, "HTTP / HTTPS",
                "http".equals(selType[0]) ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                "http".equals(selType[0]) ? Color.TRANSPARENT : UiKit.BORDER,
                "http".equals(selType[0]) ? Color.WHITE : UiKit.TEXT_SUB, 11f, 9);
        LinearLayout.LayoutParams tLp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tLp1.setMarginEnd(UiKit.dp(activity, 6));
        bSocks.setGravity(Gravity.CENTER);
        bHttp.setGravity(Gravity.CENTER);
        bSocks.setOnClickListener(v -> {
            selType[0] = "socks";
            bSocks.setBackground(UiKit.rippleRound(activity, UiKit.ACCENT_BLUE, Color.TRANSPARENT, 9));
            bSocks.setTextColor(Color.WHITE);
            bHttp.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 9));
            bHttp.setTextColor(UiKit.TEXT_SUB);
        });
        bHttp.setOnClickListener(v -> {
            selType[0] = "http";
            bHttp.setBackground(UiKit.rippleRound(activity, UiKit.ACCENT_BLUE, Color.TRANSPARENT, 9));
            bHttp.setTextColor(Color.WHITE);
            bSocks.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 9));
            bSocks.setTextColor(UiKit.TEXT_SUB);
        });
        typeRow.addView(bSocks, tLp1);
        typeRow.addView(bHttp, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(typeRow);

        LinearLayout hpRow = new LinearLayout(activity);
        hpRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams hpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hpLp.topMargin = UiKit.dp(activity, 8);
        LinearLayout.LayoutParams hEtLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f);
        hEtLp.setMarginEnd(UiKit.dp(activity, 6));
        hpRow.addView(hostEt, hEtLp);
        hpRow.addView(portEt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(hpRow, hpLp);

        LinearLayout actRow = new LinearLayout(activity);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = UiKit.dp(activity, 8);

        TextView torPreset = UiKit.makePill(activity, "Orbot Tor (9050)",
                UiKit.BG_CARD_ALT, UiKit.ACCENT_PURPLE, UiKit.ACCENT_PURPLE, 11f, 9);
        torPreset.setGravity(Gravity.CENTER);
        torPreset.setOnClickListener(v -> {
            PortalPrivacyShield.setProxyConfig(activity, true, "socks", "127.0.0.1", 9050);
            PortalPrivacyShield.syncExtensionState(activity);
            Toast.makeText(activity, Strings.t(ar, "تم تفعيل مسار Tor 127.0.0.1:9050", "Tor SOCKS5 127.0.0.1:9050 active"), Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        LinearLayout.LayoutParams tpLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tpLp.setMarginEnd(UiKit.dp(activity, 6));

        TextView saveBtn = UiKit.makePill(activity, Strings.t(ar, "حفظ وتطبيق", "Save & Apply"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setOnClickListener(v -> {
            int p = parsePort(portEt.getText().toString(), 9050);
            PortalPrivacyShield.setProxyConfig(activity, true, selType[0], hostEt.getText().toString(), p);
            PortalPrivacyShield.syncExtensionState(activity);
            Toast.makeText(activity, Strings.t(ar, "تم حفظ البروكسي", "Proxy settings saved"), Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        actRow.addView(torPreset, tpLp);
        actRow.addView(saveBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(actRow, actLp);
        host.addView(card);
    }

    private static EditText makeInput(Context ctx, String hint) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(ctx, 9));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(ctx, 9);
        et.setPadding(p, p, p, p);
        return et;
    }

    private static int parsePort(String s, int fb) {
        try {
            int p = Integer.parseInt(s.trim());
            return (p > 0 && p <= 65535) ? p : fb;
        } catch (Throwable ignored) {
            return fb;
        }
    }

    private static String extractHost(String raw) {
        if (raw == null || !raw.startsWith("http")) return "";
        try {
            String h = Uri.parse(raw).getHost();
            if (h == null || "127.0.0.1".equals(h) || "localhost".equals(h)) return "";
            return h.toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String joinArr(JSONArray arr, int limit) {
        if (arr == null || arr.length() == 0) return "none";
        StringBuilder sb = new StringBuilder();
        int n = Math.min(arr.length(), limit);
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append(", ");
            sb.append(arr.optString(i));
        }
        if (arr.length() > limit) sb.append(" (+" + (arr.length() - limit) + ")");
        return sb.toString();
    }
}
