package com.vipul.discipline;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen message shown before the night lock switches the screen off. */
public class LockActivity extends Activity {
    static final String TITLE = "🔒 PHONE OFF";
    static final String MESSAGE = "Her \"no\" is your fuel, not your verdict.\nGet back to work.";

    private final Handler h = new Handler(Looper.getMainLooper());
    private int left = NightLock.SECONDS_SHOWN;
    private TextView count;
    private boolean test;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        NightLock.cancelNotification(this);
        test = getIntent() != null && getIntent().getBooleanExtra("test", false);
        try { setShowWhenLocked(true); setTurnScreenOn(true); } catch (Throwable ignored) {}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            getWindow().setStatusBarColor(0xFF000000);
            getWindow().setNavigationBarColor(0xFF000000);
        } catch (Exception ignored) {}

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xFF000000);
        int p = dp(28);
        root.setPadding(p, p, p, p);

        TextView fire = text("🔥", 64, 0xFFFFFFFF, false);
        TextView title = text(TITLE, 30, 0xFFF97316, true);
        title.setLetterSpacing(0.1f);
        TextView msg = text(MESSAGE, 24, 0xFFFFFFFF, true);
        msg.setPadding(0, dp(22), 0, dp(22));
        msg.setLineSpacing(0, 1.2f);
        count = text("", 16, 0xFF8B949E, false);

        Button sos = new Button(this);
        sos.setText("📞 Emergency call");
        sos.setAllCaps(false);
        sos.setTextColor(0xFF8B949E);
        sos.setBackgroundColor(0x00000000);
        sos.setOnClickListener(v -> {
            Util.prefs(this).edit().putLong("lockPausedUntil", System.currentTimeMillis() + NightLock.EMERGENCY_MS).apply();
            h.removeCallbacksAndMessages(null);
            try { startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
            finish();
        });

        root.addView(fire);
        root.addView(title);
        root.addView(msg);
        root.addView(count);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(40);
        root.addView(sos, lp);
        setContentView(root);
        tick();
    }

    private void tick() {
        if (left <= 0) {
            NightLock.lockNow(this);
            if (!NightLock.adminActive(this)) {
                // Can't switch the screen off without admin; at least leave whatever app was open.
                try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
            }
            finish();
            return;
        }
        count.setText((test ? "Test · " : "") + "Screen off in " + left + "…");
        left--;
        h.postDelayed(this::tick, 1000);
    }

    @Override
    public void onBackPressed() { /* no escape */ }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
