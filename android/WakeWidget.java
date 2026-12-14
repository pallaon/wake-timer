package kr.personal.waketime;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

public class WakeWidget extends AppWidgetProvider {
    static String readTimer(Context context) {
        // Keep the same preference file used by Activity.getPreferences in version 1.
        return context.getSharedPreferences("MainActivity", Context.MODE_PRIVATE).getString("timer", "null");
    }

    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, WakeWidget.class));
        update(context, manager, ids);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        update(context, manager, ids);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (Intent.ACTION_TIME_CHANGED.equals(intent.getAction())
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            refresh(context);
        }
    }

    private static void update(Context context, AppWidgetManager manager, int[] ids) {
        if (ids.length == 0) return;

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.wake_widget);
        views.setViewVisibility(R.id.widget_running, View.GONE);
        views.setViewVisibility(R.id.widget_result, View.VISIBLE);
        views.setChronometer(R.id.widget_running, SystemClock.elapsedRealtime(), null, false);
        views.setTextViewText(R.id.widget_status, "기상 타이머");
        views.setTextViewText(R.id.widget_result, "측정 시작");
        try {
            JSONObject timer = new JSONObject(readTimer(context));
            long start = timer.getLong("start");
            if (timer.isNull("end")) {
                long elapsed = Math.max(0, System.currentTimeMillis() - start);
                views.setViewVisibility(R.id.widget_running, View.VISIBLE);
                views.setViewVisibility(R.id.widget_result, View.GONE);
                views.setTextViewText(R.id.widget_status, "기상 후");
                views.setChronometer(R.id.widget_running, SystemClock.elapsedRealtime() - elapsed, null, true);
            } else {
                long seconds = Math.max(0, timer.getLong("end") - start) / 1000;
                views.setTextViewText(R.id.widget_status, "마지막 측정");
                views.setTextViewText(R.id.widget_result, String.format(Locale.ROOT, "%02d:%02d:%02d",
                        seconds / 3600, seconds / 60 % 60, seconds % 60));
            }
        } catch (JSONException ignored) {
            // The timer is absent until the first measurement starts.
        }

        Intent openApp = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(context, 0, openApp, PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, tap);
        manager.updateAppWidget(ids, views);
    }
}
