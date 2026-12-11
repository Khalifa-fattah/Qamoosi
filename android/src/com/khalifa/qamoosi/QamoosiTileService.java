package com.khalifa.qamoosi;

import android.content.Intent;
import android.service.quicksettings.TileService;

public class QamoosiTileService extends TileService {
    @Override
    public void onClick() {
        unlockAndRun(new Runnable() {
            @Override
            public void run() {
                Intent i = new Intent(QamoosiTileService.this, AddActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivityAndCollapse(i);
            }
        });
    }
}
