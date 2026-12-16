package kr.personal.waketime;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class WakeWidget extends AppWidgetProvider {
    private static final String REFRESH = "kr.personal.waketime.REFRESH";

    static String readTimer(Context context) {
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
    public void onDisabled(Context context) {
        schedule(context, Long.MAX_VALUE);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (REFRESH.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action) || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            refresh(context);
        }
    }

    private static void schedule(Context context, long next) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        Intent intent = new Intent(context, WakeWidget.class).setAction(REFRESH);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 42, intent, PendingIntent.FLAG_IMMUTABLE);
        if (next == Long.MAX_VALUE) {
            alarms.cancel(alarm);
        } else if (TimerAlerts.exact(context)) {
            try {
                alarms.setExact(AlarmManager.RTC, next, alarm);
            } catch (SecurityException revoked) {
                alarms.set(AlarmManager.RTC, next, alarm);
            }
        } else {
            alarms.set(AlarmManager.RTC, next, alarm);
        }
    }

    private static JSONObject parse(String json) {
        try {
            return new JSONObject(json);
        } catch (JSONException empty) {
            return new JSONObject();
        }
    }

    private static WidgetState state(Context context, long now) {
        SharedPreferences prefs = context.getSharedPreferences("MainActivity", Context.MODE_PRIVATE);
        JSONObject settings = parse(prefs.getString("widget", "{}"));
        JSONObject timer = parse(readTimer(context));
        JSONArray records = timer.optJSONArray("activities");
        int count = records == null ? 0 : records.length();
        long recorded = 0;
        for (int i = 0; i < count; i++) {
            JSONObject item = records.optJSONObject(i);
            if (item != null) recorded += item.optLong("ms");
        }
        return WidgetState.create(now, timer.optLong("start"), timer.optLong("end"), recorded, count,
                settings.optString("mode", "auto"), settings.optInt("base", 420), settings.optInt("bed", -1),
                settings.optLong("deadline"), settings.optLong("duration", 1500000),
                settings.optLong("left", 1500000), settings.optString("name"),
                settings.optBoolean("up"), settings.optLong("since"),
                settings.optLong("accumulated"), settings.optBoolean("paused"));
    }

    private static Bitmap icon(WidgetState state) {
        Bitmap bitmap = Bitmap.createBitmap(120, 96, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (state.face == WidgetState.Face.WAKE) {
            brush.setColor(0xffffa53e);
            brush.setStrokeWidth(6);
            brush.setStrokeCap(Paint.Cap.ROUND);
            for (int i = -2; i <= 2; i++) {
                canvas.save();
                canvas.rotate(i * 36, 60, 62);
                canvas.drawLine(60, 9, 60, 19, brush);
                canvas.restore();
            }
            canvas.drawArc(25, 27, 95, 97, 180, 180, true, brush);
            brush.setColor(0xff43382d);
            canvas.drawLine(13, 63, 107, 63, brush);
            canvas.drawLine(39, 78, 81, 78, brush);
            canvas.drawCircle(49, 48, 3, brush);
            canvas.drawCircle(71, 48, 3, brush);
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(3);
            canvas.drawArc(55, 48, 65, 56, 10, 160, false, brush);
        } else if (state.face == WidgetState.Face.FOCUS) {
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(16);
            brush.setColor(state.stopwatch ? 0xffc5e1d5 : 0xffeed6c7);
            canvas.drawCircle(72, 48, 35, brush);
            brush.setColor(state.stopwatch ? 0xff216451 : 0xffe44832);
            canvas.drawArc(37, 13, 107, 83, -90, 360 * state.fraction, false, brush);
        } else {
            brush.setColor(0xffffd494);
            canvas.drawCircle(68, 50, 36, brush);
            brush.setColor(0xff233d34);
            canvas.drawCircle(84, 34, 34, brush);
            brush.setColor(0xffffd494);
            canvas.drawCircle(93, 19, 5, brush);
            canvas.drawCircle(77, 37, 3, brush);
        }
        return bitmap;
    }

    private static Bitmap progress(float fraction) {
        Bitmap bitmap = Bitmap.createBitmap(480, 12, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        brush.setColor(0xff52665c);
        canvas.drawRoundRect(0, 0, 480, 12, 6, 6, brush);
        brush.setColor(0xffffc577);
        canvas.drawRoundRect(0, 0, 480 * fraction, 12, 6, 6, brush);
        return bitmap;
    }

    private static void update(Context context, AppWidgetManager manager, int[] ids) {
        if (ids.length == 0) return;
        long now = System.currentTimeMillis();
        WidgetState state = state(context, now);
        boolean dark = state.face == WidgetState.Face.NIGHT || state.face == WidgetState.Face.SUMMARY;
        boolean focus = state.face == WidgetState.Face.FOCUS;
        int background = dark ? R.drawable.widget_night : focus ? R.drawable.widget_focus : R.drawable.widget_background;
        int ink = dark ? 0xfffffaf0 : focus ? 0xff4b2920 : 0xff263e31;
        int accent = dark ? 0xffffce88 : focus ? 0xffae3322 : 0xffa14616;
        if (state.stopwatch) {
            background = R.drawable.widget_stopwatch;
            ink = 0xff183f33;
            accent = 0xff216451;
        }
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.wake_widget);
        views.setInt(R.id.widget_root, "setBackgroundResource", background);
        views.setImageViewBitmap(R.id.art, icon(state));
        views.setTextViewText(R.id.widget_status, state.title);
        views.setTextColor(R.id.widget_status, focus ? accent : ink);
        views.setTextColor(R.id.widget_running, ink);
        views.setTextColor(R.id.widget_result, ink);
        views.setTextViewText(R.id.caption, state.caption);
        views.setTextColor(R.id.caption, dark ? accent : 0xff75634f);
        views.setTextViewText(R.id.detail, state.detail);
        views.setTextColor(R.id.detail, accent);
        boolean bar = state.face == WidgetState.Face.NIGHT && state.fraction > 0;
        views.setViewVisibility(R.id.progress, bar ? View.VISIBLE : View.GONE);
        if (bar) views.setImageViewBitmap(R.id.progress, progress(state.fraction));
        boolean live = state.origin > 0;
        views.setViewVisibility(R.id.widget_running, live ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_result, live ? View.GONE : View.VISIBLE);
        views.setChronometerCountDown(R.id.widget_running, state.down);
        views.setChronometer(R.id.widget_running, SystemClock.elapsedRealtime() + (live ? state.origin-now : 0), null, live);
        views.setTextViewText(R.id.widget_result, state.value);
        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (focus) open.putExtra("focus", true);
        PendingIntent tap = PendingIntent.getActivity(context, focus ? 2 : 0, open, PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, tap);
        manager.updateAppWidget(ids, views);
        schedule(context, state.nextUpdate);
    }
}
