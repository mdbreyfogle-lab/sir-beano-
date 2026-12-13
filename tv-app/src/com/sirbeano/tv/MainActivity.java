package com.sirbeano.tv;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * Full-screen wrapper that runs the game and forwards TV remote and controller input to it.
 * When Config.GAME_URL is set it loads the online copy, so updates need no reinstall;
 * offline, on an error, or if the page is slow, it falls back to the copy bundled in the app.
 */
public class MainActivity extends Activity {
    private static final String BUNDLED = "file:///android_asset/index.html";
    private static final long ONLINE_TIMEOUT_MS = 15000;
    private static final long REFRESH_AFTER_MS = 30 * 60 * 1000;

    private WebView web;
    private SharedPreferences prefs;
    private final Handler handler = new Handler();
    private boolean onBundled = true, migrating = false;
    private long loadedAt = 0;
    private float lastX = 0f, lastY = 0f;

    private final Runnable onlineTimeout = new Runnable() {
        @Override public void run() { useBundled(); }
    };

    /** Saves (best time, sound settings) live here, so they are the same online and offline. */
    public class Store {
        @JavascriptInterface public String get(String k) { return prefs.getString(k, null); }
        @JavascriptInterface public void set(String k, String v) { prefs.edit().putString(k, v).apply(); }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        int flags = WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        getWindow().setFlags(flags, flags);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0e1a15"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(s.getUserAgentString() + " SirBeanoTV");
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        prefs = getSharedPreferences("game", MODE_PRIVATE);
        web.addJavascriptInterface(new Store(), "SirBeanoApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return !(url.startsWith(BUNDLED) || (!Config.GAME_URL.isEmpty() && url.startsWith(Config.GAME_URL)));
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (url.startsWith(BUNDLED)) {
                    if (migrating) migrateOldSaves();
                } else if (!onBundled) {
                    handler.removeCallbacks(onlineTimeout);
                }
            }

            /** On Android 6+ this is only called for the page itself, not for its images or fonts. */
            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView v, int code, String description, String url) {
                if (!onBundled) useBundled();
            }

            @Override
            public void onReceivedHttpError(WebView v, WebResourceRequest req, WebResourceResponse res) {
                if (!onBundled && req.isForMainFrame() && res.getStatusCode() >= 400) useBundled();
            }
        });
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        setContentView(web);
        web.requestFocus();
        start();
    }

    private void start() {
        if (Config.GAME_URL.isEmpty()) {
            useBundled();
        } else if (!prefs.getBoolean("_migrated", false)) {
            // Earlier versions kept saves inside the bundled page; copy them over once, then go online.
            migrating = true;
            useBundled();
        } else {
            useOnline();
        }
    }

    private void useOnline() {
        onBundled = false;
        loadedAt = SystemClock.elapsedRealtime();
        handler.removeCallbacks(onlineTimeout);
        handler.postDelayed(onlineTimeout, ONLINE_TIMEOUT_MS);
        web.loadUrl(Config.GAME_URL);
    }

    private void useBundled() {
        handler.removeCallbacks(onlineTimeout);
        onBundled = true;
        loadedAt = SystemClock.elapsedRealtime();
        web.loadUrl(BUNDLED);
    }

    private void migrateOldSaves() {
        migrating = false;
        web.evaluateJavascript(
            "['sb-best','sb-music','sb-sfx'].forEach(function(k){var v=null;try{v=localStorage.getItem(k)}catch(e){}"
                + "if(v!=null&&SirBeanoApp.get(k)==null)SirBeanoApp.set(k,v)});'ok'",
            new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String v) {
                    prefs.edit().putBoolean("_migrated", true).apply();
                    useOnline();
                }
            });
    }

    private void js(String code) {
        web.evaluateJavascript(code, null);
    }

    /** Controller face buttons go to the game; the D-pad and the remote's OK pass through as arrow and Enter keys. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        String button = null;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_BUTTON_A: button = "a"; break;
            case KeyEvent.KEYCODE_BUTTON_B: button = "b"; break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: button = "start"; break;
            default: break;
        }
        if (button != null) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                js("window.tvButton&&tvButton('" + button + "')");
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** Left stick and hat-style D-pads steer the dogs and move through menus. */
    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                && e.getAction() == MotionEvent.ACTION_MOVE) {
            float x = e.getAxisValue(MotionEvent.AXIS_X);
            float y = e.getAxisValue(MotionEvent.AXIS_Y);
            float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X);
            float hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if (Math.abs(hx) > 0.5f) x = hx;
            if (Math.abs(hy) > 0.5f) y = hy;
            if (Math.abs(x - lastX) > 0.04f || Math.abs(y - lastY) > 0.04f) {
                lastX = x;
                lastY = y;
                js("window.tvStick&&tvStick(" + x + "," + y + ")");
            }
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }

    /** Back pauses or resumes during a run; on the title or end screen it leaves the app. */
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.tvBack?String(tvBack()):'false'", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String v) {
                if (v == null || !v.contains("true")) finish();
            }
        });
    }

    @Override
    protected void onPause() {
        js("window.tvPause&&tvPause()");
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        // Left open for a while? Fetch the latest version, but only on the title or end screen, never mid-run.
        if (!Config.GAME_URL.isEmpty() && SystemClock.elapsedRealtime() - loadedAt > REFRESH_AFTER_MS) {
            web.evaluateJavascript("window.sbIdle?String(sbIdle()):'false'", new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String v) {
                    if (v != null && v.contains("true")) useOnline();
                }
            });
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(onlineTimeout);
        super.onDestroy();
    }
}
