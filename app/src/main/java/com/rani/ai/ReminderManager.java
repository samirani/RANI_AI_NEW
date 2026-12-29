package com.rani.ai;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/** Local reminder scheduling; alarms are inexact to avoid requiring special exact-alarm access. */
public final class ReminderManager {
    private static final String PREFS = "rani_reminders";
    private static final String KEY_ITEMS = "items";
    private static final String CHANNEL_ID = "rani_reminders";
    private ReminderManager() {}

    public static String handleCommand(Context context, String raw) {
        ReminderCommandParser.Parsed parsed = ReminderCommandParser.parse(raw, System.currentTimeMillis());
        switch (parsed.action) {
            case CREATE:
                if (parsed.text.isEmpty() || parsed.triggerAtMillis <= System.currentTimeMillis())
                    return "زمان و متن یادآوری را کامل بگو؛ مثلاً «یادآوری کن ۱۰ دقیقه دیگه آب بخور» یا «یادآوری کن ساعت ۱۸:۳۰ خرید نان».";
                if (parsed.text.length() > 250) return "متن یادآوری خیلی طولانی است؛ کوتاه‌ترش کن.";
                String id = UUID.randomUUID().toString();
                if (!save(context, id, parsed.text, parsed.triggerAtMillis))
                    return "یادآوری در حافظهٔ گوشی ذخیره نشد.";
                if (!schedule(context, id, parsed.text, parsed.triggerAtMillis)) {
                    onTriggered(context, id);
                    return "اندروید نتوانست یادآوری را زمان‌بندی کند؛ یادآوری ذخیره‌شده هم پاک شد.";
                }
                NotificationManager nm = context.getSystemService(NotificationManager.class);
                boolean notificationsOn = nm != null && nm.areNotificationsEnabled();
                String time = new SimpleDateFormat("HH:mm، d MMMM", new Locale("fa", "IR"))
                        .format(new Date(parsed.triggerAtMillis));
                return notificationsOn ? "یادآوری برای " + time + " ثبت شد."
                        : "یادآوری برای " + time + " زمان‌بندی شد، اما اعلان‌های برنامه خاموش‌اند؛ برای دیدن هشدار، مجوز اعلان رانی را در تنظیمات فعال کن.";
            case LIST:
                return list(context);
            case CLEAR:
                return clearAll(context) ? "همهٔ یادآوری‌های زمان‌بندی‌شده پاک شدند."
                        : "پاک‌کردن فهرست یادآوری‌ها در حافظهٔ گوشی ناموفق بود.";
            default:
                return null;
        }
    }

    private static synchronized boolean save(Context context, String id, String text, long when) {
        JSONArray items = read(context);
        if (items.length() >= 100) return false;
        JSONObject item = new JSONObject();
        try {
            item.put("id", id); item.put("text", text); item.put("when", when);
            items.put(item);
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_ITEMS, items.toString()).commit();
        } catch (Exception ignored) { return false; }
    }

    private static synchronized JSONArray read(Context context) {
        try {
            return new JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ITEMS, "[]"));
        } catch (Exception ignored) { return new JSONArray(); }
    }

    private static boolean schedule(Context context, String id, String text, long when) {
        try {
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            if (alarms == null) return false;
            Intent intent = new Intent(context, ReminderReceiver.class)
                    .putExtra("reminder_id", id).putExtra("reminder_text", text);
            PendingIntent pending = PendingIntent.getBroadcast(context, id.hashCode(), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
            return true;
        } catch (Exception error) {
            return false;
        }
    }

    public static synchronized void onTriggered(Context context, String id) {
        JSONArray old = read(context), next = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null && !id.equals(item.optString("id", ""))) next.put(item);
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ITEMS, next.toString()).apply();
    }

    public static synchronized boolean clearAll(Context context) {
        JSONArray old = read(context);
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item == null) continue;
            String id = item.optString("id", "");
            Intent intent = new Intent(context, ReminderReceiver.class).putExtra("reminder_id", id);
            PendingIntent pending = PendingIntent.getBroadcast(context, id.hashCode(), intent,
                    PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
            if (pending != null) {
                if (alarms != null) alarms.cancel(pending);
                pending.cancel();
            }
        }
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ITEMS).commit();
    }

    public static synchronized void rescheduleAll(Context context) {
        JSONArray old = read(context), keep = new JSONArray();
        long now = System.currentTimeMillis();
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item == null) continue;
            long when = item.optLong("when", 0L);
            if (when <= now) continue;
            String id = item.optString("id", ""), text = item.optString("text", "");
            if (id.isEmpty() || text.isEmpty()) continue;
            keep.put(item);
            schedule(context, id, text, when);
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ITEMS, keep.toString()).apply();
    }

    private static String list(Context context) {
        JSONArray items = read(context);
        if (items.length() == 0) return "یادآوری فعالی نداری.";
        StringBuilder out = new StringBuilder("یادآوری‌های فعال:\n");
        SimpleDateFormat format = new SimpleDateFormat("HH:mm، d MMMM", new Locale("fa", "IR"));
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            out.append("• ").append(format.format(new Date(item.optLong("when", 0L))))
                    .append(" — ").append(item.optString("text", "")).append("\n");
        }
        return out.toString();
    }

    public static void showNotification(Context context, String id, String text) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return;
        if (Build.VERSION.SDK_INT >= 26) {
            android.app.NotificationChannel channel = new android.app.NotificationChannel(
                    CHANNEL_ID, "یادآوری‌های رانی", NotificationManager.IMPORTANCE_DEFAULT);
            manager.createNotificationChannel(channel);
        }
        Intent open = new Intent(context, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(context, id.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        manager.notify(id.hashCode(), new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.rani_launcher)
                .setContentTitle("یادآوری رانی")
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(content)
                .build());
    }
}
