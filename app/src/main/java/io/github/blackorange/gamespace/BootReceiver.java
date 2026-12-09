package io.github.blackorange.gamespace;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        // bypass charging never survives a restart
        if (PerfModes.canWrite(c) && Bypass.on(c)) Bypass.set(c, false);
        Games.notifySystem(c);
        try { GameWatcher.sync(c); } catch (Exception ignored) {}
    }
}
