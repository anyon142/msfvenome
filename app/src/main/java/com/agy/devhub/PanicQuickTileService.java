package com.agy.devhub;

import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/**
 * Android System Quick Settings Panic Tile:
 * One tap from the notification shade wipes clipboard + clears temporary portal data/tabs.
 */
public final class PanicQuickTileService extends TileService {

    public static final String ACTION_PANIC_WIPE_NOW = "com.agy.devhub.ACTION_PANIC_WIPE_NOW";

    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile t = getQsTile();
        if (t != null) {
            t.setState(Tile.STATE_INACTIVE);
            t.setLabel("MSF Panic Wipe");
            t.updateTile();
        }
    }

    @Override
    public void onClick() {
        super.onClick();
        PrivacySecuritySuite.wipeClipboardNow(this, false);
        getSharedPreferences("devhub_prefs", MODE_PRIVATE)
                .edit()
                .remove("saved_open_tabs_v1")
                .apply();
        Intent b = new Intent(ACTION_PANIC_WIPE_NOW);
        b.setPackage(getPackageName());
        sendBroadcast(b);

        boolean ar = getSharedPreferences("devhub_prefs", MODE_PRIVATE).getBoolean("lang_ar", true);
        Toast.makeText(this,
                Strings.t(ar, "تنظيف طارئ: تم مسح الحافظة وبيانات الجلسة!", "Panic Tile: Clipboard & session trace wiped!"),
                Toast.LENGTH_SHORT).show();

        Tile t = getQsTile();
        if (t != null) {
            t.setState(Tile.STATE_ACTIVE);
            t.updateTile();
        }
    }
}
