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
    private Distribution distribution;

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

    private android.webkit.ValueCallback<Uri[]> fileCallback;
    private String exportData;

    private void alertStatus() {
        boolean allowed = getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
        String message = !allowed ? "알림 권한을 허용해 주세요." :
                TimerAlerts.exact(this) ? "휴대폰 알림이 켜져 있어요." : "정확한 알람 권한을 허용하면 알림 지연을 줄일 수 있어요.";
        view.evaluateJavascript("window.alertStatus && alertStatus(" + JSONObject.quote(message) +
                "," + allowed + "," + TimerAlerts.exact(this) + ")", null);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        alertStatus();
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        Uri uri = result == RESULT_OK && data != null ? data.getData() : null;
        if (code == 10 && fileCallback != null) {
            fileCallback.onReceiveValue(uri == null ? null : new Uri[]{uri});
            fileCallback = null;
        }
        if (code == 11 && exportData != null) {
            String json = exportData;
            exportData = null;
            if (uri == null) return;
            try (java.io.OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
                if (output == null) throw new IOException();
                output.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                Toast.makeText(this, "백업 저장 완료", Toast.LENGTH_SHORT).show();
            } catch (IOException | SecurityException error) {
                Toast.makeText(this, "백업을 저장할 수 없어요.", Toast.LENGTH_LONG).show();
            }
        }
    }

    public class TimerStore {
        @JavascriptInterface
        public void syncWidget(String json) {
            if (json.equals(getPreferences(MODE_PRIVATE).getString("widget", null))) return;
            getPreferences(MODE_PRIVATE).edit().putString("widget", json).apply();
            runOnUiThread(() -> WakeWidget.refresh(MainActivity.this));
        }

        @JavascriptInterface
        public void schedule(String json) {
            runOnUiThread(() -> {
                TimerAlerts.schedule(MainActivity.this, json);
                if (!"[]".equals(json) && android.os.Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED &&
                        !getPreferences(MODE_PRIVATE).getBoolean("asked", false)) {
                    getPreferences(MODE_PRIVATE).edit().putBoolean("asked", true).apply();
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
                }
                alertStatus();
            });
        }

        @JavascriptInterface
        public void alarmSettings() {
            runOnUiThread(() -> {
                boolean allowed = getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
                Intent intent = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
                if (allowed && !TimerAlerts.exact(MainActivity.this)) {
                    intent = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName()));
                }
                try {
                    startActivity(intent);
                } catch (ActivityNotFoundException error) {
                    startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + getPackageName())));
                }
            });
        }

        @JavascriptInterface
        public void exportFile(String json) {
            runOnUiThread(() -> {
                exportData = json;
                Intent pick = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                        .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "wake-backup.json");
                startActivityForResult(pick, 11);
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

    public final class ApkTimerStore extends TimerStore {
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
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        view = new WebView(this);
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);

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
        view.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView browser, android.webkit.ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json"), 10);
                return true;
            }
        });
        view.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView browser, android.webkit.WebResourceRequest request) {
                return true;
            }
        });
        distribution = new Distribution(this, root, view);
        view.addJavascriptInterface(distribution.bridge(this), "TimerStore");
        setContentView(root);
        String anchor = getIntent().getBooleanExtra("focus", false) ? "#timer" : "";
        view.loadUrl("file:///android_asset/index.html" + anchor);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.getBooleanExtra("focus", false)) {
            view.evaluateJavascript("window.selectMode && selectMode(true)", null);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        view.onResume();
        distribution.resume();
        alertStatus();
        if (lastCheck > 0 && android.os.SystemClock.elapsedRealtime() - lastCheck > 3600000L) {
            checkVersion();
        }
        view.evaluateJavascript("window.render && render()", null);
    }

    @Override
    protected void onPause() {
        distribution.pause();
        view.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        distribution.destroy();
        super.onDestroy();
    }
}
