package kr.personal.waketime;

import android.app.Activity;
import android.os.Bundle;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView view;

    public final class TimerStore {
        @JavascriptInterface
        public void keepAwake(boolean active) {
            runOnUiThread(() -> view.setKeepScreenOn(active));
        }

        @JavascriptInterface
        public String read() {
            return WakeWidget.readTimer(MainActivity.this);
        }

        @JavascriptInterface
        public boolean save(String value) {
            boolean saved = getPreferences(MODE_PRIVATE).edit().putString("timer", value).commit();
            if (saved) runOnUiThread(() -> WakeWidget.refresh(MainActivity.this));
            return saved;
        }
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        view = new WebView(this);
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.addView(view);
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                int types = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime();
                android.graphics.Insets padding = insets.getInsets(types);
                v.setPadding(padding.left, padding.top, padding.right, padding.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        view.getSettings().setJavaScriptEnabled(true);
        view.getSettings().setDomStorageEnabled(true);
        view.getSettings().setAllowFileAccess(false);
        view.getSettings().setAllowContentAccess(false);
        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView browser, android.webkit.WebResourceRequest request) {
                return true;
            }
        });
        view.addJavascriptInterface(new TimerStore(), "TimerStore");
        setContentView(root);
        view.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onResume() {
        super.onResume();
        view.onResume();
        view.evaluateJavascript("window.render && render()", null);
    }

    @Override
    protected void onPause() {
        view.onPause();
        super.onPause();
    }
}
