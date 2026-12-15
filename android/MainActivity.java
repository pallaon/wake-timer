package kr.personal.waketime;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.util.Xml;
import android.widget.Toast;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import android.os.Bundle;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView view;

    private static final String SITE = "https://pallaon.github.io/wake-timer/";
    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";
    private int availableVersion;
    private boolean checking;
    private long lastCheck;

    private void checkVersion() {
        if (checking || isDestroyed()) return;
        checking = true;
        lastCheck = android.os.SystemClock.elapsedRealtime();
        new Thread(() -> {
            try {
                PackageInfo installed = getPackageManager().getPackageInfo(getPackageName(), 0);
                URL url = new URL(SITE + "android/AndroidManifest.xml?check=" + System.currentTimeMillis());
                HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(6000);
                connection.setUseCaches(false);
                connection.setInstanceFollowRedirects(false);
                try (InputStream input = connection.getInputStream()) {
                    XmlPullParser xml = Xml.newPullParser();
                    xml.setInput(input, "UTF-8");
                    xml.nextTag();
                    if (!"manifest".equals(xml.getName()) ||
                            !getPackageName().equals(xml.getAttributeValue(null, "package"))) {
                        throw new IOException("Unexpected update manifest");
                    }
                    int code = Integer.parseInt(xml.getAttributeValue(ANDROID_NS, "versionCode"));
                    String name = xml.getAttributeValue(ANDROID_NS, "versionName");
                    if (code <= 0 || name == null) throw new IOException("Missing version");
                    boolean newer = code > installed.versionCode;
                    reportVersion(newer ? code : 0, newer ? name : installed.versionName);
                } finally {
                    connection.disconnect();
                }
            } catch (Exception error) {
                reportVersion(-1, "");
            }
        }, "wake-update").start();
    }

    private void reportVersion(int version, String label) {
        runOnUiThread(() -> {
            checking = false;
            if (isDestroyed()) return;
            availableVersion = version;
            view.evaluateJavascript("window.versionResult && versionResult(" + version + "," +
                    JSONObject.quote(label) + ")", null);
        });
    }

    public final class TimerStore {
        @JavascriptInterface
        public void checkUpdate() {
            runOnUiThread(MainActivity.this::checkVersion);
        }

        @JavascriptInterface
        public void downloadUpdate() {
            runOnUiThread(() -> {
                if (availableVersion <= 0 || isDestroyed()) return;
                Uri apk = Uri.parse(SITE + "WakeTimer.apk?build=" + availableVersion);
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, apk));
                } catch (ActivityNotFoundException error) {
                    Toast.makeText(MainActivity.this, "다운로드 링크를 열 브라우저가 필요해요.",
                            Toast.LENGTH_LONG).show();
                }
            });
        }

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
        if (lastCheck > 0 && android.os.SystemClock.elapsedRealtime() - lastCheck > 3600000L) {
            checkVersion();
        }
        view.evaluateJavascript("window.render && render()", null);
    }

    @Override
    protected void onPause() {
        view.onPause();
        super.onPause();
    }
}
