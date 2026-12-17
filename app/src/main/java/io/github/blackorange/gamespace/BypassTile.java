package io.github.blackorange.gamespace;

import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

// A quick settings tile for bypass charging: the ROM's own ChargeSeparationTile is not on the global ROM's tile
// allow-list, but app tiles (custom(...)) always are. Same switch: Settings.Global charge_separation_switch.
public class BypassTile extends TileService {
    final ContentObserver obs = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean self) { show(); }
    };

    @Override
    public void onStartListening() {
        getContentResolver().registerContentObserver(Settings.Global.getUriFor(Bypass.KEY), false, obs);
        GameWatcher.syncAsync(this);
        show();
    }

    @Override
    public void onStopListening() { getContentResolver().unregisterContentObserver(obs); }

    @Override
    public void onClick() {
        if (!PerfModes.canWrite(this)) { Toast.makeText(this, "Open Game Space and grant the permission", Toast.LENGTH_SHORT).show(); return; }
        if (Bypass.on(this)) { Bypass.set(this, false); show(); return; }
        String why = Bypass.blocked(this);
        if (why != null) { Toast.makeText(this, "Bypass charging: " + why, Toast.LENGTH_SHORT).show(); return; }
        Bypass.set(this, true);
        GameWatcher.sync(this);   // the watcher turns it off when the charger is pulled
        show();
    }

    void show() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = Bypass.on(this);
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("Bypass charging");
        if (android.os.Build.VERSION.SDK_INT >= 29) t.setSubtitle(on ? "On" : "Off");
        t.updateTile();
    }
}
