package com.rani.ai;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayDeque;

/** صفحه‌خوان/کنترل‌کننده محدود به فرمان صریح کاربر و فعال‌سازی دستی در تنظیمات اندروید. */
public class RaniAccessibilityService extends AccessibilityService {
    private static volatile RaniAccessibilityService instance;

    @Override public void onServiceConnected() { super.onServiceConnected(); instance = this; }
    @Override public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) { }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() { if (instance == this) instance = null; super.onDestroy(); }

    /** null: فرمان صفحه نیست؛ true: اجرا شد؛ false: هدف پیدا نشد یا اجرا نشد. */
    public static Boolean execute(String raw) {
        RaniAccessibilityService s = instance;
        if (s == null || raw == null) return null;
        String c = IntentNormalizer.normalize(raw);
        if (has(c, "برگرد", "برگرد عقب", "صفحه قبل")) return s.performGlobalAction(GLOBAL_ACTION_BACK);
        if (has(c, "برو صفحه اصلی", "صفحه اصلی", "هوم", "برو خانه")) return s.performGlobalAction(GLOBAL_ACTION_HOME);
        if (has(c, "اعلان ها رو باز کن", "پنل اعلان", "نوتیفیکیشن ها")) return s.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
        if (has(c, "تنظیمات سریع رو باز کن", "پنل سریع", "quick settings")) return s.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
        if (has(c, "صفحه رو پایین ببر", "اسکرول پایین", "برو پایین")) return s.scroll(true);
        if (has(c, "صفحه رو بالا ببر", "اسکرول بالا", "برو بالا")) return s.scroll(false);
        String target = target(c);
        if (target != null && !target.isEmpty()) return s.clickText(target);
        return null;
    }

    private boolean scroll(boolean forward) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        q.add(root);
        try {
            while (!q.isEmpty()) {
                AccessibilityNodeInfo n = q.removeFirst();
                if (n.isScrollable()) {
                    boolean ok = n.performAction(forward ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                    if (n != root) n.recycle();
                    recycle(q);
                    return ok;
                }
                for (int i=0;i<n.getChildCount();i++) {
                    AccessibilityNodeInfo child=n.getChild(i);
                    if (child != null) q.add(child);
                }
                if (n != root) n.recycle();
            }
            return false;
        } finally { recycle(q); root.recycle(); }
    }

    private boolean clickText(String target) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        q.add(root);
        String wanted = IntentNormalizer.normalize(target);
        try {
            while (!q.isEmpty()) {
                AccessibilityNodeInfo n = q.removeFirst();
                CharSequence t=n.getText(), d=n.getContentDescription();
                String candidate=IntentNormalizer.normalize((t==null?"":t.toString())+" "+(d==null?"":d.toString()));
                if (!candidate.trim().isEmpty() && (candidate.contains(wanted) || wanted.contains(candidate.trim()))) {
                    AccessibilityNodeInfo clickable=n;
                    int depth=0;
                    while (clickable!=null && !clickable.isClickable() && depth++<5) clickable=clickable.getParent();
                    boolean ok=clickable!=null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    if (clickable!=null && clickable!=n) clickable.recycle();
                    if (n!=root) n.recycle();
                    recycle(q);
                    return ok;
                }
                for(int i=0;i<n.getChildCount();i++){ AccessibilityNodeInfo child=n.getChild(i); if(child!=null) q.add(child); }
                if(n!=root) n.recycle();
            }
            return false;
        } finally { recycle(q); root.recycle(); }
    }

    private static String target(String c) {
        String[] starts={"روی ","بزن روی ","قسمت ","بخش "};
        String v=null;
        for(String start:starts){int p=c.indexOf(start); if(p>=0){v=c.substring(p+start.length());break;}}
        if(v==null)return null;
        String[] ends={" رو بزن"," را بزن"," رو باز کن"," را باز کن"," رو انتخاب کن"," را انتخاب کن"," رو لمس کن"," را لمس کن"};
        for(String end:ends){int p=v.indexOf(end);if(p>=0){v=v.substring(0,p);break;}}
        return v.trim();
    }
    private static boolean has(String s,String... words){for(String w:words)if(s.contains(IntentNormalizer.normalize(w)))return true;return false;}
    private static void recycle(ArrayDeque<AccessibilityNodeInfo> q){while(!q.isEmpty()){AccessibilityNodeInfo n=q.removeFirst();try{n.recycle();}catch(Exception ignored){}}}
}