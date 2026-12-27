package com.agy.devhub;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Wi-Fi Evil-Twin Detector & BLE Tracker-Tag Radar (AirTag / SmartTag / Tile / Unknown Beacons).
 * Supports Android standard Wi-Fi/BLE permissions + Shizuku fallback (`cmd wifi list-scan-results`).
 */
public final class WirelessRadarDialog {

    private static final int REQ_RADAR_PERMS = 4472;
    private static final String PREF_TRUSTED_APS = "radar_trusted_aps_json";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, BleSighting> BLE_SEEN = new LinkedHashMap<>();

    private static final class BleSighting {
        final String mac;
        final String tagType;
        int rssi;
        int sightings;
        long lastSeenMs;

        BleSighting(String mac, String tagType, int rssi) {
            this.mac = mac;
            this.tagType = tagType;
            this.rssi = rssi;
            this.sightings = 1;
            this.lastSeenMs = System.currentTimeMillis();
        }
    }

    private WirelessRadarDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {0}; // 0=Wi-Fi Evil-Twin, 1=BLE Tracker Radar
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = UiKit.dp(activity, 10);
        root.addView(tabRow, tLp);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        Runnable[] renderTabs = new Runnable[1];
        Runnable[] renderBody = new Runnable[1];

        renderTabs[0] = () -> {
            tabRow.removeAllViews();
            String[] labels = {
                    Strings.t(ar, "رادار Evil-Twin Wi-Fi", "Wi-Fi Evil-Twin Radar"),
                    Strings.t(ar, "كاشف متتبعات BLE", "BLE Tracker-Tag Radar")
            };
            for (int i = 0; i < 2; i++) {
                int idx = i;
                boolean sel = tab[0] == idx;
                TextView p = UiKit.makePill(activity, labels[i],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB, 11.5f, 10);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i == 0) lp.setMarginEnd(UiKit.dp(activity, 6));
                p.setOnClickListener(v -> {
                    tab[0] = idx;
                    renderTabs[0].run();
                    renderBody[0].run();
                });
                tabRow.addView(p, lp);
            }
        };

        renderBody[0] = () -> {
            host.removeAllViews();
            if (tab[0] == 0) {
                buildWifiRadarTab(activity, shizuku, ar, host, renderBody[0]);
            } else {
                buildBleRadarTab(activity, ar, host);
            }
        };

        renderTabs[0].run();
        renderBody[0].run();

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "الرادار اللاسلكي: Evil-Twin و BLE", "Wireless Rogue & Tracker Radar"),
                Strings.t(ar, "اكتشاف نقاط Wi-Fi المزيفة وأجهزة التتبع القريبة (AirTag / SmartTag / Tile)",
                        "Detect Wi-Fi Evil-Twin AP spoofing & nearby BLE stalker tags"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static void requestRadarPerms(Activity activity) {
        List<String> req = new ArrayList<>();
        if (activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            req.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 31) {
            if (activity.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                req.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            if (activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                req.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
        }
        if (!req.isEmpty()) {
            activity.requestPermissions(req.toArray(new String[0]), REQ_RADAR_PERMS);
        }
    }

    @SuppressLint("MissingPermission")
    private static void buildWifiRadarTab(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            LinearLayout host,
            Runnable refresh
    ) {
        LinearLayout ctrl = UiKit.makeCard(activity, 13, 12);
        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView scanBtn = UiKit.makePill(activity, Strings.t(ar, "مسح نقاط Wi-Fi الآن", "Scan Wi-Fi APs"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        scanBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
        sLp.setMarginEnd(UiKit.dp(activity, 6));
        btnRow.addView(scanBtn, sLp);

        TextView trustBtn = UiKit.makePill(activity, Strings.t(ar, "توثيق الشبكة الحالية", "Trust Current AP"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11f, 9);
        trustBtn.setGravity(Gravity.CENTER);
        btnRow.addView(trustBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ctrl.addView(btnRow);

        TextView statusTv = new TextView(activity);
        statusTv.setTextColor(UiKit.TEXT_SUB);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        statusTv.setPadding(0, UiKit.dp(activity, 8), 0, 0);
        ctrl.addView(statusTv);
        host.addView(ctrl);

        LinearLayout resultsList = new LinearLayout(activity);
        resultsList.setOrientation(LinearLayout.VERTICAL);
        host.addView(resultsList);

        trustBtn.setOnClickListener(v -> {
            WifiManager wm = (WifiManager) activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return;
            if (activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                requestRadarPerms(activity);
                return;
            }
            WifiInfo wi = wm.getConnectionInfo();
            if (wi == null || wi.getBSSID() == null || "02:00:00:00:00:00".equals(wi.getBSSID())) {
                Toast.makeText(activity, Strings.t(ar, "اتصل بشبكة Wi-Fi وامنح إذن الموقع أولاً", "Connect to Wi-Fi & grant location first"), Toast.LENGTH_SHORT).show();
                return;
            }
            String ssid = wi.getSSID() != null ? wi.getSSID().replace("\"", "") : "";
            String bssid = wi.getBSSID().toLowerCase(Locale.ROOT);
            saveTrustedAp(activity, ssid, bssid, "WPA");
            Toast.makeText(activity, Strings.t(ar, "تم توثيق الشبكة: ", "Trusted AP saved: ") + ssid + " (" + bssid + ")", Toast.LENGTH_LONG).show();
            refresh.run();
        });

        Runnable runWifiAudit = () -> {
            resultsList.removeAllViews();
            WifiManager wm = (WifiManager) activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            boolean hasLoc = activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
            if (!hasLoc) requestRadarPerms(activity);

            List<ApEntry> aps = new ArrayList<>();
            if (wm != null && hasLoc) {
                try {
                    wm.startScan();
                    List<android.net.wifi.ScanResult> sr = wm.getScanResults();
                    if (sr != null) {
                        for (android.net.wifi.ScanResult r : sr) {
                            String ssid = r.SSID != null && !r.SSID.isEmpty() ? r.SSID : "<HIDDEN SSID>";
                            String bssid = r.BSSID != null ? r.BSSID.toLowerCase(Locale.ROOT) : "";
                            aps.add(new ApEntry(ssid, bssid, r.capabilities != null ? r.capabilities : "", r.level));
                        }
                    }
                } catch (Throwable ignored) {
                }
            }

            if (aps.isEmpty() && shizuku != null && shizuku.hasShizukuPermission()) {
                statusTv.setText(Strings.t(ar, "جاري قراءة نتائج المسح عبر Shizuku...", "Reading Wi-Fi scan results via Shizuku..."));
                shizuku.runCommandAsync("cmd wifi list-scan-results 2>/dev/null | head -n 45", res -> {
                    if (res.ok && res.output != null) {
                        List<ApEntry> szAps = parseShizukuWifiOutput(res.output);
                        renderWifiEntries(activity, resultsList, statusTv, szAps, ar);
                    } else {
                        statusTv.setText(Strings.t(ar, "تعذر المسح — تأكد من تفعيل الموقع أو Shizuku.", "Scan unavailable — enable Location or Shizuku."));
                    }
                });
            } else {
                renderWifiEntries(activity, resultsList, statusTv, aps, ar);
            }
        };

        scanBtn.setOnClickListener(v -> runWifiAudit.run());
        runWifiAudit.run();
    }

    private static final class ApEntry {
        final String ssid;
        final String bssid;
        final String caps;
        final int rssi;

        ApEntry(String ssid, String bssid, String caps, int rssi) {
            this.ssid = ssid;
            this.bssid = bssid;
            this.caps = caps;
            this.rssi = rssi;
        }
    }

    private static void renderWifiEntries(
            Activity activity,
            LinearLayout listHost,
            TextView statusTv,
            List<ApEntry> aps,
            boolean ar
    ) {
        listHost.removeAllViews();
        if (aps.isEmpty()) {
            statusTv.setText(Strings.t(ar, "لم يتم العثور على شبكات (تأكد من تشغيل Wi-Fi وإذن الموقع).", "No Wi-Fi networks returned (check Wi-Fi & Location permission)."));
            return;
        }

        Map<String, Set<String>> ssidToBssids = new HashMap<>();
        Map<String, Boolean> ssidHasOpen = new HashMap<>();
        Map<String, Boolean> ssidHasSecure = new HashMap<>();
        for (ApEntry ap : aps) {
            ssidToBssids.computeIfAbsent(ap.ssid, k -> new HashSet<>()).add(ap.bssid);
            boolean open = isOpenCap(ap.caps);
            if (open) ssidHasOpen.put(ap.ssid, true);
            else ssidHasSecure.put(ap.ssid, true);
        }

        Map<String, Set<String>> trusted = loadTrustedAps(activity);
        int alerts = 0;
        Collections.sort(aps, (a, b) -> Integer.compare(b.rssi, a.rssi));

        for (ApEntry ap : aps) {
            boolean rogueBssid = trusted.containsKey(ap.ssid) && !trusted.get(ap.ssid).contains(ap.bssid);
            boolean downgradeTwin = Boolean.TRUE.equals(ssidHasOpen.get(ap.ssid)) && Boolean.TRUE.equals(ssidHasSecure.get(ap.ssid));
            boolean openNet = isOpenCap(ap.caps);
            boolean isAlert = rogueBssid || downgradeTwin;
            if (isAlert) alerts++;

            LinearLayout card = UiKit.makeCard(activity, true);
            TextView title = new TextView(activity);
            String badge = rogueBssid ? "  [ROGUE BSSID!]" : (downgradeTwin ? "  [EVIL-TWIN DOWNGRADE!]" : (openNet ? "  [OPEN]" : ""));
            title.setText(ap.ssid + badge);
            title.setTextColor(isAlert ? UiKit.ACCENT_DANGER : (openNet ? UiKit.ACCENT_ORANGE : UiKit.TEXT_MAIN));
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            card.addView(title);

            TextView sub = new TextView(activity);
            int dupCount = ssidToBssids.getOrDefault(ap.ssid, Collections.emptySet()).size();
            sub.setText("BSSID: " + ap.bssid + " • " + ap.rssi + " dBm • APs:" + dupCount + "\n" + ap.caps);
            sub.setTextColor(UiKit.TEXT_SUB);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            card.addView(sub);

            card.setOnClickListener(v -> {
                saveTrustedAp(activity, ap.ssid, ap.bssid, ap.caps);
                Toast.makeText(activity, Strings.t(ar, "تمت إضافة AP للموثوقة: ", "Added to Trusted APs: ") + ap.bssid, Toast.LENGTH_SHORT).show();
            });
            listHost.addView(card);
        }

        statusTv.setText(Strings.t(ar,
                "الشبكات المرصودة: " + aps.size() + " • إنذارات Evil-Twin: " + alerts + " (اضغط على أي AP لتوثيقها)",
                "APs scanned: " + aps.size() + " • Evil-Twin alerts: " + alerts + " (tap any AP to trust BSSID)"));
        statusTv.setTextColor(alerts > 0 ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN);
    }

    @SuppressLint("MissingPermission")
    private static void buildBleRadarTab(Activity activity, boolean ar, LinearLayout host) {
        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        TextView scanBtn = UiKit.makePill(activity, Strings.t(ar, "بدء مسح BLE (6 ثوانٍ)", "Start 6s BLE Tracker Scan"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 12f, 9);
        scanBtn.setGravity(Gravity.CENTER);
        card.addView(scanBtn);

        TextView statusTv = new TextView(activity);
        statusTv.setText(Strings.t(ar,
                "يرصد إعلانات BLE القريبة: Apple Find My / AirTag، Samsung SmartTag، Tile، Google FMD.",
                "Detects nearby Apple AirTag/FindMy, Samsung SmartTag, Tile & Google FMD beacons."));
        statusTv.setTextColor(UiKit.TEXT_SUB);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        statusTv.setPadding(0, UiKit.dp(activity, 8), 0, 0);
        card.addView(statusTv);
        host.addView(card);

        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        host.addView(listBox);

        Runnable renderBle = () -> {
            listBox.removeAllViews();
            List<BleSighting> items = new ArrayList<>(BLE_SEEN.values());
            Collections.sort(items, (a, b) -> Integer.compare(b.rssi, a.rssi));
            int trackerCount = 0;
            for (BleSighting s : items) {
                boolean isKnownTracker = !"BLE Device".equals(s.tagType);
                if (isKnownTracker) trackerCount++;
                LinearLayout row = UiKit.makeCard(activity, false);
                TextView t = new TextView(activity);
                String dist = s.rssi >= -55 ? "VERY CLOSE (<1.5m)" : (s.rssi >= -72 ? "NEAR (2-5m)" : "FAR (>6m)");
                t.setText(s.tagType + " • " + s.mac + " [" + dist + "]");
                t.setTextColor(isKnownTracker ? UiKit.ACCENT_DANGER : UiKit.TEXT_MAIN);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                row.addView(t);

                TextView sub = new TextView(activity);
                sub.setText("RSSI: " + s.rssi + " dBm • Sightings across scans: " + s.sightings
                        + (s.sightings >= 3 && isKnownTracker ? " [PERSISTENT / MOVING WITH YOU?]" : ""));
                sub.setTextColor(UiKit.TEXT_SUB);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                row.addView(sub);
                listBox.addView(row);
            }
            if (!items.isEmpty()) {
                statusTv.setText(Strings.t(ar,
                        "الأجهزة المرصودة: " + items.size() + " • أجهزة تتبع محتملة: " + trackerCount,
                        "BLE Beacons: " + items.size() + " • Known Tracker Tags: " + trackerCount));
                statusTv.setTextColor(trackerCount > 0 ? UiKit.ACCENT_ORANGE : UiKit.ACCENT_GREEN);
            }
        };

        renderBle.run();

        scanBtn.setOnClickListener(v -> {
            requestRadarPerms(activity);
            boolean canScan = Build.VERSION.SDK_INT < 31
                    || activity.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
            if (!canScan) {
                Toast.makeText(activity, Strings.t(ar, "يرجى منح إذن البلوتوث ثم إعادة الضغط", "Grant Bluetooth permission then tap Scan again"), Toast.LENGTH_SHORT).show();
                return;
            }
            BluetoothManager bm = (BluetoothManager) activity.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter adapter = bm != null ? bm.getAdapter() : BluetoothAdapter.getDefaultAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                statusTv.setText(Strings.t(ar, "البلوتوث مغلق حالياً — شغّل البلوتوث لإجراء المسح.", "Bluetooth is OFF — enable Bluetooth to scan."));
                return;
            }
            BluetoothLeScanner scanner = adapter.getBluetoothLeScanner();
            if (scanner == null) return;

            statusTv.setText(Strings.t(ar, "جاري مسح BLE لمدة 6 ثوانٍ...", "Scanning BLE beacons for 6 seconds..."));
            ScanCallback cb = new ScanCallback() {
                @Override
                public void onScanResult(int callbackType, ScanResult result) {
                    if (result == null || result.getDevice() == null) return;
                    String mac = result.getDevice().getAddress();
                    String tagType = classifyBleTracker(result.getScanRecord());
                    BleSighting cur = BLE_SEEN.get(mac);
                    if (cur == null) {
                        BLE_SEEN.put(mac, new BleSighting(mac, tagType, result.getRssi()));
                    } else {
                        cur.rssi = result.getRssi();
                        cur.sightings++;
                        cur.lastSeenMs = System.currentTimeMillis();
                    }
                    MAIN.post(renderBle);
                }
            };
            scanner.startScan(cb);
            MAIN.postDelayed(() -> {
                try {
                    scanner.stopScan(cb);
                } catch (Throwable ignored) {
                }
                renderBle.run();
            }, 6000);
        });
    }

    private static String classifyBleTracker(ScanRecord rec) {
        if (rec == null) return "BLE Device";
        SparseArray<byte[]> mfg = rec.getManufacturerSpecificData();
        if (mfg != null) {
            byte[] apple = mfg.get(0x004C);
            if (apple != null && apple.length >= 2 && (apple[0] & 0xFF) == 0x12) {
                return "Apple FindMy / AirTag";
            }
            if (mfg.get(0x0075) != null && rec.getServiceData(ParcelUuid.fromString("0000fd5a-0000-1000-8000-00805f9b34fb")) != null) {
                return "Samsung SmartTag";
            }
        }
        List<ParcelUuid> uuids = rec.getServiceUuids();
        if (uuids != null) {
            for (ParcelUuid u : uuids) {
                String s = u.toString().toLowerCase(Locale.ROOT);
                if (s.startsWith("0000fd5a")) return "Samsung SmartTag";
                if (s.startsWith("0000feed")) return "Tile Tracker";
                if (s.startsWith("0000fe2c") || s.startsWith("0000fef3")) return "Google FindMy Tag";
                if (s.startsWith("0000fd44")) return "Apple FindMy Accessory";
            }
        }
        return "BLE Device";
    }

    private static boolean isOpenCap(String caps) {
        if (caps == null) return true;
        String u = caps.toUpperCase(Locale.ROOT);
        return !u.contains("WPA") && !u.contains("WEP") && !u.contains("SAE") && !u.contains("PSK") && !u.contains("EAP");
    }

    private static List<ApEntry> parseShizukuWifiOutput(String out) {
        List<ApEntry> list = new ArrayList<>();
        for (String line : out.split("\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("BSSID") || t.startsWith("---")) continue;
            String[] parts = t.split("\\s{2,}");
            if (parts.length >= 4 && parts[0].contains(":")) {
                String bssid = parts[0].trim().toLowerCase(Locale.ROOT);
                int rssi = -70;
                try { rssi = Integer.parseInt(parts[2].replaceAll("[^0-9\\-]", "")); } catch (Throwable ignored) {}
                String ssid = parts.length >= 5 ? parts[4].trim() : parts[3].trim();
                String caps = parts.length >= 4 ? parts[3].trim() : "";
                list.add(new ApEntry(ssid.isEmpty() ? "<HIDDEN>" : ssid, bssid, caps, rssi));
            }
        }
        return list;
    }

    private static Map<String, Set<String>> loadTrustedAps(Context ctx) {
        Map<String, Set<String>> map = new HashMap<>();
        try {
            JSONObject obj = new JSONObject(ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                    .getString(PREF_TRUSTED_APS, "{}"));
            java.util.Iterator<String> it = obj.keys();
            while (it.hasNext()) {
                String ssid = it.next();
                JSONArray arr = obj.optJSONArray(ssid);
                Set<String> set = new HashSet<>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) set.add(arr.optString(i));
                }
                map.put(ssid, set);
            }
        } catch (Throwable ignored) {
        }
        return map;
    }

    private static void saveTrustedAp(Context ctx, String ssid, String bssid, String caps) {
        if (ssid == null || ssid.isEmpty() || bssid == null || bssid.isEmpty()) return;
        SharedPreferences sp = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);
        try {
            JSONObject obj = new JSONObject(sp.getString(PREF_TRUSTED_APS, "{}"));
            JSONArray arr = obj.optJSONArray(ssid);
            if (arr == null) arr = new JSONArray();
            boolean exists = false;
            for (int i = 0; i < arr.length(); i++) {
                if (bssid.equalsIgnoreCase(arr.optString(i))) exists = true;
            }
            if (!exists) arr.put(bssid.toLowerCase(Locale.ROOT));
            obj.put(ssid, arr);
            sp.edit().putString(PREF_TRUSTED_APS, obj.toString()).apply();
        } catch (Throwable ignored) {
        }
    }
}
