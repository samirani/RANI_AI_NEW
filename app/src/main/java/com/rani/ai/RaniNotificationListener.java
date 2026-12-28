package com.rani.ai;

import android.app.Notification;
import android.content.Context;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Stores a short, local-only history of notifications after the user enables notification access. */
public class RaniNotificationListener extends NotificationListenerService {
    private static final String PREFS="rani_notification_history";
    private static final String KEY="items";
    private static final int MAX_ITEMS=12;

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if(sbn==null || sbn.getNotification()==null) return;
        Notification n=sbn.getNotification();
        CharSequence title=n.extras==null?null:n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text=n.extras==null?null:n.extras.getCharSequence(Notification.EXTRA_TEXT);
        String line=(title==null?"":title.toString())+(TextUtils.isEmpty(text)?"":" — "+text);
        if(line.trim().isEmpty()) return;
        if (line.length() > 500) line = line.substring(0, 500);
        // Avoid storing ongoing service notifications or this app's own notifications.
        if(sbn.isOngoing() || getPackageName().equals(sbn.getPackageName())) return;
        android.content.SharedPreferences p=getSharedPreferences(PREFS,MODE_PRIVATE);
        String old=p.getString(KEY,"");
        String entry=new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date(sbn.getPostTime()))
                +" | "+sbn.getPackageName()+" | "+line.replace('\n',' ').replace('\r',' ');
        String combined=entry+(old.isEmpty()?"":"\n"+old);
        String[] rows=combined.split("\n");
        StringBuilder kept=new StringBuilder();
        for(int i=0;i<rows.length && i<MAX_ITEMS;i++){if(kept.length()>0)kept.append('\n');kept.append(rows[i]);}
        p.edit().putString(KEY,kept.toString()).apply();
    }

    public static String getRecent(Context context) {
        return context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getString(KEY,"");
    }
}
