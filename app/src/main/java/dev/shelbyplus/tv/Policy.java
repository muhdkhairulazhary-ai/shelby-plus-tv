package dev.shelbyplus.tv;

import java.time.*;

/** Pure rules: no Android, clocks supplied by callers for repeatable tests. */
public final class Policy {
    public static final ZoneId ZONE = ZoneId.of("Asia/Kuala_Lumpur");
    public static String day(long epochMillis) { return Instant.ofEpochMilli(epochMillis).atZone(ZONE).toLocalDate().toString(); }
    public static boolean bedtime(String start, String end, LocalTime now) {
        LocalTime a = LocalTime.parse(start), b = LocalTime.parse(end);
        if (a.equals(b)) return false;
        return a.isBefore(b) ? !now.isBefore(a) && now.isBefore(b) : !now.isBefore(a) || now.isBefore(b);
    }
    public static long remaining(int minutes, int bonus, long usedMillis) {
        return Math.max(0, (minutes + bonus) * 60_000L - Math.max(0, usedMillis));
    }
    public static String reason(boolean locked, boolean bedtime, long remaining) {
        return locked ? "Aplikasi dikunci ibu bapa" : bedtime ? "Waktu rehat keluarga" : remaining <= 0 ? "Masa hiburan hari ini sudah habis" : "";
    }
}
