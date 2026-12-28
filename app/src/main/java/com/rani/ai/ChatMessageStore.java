package com.rani.ai;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.UUID;

/**
 * Small app-private conversation history shared by the foreground UI and voice service.
 * It stores finalized chat messages only; the live transcript draft is kept separately.
 */
public final class ChatMessageStore {
    private static final String PREFS = "rani_chat_history";
    private static final String KEY_MESSAGES = "messages";
    private static final String KEY_DRAFT = "voice_draft";
    private static final int MAX_MESSAGES = 300;

    private ChatMessageStore() {}

    public static String append(Context context, String role, String text) {
        return append(context, role, text, true);
    }

    public static synchronized String append(Context context, String role, String text, boolean notifyUi) {
        if (context == null || text == null || text.trim().isEmpty()) return "";
        String safeRole = "user".equals(role) ? "user" : "assistant";
        String id = UUID.randomUUID().toString();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray old;
        try { old = new JSONArray(prefs.getString(KEY_MESSAGES, "[]")); }
        catch (Exception ignored) { old = new JSONArray(); }

        JSONArray updated = new JSONArray();
        int start = Math.max(0, old.length() - MAX_MESSAGES + 1);
        for (int i = start; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null) updated.put(item);
        }
        JSONObject message = new JSONObject();
        try {
            message.put("id", id);
            message.put("role", safeRole);
            message.put("text", text.trim());
            message.put("timestamp", System.currentTimeMillis());
            updated.put(message);
        } catch (Exception ignored) { return ""; }

        prefs.edit().putString(KEY_MESSAGES, updated.toString()).apply();
        if (notifyUi) {
            Intent changed = new Intent(VoiceService.ACTION_CHAT_HISTORY_UPDATED);
            changed.setPackage(context.getPackageName());
            changed.putExtra(VoiceService.EXTRA_CHAT_MESSAGE_ID, id);
            context.sendBroadcast(changed);
        }
        return id;
    }

    public static JSONArray load(Context context) {
        try {
            return new JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_MESSAGES, "[]"));
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    public static void setDraft(Context context, String text) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_DRAFT, text == null ? "" : text).apply();
    }

    public static String getDraft(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DRAFT, "");
    }

    public static void clearDraft(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_DRAFT).apply();
    }
}
