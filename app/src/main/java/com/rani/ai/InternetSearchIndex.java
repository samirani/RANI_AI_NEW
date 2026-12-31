package com.rani.ai;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;

/**
 * Small on-device index for public pages RANI has already fetched safely.
 * It is a fast local cache/index, not a claim of a complete copy of the public web.
 */
public final class InternetSearchIndex extends SQLiteOpenHelper {
    private static final String DB_NAME = "rani_internet_index.db";
    private static final int DB_VERSION = 1;
    private static final int MAX_DOCUMENTS = 1200;
    private static final int MAX_BODY_CHARS = 6000;

    public InternetSearchIndex(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    public static String search(Context context, String query) {
        InternetSearchIndex store = new InternetSearchIndex(context);
        try { return store.search(query); } finally { store.close(); }
    }

    public static void indexPage(Context context, String pageText) {
        InternetSearchIndex store = new InternetSearchIndex(context);
        try { store.indexPage(pageText); } finally { store.close(); }
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE pages (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL UNIQUE, title TEXT NOT NULL, body TEXT NOT NULL, normalized TEXT NOT NULL, digest TEXT NOT NULL, fetched_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX pages_fetched_at_idx ON pages(fetched_at)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Preserve existing indexed content; future schema changes must be additive.
    }

    /** Stores one already-validated public page. Never accepts or fetches a URL here. */
    public void indexPage(String pageText) {
        if (pageText == null || pageText.trim().length() < 180) return;
        String[] lines = pageText.split("\\n", 4);
        if (lines.length < 3 || !lines[1].startsWith("نشانی: ")) return;
        String title = lines[0].replaceFirst("^صفحه:\\s*", "").trim();
        String url = lines[1].substring("نشانی: ".length()).trim();
        if (!SafePageReader.isSyntacticallySafeUrl(url)) return;
        String body = lines[2].trim();
        if (body.length() > MAX_BODY_CHARS) body = body.substring(0, MAX_BODY_CHARS);
        String normalized = normalize(title + " " + body);
        if (normalized.length() < 100) return;
        String digest = digest(url + "\\n" + normalized);
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("url", url);
        values.put("title", title);
        values.put("body", body);
        values.put("normalized", normalized);
        values.put("digest", digest);
        values.put("fetched_at", System.currentTimeMillis());
        db.insertWithOnConflict("pages", null, values, SQLiteDatabase.CONFLICT_REPLACE);
        db.execSQL("DELETE FROM pages WHERE id NOT IN (SELECT id FROM pages ORDER BY fetched_at DESC LIMIT " + MAX_DOCUMENTS + ")");
    }

    /** Returns compact local evidence only when at least two meaningful query terms match. */
    public String search(String query) {
        LinkedHashSet<String> terms = terms(query);
        if (terms.size() < 2) return null;
        StringBuilder where = new StringBuilder();
        ArrayList<String> args = new ArrayList<>();
        for (String term : terms) {
            if (where.length() > 0) where.append(" AND ");
            where.append("normalized LIKE ?");
            args.add("%" + term + "%");
        }
        Cursor cursor = null;
        try {
            cursor = getReadableDatabase().query("pages",
                    new String[]{"title", "url", "body", "fetched_at"},
                    where.toString(), args.toArray(new String[0]), null, null,
                    "fetched_at DESC", "5");
            StringBuilder result = new StringBuilder();
            int count = 0;
            while (cursor.moveToNext()) {
                if (count++ > 0) result.append("\\n");
                result.append("نتیجهٔ ذخیره‌شده: ").append(cursor.getString(0)).append("\\n")
                        .append("نشانی: ").append(cursor.getString(1)).append("\\n")
                        .append(cursor.getString(2)).append("\\n");
            }
            return count == 0 ? null : result.toString();
        } catch (Exception ignored) {
            return null;
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    static String normalize(String value) {
        if (value == null) return "";
        return value.toLowerCase(Locale.ROOT)
                .replace('ي', 'ی').replace('ك', 'ک')
                .replaceAll("[\\u064B-\\u065F\\u0670]", "")
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .replaceAll("\\s+", " ").trim();
    }

    private static LinkedHashSet<String> terms(String query) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String term : normalize(query).split(" ")) {
            if (term.length() >= 3 && !term.matches("\\d+")) out.add(term);
            if (out.size() == 6) break;
        }
        return out;
    }

    private static String digest(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes("UTF-8"));
            StringBuilder out = new StringBuilder();
            for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            return out.toString();
        } catch (Exception ignored) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
