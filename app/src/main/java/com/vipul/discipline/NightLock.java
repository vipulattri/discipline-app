package com.vipul.discipline;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

/**
 * Night lock: at bedtime the phone shows a message, then the screen is switched off and locked.
 * Until the morning, every time the phone is woken up it shows the message and locks again.
 * (Android doesn't let normal apps power the phone off, so this locks the screen instead.)
 */
final class NightLock {
    static final int DEFAULT_START = 23 * 60 + 30; // 11:30 PM
    static final int DEFAULT_END = 5 * 60 + 30;    // 5:30 AM
    static final int SECONDS_SHOWN = 8;
    static final long EMERGENCY_MS = 3 * 60 * 1000L;
    private static final int REQ_ALARM = 900;
    private static final int NOTIF_ID = 901;

    private NightLock() {}

    static ComponentName admin(Context c) { return new ComponentName(c, AdminReceiver.class); }

    static boolean adminActive(Context c) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        return dpm != null && dpm.isAdminActive(admin(c));
    }

    static boolean on(Context c) { return Util.prefs(c).getBoolean("lockOn", true); }
    static int start(Context c) { return Util.prefs(c).getInt("lockStart", DEFAULT_START); }
    static int end(Context c) { return Util.prefs(c).getInt("lockEnd", DEFAULT_END); }

    static boolean inWindow(Context c) {
        Calendar cal = Calendar.getInstance();
        int m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
        int s = start(c), e = end(c);
        if (s == e) return false;
        return s < e ? (m >= s && m < e) : (m >= s || m < e);
    }

    static boolean paused(Context c) {
        return System.currentTimeMillis() < Util.prefs(c).getLong("lockPausedUntil", 0);
    }

    /** True when the phone should be locked right now. */
    static boolean shouldLock(Context c) {
        return on(c) && adminActive(c) && inWindow(c) && !paused(c);
    }

    static void lockNow(Context c) {
        try {
            DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
            if (dpm != null && dpm.isAdminActive(admin(c))) dpm.lockNow();
        } catch (Exception ignored) {}
    }

    /** Show the message screen; it switches the screen off when its countdown ends. */
    static void show(Context c, boolean test) {
        Intent i = new Intent(c, LockActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("test", test);
        BlockerService s = BlockerService.instance;
        boolean started = false;
        try {
            if (s != null) { s.startActivity(i); started = true; }
            else if (test) { c.startActivity(i); started = true; }
        } catch (Exception ignored) {}
        if (!started) {
            // Fallback: a full-screen notification opens the message screen over the lock screen.
            try {
                Util.ensureChannels(c);
                PendingIntent pi = PendingIntent.getActivity(c, 902, i,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                Notification n = new Notification.Builder(c, Util.CH_LEAVE)
                        .setSmallIcon(R.drawable.ic_stat)
                        .setContentTitle("🔒 Phone off — night lock")
                        .setContentText(LockActivity.MESSAGE)
                        .setCategory(Notification.CATEGORY_ALARM)
                        .setFullScreenIntent(pi, true)
                        .setContentIntent(pi)
                        .setAutoCancel(true)
                        .build();
                NotificationManager nm = c.getSystemService(NotificationManager.class);
                if (nm != null) nm.notify(NOTIF_ID, n);
            } catch (Exception ignored) {}
        }
    }

    static void cancelNotification(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(NOTIF_ID);
    }

    /** Called by the bedtime alarm. */
    static void fire(Context c) {
        schedule(c);
        if (shouldLock(c)) show(c, false);
    }

    static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        Intent it = new Intent(c, AlarmReceiver.class).putExtra("lock", true);
        PendingIntent pi = PendingIntent.getBroadcast(c, REQ_ALARM, it,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (!on(c)) { am.cancel(pi); return; }
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, start(c) / 60);
        cal.set(Calendar.MINUTE, start(c) % 60);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis() + 1000) cal.add(Calendar.DAY_OF_YEAR, 1);
        long t = cal.getTimeInMillis();
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
        }
    }
}
