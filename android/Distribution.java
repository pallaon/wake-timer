package kr.personal.waketime;

import android.webkit.WebView;
import android.widget.FrameLayout;

final class Distribution {
    Distribution(MainActivity activity, FrameLayout root, WebView view) {
        root.addView(view);
    }

    MainActivity.TimerStore bridge(MainActivity activity) {
        return activity.new ApkTimerStore();
    }

    void resume() {}
    void pause() {}
    void destroy() {}
}
