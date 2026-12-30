package com.rani.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONArray;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Opt-in, encrypted, app-private user memory. Raw audio and chat history are never stored here. */
public final class LocalMemoryStore {
    private static final String PREFS = "rani_local_memory";
    private static final String KEY_DATA = "encrypted_memory";
    private static final String KEY_ALIAS = "RANI_LOCAL_MEMORY_AES";
    private static final String SETTINGS = "rani_settings";
    private static final String ENABLED = "local_memory_enabled";
    private static final int MAX_ITEMS = 50;
    private static final int MAX_CHARS = 500;
    private LocalMemoryStore() {}

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getBoolean(ENABLED, true);
    }
    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply();
    }

    /** True when the encrypted store can currently be decrypted (or memory is disabled). */
    public static synchronized boolean isReadable(Context context) {
        return context == null || !isEnabled(context) || read(context) != null;
    }

    public static synchronized boolean remember(Context context, String value) {
        if (context == null || !isEnabled(context) || value == null) return false;
        String clean = value.trim();
        if (clean.isEmpty() || clean.length() > MAX_CHARS) return false;
        JSONArray items = read(context);
        if (items == null) return false;
        String normalized = PersianLanguage.normalize(clean);
        for (int i = 0; i < items.length(); i++) {
            if (normalized.equals(PersianLanguage.normalize(items.optString(i)))) return true;
        }
        if (items.length() >= MAX_ITEMS) return false;
        items.put(clean);
        return write(context, items);
    }

    public static synchronized boolean forget(Context context, String value) {
        if (context == null || value == null) return false;
        JSONArray old = read(context);
        if (old == null) return false;
        JSONArray next = new JSONArray();
        String target = PersianLanguage.normalize(value);
        boolean removed = false;
        for (int i = 0; i < old.length(); i++) {
            String item = old.optString(i, "");
            if (!removed && target.equals(PersianLanguage.normalize(item))) removed = true;
            else next.put(item);
        }
        return removed && write(context, next);
    }

    public static synchronized boolean clear(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_DATA).commit();
    }

    /** Finds the best matching explicitly saved fact for a natural-language recall question. */
    public static synchronized String findRelevant(Context context, String question) {
        if (context == null || !isEnabled(context) || question == null) return null;
        JSONArray items = read(context);
        if (items == null || items.length() == 0) return null;
        String best = null;
        double bestScore = 0.0;
        double secondScore = 0.0;
        for (int i = 0; i < items.length(); i++) {
            String candidate = items.optString(i, "").trim();
            if (candidate.isEmpty()) continue;
            double score = MemoryRelevanceMatcher.score(question, candidate);
            if (score > bestScore) {
                secondScore = bestScore;
                bestScore = score;
                best = candidate;
            } else if (score > secondScore) {
                secondScore = score;
            }
        }
        // Avoid returning a potentially wrong fact when several memories match equally.
        return bestScore >= 0.55 && (secondScore == 0.0 || bestScore - secondScore >= 0.10)
                ? best : null;
    }

    /** Returns only the most relevant saved facts, not an arbitrary truncated prefix. */
    public static synchronized String getRelevantMemoryText(Context context, String question) {
        if (context == null || !isEnabled(context) || question == null) return "";
        JSONArray items = read(context);
        if (items == null || items.length() == 0) return "";
        java.util.List<MemoryCandidate> ranked = new java.util.ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            String value = items.optString(i, "").trim();
            if (value.isEmpty()) continue;
            double score = MemoryRelevanceMatcher.score(question, value);
            if (score >= 0.30) ranked.add(new MemoryCandidate(value, score));
        }
        java.util.Collections.sort(ranked, (left, right) -> Double.compare(right.score, left.score));
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (MemoryCandidate candidate : ranked) {
            if (count++ >= 8 || out.length() >= 2200) break;
            if (out.length() > 0) out.append("\\n");
            out.append("- ").append(candidate.value);
        }
        return out.toString();
    }

    private static final class MemoryCandidate {
        final String value;
        final double score;
        MemoryCandidate(String value, double score) { this.value = value; this.score = score; }
    }

    public static synchronized String getMemoryText(Context context) {
        if (context == null || !isEnabled(context)) return "";
        JSONArray items = read(context);
        if (items == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < items.length(); i++) {
            String item = items.optString(i, "").trim();
            if (!item.isEmpty()) {
                if (out.length() > 0) out.append("\n");
                out.append("- ").append(item);
            }
        }
        return out.toString();
    }

    public static String handleCommand(Context context, String raw) {
        MemoryCommandParser.Parsed parsed = MemoryCommandParser.parse(raw);
        switch (parsed.action) {
            case REMEMBER:
                if (!isEnabled(context)) return "حافظهٔ شخصی خاموش است. برای ذخیره، حافظهٔ محلی را در تنظیمات روشن کن.";
                if (!isReadable(context)) return "خواندن حافظهٔ رمزنگاری‌شده ناموفق است؛ احتمالاً کلید امن گوشی در دسترس نیست. برای جلوگیری از حذف ناخواسته، داده‌ها را خودکار پاک نمی‌کنم.";
                return remember(context, parsed.value)
                        ? "این مورد به‌صورت رمزنگاری‌شده روی همین گوشی ذخیره شد."
                        : "ذخیره انجام نشد؛ متن خالی/بیش از حد طولانی است یا ظرفیت حافظه پر شده.";
            case FORGET_ONE:
                if (!isReadable(context)) return "خواندن حافظهٔ رمزنگاری‌شده ناموفق است؛ موردی حذف نشد.";
                return forget(context, parsed.value) ? "آن مورد از حافظهٔ محلی حذف شد." : "موردی با این متن در حافظه پیدا نکردم.";
            case FORGET_ALL:
                return clear(context) ? "همهٔ موارد حافظهٔ شخصی از فضای محلی پاک شد."
                        : "پاک‌کردن حافظهٔ محلی در سیستم ذخیره‌سازی ناموفق بود.";
            case LIST:
                if (!isEnabled(context)) return "حافظهٔ محلی خاموش است.";
                if (!isReadable(context)) return "خواندن حافظهٔ رمزنگاری‌شده ناموفق است؛ احتمالاً کلید امن گوشی در دسترس نیست. داده‌ها را خودکار پاک نمی‌کنم.";
                String memory = getMemoryText(context);
                return memory.isEmpty() ? "هنوز چیزی در حافظهٔ محلی ذخیره نشده." : "این موارد را به درخواست خودت به خاطر سپرده‌ام:\n" + memory;
            case IMPORT:
                return importMemoryText(context, parsed.value);
            default:
                return null;
        }
    }

    /** Imports a user-pasted bullet list, e.g. copied from the old app before reinstalling. */
    private static synchronized String importMemoryText(Context context, String payload) {
        if (context == null) return "حافظهٔ محلی در دسترس نیست.";
        if (!isEnabled(context)) return "حافظهٔ محلی خاموش است؛ ابتدا آن را در تنظیمات روشن کن.";
        JSONArray items = read(context);
        if (items == null) return "خواندن حافظهٔ رمزنگاری‌شده ناموفق است؛ هیچ داده‌ای تغییر نکرد.";
        if (payload == null || payload.trim().isEmpty()) return "متن حافظه برای وارد کردن خالی است.";
        int imported = 0;
        int skipped = 0;
        String[] lines = payload.split("\\R");
        for (String line : lines) {
            String item = line == null ? "" : line.trim();
            if (item.isEmpty() || item.startsWith("این موارد را به درخواست خودت")) continue;
            if (item.startsWith("-") || item.startsWith("•") || item.startsWith("*")) {
                item = item.substring(1).trim();
            } else {
                item = item.replaceFirst("^\\d+[.)]\\s*", "");
            }
            if (item.isEmpty()) continue;
            if (item.length() > MAX_CHARS) { skipped++; continue; }
            String normalized = PersianLanguage.normalize(item);
            boolean duplicate = false;
            for (int i = 0; i < items.length(); i++) {
                if (normalized.equals(PersianLanguage.normalize(items.optString(i)))) {
                    duplicate = true;
                    break;
                }
            }
            if (duplicate) continue;
            if (items.length() >= MAX_ITEMS) { skipped++; continue; }
            items.put(item);
            imported++;
        }
        if (imported == 0) return skipped == 0
                ? "مورد تازه‌ای برای وارد کردن پیدا نکردم؛ حافظهٔ قبلی تغییری نکرد."
                : "هیچ مورد تازه‌ای وارد نشد؛ بعضی موارد از حد طول یا ظرفیت حافظه بیشتر بودند.";
        return write(context, items)
                ? imported + " مورد به حافظهٔ رمزنگاری‌شده اضافه شد." + (skipped > 0 ? " " + skipped + " مورد به‌دلیل محدودیت طول یا ظرفیت رد شد." : "")
                : "ذخیرهٔ موارد واردشده ناموفق بود؛ حافظهٔ قبلی دست‌نخورده ماند.";
    }

    private static JSONArray read(Context context) {
        String encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DATA, "");
        if (encoded == null || encoded.isEmpty()) return new JSONArray();
        try {
            byte[] all = Base64.decode(encoded, Base64.NO_WRAP);
            if (all.length < 13) return null;
            byte[] iv = new byte[12];
            System.arraycopy(all, 0, iv, 0, iv.length);
            byte[] cipherText = new byte[all.length - iv.length];
            System.arraycopy(all, iv.length, cipherText, 0, cipherText.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getKey(), new GCMParameterSpec(128, iv));
            return new JSONArray(new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8));
        } catch (Exception error) {
            return null;
        }
    }

    private static boolean write(Context context, JSONArray items) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getKey());
            byte[] iv = cipher.getIV();
            byte[] encrypted = cipher.doFinal(items.toString().getBytes(StandardCharsets.UTF_8));
            byte[] all = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, all, 0, iv.length);
            System.arraycopy(encrypted, 0, all, iv.length, encrypted.length);
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_DATA, Base64.encodeToString(all, Base64.NO_WRAP)).commit();
        } catch (Exception error) {
            return false;
        }
    }

    private static SecretKey getKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        java.security.Key existing = store.getKey(KEY_ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }
}
