package com.rani.ai;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Build;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayDeque;

/** صفحه‌خوان و کنترل‌کننده صفحه؛ فقط در پاسخ به فرمان صریح کاربر. */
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
            focus.recycle();
            return ok;
        } finally { root.recycle(); }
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
                    if (n != root) n.recycle(); recycle(q); return ok;
                }
                for (int i=0;i<n.getChildCount();i++) { AccessibilityNodeInfo child=n.getChild(i); if(child!=null) q.add(child); }
                if (n != root) n.recycle();
            }
            return false;
        } finally { recycle(q); root.recycle(); }
    }

    private boolean clickText(String target) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return false;
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>(); q.add(root);
        String wanted=IntentNormalizer.normalize(target);
        try {
            while (!q.isEmpty()) {
                AccessibilityNodeInfo n=q.removeFirst();
                CharSequence t=n.getText(), d=n.getContentDescription();
                String candidate=IntentNormalizer.normalize((t==null?"":t.toString())+" "+(d==null?"":d.toString()));
                if (!candidate.trim().isEmpty() && (candidate.contains(wanted)||wanted.contains(candidate.trim()))) {
                    AccessibilityNodeInfo clickable=n; int depth=0;
                    while(clickable!=null&&!clickable.isClickable()&&depth++<5) clickable=clickable.getParent();
                    boolean ok=clickable!=null&&clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                    if(clickable!=null&&clickable!=n)clickable.recycle();
                    if(n!=root)n.recycle(); recycle(q); return ok;
                }
                for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo child=n.getChild(i);if(child!=null)q.add(child);}
                if(n!=root)n.recycle();
            }
            return false;
        } finally { recycle(q); root.recycle(); }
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
    private static void recycle(ArrayDeque<AccessibilityNodeInfo> q){while(!q.isEmpty()){AccessibilityNodeInfo n=q.removeFirst();try{n.recycle();}catch(Exception ignored){}}}
}
