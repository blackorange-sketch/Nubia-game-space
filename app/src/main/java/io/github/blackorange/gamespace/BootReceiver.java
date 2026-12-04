package io.github.blackorange.gamespace;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        Games.notifySystem(c);
        try { WatchService.sync(c); } catch (Exception ignored) {}
    }
}
