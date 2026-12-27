package com.agy.devhub;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/**
 * Notification-shade Quick Settings Tile for one-tap Private DNS switching
 * (toggles between user's chosen Private DNS host such as dns.adguard.com and Automatic/Off).
 */
public class DnsQuickTileService extends TileService {

    public static final String PREF_NAME = "devhub_prefs";
    public static final String KEY_TILE_HOST = "quick_tile_dns_host";
    public static final String DEFAULT_TILE_HOST = "dns.adguard.com";

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTileAppearance();
    }

    @Override
    public void onClick() {
        super.onClick();

        if (checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this,
                    "افتح MSFVENOME وامنح صلاحية WRITE_SECURE_SETTINGS عبر Shizuku أولاً",
                    Toast.LENGTH_LONG).show();
            Intent openApp = new Intent(this, MainActivity.class);
            openApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    startActivityAndCollapse(android.app.PendingIntent.getActivity(
                            this, 0, openApp, android.app.PendingIntent.FLAG_IMMUTABLE));
                } catch (Throwable ignored) {
                }
            } else {
                startActivityAndCollapse(openApp);
            }
            return;
        }

        java.util.List<ShizukuHelper.DnsPreset> presets = ShizukuHelper.getDnsPresets();
        String curMode = readGlobal("private_dns_mode", "opportunistic");
        String curHost = readGlobal("private_dns_specifier", "");

        int curIdx = -1;
        for (int i = 0; i < presets.size(); i++) {
            ShizukuHelper.DnsPreset p = presets.get(i);
            if ("hostname".equals(curMode) && "hostname".equals(p.mode) && curHost.equalsIgnoreCase(p.hostname)) {
                curIdx = i;
                break;
            } else if (!"hostname".equals(curMode) && curMode.equals(p.mode)) {
                curIdx = i;
                break;
            }
        }

        // Cycle bottom-to-top on every tap
        int nextIdx = (curIdx <= 0) ? (presets.size() - 1) : (curIdx - 1);
        ShizukuHelper.DnsPreset next = presets.get(nextIdx);

        try {
            Settings.Global.putString(getContentResolver(), "private_dns_mode", next.mode);
            if ("hostname".equals(next.mode) && !next.hostname.isEmpty()) {
                Settings.Global.putString(getContentResolver(), "private_dns_specifier", next.hostname);
            }
            Toast.makeText(this, "DNS الآن: " + next.titleEn, Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
        updateTileAppearance();
    }

    private void updateTileAppearance() {
        Tile tile = getQsTile();
        if (tile == null) return;

        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        String preferredHost = prefs.getString(KEY_TILE_HOST, DEFAULT_TILE_HOST);

        String mode = readGlobal("private_dns_mode", "opportunistic");
        String activeHost = readGlobal("private_dns_specifier", "");

        if ("hostname".equals(mode) && !activeHost.isEmpty()) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setLabel("DNS: " + shortHostLabel(activeHost));
            if (Build.VERSION.SDK_INT >= 29) {
                tile.setSubtitle(activeHost);
            }
        } else if ("off".equals(mode)) {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setLabel("DNS: Off");
            if (Build.VERSION.SDK_INT >= 29) {
                tile.setSubtitle("Tap for " + preferredHost);
            }
        } else {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setLabel("DNS: Auto");
            if (Build.VERSION.SDK_INT >= 29) {
                tile.setSubtitle("Tap for " + preferredHost);
            }
        }
        tile.updateTile();
    }

    private String shortHostLabel(String host) {
        if (host.contains("adguard")) return "AdGuard";
        if (host.contains("one.one") || host.contains("cloudflare")) return "Cloudflare";
        if (host.contains("quad9")) return "Quad9";
        if (host.contains("mullvad")) return "Mullvad";
        if (host.contains("google")) return "Google";
        return host.length() > 14 ? host.substring(0, 14) + "…" : host;
    }

    private String readGlobal(String key, String fallback) {
        try {
            String val = Settings.Global.getString(getContentResolver(), key);
            return val != null ? val : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
