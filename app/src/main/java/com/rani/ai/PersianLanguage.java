package com.rani.ai;

import java.util.Locale;

/**
 * Persian colloquial-language normalization for RANI's offline intent matching.
 * This is a lightweight rule-based layer: it does not need internet or an API key.
 */
public final class PersianLanguage {
    private PersianLanguage() {}

    public static String normalize(String input) {
        if (input == null) return "";
        String s = input
                .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
                .replace('ۀ', 'ه').replace('ة', 'ه')
                .replace('\u200c', ' ').replace('\u200f', ' ').replace('\u200e', ' ')
                .replaceAll("[ًٌٍَُِّْـ]", "")
                .toLowerCase(Locale.ROOT);

        // Speech-recognition and everyday spelling variants.
        s = s.replace("واتس اپ", "واتساپ").replace("واتسآپ", "واتساپ")
                .replace("تلگرامم", "تلگرام")
                .replace("یو تیوب", "یوتیوب").replace("گوگل مپ", "نقشه")
                .replace("گالری عکس", "گالری").replace("فایل منیجر", "مدیریت فایل")
                .replace("ماشینحساب", "ماشین حساب")
                .replace("وایفای", "وای فای").replace("وای فای", "وای فای")
                .replace("بلوتوثم", "بلوتوث");

        // Standalone shorthand only: never rewrite the prefix inside canonical «اینستاگرام».
        s = s.replaceAll("(?<![\\p{L}\\p{N}])اینستا(?![\\p{L}\\p{N}])", "اینستاگرام");

        // Colloquial object suffixes commonly heard in Persian speech.
        s = s.replace("واتساپو", "واتساپ").replace("تلگرامو", "تلگرام")
                .replace("اینستاگرامو", "اینستاگرام").replace("اینستارو", "اینستاگرام")
                .replace("یوتیوبو", "یوتیوب").replace("کرومو", "کروم")
                .replace("گالریو", "گالری").replace("دوربینو", "دوربین")
                .replace("پیامامو", "پیام ها").replace("پیامام", "پیام ها")
                .replace("پیام هامو", "پیام ها").replace("پیام‌هامو", "پیام ها")
                .replace("عکسامو", "عکس ها").replace("عکسام", "عکس ها")
                .replace("فایلامو", "فایل ها").replace("فایلام", "فایل ها")
                .replace("چراغو", "چراغ قوه").replace("فلشو", "فلش")
                .replace("صداتو", "صدا").replace("ولومو", "ولوم");

        // Natural ways of asking to open an app or screen.
        s = s.replace("چراغ قوه روشن کن", "چراغ قوه رو روشن کن")
                .replace("چراغ قوه خاموش کن", "چراغ قوه رو خاموش کن")
                .replace("فلش روشن کن", "فلش رو روشن کن")
                .replace("فلش خاموش کن", "فلش رو خاموش کن")
                .replace("صدا زیاد کن", "صدا رو زیاد کن")
                .replace("صدا کم کن", "صدا رو کم کن")
                .replace("صدا قطع کن", "صدا رو قطع کن")
                .replace("بیاری بالا", "باز کن").replace("بیاره بالا", "باز کن")
                .replace("بیارمش بالا", "باز کن").replace("بازش کن", "باز کن");
        s = s.replace("بیارش بالا", "باز کن").replace("بیار بالا", "باز کن")
                .replace("بیار بالا", "باز کن").replace("بازش کن", "باز کن")
                .replace("بازش", "باز کن").replace("برو تو", "باز کن")
                .replace("برو داخل", "باز کن").replace("برو به", "باز کن")
                .replace("وارد شو به", "باز کن").replace("بزن روش", "باز کن")
                .replace("برو توی", "باز کن").replace("بیا تو", "باز کن");

        // Frequent conversational forms and ASR confusions.
        s = s.replace("روشنش کن", "روشن کن").replace("خاموشش کن", "خاموش کن")
                .replace("زیادتر کن", "زیاد کن").replace("کمترش کن", "کم کن")
                .replace("کمتر کن", "کم کن").replace("بیشتر کن", "زیاد کن")
                .replace("لطفا", " ").replace("خواهشا", " ")
                .replace("میشه", " ").replace("میتونی", " ")
                .replace("میشه لطفا", " ");

        // Normalize common spoken spellings without changing meaning.
        // Convert only the standalone object particle «را»; global substring replacement
        // corrupts ordinary words such as «چراغ», «برای», and «قرار».
        s = s.replaceAll("(?<![\\p{L}\\p{N}])را(?![\\p{L}\\p{N}])", "رو")
                .replace("میخوام", "می خواهم").replace("میخای", "می خواهی")
                .replace("می خوام", "می خواهم").replace("می خوای", "می خواهی")
                .replace("نمیخوام", "نمی خواهم").replace("نمیشه", "نمی شود")
                .replace("چجوری", "چطوری").replace("چیه", "چی است")
                .replace("کجاس", "کجاست").replace("چنده", "چند است");

        s = s.replaceAll("[؟?!،؛,.]+", " ")
                .replaceAll("[^\\p{L}\\p{N}: +*/().-]", " ")
                .replaceAll("\\s+", " ").trim();
        return s;
    }
}
