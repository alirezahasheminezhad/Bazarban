package ir.bazarban.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import androidx.activity.OnBackPressedCallback;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.getcapacitor.BridgeActivity;
import com.getcapacitor.Plugin;
import com.getcapacitor.annotation.CapacitorPlugin;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        registerPlugin(Bridge.class);  // پیش از super تا BZB قبل از بارگذاری صفحه آماده باشد
        super.onCreate(savedInstanceState);
        WebView web = getBridge().getWebView();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (web.canGoBack()) web.goBack();
                else moveTaskToBack(true);
            }
        });
        Bazar.schedule(this);
        Bazar.refreshSoon(this);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        Bazar.refreshSoon(this);
    }

    @CapacitorPlugin(name = "BzbBridge")
    public static class Bridge extends Plugin {
        @Override
        public void load() {
            getBridge().getWebView().addJavascriptInterface(((MainActivity) getActivity()).new Native(), "BZB");
        }
    }

    /** پل بین صفحه و اندروید (فقط صفحه‌ی داخل خود برنامه در این WebView باز می‌شود). */
    private final class Native {
        @JavascriptInterface
        public void setBars(String color, boolean darkIcons) {
            runOnUiThread(() -> {
                int c = Color.parseColor(color);
                getWindow().setStatusBarColor(c);
                getWindow().setNavigationBarColor(c);
                getWindow().getDecorView().setBackgroundColor(c);
                WindowInsetsControllerCompat i = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
                i.setAppearanceLightStatusBars(darkIcons);
                i.setAppearanceLightNavigationBars(darkIcons);
            });
        }

        @JavascriptInterface
        public void setAlerts(boolean on, double pct) {
            boolean was = Bazar.prefs(MainActivity.this).getBoolean("alerts", false);
            android.content.SharedPreferences.Editor e = Bazar.prefs(MainActivity.this).edit()
                    .putBoolean("alerts", on).putFloat("pct", (float) pct);
            // تازه روشن شده: مبنا از قیمت همین حالا، نه از دفعه‌ی قبل
            if (on && !was) for (String k : new String[]{"rate", "gold", "coin", "turmeric", "pepper"}) e.remove("base:" + k);
            e.apply();
            if (!on) return;
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            }
            if (!was) Bazar.refreshSoon(MainActivity.this);
        }

        @JavascriptInterface
        public void setLock(boolean on) {
            boolean was = Bazar.prefs(MainActivity.this).getBoolean("lock", false);
            Bazar.prefs(MainActivity.this).edit().putBoolean("lock", on).apply();
            if (on && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            }
            if (on != was) Bazar.refreshSoon(MainActivity.this);
        }

        @JavascriptInterface
        public void saveFile(String name, String mime, String base64) {
            byte[] bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT);
            runOnUiThread(() -> Files.save(MainActivity.this, name, mime, bytes));
        }

        @JavascriptInterface
        public void update(String build, String notes) {
            runOnUiThread(() -> Files.update(MainActivity.this, build, notes));
        }

        @JavascriptInterface
        public void setCalc(String json) {
            Bazar.prefs(MainActivity.this).edit().putString("calc", json).apply();
        }

        @JavascriptInterface
        public void refreshWidgets() {
            Bazar.refreshSoon(MainActivity.this);
        }
    }
}
