package com.rani.ai;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Path;
import android.os.Build;
import android.os.SystemClock;
import android.widget.Toast;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayDeque;
import java.util.ArrayList;

/** صفحه‌خوان و کنترل‌کننده صفحه؛ فقط در پاسخ به فرمان صریح کاربر. */
public class RaniAccessibilityService extends AccessibilityService {
    private static volatile RaniAccessibilityService instance;
    private static volatile String lastActionError = null;
    private static final long TOGGLE_DEBOUNCE_MS = 700L;
    private long lastToggleAt = 0L;
    private boolean stateReceiverRegistered = false;

    private final BroadcastReceiver serviceStateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateAccessibilityButtonAppearance();
        }
    };

    public static String getLastActionError() { return lastActionError; }

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                AccessibilityServiceInfo info = getServiceInfo();
                if (info != null) {
                    info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON;
                    setServiceInfo(info);
                }
            } catch (RuntimeException ignored) { }
        }
        IntentFilter filter = new IntentFilter(VoiceService.ACTION_SERVICE_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(serviceStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(serviceStateReceiver, filter);
        }
        stateReceiverRegistered = true;
        updateAccessibilityButtonAppearance();
    }

    @Override public void onAccessibilityButtonClicked() {
        super.onAccessibilityButtonClicked();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        long now = SystemClock.elapsedRealtime();
        if (now - lastToggleAt < TOGGLE_DEBOUNCE_MS) return;
        lastToggleAt = now;

        Intent voiceIntent = new Intent(this, VoiceService.class);
        if (VoiceService.isRunning()) {
            boolean stopRequested = stopService(voiceIntent);
            String message = stopRequested
                    ? "درخواست خاموش‌شدن رانی ارسال شد."
                    : "خاموش‌کردن رانی انجام نشد؛ وضعیت سرویس را بررسی کن.";
            announceForAccessibility(message);
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        } else {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                String message = "برای روشن‌کردن رانی، ابتدا مجوز میکروفون را از تنظیمات برنامه فعال کن.";
                announceForAccessibility(message);
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                updateAccessibilityButtonAppearance();
                return;
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(voiceIntent);
                } else {
                    startService(voiceIntent);
                }
                String message = "درخواست روشن‌شدن رانی ارسال شد؛ تا آماده‌شدن میکروفون صبر کن.";
                announceForAccessibility(message);
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            } catch (RuntimeException error) {
                String detail = "شروع سرویس ناموفق بود: " + error.getClass().getSimpleName()
                        + (error.getMessage() == null ? "" : ": " + error.getMessage());
                getSharedPreferences("rani_settings", MODE_PRIVATE).edit()
                        .putBoolean("assistant_enabled", false)
                        .putBoolean("speech_engine_loaded", false)
                        .putString("voice_service_status", "error")
                        .putString("voice_service_detail", detail)
                        .apply();
                broadcastServiceState();
                announceForAccessibility("رانی روشن نشد؛ " + detail);
                Toast.makeText(this, "رانی روشن نشد؛ " + detail, Toast.LENGTH_LONG).show();
            }
        }
        updateAccessibilityButtonAppearance();
    }

    private void updateAccessibilityButtonAppearance() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        SharedPreferences prefs = getSharedPreferences("rani_settings", MODE_PRIVATE);
        String status = prefs.getString("voice_service_status", "off");
        int state = AccessibilityButtonState.resolve(VoiceService.isRunning(), status);
        int color = state == AccessibilityButtonState.READY
                ? Color.rgb(25, 170, 95)
                : state == AccessibilityButtonState.STARTING
                    ? Color.rgb(220, 155, 35)
                    : Color.rgb(195, 48, 58);
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        drawable.setStroke(dp(2), Color.WHITE);
        drawable.setSize(dp(24), dp(24));
        try { setAccessibilityButtonDrawable(drawable); }
        catch (RuntimeException ignored) { }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void broadcastServiceState() {
        Intent update = new Intent(VoiceService.ACTION_SERVICE_STATE_CHANGED);
        update.setPackage(getPackageName());
        sendBroadcast(update);
    }
    @Override public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) { }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() {
        if (stateReceiverRegistered) {
            try { unregisterReceiver(serviceStateReceiver); } catch (IllegalArgumentException ignored) { }
            stateReceiverRegistered = false;
        }
        if (instance == this) instance = null;
        super.onDestroy();
    }

    /** null: فرمان صفحه نیست؛ true: اجرا شد؛ false: هدف پیدا نشد یا اجرا نشد. */
    public static Boolean execute(String raw) {
        RaniAccessibilityService s = instance;
        if (s == null || raw == null) return null;
        lastActionError = null;
        String c = IntentNormalizer.normalize(raw);
        if (has(c, "برگرد", "برگرد عقب", "صفحه قبل")) return s.performGlobalAction(GLOBAL_ACTION_BACK);
        if (has(c, "برو صفحه اصلی", "صفحه اصلی", "هوم", "برو خانه")) return s.performGlobalAction(GLOBAL_ACTION_HOME);
        if (has(c, "اعلان ها رو باز کن", "پنل اعلان", "نوتیفیکیشن ها")) return s.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
        if (has(c, "تنظیمات سریع رو باز کن", "پنل سریع", "quick settings")) return s.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
        if (has(c, "صفحه رو پایین ببر", "اسکرول پایین", "برو پایین")) return s.scroll(true);
        if (has(c, "صفحه رو بالا ببر", "اسکرول بالا", "برو بالا")) return s.scroll(false);
        if (has(c, "متن بنویس ", "تایپ کن ", "وارد کن ")) {
            String text = afterAny(c, "متن بنویس ", "تایپ کن ", "وارد کن ");
            return text.isEmpty() ? false : s.setFocusedText(text);
        }
        if (has(c, "سوایپ به بالا", "کشیدن به بالا", "بکش بالا")) return s.swipe("up");
        if (has(c, "سوایپ به پایین", "کشیدن به پایین", "بکش پایین")) return s.swipe("down");
        if (has(c, "سوایپ به چپ", "کشیدن به چپ", "بکش چپ")) return s.swipe("left");
        if (has(c, "سوایپ به راست", "کشیدن به راست", "بکش راست")) return s.swipe("right");
        String target = target(c);
        if (target != null && !target.isEmpty()) return s.clickText(target);
        return null;
    }

    private boolean swipe(String direction) {
        if (Build.VERSION.SDK_INT < 24) return false;
        float w = getResources().getDisplayMetrics().widthPixels;
        float h = getResources().getDisplayMetrics().heightPixels;
        float x1=w/2f, y1=h/2f, x2=x1, y2=y1;
        if ("up".equals(direction)) { y1=h*.78f; y2=h*.25f; }
        if ("down".equals(direction)) { y1=h*.25f; y2=h*.78f; }
        if ("left".equals(direction)) { x1=w*.82f; x2=w*.18f; }
        if ("right".equals(direction)) { x1=w*.18f; x2=w*.82f; }
        Path path=new Path(); path.moveTo(x1,y1); path.lineTo(x2,y2);
        return dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path,0,350)).build(), null, null);
    }

    private boolean setFocusedText(String value) {
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null)return false;
        try {
            AccessibilityNodeInfo focus=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if(focus==null)return false;
            android.os.Bundle args=new android.os.Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
            boolean ok=focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);
            releaseNode(focus);
            return ok;
        } finally { releaseNode(root); }
    }

    private boolean scroll(boolean forward) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>(); q.add(root);
        try {
            while (!q.isEmpty()) {
                AccessibilityNodeInfo n = q.removeFirst();
                if (n.isScrollable()) {
                    boolean ok = n.performAction(forward ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                    if (n != root) releaseNode(n); recycle(q); return ok;
                }
                for (int i=0;i<n.getChildCount();i++) { AccessibilityNodeInfo child=n.getChild(i); if(child!=null) q.add(child); }
                if (n != root) releaseNode(n);
            }
            return false;
        } finally { recycle(q); releaseNode(root); }
    }

    private boolean clickText(String target) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            lastActionError = "صفحه فعلی برای بررسی در دسترس نیست.";
            return false;
        }
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        ArrayList<AccessibilityNodeInfo> exact = new ArrayList<>();
        ArrayList<AccessibilityNodeInfo> partial = new ArrayList<>();
        q.add(root);
        String wanted = IntentNormalizer.normalize(target);
        try {
            while (!q.isEmpty()) {
                AccessibilityNodeInfo node = q.removeFirst();
                String text = node.getText() == null ? "" : IntentNormalizer.normalize(node.getText().toString());
                String description = node.getContentDescription() == null ? "" :
                        IntentNormalizer.normalize(node.getContentDescription().toString());
                boolean exactMatch = !wanted.isEmpty() && (wanted.equals(text) || wanted.equals(description));
                boolean partialMatch = !exactMatch && wanted.length() >= 2 &&
                        ((text.length() >= 2 && text.contains(wanted)) ||
                         (description.length() >= 2 && description.contains(wanted)));
                if (exactMatch || partialMatch) {
                    AccessibilityNodeInfo clickable = clickableAncestor(node);
                    if (clickable != null) addUnique(exactMatch ? exact : partial, clickable);
                }
                for (int i = 0; i < node.getChildCount(); i++) {
                    AccessibilityNodeInfo child = node.getChild(i);
                    if (child != null) q.add(child);
                }
                if (node != root) releaseNode(node);
            }
        } finally {
            recycle(q);
            releaseNode(root);
        }

        ArrayList<AccessibilityNodeInfo> matches = !exact.isEmpty() ? exact : partial;
        ArrayList<AccessibilityNodeInfo> unused = !exact.isEmpty() ? partial : exact;
        recycleNodes(unused);
        if (matches.size() != 1) {
            int matchCount = matches.size();
            recycleNodes(matches);
            lastActionError = matchCount == 0
                    ? "متن «" + target + "» در صفحه پیدا نشد."
                    : "چند گزینه با نام «" + target + "» پیدا شد؛ دقیق‌تر بگو کدام گزینه را انتخاب کنم.";
            return false;
        }
        AccessibilityNodeInfo selected = matches.get(0);
        boolean success = false;
        try { success = selected.performAction(AccessibilityNodeInfo.ACTION_CLICK); }
        finally { releaseNode(selected); }
        if (!success) lastActionError = "گزینه پیدا شد، اما اندروید اجازه کلیک روی آن را نداد.";
        return success;
    }

    private AccessibilityNodeInfo clickableAncestor(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo current = copyNode(node);
        for (int depth = 0; current != null && depth <= 5; depth++) {
            if (current.isClickable()) return current;
            AccessibilityNodeInfo parent = current.getParent();
            releaseNode(current);
            current = parent;
        }
        if (current != null) releaseNode(current);
        return null;
    }

    private static void addUnique(ArrayList<AccessibilityNodeInfo> nodes, AccessibilityNodeInfo candidate) {
        for (AccessibilityNodeInfo existing : nodes) {
            if (existing.equals(candidate)) {
                releaseNode(candidate);
                return;
            }
        }
        nodes.add(candidate);
    }

    private static void recycleNodes(ArrayList<AccessibilityNodeInfo> nodes) {
        for (AccessibilityNodeInfo node : nodes) {
            try { releaseNode(node); } catch (Exception ignored) { }
        }
        nodes.clear();
    }

    private static String target(String c) {
        String[] starts={"روی ","بزن روی ","قسمت ","بخش "}; String v=null;
        for(String start:starts){int p=c.indexOf(start);if(p>=0){v=c.substring(p+start.length());break;}}
        if(v==null)return null;
        String[] ends={" رو بزن"," را بزن"," رو باز کن"," را باز کن"," رو انتخاب کن"," را انتخاب کن"," رو لمس کن"," را لمس کن"};
        for(String end:ends){int p=v.indexOf(end);if(p>=0){v=v.substring(0,p);break;}}
        return v.trim();
    }
    private static String afterAny(String s,String... starts){for(String start:starts){int p=s.indexOf(start);if(p>=0)return s.substring(p+start.length()).trim();}return "";}
    private static boolean has(String s,String... words){for(String w:words)if(s.contains(IntentNormalizer.normalize(w)))return true;return false;}
    private static void recycle(ArrayDeque<AccessibilityNodeInfo> q){while(!q.isEmpty()){AccessibilityNodeInfo n=q.removeFirst();try{releaseNode(n);}catch(Exception ignored){}}}

    @SuppressWarnings("deprecation")
    private static void releaseNode(AccessibilityNodeInfo node) {
        if (node != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) node.recycle();
    }

    @SuppressWarnings("deprecation")
    private static AccessibilityNodeInfo copyNode(AccessibilityNodeInfo node) {
        return AccessibilityNodeInfo.obtain(node);
    }
}
