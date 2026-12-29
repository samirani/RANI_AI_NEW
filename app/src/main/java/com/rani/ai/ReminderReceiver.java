package com.rani.ai;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String id = intent.getStringExtra("reminder_id");
        String text = intent.getStringExtra("reminder_text");
        if (id == null || id.isEmpty() || text == null || text.isEmpty()) return;
        ReminderManager.onTriggered(context, id);
        ReminderManager.showNotification(context, id, text);
    }
}
