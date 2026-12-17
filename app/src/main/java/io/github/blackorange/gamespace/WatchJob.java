package io.github.blackorange.gamespace;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

// Every 15 minutes, only while some game has settings of its own: is the game watcher really running? When the system
// killed its process it does not start again by itself (see GameWatcher.bound); this job puts it back. Survives the
// app's process being killed and a restart; costs a few milliseconds a quarter of an hour.
public class WatchJob extends JobService {
    static final int ID = 7101;

    static void schedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js.getPendingJob(ID) != null) return;
            js.schedule(new JobInfo.Builder(ID, new ComponentName(c, WatchJob.class))
                    .setPeriodic(15 * 60 * 1000L).setPersisted(true).build());
        } catch (Exception ignored) {}
    }

    static void cancel(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js.getPendingJob(ID) != null) js.cancel(ID);
        } catch (Exception ignored) {}
    }

    @Override
    public boolean onStartJob(JobParameters p) {
        new Thread(() -> {
            try { GameWatcher.sync(this); GameWatcher.heal(this); } catch (Exception ignored) {}
            jobFinished(p, false);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }
}
