package com.rani.ai;

import java.util.Locale;

/**
 * Intent understanding layer for RANI.
 *
 * Converts colloquial Persian, common ASR mistakes/variants and English
 * device commands into the canonical phrases already understood by the
 * device-action layer. It is deliberately deterministic and offline.
 */
public final class SmartCommandEngine {
    private SmartCommandEngine() {}

    public static String normalize(String raw) {
        if (raw == null) return "";
        String s = PersianLanguage.normalize(raw)
                .toLowerCase(Locale.ROOT)
                .replace('ي', 'ی').replace('ك', 'ک')
                .replace('‌', ' ').replace('-', ' ').replace('_', ' ')
                .replaceAll("[،؛؟?!,.]", " ")
                .replaceAll("\\s+", " ").trim();

        // Wake phrase and conversational padding.
        s = s.replace("سلام رانی", "").replace("هی رانی", "")
                .replace("رانی جان", "").replace("رانی", "")
                .replace("لطفا", "").replace("لطفاً", "")
                .replace("خواهشا", "").replace("اگه میشه", "")
                .replace("میشه", "").replace("امکانش هست", "")
                .replace("زحمت بکش", "").replaceAll("\\s+", " ").trim();

        // Screen power commands are explicit device actions, not generic navigation.
        if ((containsAny(s, "صفحه", "نمایشگر", "صفحه نمایش", "screen", "display"))
                && containsAny(s, "خاموش", "خاموش کن", "خاموشش کن", "off", "turn off")) {
            return "صفحه گوشی رو خاموش کن";
        }
        if (containsAny(s, "قفل", "lock")
                && containsAny(s, "گوشی", "موبایل", "دستگاه", "صفحه", "phone", "device", "screen")) {
            return "گوشی رو قفل کن";
        }
        // English commands -> canonical Persian intents.
        s = replaceAny(s, new String[]{
                "turn on wi fi", "turn on wifi", "enable wi fi", "enable wifi",
                "switch on wifi", "wifi on", "wi fi on", "connect to wifi"
        }, "وای فای رو روشن کن");
        s = replaceAny(s, new String[]{
                "turn off wi fi", "turn off wifi", "disable wi fi", "disable wifi",
                "switch off wifi", "wifi off", "wi fi off", "disconnect wifi"
        }, "وای فای رو خاموش کن");
        s = replaceAny(s, new String[]{
                "open wi fi settings", "open wifi settings", "wi fi settings", "wifi settings"
        }, "تنظیمات وای فای رو باز کن");
        s = replaceAny(s, new String[]{
                "turn on bluetooth", "enable bluetooth", "switch on bluetooth", "bluetooth on"
        }, "بلوتوث رو روشن کن");
        s = replaceAny(s, new String[]{
                "turn off bluetooth", "disable bluetooth", "switch off bluetooth", "bluetooth off"
        }, "بلوتوث رو خاموش کن");
        s = replaceAny(s, new String[]{"open settings", "phone settings"}, "تنظیمات گوشی رو باز کن");
        s = replaceAny(s, new String[]{"open camera", "launch camera"}, "دوربین رو باز کن");
        s = replaceAny(s, new String[]{"open calculator", "launch calculator"}, "ماشین حساب رو باز کن");
        s = replaceAny(s, new String[]{"go home", "home screen"}, "برو صفحه اصلی");
        s = replaceAny(s, new String[]{"go back", "back"}, "برگرد عقب");
        s = replaceAny(s, new String[]{"turn off screen", "screen off", "turn off display", "display off"},
                "صفحه گوشی رو خاموش کن");
        s = replaceAny(s, new String[]{"lock phone", "lock the phone", "lock device", "lock screen"},
                "گوشی رو قفل کن");
        s = replaceAny(s, new String[]{"open notifications", "notification panel"}, "پنل اعلان رو باز کن");
        s = replaceAny(s, new String[]{"open quick settings", "quick settings panel"}, "تنظیمات سریع رو باز کن");
        s = replaceAny(s, new String[]{"increase volume", "turn volume up", "volume up"}, "صدا رو زیاد کن");
        s = replaceAny(s, new String[]{"decrease volume", "turn volume down", "volume down"}, "صدا رو کم کن");
        s = replaceAny(s, new String[]{"mute phone", "mute volume"}, "صدا رو قطع کن");
        s = replaceAny(s, new String[]{"unmute phone", "unmute volume"}, "صدا رو وصل کن");

        // Spoken Persian synonyms and frequent speech-recognition variants.
        s = replaceAny(s, new String[]{
                "وایفای", "وای فای", "وای فایم", "وایفایم", "اینترنت بی سیم",
                "اینترنت بیسیم", "شبکه بی سیم", "شبکه وایرلس", "وایرلس"
        }, "وای فای");
        s = replaceAny(s, new String[]{"بلوتوثم", "بلوتوث گوشی", "بلو توث"}, "بلوتوث");
        s = replaceAny(s, new String[]{
                "چراغ پشت گوشی", "نور پشت گوشی", "فلش گوشی", "فلاش گوشی",
                "چراغ موبایل", "نور موبایل", "چراغو", "چراغقوه"
        }, "چراغ قوه");
        s = replaceAny(s, new String[]{
                "فعال کن", "فعال سازی کن", "روشنش کن", "روشنش", "بزن روشن",
                "راه بنداز", "به کار بنداز", "وصلش کن", "متصلش کن"
        }, "روشن کن");
        s = replaceAny(s, new String[]{
                "غیرفعال کن", "غیر فعال کن", "غیرفعالش کن", "خاموشش کن",
                "خاموشش", "بزن خاموش", "قطعش کن", "از کار بنداز"
        }, "خاموش کن");
        s = replaceAny(s, new String[]{
                "واش کن", "بازش کن", "بیار بالا", "بیارش بالا", "برو تو", "برو داخل"
        }, "باز کن");
        s = replaceAny(s, new String[]{
                "صدا رو ببر بالا", "صدا را ببر بالا", "بلندترش کن",
                "ولوم رو زیاد کن", "صدای گوشی رو زیاد کن", "صدا رو بیشتر کن",
                "صداشو زیاد کن", "صداش رو زیاد کن"
        }, "صدا رو زیاد کن");
        s = replaceAny(s, new String[]{
                "صدا رو بیار پایین", "صدا را بیار پایین", "آرومتر کن",
                "آروم تر کن", "ولوم رو کم کن", "صدای گوشی رو کم کن",
                "صدا رو کمتر کن", "صداشو کم کن", "صداش رو کم کن"
        }, "صدا رو کم کن");
        s = replaceAny(s, new String[]{"بی صدا کن", "سایلنت کن", "گوشی رو سایلنت کن"}, "صدا رو قطع کن");

        // Resolve target + action regardless of word order.
        if (containsAny(s, "وای فای", "wifi", "wireless")) {
            if (containsAny(s, "خاموش", "قطع", "غیرفعال", "disable", "off")) return "وای فای رو خاموش کن";
            if (containsAny(s, "روشن", "فعال", "وصل", "متصل", "enable", "turn on", " on")) return "وای فای رو روشن کن";
            if (containsAny(s, "باز", "تنظیم", "settings")) return "تنظیمات وای فای رو باز کن";
        }
        if (containsAny(s, "بلوتوث", "bluetooth")) {
            if (containsAny(s, "خاموش", "قطع", "غیرفعال", "disable", "off")) return "بلوتوث رو خاموش کن";
            if (containsAny(s, "روشن", "فعال", "وصل", "متصل", "enable", "turn on", " on")) return "بلوتوث رو روشن کن";
            if (containsAny(s, "باز", "تنظیم", "settings")) return "تنظیمات بلوتوث رو باز کن";
        }
        if (containsAny(s, "چراغ قوه", "چراغ", "فلش", "فلاش")) {
            if (containsAny(s, "خاموش", "قطع")) return "چراغ قوه رو خاموش کن";
            if (containsAny(s, "روشن", "فعال", "بزن")) return "چراغ قوه رو روشن کن";
        }

        // Map colloquial navigation phrases to the accessibility action vocabulary.
        if (containsAny(s, "برگرد", "عقب برو", "صفحه قبلی")) return "برگرد عقب";
        if (containsAny(s, "برو خونه", "برو خانه", "صفحه اول", "هوم")) return "برو صفحه اصلی";
        if (containsAny(s, "اعلان ها", "اعلانها", "نوتیفیکیشن")) {
            if (containsAny(s, "باز", "نشون", "نمایش", "بیار")) return "پنل اعلان رو باز کن";
        }
        if (containsAny(s, "پنل سریع", "تنظیمات سریع", "کوییک ستینگ")) return "تنظیمات سریع رو باز کن";

        // Preserve app/contact/file names while normalizing the action phrase.
        s = s.replace("اجراش کن", "باز کن").replace("اجرا کن", "باز کن")
                .replace("راه اندازی کن", "باز کن")
                .replace("اپلیکیشن", "برنامه")
                .replaceAll("\\s+", " ").trim();

        // Run the existing conservative spelling normalizer last.
        return IntentNormalizer.normalize(s);
    }

    private static String replaceAny(String source, String[] variants, String replacement) {
        String result = source;
        for (String variant : variants) result = result.replace(variant, replacement);
        return result.replaceAll("\\s+", " ").trim();
    }

    private static boolean containsAny(String source, String... values) {
        for (String value : values) if (source.contains(value)) return true;
        return false;
    }
}
