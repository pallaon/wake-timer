package kr.personal.waketime;

import java.util.Calendar;
import java.util.Locale;

final class WidgetState {
    static final long MINUTE = 60000L;
    enum Face { WAKE, NIGHT, FOCUS, SUMMARY }
    Face face;
    String title;
    String value;
    String caption;
    String detail;
    long nextUpdate = Long.MAX_VALUE;
    long origin;
    boolean down;
    boolean stopwatch;
    float fraction;

    static long bedtime(long start, int minute) {
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(start);
        target.set(Calendar.HOUR_OF_DAY, minute / 60);
        target.set(Calendar.MINUTE, minute % 60);
        target.set(Calendar.SECOND, 0);
        target.set(Calendar.MILLISECOND, 0);
        if (target.getTimeInMillis() <= start) target.add(Calendar.DAY_OF_YEAR, 1);
        return target.getTimeInMillis();
    }

    private static String clock(long time) {
        return String.format(Locale.ROOT, "%tH:%<tM", time);
    }

    private static String duration(long ms) {
        long minutes = ms / MINUTE;
        if (minutes == 0 && ms > 0) return "1분 미만";
        if (minutes < 60) return minutes + "분";
        return minutes / 60 + "시간 " + minutes % 60 + "분";
    }

    private static String personal(long elapsed, int base) {
        long minutes = (elapsed / MINUTE + base) % 1440;
        long hour = minutes / 60;
        return String.format(Locale.ROOT, "%s %d:%02d", hour < 12 ? "오전" : "오후",
                hour % 12 == 0 ? 12 : hour % 12, minutes % 60);
    }

    static WidgetState create(long now, long start, long end, long recorded, int count,
            String mode, int base, int bed, long deadline, long duration, long left, String name,
            boolean up, long since, long accumulated, boolean upPaused) {
        WidgetState state = new WidgetState();
        boolean awake = start > 0 && end == 0;
        boolean auto = mode.equals("auto");
        long target = awake && bed >= 0 ? bedtime(start, bed) : 0;
        long elapsed = Math.max(0, (end > 0 ? end : now) - start);
        long nextMinute = now + MINUTE - elapsed % MINUTE;
        boolean active = deadline > now;
        boolean paused = deadline == 0 && left > 0 && left < duration;

        if (up && (mode.equals("focus") || auto && (since > 0 || upPaused))) {
            state.face = Face.FOCUS;
            state.stopwatch = true;
            state.title = "스톱워치";
            state.caption = name.isEmpty() ? "경과 시간" : name;
            state.detail = since > 0 ? "측정 중" : upPaused ? "일시정지" : "시작";
            if (since > 0) {
                state.origin = since - accumulated;
                long measured = Math.max(0, now - state.origin);
                state.fraction = (measured % (60 * MINUTE)) / (60f * MINUTE);
                state.nextUpdate = now + MINUTE - measured % MINUTE;
            } else {
                long seconds = accumulated / 1000;
                state.value = String.format(Locale.ROOT, "%02d:%02d:%02d",
                        seconds / 3600, seconds / 60 % 60, seconds % 60);
                state.fraction = (accumulated % (60 * MINUTE)) / (60f * MINUTE);
            }
        } else if (mode.equals("focus") || auto && (active || paused)) {
            state.face = Face.FOCUS;
            long remaining = deadline > 0 ? Math.max(0, deadline - now) : left;
            state.fraction = Math.min(1f, remaining / (float)Math.max(1, duration));
            state.title = active ? (name.isEmpty() ? "집중 중" : name + " 중") :
                    paused ? "일시정지" : remaining == 0 ? "집중 완료" : "원형 타이머";
            if (active) {
                state.down = true;
                state.origin = deadline;
                state.nextUpdate = Math.min(deadline, now + MINUTE);
            } else {
                long seconds = (remaining + 999) / 1000;
                state.value = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
            }
            state.caption = awake ? "기상 후" : "설정 시간";
            state.detail = duration(awake ? elapsed : duration);
            if (awake) state.nextUpdate = Math.min(nextMinute, state.nextUpdate);
        } else if (end > 0 && auto) {
            state.face = Face.SUMMARY;
            state.title = "오늘의 활동";
            state.value = duration(recorded);
            state.caption = count + "회 기록";
            state.detail = clock(start) + " – " + clock(end);
        } else if (mode.equals("night") || auto && target > 0 && now >= target - 120 * MINUTE) {
            state.face = Face.NIGHT;
            state.title = "취침 목표까지";
            state.caption = start > 0 ? "기상 " + clock(start) : "기상 타이머";
            state.detail = bed < 0 ? "설정" : String.format(Locale.ROOT, "취침 %02d:%02d", bed/60, bed%60);
            if (target == 0) {
                state.value = bed < 0 ? "목표 설정" : "기상 시작";
            } else {
                state.fraction = Math.min(1f, elapsed / (float)(target - start));
                if (target > now) {
                    state.value = duration(target-now+MINUTE-1) + " 남음";
                    state.nextUpdate = Math.min(target, now + MINUTE - now % MINUTE);
                } else {
                    state.title = "취침 목표";
                    state.value = "잘 시간이에요";
                }
            }
        } else {
            state.face = Face.WAKE;
            state.title = awake ? "기상 후" : start == 0 ? "기상 타이머" : "마지막 측정";
            if (awake) {
                state.origin = start;
                state.nextUpdate = nextMinute;
                if (auto && target > 0) state.nextUpdate = Math.min(nextMinute,target - 120 * MINUTE);
            } else {
                state.value = start == 0 ? "측정 시작" : duration(elapsed);
            }
            state.caption = start == 0 ? "기준 시각" : "내 시계";
            state.detail = personal(start == 0 ? 0 : elapsed,base);
        }
        return state;
    }
}
