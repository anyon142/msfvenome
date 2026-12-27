package com.agy.devhub;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * ShizuWall Engine — Rootless No-VPN System Firewall using Android's native
 * FIREWALL_CHAIN_OEM_DENY_3 (`cmd connectivity set-chain3-enabled` +
 * `set-package-networking-enabled`) & background netpolicy UID controls via Shizuku.
 * Leaves the single Android VPN slot completely free for WARP / WireGuard / Tor VPNs!
 */
public final class ShizuWallDialog {

    private static final String PREFS = "devhub_prefs";
    private static final String KEY_BLOCKED_PKGS = "shizuwall_blocked_pkgs_json";
    private static final String KEY_CHAIN_ENABLED = "shizuwall_chain_active";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static final class AppNetRow {
        public final String packageName;
        public final String label;
        public final int uid;
        public final boolean isSystem;

        public AppNetRow(String packageName, String label, int uid, boolean isSystem) {
            this.packageName = packageName;
            this.label = label;
            this.uid = uid;
            this.isSystem = isSystem;
        }
    }

    private ShizuWallDialog() {
    }

    public static Set<String> getBlockedPackages(Context ctx) {
        Set<String> set = new HashSet<>();
        try {
            String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BLOCKED_PKGS, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String p = arr.optString(i, "").trim();
                if (!p.isEmpty()) set.add(p);
            }
        } catch (Throwable ignored) {
        }
        return set;
    }

    private static void saveBlockedPackages(Context ctx, Set<String> pkgs) {
        JSONArray arr = new JSONArray();
        for (String p : pkgs) arr.put(p);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_BLOCKED_PKGS, arr.toString()).apply();
    }

    public static boolean isPackageBlocked(Context ctx, String pkg) {
        return getBlockedPackages(ctx).contains(pkg);
    }

    public static boolean isChainMasterEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CHAIN_ENABLED, false);
    }

    public static void blockPackageViaShizukuAsync(Context ctx, ShizukuHelper shizuku, String pkg, boolean block, Runnable onDone) {
        if (ctx == null || pkg == null || !pkg.matches("[a-zA-Z0-9._]+") || ctx.getPackageName().equals(pkg)) {
            if (onDone != null) MAIN.post(onDone);
            return;
        }
        Set<String> set = getBlockedPackages(ctx);
        if (block) set.add(pkg);
        else set.remove(pkg);
        saveBlockedPackages(ctx, set);
        if (block) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_CHAIN_ENABLED, true).apply();
        }

        int uid = resolveUid(ctx, pkg);
        StringBuilder cmd = new StringBuilder();
        if (block) {
            cmd.append("cmd connectivity set-chain3-enabled true 2>/dev/null; ");
            cmd.append("cmd connectivity set-package-networking-enabled false ").append(pkg).append(" 2>/dev/null; ");
            if (uid > 1000) {
                cmd.append("cmd netpolicy add restrict-background-blacklist ").append(uid).append(" 2>/dev/null; ");
                cmd.append("cmd connectivity set-background-networking-enabled-for-uid ").append(uid).append(" false 2>/dev/null; ");
            }
            cmd.append("echo SHIZUWALL_BLOCKED ").append(pkg);
        } else {
            cmd.append("cmd connectivity set-package-networking-enabled true ").append(pkg).append(" 2>/dev/null; ");
            if (uid > 1000) {
                cmd.append("cmd netpolicy remove restrict-background-blacklist ").append(uid).append(" 2>/dev/null; ");
                cmd.append("cmd connectivity set-background-networking-enabled-for-uid ").append(uid).append(" true 2>/dev/null; ");
            }
            cmd.append("echo SHIZUWALL_ALLOWED ").append(pkg);
        }

        if (shizuku != null && shizuku.hasShizukuPermission()) {
            shizuku.runCommandAsync(cmd.toString(), res -> {
                if (onDone != null) onDone.run();
            });
        } else if (BuiltInAdbManager.get(ctx).isConnected()) {
            new Thread(() -> {
                BuiltInAdbManager.get(ctx).runShellBlocking(cmd.toString());
                if (onDone != null) MAIN.post(onDone);
            }).start();
        } else {
            if (onDone != null) MAIN.post(onDone);
        }
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onChanged) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        boolean szOk = shizuku != null && shizuku.hasShizukuPermission();

        LinearLayout infoCard = UiKit.makeCard(activity, 14, 12);
        TextView head = new TextView(activity);
        head.setText(Strings.t(ar,
                "جدار الحماية الشبح ShizuWall (بدون VPN)",
                "ShizuWall Rootless Engine (No-VPN Slot Used)"));
        head.setTextColor(szOk ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        head.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        infoCard.addView(head);

        TextView sub = new TextView(activity);
        sub.setText(Strings.t(ar,
                "يقطع الإنترنت كلياً عن أي تطبيق عبر سلسلة النظام (OEM_DENY_3 + netpolicy) عبر Shizuku — مع بقاء خانة الـ VPN حرة بالكامل لتشغيل WARP أو WireGuard!",
                "Blocks per-app internet natively via Android's FIREWALL_CHAIN_OEM_DENY_3 & netpolicy over Shizuku — keeping your VPN slot 100% free for WARP or WireGuard!"));
        sub.setTextColor(UiKit.TEXT_SUB);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        sub.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        infoCard.addView(sub);

        TextView statusBadge = new TextView(activity);
        statusBadge.setTextColor(UiKit.ACCENT_BLUE);
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        statusBadge.setTypeface(Typeface.MONOSPACE);
        infoCard.addView(statusBadge);

        LinearLayout topBtns = new LinearLayout(activity);
        topBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbLp.topMargin = UiKit.dp(activity, 8);

        TextView syncBtn = UiKit.makePill(activity, Strings.t(ar, "تفعيل السلسلة وتطبيق الكل", "Arm Chain3 & Apply"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        syncBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f);
        s1.setMarginEnd(UiKit.dp(activity, 6));
        topBtns.addView(syncBtn, s1);

        TextView clearBtn = UiKit.makePill(activity, Strings.t(ar, "السماح للكل", "Allow All"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11f, 9);
        clearBtn.setGravity(Gravity.CENTER);
        topBtns.addView(clearBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        infoCard.addView(topBtns, tbLp);
        root.addView(infoCard);

        final boolean[] showSys = {false};
        final String[] query = {""};

        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fLp.bottomMargin = UiKit.dp(activity, 8);

        EditText searchEt = new EditText(activity);
        searchEt.setHint(Strings.t(ar, "ابحث باسم التطبيق أو الحزمة...", "Filter app name or package..."));
        searchEt.setSingleLine(true);
        searchEt.setTextColor(UiKit.TEXT_MAIN);
        searchEt.setHintTextColor(UiKit.TEXT_SUB);
        searchEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        GradientDrawable sBg = new GradientDrawable();
        sBg.setColor(UiKit.BG_CARD_ALT);
        sBg.setCornerRadius(UiKit.dp(activity, 10));
        sBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        searchEt.setBackground(sBg);
        int spPad = UiKit.dp(activity, 9);
        searchEt.setPadding(spPad, spPad, spPad, spPad);
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        eLp.setMarginEnd(UiKit.dp(activity, 6));
        filterRow.addView(searchEt, eLp);

        TextView sysPill = UiKit.makePill(activity, Strings.t(ar, "تطبيقات النظام", "+System"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10.5f, 10);
        filterRow.addView(sysPill);
        root.addView(filterRow, fLp);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        root.addView(listHost);

        List<AppNetRow> allApps = loadInstalledApps(activity);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            Set<String> blocked = getBlockedPackages(activity);
            statusBadge.setText(Strings.t(ar,
                    "الحالة: " + (szOk ? "Shizuku متصل" : "Shizuku غير مفعل") + "  |  تطبيقات محظور إنترنتها: " + blocked.size(),
                    "Status: " + (szOk ? "Shizuku READY" : "Need Shizuku") + "  |  Network Blocked Apps: " + blocked.size()));

            sysPill.setBackground(UiKit.rippleRound(activity,
                    showSys[0] ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                    showSys[0] ? Color.TRANSPARENT : UiKit.BORDER, 10));
            sysPill.setTextColor(showSys[0] ? Color.WHITE : UiKit.TEXT_SUB);

            listHost.removeAllViews();
            String q = query[0].toLowerCase(Locale.ROOT).trim();
            int shown = 0;
            for (AppNetRow app : allApps) {
                if (!showSys[0] && app.isSystem && !blocked.contains(app.packageName)) continue;
                if (!q.isEmpty()
                        && !app.label.toLowerCase(Locale.ROOT).contains(q)
                        && !app.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                if (shown >= 80) break;
                shown++;
                boolean isBlk = blocked.contains(app.packageName);

                LinearLayout row = UiKit.makeCard(activity, 11, 10);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);

                LinearLayout col = new LinearLayout(activity);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView t = new TextView(activity);
                t.setText(app.label);
                t.setTextColor(isBlk ? UiKit.ACCENT_DANGER : UiKit.TEXT_MAIN);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                t.setSingleLine(true);
                col.addView(t);

                TextView p = new TextView(activity);
                p.setText(app.packageName + "  (uid=" + app.uid + ")");
                p.setTextColor(UiKit.TEXT_SUB);
                p.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                p.setTypeface(Typeface.MONOSPACE);
                p.setSingleLine(true);
                col.addView(p);
                row.addView(col);

                TextView tog = UiKit.makePill(activity,
                        isBlk ? Strings.t(ar, "محظور Net", "BLOCKED") : Strings.t(ar, "مسموح", "ALLOW"),
                        isBlk ? Color.parseColor("#3B1619") : UiKit.BG_CARD_ALT,
                        isBlk ? UiKit.ACCENT_DANGER : UiKit.BORDER,
                        isBlk ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN,
                        10.5f, 8);
                tog.setOnClickListener(v -> {
                    if (!szOk && !BuiltInAdbManager.get(activity).isConnected()) {
                        Toast.makeText(activity, Strings.t(ar, "شغّل Shizuku أولاً لتطبيق الحظر النظامي", "Connect Shizuku first to enforce firewall"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    blockPackageViaShizukuAsync(activity, shizuku, app.packageName, !isBlk, () -> {
                        if (onChanged != null) onChanged.run();
                        render[0].run();
                    });
                });
                row.addView(tog);
                listHost.addView(row);
            }
            if (shown == 0) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar, "لا توجد تطبيقات مطابقة", "No matching apps found"));
                empty.setTextColor(UiKit.TEXT_SUB);
                listHost.addView(empty);
            }
        };

        sysPill.setOnClickListener(v -> {
            showSys[0] = !showSys[0];
            render[0].run();
        });

        syncBtn.setOnClickListener(v -> {
            if (!szOk) {
                Toast.makeText(activity, Strings.t(ar, "يلزم صلاحية Shizuku", "Shizuku permission required"), Toast.LENGTH_SHORT).show();
                return;
            }
            Set<String> blocked = getBlockedPackages(activity);
            StringBuilder cmd = new StringBuilder("cmd connectivity set-chain3-enabled true; ");
            for (String p : blocked) {
                if (p.matches("[a-zA-Z0-9._]+")) {
                    cmd.append("cmd connectivity set-package-networking-enabled false ").append(p).append("; ");
                }
            }
            cmd.append("cmd connectivity get-chain3-enabled");
            shizuku.runCommandAsync(cmd.toString(), res -> {
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_CHAIN_ENABLED, true).apply();
                Toast.makeText(activity, Strings.t(ar,
                        "تم تفعيل OEM_DENY_3 وتطبيق " + blocked.size() + " قاعدة",
                        "Chain3 enabled & " + blocked.size() + " rules enforced"), Toast.LENGTH_SHORT).show();
                render[0].run();
            });
        });

        clearBtn.setOnClickListener(v -> {
            Set<String> blocked = getBlockedPackages(activity);
            StringBuilder cmd = new StringBuilder();
            for (String p : blocked) {
                if (p.matches("[a-zA-Z0-9._]+")) {
                    cmd.append("cmd connectivity set-package-networking-enabled true ").append(p).append("; ");
                    int uid = resolveUid(activity, p);
                    if (uid > 1000) {
                        cmd.append("cmd netpolicy remove restrict-background-blacklist ").append(uid).append("; ");
                    }
                }
            }
            cmd.append("cmd connectivity set-chain3-enabled false");
            saveBlockedPackages(activity, new HashSet<>());
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_CHAIN_ENABLED, false).apply();
            if (szOk) shizuku.runCommandAsync(cmd.toString(), r -> {});
            Toast.makeText(activity, Strings.t(ar, "تمت إزالة حظر الشبكة عن كل التطبيقات", "Unblocked all apps"), Toast.LENGTH_SHORT).show();
            if (onChanged != null) onChanged.run();
            render[0].run();
        });

        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                query[0] = s != null ? s.toString() : "";
                render[0].run();
            }
        });

        render[0].run();

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "ShizuWall — جدار الحماية بدون VPN", "ShizuWall — Rootless No-VPN Firewall"),
                Strings.t(ar, "حجب الإنترنت عن التطبيقات دون إشغال قناة VPN", "Per-app OS network kill-switch leaving VPN slot free"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static List<AppNetRow> loadInstalledApps(Context ctx) {
        List<AppNetRow> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        String self = ctx.getPackageName();
        try {
            List<ApplicationInfo> list = pm.getInstalledApplications(PackageManager.GET_META_DATA);
            for (ApplicationInfo ai : list) {
                if (self.equals(ai.packageName)) continue;
                boolean sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                String lbl;
                try {
                    lbl = String.valueOf(pm.getApplicationLabel(ai));
                } catch (Throwable ignored) {
                    lbl = ai.packageName;
                }
                out.add(new AppNetRow(ai.packageName, lbl, ai.uid, sys));
            }
            Collections.sort(out, (a, b) -> {
                if (a.isSystem != b.isSystem) return a.isSystem ? 1 : -1;
                return a.label.compareToIgnoreCase(b.label);
            });
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static int resolveUid(Context ctx, String pkg) {
        try {
            return ctx.getPackageManager().getApplicationInfo(pkg, 0).uid;
        } catch (Throwable ignored) {
            return -1;
        }
    }
}
