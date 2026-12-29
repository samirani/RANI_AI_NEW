package com.rani.ai;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure parser for explicit reminder commands. */
public final class ReminderCommandParser {
    public enum Action { NONE, CREATE, LIST, CLEAR }
    public static final class Parsed {
        public final Action action;
        public final String text;
        public final long triggerAtMillis;
        Parsed(Action action, String text, long triggerAtMillis) {
            this.action = action; this.text = text; this.triggerAtMillis = triggerAtMillis;
        }
    }
    private ReminderCommandParser() {}

    public static Parsed parse(String raw, long nowMillis) {
        String s = PersianLanguage.normalize(raw);
        if (s.equals("یادآوری ها رو پاک کن") || s.equals("همه یادآوری ها رو پاک کن"))
            return new Parsed(Action.CLEAR, "", 0L);
        if (s.equals("یادآوری ها رو نشون بده") || s.equals("یادآوری هام چیه") || s.equals("یادآوری هام چی است") || s.equals("چه یادآوری هایی دارم"))
            return new Parsed(Action.LIST, "", 0L);
        if (!s.startsWith("یادآوری کن ") && !s.startsWith("یادم بنداز ")) return new Parsed(Action.NONE, "", 0L);
        String payload = s.substring(s.indexOf(' ') + 1).trim();
        Matcher relative = Pattern.compile("(\\d+)\\s*(ثانیه|دقیقه|ساعت)\\s*(?:دیگه|بعد)\\s+(.+)$").matcher(toEnglishDigits(payload));
        if (relative.find()) {
            int amount = parseDigits(relative.group(1));
            String unit = relative.group(2);
            long multiplier = "ساعت".equals(unit) ? 3600000L : "دقیقه".equals(unit) ? 60000L : 1000L;
            if (amount <= 0 || amount > 10000) return new Parsed(Action.CREATE, "", 0L);
            return new Parsed(Action.CREATE, relative.group(3).trim(), nowMillis + amount * multiplier);
        }
        Matcher clock = Pattern.compile("ساعت\\s*(\\d{1,2})\\s*[:٫.]\\s*(\\d{1,2})\\s+(.+)$").matcher(toEnglishDigits(payload));
        if (clock.find()) {
            int hour = Integer.parseInt(clock.group(1)), minute = Integer.parseInt(clock.group(2));
            if (hour > 23 || minute > 59) return new Parsed(Action.CREATE, "", 0L);
            java.util.Calendar calendar = java.util.Calendar.getInstance();
            calendar.setTimeInMillis(nowMillis);
            calendar.set(java.util.Calendar.HOUR_OF_DAY, hour);
            calendar.set(java.util.Calendar.MINUTE, minute);
            calendar.set(java.util.Calendar.SECOND, 0);
            calendar.set(java.util.Calendar.MILLISECOND, 0);
            if (calendar.getTimeInMillis() <= nowMillis) calendar.add(java.util.Calendar.DAY_OF_YEAR, 1);
            return new Parsed(Action.CREATE, clock.group(3).trim(), calendar.getTimeInMillis());
        }
        return new Parsed(Action.CREATE, "", 0L);
    }

    private static String toEnglishDigits(String value) {
        StringBuilder out = new StringBuilder(value);
        String fa = "۰۱۲۳۴۵۶۷۸۹", ar = "٠١٢٣٤٥٦٧٨٩";
        for (int i = 0; i < out.length(); i++) {
            int index = fa.indexOf(out.charAt(i));
            if (index >= 0) out.setCharAt(i, (char) ('0' + index));
            else {
                index = ar.indexOf(out.charAt(i));
                if (index >= 0) out.setCharAt(i, (char) ('0' + index));
            }
        }
        return out.toString();
    }

    private static int parseDigits(String value) {
        try { return Integer.parseInt(toEnglishDigits(value)); }
        catch (Exception ignored) { return -1; }
    }
}
