package io.github.blackorange.gamespace;

import android.app.Application;

import rikka.shizuku.ShizukuProvider;

// Two processes: the app (screen, provider, overlay) and ":watch" (the small screen-rate watcher), so that the app's
// process with its icons can go when its screen is closed. Shizuku's binder arrives in the app's process; the
// watcher's process asks for it too.
public class GameSpaceApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        String proc = Application.getProcessName();
        if (proc != null && proc.endsWith(":watch")) ShizukuProvider.requestBinderForNonProviderProcess(this);
        else {
            ShizukuProvider.enableMultiProcessSupport(true);
            // the process starts when the system asks for the games list, a tile is used, a job runs...: a good moment
            // to see that the watcher still runs
            GameWatcher.syncAsync(this);
        }
    }
}
