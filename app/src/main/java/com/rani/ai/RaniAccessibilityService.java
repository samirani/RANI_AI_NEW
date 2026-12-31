package com.rani.ai;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.PixelFormat;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.graphics.Typeface;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.content.ContextCompat;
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
    private WindowManager windowManager;
    private TextView overlayButton;
    private float touchDownRawX;
    private float touchDownRawY;
    private int touchStartX;
    private int touchStartY;
    private boolean overlayDragged;

    private final BroadcastReceiver serviceStateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateFloatingButtonAppearance();
        }
    };

    public static String getLastActionError() { return lastActionError; }

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        if (!stateReceiverRegistered) {
            IntentFilter filter = new IntentFilter(VoiceService.ACTION_SERVICE_STATE_CHANGED);
            ContextCompat.registerReceiver(this, serviceStateReceiver, filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED);
            stateReceiverRegistered = true;
        }
        createFloatingButton();
        updateFloatingButtonAppearance();
    }

    private void createFloatingButton() {
        if (overlayButton != null) return;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (windowManager == null) return;

        TextView button = new TextView(this);
        button.setText("R");
        button.setTextSize(19f);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(Color.WHITE);
        button.setGravity(Gravity.CENTER);
        button.setContentDescription("روشن و خاموش کردن رانی");
        button.setClickable(true);
        button.setFocusable(true);
        button.setElevation(dp(6));
        button.setOnClickListener(view -> toggleVoiceService());

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                dp(52), dp(52),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.END;
        params.x = dp(16);
        params.y = dp(180);
        params.setTitle("RANI AI floating toggle");

        int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        button.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    touchDownRawX = event.getRawX();
                    touchDownRawY = event.getRawY();
                    touchStartX = params.x;
                    touchStartY = params.y;
                    overlayDragged = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = event.getRawX() - touchDownRawX;
                    float dy = event.getRawY() - touchDownRawY;
                    if (!overlayDragged && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                        overlayDragged = true;
                    }
                    if (overlayDragged) {
                        params.x = Math.max(0, touchStartX - Math.round(dx));
                        params.y = Math.max(dp(8), touchStartY + Math.round(dy));
                        try { windowManager.updateViewLayout(button, params); }
                        catch (RuntimeException ignored) { }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!overlayDragged) view.performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    return true;
                default:
                    return true;
            }
        });

        try {
            windowManager.addView(button, params);
            overlayButton = button;
        } catch (RuntimeException error) {
            overlayButton = null;
            Toast.makeText(this, "نمایش آیکون شناور رانی ممکن نشد.", Toast.LENGTH_LONG).show();
        }
    }

    private void toggleVoiceService() {
        long now = SystemClock.elapsedRealtime();
        if (lastToggleAt != 0L && now - lastToggleAt < TOGGLE_DEBOUNCE_MS) return;
        lastToggleAt = now;

        Intent voiceIntent = new Intent(this, VoiceService.class);
        if (VoiceService.isRunning()) {
            boolean stopRequested = stopService(voiceIntent);
            String message = stopRequested
                    ? "درخواست خاموش‌شدن رانی ارسال شد."
                    : "خاموش‌کردن رانی انجام نشد؛ وضعیت سرویس را بررسی کن.";
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        } else {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this,
                        "برای روشن‌کردن رانی، ابتدا مجوز میکروفون را از تنظیمات برنامه فعال کن.",
                        Toast.LENGTH_LONG).show();
                updateFloatingButtonAppearance();
                return;
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(voiceIntent);
                } else {
                    startService(voiceIntent);
                }
                Toast.makeText(this,
                        "درخواست روشن‌شدن رانی ارسال شد؛ تا آماده‌شدن میکروفون صبر کن.",
                        Toast.LENGTH_SHORT).show();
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
                Toast.makeText(this, "رانی روشن نشد؛ " + detail, Toast.LENGTH_LONG).show();
            }
        }
        updateFloatingButtonAppearance();
    }

    private void updateFloatingButtonAppearance() {
        if (overlayButton == null) return;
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
        overlayButton.setBackground(drawable);
        overlayButton.setTextColor(Color.WHITE);
        overlayButton.setContentDescription(state == AccessibilityButtonState.READY
                ? "رانی روشن است؛ لمس برای خاموش کردن"
                : state == AccessibilityButtonState.STARTING
                    ? "رانی در حال آماده‌سازی است"
                    : "رانی خاموش است؛ لمس برای روشن کردن");
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void broadcastServiceState() {
        Intent update = new Intent(VoiceService.ACTION_SERVICE_STATE_CHANGED);
        update.setPackage(getPackageName());
        sendBroadcast(update);
    }

    private void removeFloatingButton() {
        if (overlayButton != null && windowManager != null) {
            try { windowManager.removeView(overlayButton); }
            catch (RuntimeException ignored) { }
        }
        overlayButton = null;
        windowManager = null;
    }

    @Override public void onAccessibilityEvent(android.view.accessibility.AccessibilityEvent event) { }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() {
        if (stateReceiverRegistered) {
            try { unregisterReceiver(serviceStateReceiver); } catch (IllegalArgumentException ignored) { }
            stateReceiverRegistered = false;
        }
        removeFloatingButton();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    /** null: فرمان صفحه نیست؛ true: اجرا شد؛ false: هدف پیدا نشد یا اجرا نشد. */
    public static Boolean execute(String raw) {
        if (raw == null) return null;
        String c = IntentNormalizer.normalize(raw);
        boolean screenOffRequest = has(c, "صفحه گوشی رو خاموش کن", "صفحه رو خاموش کن",
                "نمایشگر رو خاموش کن", "صفحه نمایش رو خاموش کن");
        boolean lockRequest = has(c, "گوشی رو قفل کن", "دستگاه رو قفل کن",
                "موبایل رو قفل کن", "قفل صفحه", "قفل کن");
        if (screenOffRequest || lockRequest) {
            lastActionError = null;
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                lastActionError = "این نسخه اندروید از قفل‌کردن صفحه از طریق سرویس دسترس‌پذیری پشتیبانی نمی‌کند.";
                return false;
            }
            RaniAccessibilityService service = instance;
            if (service == null) {
                lastActionError = "برای خاموش‌کردن صفحه یا قفل‌کردن گوشی، سرویس دسترس‌پذیری RANI AI را از تنظیمات گوشی فعال کن.";
                return false;
            }
            boolean performed = service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
            if (!performed) {
                lastActionError = "اندروید اجرای فرمان قفل صفحه را نپذیرفت؛ وضعیت سرویس دسترس‌پذیری را بررسی کن.";
                return false;
            }
            // Android exposes one public accessibility action for both intents:
            // turning the display off also locks the device; a non-locking screen-off
            // operation is not available to ordinary third-party apps.
            return true;
        }

        RaniAccessibilityService s = instance;
        if (isCaptureRequest(c)) {
            lastActionError = null;
            if (s == null) {
                lastActionError = "برای گرفتن عکس با فرمان، سرویس دسترس‌پذیری رانی را فعال کن و دوربین را باز نگه دار.";
                return false;
            }
            return s.capturePhoto();
        }
        if (s == null) return null;
        lastActionError = null;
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
        if (target != null && !target.isEmpty()) return s.clickTarget(target);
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

    static boolean isCaptureRequest(String command) {
        return has(command, "عکس بگیر", "یه عکس بگیر", "یک عکس بگیر",
                "تصویر بگیر", "take a photo", "take photo", "capture photo");
    }

    static boolean isCameraPackageName(String packageName) {
        if (packageName == null) return false;
        String value = packageName.toLowerCase(java.util.Locale.ROOT);
        return value.contains("camera") || value.equals("com.sec.android.app.camera");
    }

    private boolean capturePhoto() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            lastActionError = "صفحه دوربین برای بررسی در دسترس نیست.";
            return false;
        }
        String packageName = root.getPackageName() == null ? "" : root.getPackageName().toString();
        releaseNode(root);
        if (!isCameraPackageName(packageName)) {
            lastActionError = "دوربین در صفحه فعال نیست؛ ابتدا دوربین را باز کن و دوباره فرمان عکس بگیر را بگو.";
            return false;
        }
        // Xiaomi/MIUI camera often exposes the shutter as an unlabeled ImageView.
        // Prefer its stable Android view-id before trying localized accessibility labels.
        if (clickShutterByViewId()) return true;

        String[] shutterLabels = {
                "شاتر", "گرفتن عکس", "عکس گرفتن", "دکمه شاتر", "ثبت عکس",
                "Shutter", "Take photo", "Take picture", "Capture", "Photo"
        };
        for (String label : shutterLabels) {
            if (clickText(label)) return true;
        }
        lastActionError = "دکمه شاتر دوربین پیدا نشد؛ رابط دوربین این گوشی دکمه را در دسترس‌پذیری معرفی نکرد.";
        return false;
    }

    private boolean clickShutterByViewId() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            lastActionError = "صفحه دوربین برای بررسی در دسترس نیست.";
            return false;
        }
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        ArrayList<AccessibilityNodeInfo> matches = new ArrayList<>();
        q.add(root);
        try {
            while (!q.isEmpty()) {
                AccessibilityNodeInfo node = q.removeFirst();
                String viewId = node.getViewIdResourceName();
                if (isShutterResourceId(viewId)) {
                    AccessibilityNodeInfo clickable = clickableAncestor(node);
                    if (clickable != null) addUnique(matches, clickable);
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
        if (matches.size() != 1) {
            recycleNodes(matches);
            return false;
        }
        AccessibilityNodeInfo shutter = matches.get(0);
        boolean clicked;
        try {
            clicked = shutter.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        } finally {
            releaseNode(shutter);
        }
        if (!clicked) lastActionError = "دکمه شاتر پیدا شد، اما اندروید اجرای کلیک را نپذیرفت.";
        return clicked;
    }

    static boolean isShutterResourceId(String resourceId) {
        if (resourceId == null) return false;
        String id = resourceId.toLowerCase(java.util.Locale.ROOT);
        return id.contains("shutter") || id.contains("capture")
                || id.contains("take_photo") || id.contains("takepicture")
                || id.contains("photo_shoot");
    }

    /**
     * Click a visible, uniquely identified control. Connectivity names include
     * common Android/MIUI labels because Wi-Fi may be exposed as the Internet tile.
     */
    private boolean clickTarget(String target) {
        String[] aliases = targetAliases(target);
        for (String alias : aliases) {
            if (clickText(alias)) return true;
            String error = lastActionError == null ? "" : lastActionError;
            // Only continue through aliases when this label was absent. Ambiguous
            // matches or rejected clicks must be reported rather than guessed.
            if (!error.contains("پیدا نشد")) return false;
        }
        return false;
    }

    static String[] targetAliases(String target) {
        String value = IntentNormalizer.normalize(target == null ? "" : target)
                .replaceFirst("^(کلید|دکمه|گزینه|قسمت|بخش)\\s+", "").trim();
        if (value.isEmpty()) return new String[0];
        if (value.contains("وای فای") || value.contains("وایفای")
                || value.equals("wifi") || value.equals("wi fi")) {
            return new String[] {"Wi-Fi", "WiFi", "Internet", "اینترنت", "وای فای", "وایفای"};
        }
        if (value.contains("بلوتوث") || value.equals("bluetooth")) {
            return new String[] {"Bluetooth", "بلوتوث"};
        }
        if (value.equals("اینترنت") || value.equals("internet")) {
            return new String[] {"Internet", "اینترنت", "Wi-Fi", "WiFi"};
        }
        return new String[] {target};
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

    static String target(String c) {
        String[] starts={"بزن روی ","روی ","کلید ","دکمه ","گزینه ","قسمت ","بخش "}; String v=null;
        for(String start:starts){int p=c.indexOf(start);if(p>=0){v=c.substring(p+start.length());break;}}
        if(v==null)return null;
        String[] ends={" رو روشن کن"," را روشن کن"," رو خاموش کن"," را خاموش کن",
                " رو بزن"," را بزن"," رو لمس کن"," را لمس کن"," رو انتخاب کن"," را انتخاب کن",
                " رو باز کن"," را باز کن"," رو فعال کن"," را فعال کن"," رو غیرفعال کن"," را غیرفعال کن",
                " بزن"," لمس کن"," انتخاب کن"};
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
