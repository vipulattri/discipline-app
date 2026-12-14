package com.vipul.discipline;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

final class Reminders {
    static final int[][] TIMES = {
            {6, 0}, {9, 0}, {9, 0}, {12, 0}, {15, 0}, {18, 0}, {19, 30}, {20, 0}, {22, 0}, {23, 5},
            {6, 2}, {7, 48}, {17, 0}, {19, 31}, {6, 40}, {8, 50}, {20, 30}, {21, 40}, {23, 0}
    };
    static final String[] TITLES = {
            "Good morning ☀️", "Shampoo day 🧼", "Sunscreen 🧴", "Sunscreen 🧴", "Sunscreen 🧴", "Sunscreen 🧴",
            "Evening skin & hair 💧", "Dinner 🍽️", "Freelancing 💻", "Day done ✅",
            "Monthly weigh-in ⚖️", "Protein after gym 🥛", "Protein snack 🫘", "Dermaroller night 🪡", "Almonds 🌰 (compulsory)",
            "Minoxidil 💆", "Study time 📚", "AI quiz 🧠", "Tretinoin night 🌙"
    };
    static final String[] MSGS = {
            "Start your routine: walk → gym → face wash → ice roller → gua sha → serum → sunscreen → lip cream → lookmaxxing → minoxidil.",
            "Shampoo day (Mon, Wed, Sat) — wash your hair now.",
            "Time to reapply sunscreen on your face.",
            "Time to reapply sunscreen on your face.",
            "Time to reapply sunscreen on your face.",
            "Time to reapply sunscreen on your face.",
            "Face wash → serum → azelaic acid → minoxidil.",
            "Dinner (8:00–8:30 PM).",
            "Freelancing work (10:00–11:00 PM). Start the timer.",
            "Mark your tasks in the app and wind down. No phone in bed.",
            "It's been a month. Weigh yourself now, before eating, and log it in ARG → Body.",
            "Have your whey shake (1 scoop) now.",
            "Soya chunks, sprouts or roasted chana — keep protein up and skip the junk.",
            "Alternate Sunday: on your clean face roll gently (up-down, side-to-side, diagonal), then apply serum. Disinfect the roller after.",
            "Eat your 5 soaked almonds now. It's compulsory — tick it in ARG.",
            "Apply minoxidil to your scalp now.",
            "Personal study — today's AI roadmap topic (8:30–10:00 PM). Start the timer.",
            "Write what you learned today in ARG → AI and take your 10-question quiz.",
            "Tretinoin night — a pea-sized amount on dry skin."
    };
    /** 0 = every day, -1 = Monday to Saturday (gym days), -4 = alternate Sundays (from 20 Dec 2026), -5 = Mon/Wed/Sat, -6 = Wed/Sat. */
    static final int[] DAY = {0, -5, 0, 0, 0, 0, 0, 0, 0, 0, 0, -1, 0, -4, 0, 0, 0, 0, -6};
    static final int WEIGH = 10;

    private Reminders() {}

    /** True on the Sundays the dermaroller is due: 20 Dec 2026 and every second Sunday after it. */
    static boolean altSunday(Calendar day) {
        Calendar ref = Calendar.getInstance();
        ref.clear();
        ref.set(2026, Calendar.DECEMBER, 20);
        Calendar d = Calendar.getInstance();
        d.clear();
        d.set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
        long weeks = Math.round((d.getTimeInMillis() - ref.getTimeInMillis()) / (7.0 * 86400000L));
        return ((weeks % 2) + 2) % 2 == 0;
    }

    static void scheduleAll(Context c) {
        for (int i = 0; i < TIMES.length; i++) schedule(c, i);
    }

    static void schedule(Context c, int i) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, TIMES[i][0]);
        cal.set(Calendar.MINUTE, TIMES[i][1]);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis() + 1000) cal.add(Calendar.DAY_OF_YEAR, 1);
        if (DAY[i] > 0) {
            while (cal.get(Calendar.DAY_OF_WEEK) != DAY[i]) cal.add(Calendar.DAY_OF_YEAR, 1);
        } else if (DAY[i] == -1 && cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        } else if (DAY[i] == -4) {
            while (cal.get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY || !altSunday(cal)) cal.add(Calendar.DAY_OF_YEAR, 1);
        } else if (DAY[i] == -5) {
            while (cal.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY && cal.get(Calendar.DAY_OF_WEEK) != Calendar.WEDNESDAY
                    && cal.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY)
                cal.add(Calendar.DAY_OF_YEAR, 1);
        } else if (DAY[i] == -6) {
            while (cal.get(Calendar.DAY_OF_WEEK) != Calendar.WEDNESDAY && cal.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY)
                cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        Intent it = new Intent(c, AlarmReceiver.class).putExtra("i", i);
        PendingIntent pi = PendingIntent.getBroadcast(c, 100 + i, it,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        long t = cal.getTimeInMillis();
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi);
        }
    }
}
