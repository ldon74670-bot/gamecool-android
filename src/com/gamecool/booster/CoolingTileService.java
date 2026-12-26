package com.gamecool.booster;

import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings Tile in Android notification shade for 1-tap Cooling + Overlay toggle. */
public class CoolingTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        boolean currentlyActive = CoolingPrefs.isCoolActive(this);
        Intent svc = new Intent(this, GameCoolService.class);
        if (currentlyActive) {
            svc.setAction(GameCoolService.ACTION_STOP);
            try { startService(svc); } catch (Throwable ignored) {
                CoolingController.restoreDefaults(this);
            }
        } else {
            svc.setAction(GameCoolService.ACTION_ENABLE_COOL);
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(svc);
                } else {
                    startService(svc);
                }
            } catch (Throwable ignored) {
                CoolingController.enableCooling(this);
            }
        }
        updateTile();
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) return;
        boolean active = CoolingPrefs.isCoolActive(this);
        DeviceMonitor.Snapshot s = DeviceMonitor.read(this);

        tile.setState(active ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(getString(R.string.tile_label));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.setSubtitle(active
                    ? "يعمل • " + DeviceMonitor.formatTemp(s.tempC)
                    : DeviceMonitor.formatTemp(s.tempC));
        }
        tile.updateTile();
    }
}
