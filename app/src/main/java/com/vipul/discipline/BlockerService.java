package com.vipul.discipline;

import android.accessibilityservice.AccessibilityService;
import android.app.ActivityManager;
import android.os.Bundle;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Self-control blocker. Watches what you type and the address bar of browsers;
 * if it sees an adult keyword or site, it backs out to the home screen.
 */
public class BlockerService extends AccessibilityService {

    /** Matched anywhere, after removing spaces/symbols (catches "p o r n", "porn-hub"). */
    static final List<String> SUBSTRINGS = Arrays.asList(
            "porn", "fuck", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "brazzers", "onlyfans",
            "hentai", "chaturbate", "spankbang", "eporner", "stripchat", "rule34", "nsfw", "fapello",
            "beeg", "tube8", "motherless", "camsoda", "livejasmin", "bongacams", "chudai", "antarvasna",
            "indianxxx", "desixxx", "sexvideo", "sexyvideo", "nudevideo", "nangivideo", "masturbat");

    /** Matched as whole words only (so "Essex" or "nudge" don't trigger). */
    static final List<String> WORDS = Arrays.asList(
            "sex", "sexy", "xxx", "nude", "nudes", "naked", "boobs", "tits", "milf", "nangi", "bf video");

    /** Apps blocked during the nightly focus window (7:30–10:00 PM). */
    static final String[] FOCUS_APPS = { "com.instagram.android", "com.instagram.lite" };

    static final String[] URL_BAR_IDS = {
            "com.android.chrome:id/url_bar",
            "com.android.chrome:id/search_box_text",
            "com.chrome.beta:id/url_bar",
            "com.brave.browser:id/url_bar",
            "com.microsoft.emmx:id/url_bar",
            "com.kiwibrowser.browser:id/url_bar",
            "com.vivaldi.browser:id/url_bar",
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "org.mozilla.firefox:id/url_bar_title",
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "com.opera.browser:id/url_field",
            "com.opera.mini.native:id/url_field",
            "com.UCMobile.intl:id/titlebar_url",
            "com.mi.globalbrowser:id/url",
            "com.duckduckgo.mobile.android:id/omnibarTextInput",
            "com.google.android.googlequicksearchbox:id/googleapp_search_box",
    };

    /** Opened instead of YouTube Shorts. */
    static final String SHORTS_VIDEO = "https://www.youtube.com/watch?v=PU4ABxOZtu0";
    static final String YT = "com.google.android.youtube";
    static final String[] SHORTS_IDS = {
            YT + ":id/reel_recycler",
            YT + ":id/reel_player_page_container",
            YT + ":id/reel_watch_player",
            YT + ":id/shorts_container",
    };

    static BlockerService instance;
    private long lastShorts = 0;

    private final BroadcastReceiver screenRx = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (NightLock.shouldLock(c)) NightLock.show(c, false);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        try { registerReceiver(screenRx, f); } catch (Exception ignored) {}
    }

    @Override
    public void onDestroy() {
        instance = null;
        try { unregisterReceiver(screenRx); } catch (Exception ignored) {}
        super.onDestroy();
    }

    private void openShortsVideo(boolean inYoutube) {
        long now = System.currentTimeMillis();
        if (now - lastShorts < 4000) return;
        lastShorts = now;
        int n = Util.prefs(this).getInt("shortsCount", 0) + 1;
        Util.prefs(this).edit().putInt("shortsCount", n).apply();
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(SHORTS_VIDEO)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (inYoutube) i.setPackage(YT);
            startActivity(i);
        } catch (Exception e) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(SHORTS_VIDEO)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
        }
        handler.postDelayed(() -> {
            try { Toast.makeText(this, "▶️ No Shorts. Watch this instead.", Toast.LENGTH_SHORT).show(); } catch (Exception ignored) {}
        }, 400);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastBlock = 0;
    private long lastScan = 0;
    private Pattern wordPattern;
    private List<String> extraSub = new ArrayList<>();
    private long wordsVersion = -1;

    static boolean isEnabled(Context c) {
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return s != null && s.contains(c.getPackageName() + "/") && s.contains("BlockerService");
        } catch (Exception e) {
            return false;
        }
    }

    private void loadWords() {
        long v = Util.prefs(this).getLong("wordsVersion", 0);
        if (v == wordsVersion && wordPattern != null) return;
        wordsVersion = v;
        List<String> words = new ArrayList<>(WORDS);
        extraSub = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Util.prefs(this).getString("blockWords", "[]"));
            for (int i = 0; i < a.length(); i++) {
                String w = a.getString(i).toLowerCase(Locale.ROOT).trim();
                if (w.length() < 2) continue;
                if (w.length() >= 5) extraSub.add(w.replaceAll("[^a-z0-9]", ""));
                else words.add(w);
            }
        } catch (Exception ignored) {}
        StringBuilder sb = new StringBuilder("(?<![a-z])(");
        for (int i = 0; i < words.size(); i++) {
            if (i > 0) sb.append('|');
            sb.append(Pattern.quote(words.get(i)));
        }
        sb.append(")(?![a-z])");
        wordPattern = Pattern.compile(sb.toString());
    }

    boolean matches(CharSequence cs) {
        if (cs == null || cs.length() < 2) return false;
        String t = cs.toString().toLowerCase(Locale.ROOT);
        String compact = t.replaceAll("[^a-z0-9]", "");
        for (String s : SUBSTRINGS) if (compact.contains(s)) return true;
        for (String s : extraSub) if (!s.isEmpty() && compact.contains(s)) return true;
        return wordPattern.matcher(t).find();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        if (pkg.equals(getPackageName()) || pkg.equals("com.android.systemui")) return;
        // Night lock: any app opened during the lock hours locks the phone again.
        if (NightLock.shouldLock(this) && !pkg.equals("com.android.dialer") && !pkg.contains("telecom")
                && !pkg.contains("incallui") && !pkg.contains("deskclock")) {
            long t = System.currentTimeMillis();
            if (t - lastNightKick > 15000) { lastNightKick = t; NightLock.show(this, false); }
            return;
        }
        if (!Util.prefs(this).getBoolean("blockerOn", true)) return;

        // Nightly focus lock: block Instagram (and similar) between 7:30 and 10:00 PM.
        if (isFocusApp(pkg) && Util.prefs(this).getBoolean("igBlockOn", true) && inFocusWindow()) {
            kickOutFocus(pkg);
            return;
        }

        loadWords();

        int type = e.getEventType();
        if (type == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            StringBuilder sb = new StringBuilder();
            for (CharSequence c : e.getText()) sb.append(c).append(' ');
            if (matches(sb)) { block(pkg, e.getSource()); return; }
        }
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            StringBuilder sb = new StringBuilder();
            for (CharSequence c : e.getText()) sb.append(c).append(' ');
            if (matches(sb)) { block(pkg, null); return; }
        }
        // Browser address bars (throttled)
        long now = System.currentTimeMillis();
        if (now - lastScan < 600) return;
        lastScan = now;
        AccessibilityNodeInfo root;
        try { root = getRootInActiveWindow(); } catch (Exception ex) { return; }
        if (root == null) return;
        boolean shortsOn = Util.prefs(this).getBoolean("shortsOn", true);
        // YouTube Shorts in the YouTube app -> play the chosen video instead
        if (shortsOn && pkg.equals(YT)) {
            try {
                for (String id : SHORTS_IDS) {
                    List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(id);
                    if (nodes != null && !nodes.isEmpty()) { openShortsVideo(true); return; }
                }
            } catch (Exception ignored) {}
        }
        try {
            for (String id : URL_BAR_IDS) {
                if (!id.startsWith(pkg + ":")) continue;
                List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(id);
                if (nodes == null) continue;
                for (AccessibilityNodeInfo n : nodes) {
                    if (n != null && matches(n.getText())) { block(pkg, n); return; }
                    if (shortsOn && n != null && n.getText() != null
                            && n.getText().toString().toLowerCase(Locale.ROOT).contains("youtube.com/shorts")) {
                        openShortsVideo(false); return;
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    private void block(String pkg, AccessibilityNodeInfo field) {
        long now = System.currentTimeMillis();
        if (now - lastBlock < 2500) return;
        lastBlock = now;
        // 1. wipe what was typed so it can't be searched
        try {
            if (field != null && field.isEditable()) {
                Bundle b = new Bundle();
                b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "");
                field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
            }
        } catch (Exception ignored) {}
        int count = Util.prefs(this).getInt("blockedCount", 0) + 1;
        Util.prefs(this).edit().putInt("blockedCount", count).putLong("lastBlocked", now).apply();

        // 2. back out of the page, go home, then close the app
        performGlobalAction(GLOBAL_ACTION_BACK);
        handler.postDelayed(() -> performGlobalAction(GLOBAL_ACTION_BACK), 120);
        handler.postDelayed(() -> performGlobalAction(GLOBAL_ACTION_HOME), 260);
        handler.postDelayed(() -> {
            try {
                ActivityManager am = getSystemService(ActivityManager.class);
                if (am != null && !pkg.equals(getPackageName())) am.killBackgroundProcesses(pkg);
            } catch (Exception ignored) {}
        }, 900);
        handler.postDelayed(() -> {
            long start = Util.prefs(this).getLong("streakStart", 0);
            String msg = "🛡️ Rejection #" + count + ". You said NO. Stay strong";
            if (start > 0) msg += " — day " + ((now - start) / 86400000L) + " clean";
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            try {
                Intent i = new Intent(this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        .putExtra("blocked", true);
                startActivity(i);
            } catch (Exception ignored) {}
        }, 1100);
    }

    private long lastFocusKick = 0;
    private long lastNightKick = 0;

    private boolean isFocusApp(String pkg) {
        for (String p : FOCUS_APPS) if (p.equals(pkg)) return true;
        return false;
    }

    /** True between 19:30 and 22:00 local time. */
    private boolean inFocusWindow() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        int mins = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE);
        return mins >= (19 * 60 + 30) && mins < (22 * 60);
    }

    private void kickOutFocus(String pkg) {
        long now = System.currentTimeMillis();
        if (now - lastFocusKick < 2000) return;
        lastFocusKick = now;
        performGlobalAction(GLOBAL_ACTION_BACK);
        handler.postDelayed(() -> performGlobalAction(GLOBAL_ACTION_HOME), 150);
        handler.postDelayed(() -> {
            try {
                ActivityManager am = getSystemService(ActivityManager.class);
                if (am != null && !pkg.equals(getPackageName())) am.killBackgroundProcesses(pkg);
            } catch (Exception ignored) {}
        }, 700);
        handler.postDelayed(() -> {
            try {
                Toast.makeText(this, "📵 Instagram is off till 10 PM — focus time, go study.", Toast.LENGTH_LONG).show();
            } catch (Exception ignored) {}
        }, 850);
    }

    @Override
    public void onInterrupt() {}
}
