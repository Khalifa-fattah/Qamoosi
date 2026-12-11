package com.khalifa.qamoosi;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.TileService;

public class QamoosiTileService extends TileService {
    private SharedPreferences prefs() {
        return getSharedPreferences("settings", MODE_PRIVATE);
    }

    @Override
    public void onStartListening() {
        boolean active = prefs().getBoolean("floatingButton", false);
        if (getQsTile() != null) {
            getQsTile().setState(active ? 2 : 1);
            getQsTile().updateTile();
        }
    }

    @Override
    public void onClick() {
        unlockAndRun(new Runnable() {
            @Override
            public void run() {
                boolean active = prefs().getBoolean("floatingButton", false);
                if (active) {
                    prefs().edit().putBoolean("floatingButton", false).apply();
                    stopService(new Intent(QamoosiTileService.this, FloatingButtonService.class));
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                            && !Settings.canDrawOverlays(QamoosiTileService.this)) {
                        Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                        i.setData(android.net.Uri.parse("package:" + getPackageName()));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivityAndCollapse(i);
                        return;
                    }
                    prefs().edit().putBoolean("floatingButton", true).apply();
                    startService(new Intent(QamoosiTileService.this, FloatingButtonService.class));
                }
                onStartListening();
            }
        });
    }
}
