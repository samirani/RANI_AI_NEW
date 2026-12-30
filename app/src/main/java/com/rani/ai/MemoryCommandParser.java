package com.rani.ai;

/** Parses only explicit user requests to save, list, or delete local memories. */
public final class MemoryCommandParser {
    public enum Action { NONE, REMEMBER, FORGET_ONE, FORGET_ALL, LIST, IMPORT }
    public static final class Parsed {
        public final Action action;
        public final String value;
        Parsed(Action action, String value) { this.action = action; this.value = value; }
    }
    private MemoryCommandParser() {}

    public static Parsed parse(String raw) {
        if (raw != null) {
            String original = raw.trim();
            String importPrefix = "وارد کردن حافظه";
            if (original.startsWith(importPrefix)) {
                String payload = original.substring(importPrefix.length()).replaceFirst("^[\\s:：]+", "");
                return new Parsed(Action.IMPORT, payload);
            }
        }
        String s = VoiceTurnRules.stripTrailingOk(PersianLanguage.normalize(raw)).trim();
        if (s.isEmpty()) return new Parsed(Action.NONE, "");
        String rememberSuffix = " به یاد داشته باش";
        if (s.endsWith(rememberSuffix)) {
            String value = s.substring(0, s.length() - rememberSuffix.length()).trim();
            if (!value.isEmpty()) return new Parsed(Action.REMEMBER, value);
        }
        if (s.startsWith("به یاد داشته باش ")) {
            String value = s.substring("به یاد داشته باش ".length()).trim();
            if (!value.isEmpty()) return new Parsed(Action.REMEMBER, value);
        }
        if (s.equals("حافظه رانی رو پاک کن") || s.equals("همه چیز رو از حافظه پاک کن")
                || s.equals("همه چیز را از حافظه پاک کن")) return new Parsed(Action.FORGET_ALL, "");
        if (s.equals("چی یادت هست") || s.equals("چی از من یادت هست")
                || s.equals("حافظه ات چیه") || s.equals("حافظه رانی رو نشون بده"))
            return new Parsed(Action.LIST, "");
        String[] rememberPrefixes = {"یادت باشه ", "این رو به خاطر بسپار ", "به خاطر بسپار "};
        for (String prefix : rememberPrefixes) {
            if (s.startsWith(prefix)) return new Parsed(Action.REMEMBER, s.substring(prefix.length()).trim());
        }
        if (s.startsWith("فراموش کن ")) return new Parsed(Action.FORGET_ONE, s.substring("فراموش کن ".length()).trim());
        return new Parsed(Action.NONE, "");
    }
}
