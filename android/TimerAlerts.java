package kr.personal.waketime;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class TimerAlerts extends BroadcastReceiver {
    private static final String CHANNEL = "wake_reminders";
    private static final int[] IDS = {1, 8, 12, 16};

    static boolean exact(Context context) {
        return Build.VERSION.SDK_INT < 31 ||
                context.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    static void schedule(Context context, String json) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        SharedPreferences prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE);
        try {
            JSONArray list = new JSONArray(json);
            prefs.edit().putString("alerts", json).apply();
            for (int id : IDS) {
                Intent intent = new Intent(context, TimerAlerts.class);
                PendingIntent previous = PendingIntent.getBroadcast(context, id, intent,
                        PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
                if (previous != null) alarms.cancel(previous);
            }
            for (int i = 0; i < list.length(); i++) {
                JSONObject entry = list.getJSONObject(i);
                long time = entry.getLong("time");
                int id = entry.getInt("id");
                if (time <= System.currentTimeMillis()) continue;
                Intent intent = new Intent(context, TimerAlerts.class)
                        .putExtra("id", id).putExtra("time", time).putExtra("title", entry.getString("title"));
                PendingIntent alarm = PendingIntent.getBroadcast(context, id, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                if (exact(context)) {
                    try {
                        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm);
                        continue;
                    } catch (SecurityException revoked) {
                        // Fall back if the permission changed while scheduling.
                    }
                }
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, alarm);
            }
        } catch (JSONException invalid) {
            android.util.Log.w("WakeTimer", "Invalid reminder schedule");
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String saved = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
                .getString("alerts", "[]");
        if (intent.getAction() != null) {
            schedule(context, saved);
            return;
        }
        int id = intent.getIntExtra("id", 0);
        if (!saved.contains(String.valueOf(intent.getLongExtra("time", -1)))) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (!manager.areNotificationsEnabled()) return;
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "타이머와 기상 알림",
                NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("기상 타이머").setContentText(intent.getStringExtra("title"))
                .setContentIntent(open).setAutoCancel(true).build();
        manager.notify(id, notification);
    }
}
