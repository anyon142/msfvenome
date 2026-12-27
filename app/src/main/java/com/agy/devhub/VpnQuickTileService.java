package com.agy.devhub;

import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/**
 * Quick Settings Tile to start/stop MSFVENOME Shield VPN directly from Android's
 * notification shade without opening the app.
 */
public class VpnQuickTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTileState();
    }

    @Override
    public void onClick() {
        super.onClick();

        if (LocalDnsVpnService.isRunning) {
            Intent stopIntent = new Intent(this, LocalDnsVpnService.class);
            stopIntent.setAction(LocalDnsVpnService.ACTION_STOP);
            startService(stopIntent);
            Toast.makeText(this, "MSFVENOME Shield VPN: OFF", Toast.LENGTH_SHORT).show();
            updateTileState(false);
            return;
        }

        Intent prep = VpnService.prepare(this);
        if (prep != null) {
            Toast.makeText(this, "وافق على إذن VPN ليعمل من اللوحة السريعة", Toast.LENGTH_LONG).show();
            prep.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    startActivityAndCollapse(android.app.PendingIntent.getActivity(
                            this, 202, prep, android.app.PendingIntent.FLAG_IMMUTABLE));
                } catch (Throwable ignored) {}
            } else {
                startActivityAndCollapse(prep);
            }
            return;
        }

        Intent startIntent = new Intent(this, LocalDnsVpnService.class);
        startIntent.setAction(LocalDnsVpnService.ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(startIntent);
        } else {
            startService(startIntent);
        }
        int rules = FilterListManager.get(this).getActiveDomainCount();
        Toast.makeText(this, "MSFVENOME Shield VPN: ON (" + rules + " rules)", Toast.LENGTH_SHORT).show();
        updateTileState(true);
    }

    private void updateTileState() {
        updateTileState(LocalDnsVpnService.isRunning);
    }

    private void updateTileState(boolean running) {
        Tile tile = getQsTile();
        if (tile == null) return;
        int rules = FilterListManager.get(this).getActiveDomainCount();
        tile.setState(running ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(running ? "MSF VPN: ON" : "MSF VPN: OFF");
        if (Build.VERSION.SDK_INT >= 29) {
            tile.setSubtitle(running ? (rules + " blocked rules") : "Tap to arm Shield VPN");
        }
        tile.updateTile();
    }
}
