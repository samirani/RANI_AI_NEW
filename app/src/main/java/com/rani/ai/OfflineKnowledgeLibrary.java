package com.rani.ai;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local, searchable, source-aware knowledge library.
 *
 * The database is created on-device from a small bundled seed set. Future
 * licensed knowledge packs can be imported independently without changing
 * the orchestrator or loading the entire corpus into RAM.
 */
public final class OfflineKnowledgeLibrary extends SQLiteOpenHelper {
    private static final String DB_NAME = "rani_knowledge.db";
    private static final int DB_VERSION = 1;
    private static final int MAX_QUERY_TERMS = 12;
    private static volatile OfflineKnowledgeLibrary instance;

    private static final class Hit {
        final String collection, title, body, source, license, version;
        final int score;
        Hit(String c, String t, String b, String s, String l, String v, int score) {
            collection=c; title=t; body=b; source=s; license=l; version=v; this.score=score;
        }
    }

    private OfflineKnowledgeLibrary(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
        setWriteAheadLoggingEnabled(true);
    }

    private static OfflineKnowledgeLibrary get(Context context) {
        if (instance == null) {
            synchronized (OfflineKnowledgeLibrary.class) {
                if (instance == null) instance = new OfflineKnowledgeLibrary(context);
            }
        }
        return instance;
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE knowledge_docs (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "collection_id TEXT NOT NULL," +
                "title TEXT NOT NULL," +
                "body TEXT NOT NULL," +
                "keywords TEXT NOT NULL," +
                "source_name TEXT NOT NULL," +
                "source_license TEXT NOT NULL," +
                "source_version TEXT NOT NULL," +
                "updated_at TEXT NOT NULL," +
                "content_hash TEXT NOT NULL)");
        db.execSQL("CREATE VIRTUAL TABLE knowledge_fts USING fts4(title, body, keywords, tokenize=unicode61)");
        seed(db);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Knowledge schema migrations must preserve user-imported packs.
        // Add explicit versioned migrations here; never drop the corpus.
    }

    private static void seed(SQLiteDatabase db) {
        if (rowCount(db) > 0) return;
        db.beginTransaction();
        try {
            add(db, "science.physics", "سرعت نور", "سرعت نور در خلأ دقیقاً ۲۹۹٬۷۹۲٬۴۵۸ متر بر ثانیه است. در محیط‌هایی مانند آب و شیشه سرعت نور کمتر می‌شود.", "نور سرعت فیزیک خلأ", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "science.physics", "قانون بقای انرژی", "در یک سامانه بسته، انرژی نه ایجاد می‌شود و نه از بین می‌رود؛ انرژی می‌تواند از شکلی به شکل دیگر تبدیل شود. برای تحلیل هر مسئله باید مرز سامانه و تبادل انرژی با محیط مشخص باشد.", "انرژی فیزیک قانون بقا", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "science.chemistry", "ساختار اتم", "اتم از هسته‌ای شامل پروتون و نوترون و الکترون‌هایی پیرامون هسته تشکیل شده است. تعداد پروتون‌ها عدد اتمی و هویت عنصر را تعیین می‌کند.", "اتم پروتون نوترون الکترون شیمی", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "science.biology", "فتوسنتز", "در فتوسنتز، گیاهان و برخی جانداران با استفاده از انرژی نور، از آب و دی‌اکسیدکربن مواد آلی می‌سازند. اکسیژن در فتوسنتز اکسیژنی آزاد می‌شود.", "گیاه نور دی اکسید کربن زیست شناسی", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "math.basics", "محاسبه درصد", "برای به‌دست‌آوردن درصدی از یک مقدار، مقدار را در عدد درصد ضرب و بر ۱۰۰ تقسیم کنید. مثال: ۲۰ درصدِ ۱۵۰ برابر ۳۰ است.", "ریاضی درصد محاسبه", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "math.basics", "میانگین حسابی", "میانگین حسابی برابر مجموع داده‌ها تقسیم بر تعداد داده‌هاست. پیش از محاسبه، مطمئن شوید همه داده‌ها واحد و معنای قابل مقایسه دارند.", "ریاضی میانگین متوسط", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "technology.android", "حافظه RAM و فضای ذخیره‌سازی", "RAM حافظه کاری موقت برنامه‌های در حال اجراست و با خاموش شدن دستگاه محتوای معمول آن از بین می‌رود. فضای ذخیره‌سازی برای نگهداری پایدار برنامه‌ها و فایل‌هاست. زیاد بودن فضای ذخیره‌سازی به معنی RAM بیشتر نیست.", "گوشی اندروید رم حافظه داخلی ذخیره سازی", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "technology.security", "رمزنگاری و گذرواژه", "رمزنگاری با استفاده از الگوریتم و کلید، داده را به شکلی تبدیل می‌کند که بدون کلید مناسب قابل بازیابی نباشد. گذرواژه طولانی و یکتا همراه با احراز هویت دومرحله‌ای خطر دسترسی غیرمجاز را کاهش می‌دهد.", "امنیت رمز عبور رمزنگاری احراز هویت", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "geography.world", "قاره‌های زمین", "در تقسیم‌بندی رایج هفت‌قاره‌ای، قاره‌ها آسیا، آفریقا، اروپا، آمریکای شمالی، آمریکای جنوبی، اقیانوسیه و جنوبگان هستند. برخی نظام‌های آموزشی تقسیم‌بندی متفاوتی دارند.", "جغرافیا قاره آسیا اروپا آفریقا", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "geography.world", "اقلیم و هواشناسی", "هواشناسی وضعیت کوتاه‌مدت جو مانند دمای امروز و بارش فردا را بررسی می‌کند. اقلیم الگوی آماری بلندمدت شرایط جوی یک منطقه در چند دهه است.", "آب و هوا اقلیم هواشناسی جغرافیا", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "everyday.cooking", "ایمنی نگهداری غذا", "غذای پخته را برای مدت طولانی در دمای اتاق رها نکنید. برای نگهداری، آن را در ظرف مناسب و یخچال سرد قرار دهید و هنگام گرم‌کردن، تمام بخش‌های غذا را به دمای ایمن برسانید. زمان و دمای دقیق به نوع غذا و راهنمای معتبر ایمنی غذا بستگی دارد.", "آشپزی غذا یخچال نگهداری ایمنی", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "health.general", "محدودیت اطلاعات سلامت", "اطلاعات عمومی سلامت جای معاینه، تشخیص یا درمان فردی را نمی‌گیرد. شدت علائم، سن، سابقه پزشکی و داروها می‌توانند تصمیم مناسب را تغییر دهند. در علائم شدید یا ناگهانی باید از خدمات فوریت پزشکی کمک گرفت.", "پزشکی سلامت علائم تشخیص درمان فوریت", "RANI safety note", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "automotive.basics", "وظیفه روغن موتور", "روغن موتور میان قطعات متحرک لایه روان‌کار ایجاد می‌کند، به کاهش سایش کمک می‌کند و بخشی از گرما و آلودگی را جابه‌جا می‌کند. گرانروی و زمان تعویض باید مطابق مشخصات سازنده خودرو انتخاب شود.", "خودرو موتور روغن روانکاری سرویس", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "automotive.basics", "ایمنی سامانه خنک‌کاری", "سامانه خنک‌کاری دمای موتور را در محدوده کاری طراحی‌شده نگه می‌دارد. بازکردن درِ رادیاتور یا مخزن تحت فشار در حالت داغ می‌تواند باعث پاشش مایع و سوختگی شدید شود؛ پیش از بررسی باید موتور کاملاً خنک شود.", "خودرو رادیاتور جوش آوردن ضدیخ ایمنی", "RANI curated seed", "RANI original summary; redistribution license review pending", "seed-1");
            add(db, "history.method", "ارزیابی ادعاهای تاریخی", "برای بررسی یک ادعای تاریخی، تاریخ و مکان، نویسنده یا نهاد منتشرکننده، نوع منبع، فاصله زمانی منبع از رویداد و تأیید مستقل را بررسی کنید. روایت‌های متعارض باید جداگانه معرفی شوند.", "تاریخ منبع پژوهش سند روایت", "RANI research guide", "RANI original summary; redistribution license review pending", "seed-1");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static long rowCount(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM knowledge_docs", null)) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        } catch (Exception ignored) { return 0; }
    }

    private static void add(SQLiteDatabase db, String collection, String title, String body,
                             String keywords, String source, String license, String version) {
        String normalized = normalize(title + " " + body + " " + keywords);
        String hash = sha256(normalized);
        ContentValues v = new ContentValues();
        v.put("collection_id", collection); v.put("title", title); v.put("body", body);
        v.put("keywords", keywords); v.put("source_name", source); v.put("source_license", license);
        v.put("source_version", version); v.put("updated_at", "2026-12-28"); v.put("content_hash", hash);
        long id = db.insertOrThrow("knowledge_docs", null, v);
        ContentValues f = new ContentValues();
        f.put("docid", id); f.put("title", normalize(title)); f.put("body", normalize(body));
        f.put("keywords", normalize(keywords));
        db.insertOrThrow("knowledge_fts", null, f);
    }

    /** Returns compact retrieved evidence for the local language model. */
    public static String retrieveContext(Context context, String question, int limit) {
        if (context == null || question == null || question.trim().isEmpty()) return "";
        List<String> terms = terms(question);
        if (terms.isEmpty()) return "";
        if (terms.size() > MAX_QUERY_TERMS) terms = terms.subList(0, MAX_QUERY_TERMS);
        String normalizedQuestion = normalize(question);
        List<String> searchTerms = expandSearchTerms(terms);
        StringBuilder match = new StringBuilder();
        for (String term : searchTerms) {
            if (match.length() > 0) match.append(" OR ");
            match.append('"').append(term.replace("\\"", "")).append('"');
        }
        List<Hit> hits = new ArrayList<>();
        SQLiteDatabase db = null;
        try {
            db = get(context).getReadableDatabase();
            String sql = "SELECT d.collection_id,d.title,d.body,d.keywords,d.source_name,d.source_license,d.source_version " +
                    "FROM knowledge_fts JOIN knowledge_docs d ON d.id=knowledge_fts.docid " +
                    "WHERE knowledge_fts MATCH ? LIMIT 40";
            try (Cursor c = db.rawQuery(sql, new String[]{match.toString()})) {
                while (c.moveToNext()) {
                    String title=c.getString(1), body=c.getString(2), keywords=c.getString(3);
                    String titleText=normalize(title);
                    String bodyText=normalize(body);
                    String keywordText=normalize(keywords);
                    String searchable=titleText+" "+bodyText+" "+keywordText;
                    int score=0;
                    int matched=0;
                    for(String term:terms) {
                        boolean found=searchable.contains(term);
                        if(found) matched++;
                        if(titleText.contains(term)) score+=8;
                        if(keywordText.contains(term)) score+=6;
                        if(bodyText.contains(term)) score+=2;
                    }
                    if(!normalizedQuestion.isEmpty() && titleText.contains(normalizedQuestion)) score+=24;
                    else if(!normalizedQuestion.isEmpty() && bodyText.contains(normalizedQuestion)) score+=10;
                    if(!terms.isEmpty()) score+=(matched*6)/terms.size();
                    for(String expanded:searchTerms) {
                        if(terms.contains(expanded)) continue;
                        if(titleText.contains(expanded)) score+=3;
                        else if(keywordText.contains(expanded)) score+=2;
                        else if(bodyText.contains(expanded)) score++;
                    }
                    hits.add(new Hit(c.getString(0),title,body,c.getString(4),c.getString(5),c.getString(6),score));
                }
            }
        } catch (Exception ignored) {
            return "";
        }
        Collections.sort(hits, new Comparator<Hit>() {
            @Override public int compare(Hit a, Hit b) { return Integer.compare(b.score, a.score); }
        });
        StringBuilder out = new StringBuilder();
        int max=Math.max(1, Math.min(limit, 6));
        for(int i=0;i<hits.size() && i<max;i++) {
            Hit h=hits.get(i);
            if(h.score<=0) continue;
            out.append("دانش محلی [").append(h.collection).append("] — ").append(h.title)
                    .append(": ").append(h.body)
                    .append(" (منبع: ").append(h.source).append("؛ مجوز/وضعیت: ")
                    .append(h.license).append("؛ نسخه: ").append(h.version).append(")\n");
        }
        return out.toString().trim();
    }

    /**
     * Conservative extractive fallback for cases where the local LLM is not ready.
     * It only returns a directly retrieved, source-labelled entry; it does not
     * invent a synthesized answer.
     */
    public static String answerFromLibrary(Context context, String question) {
        String evidence = retrieveContext(context, question, 1);
        if (evidence.isEmpty()) return null;
        int titleStart = evidence.indexOf(" — ");
        int titleEnd = titleStart < 0 ? -1 : evidence.indexOf(": ", titleStart + 3);
        int sourceStart = titleEnd < 0 ? -1 : evidence.indexOf(" (منبع:", titleEnd + 2);
        if (titleStart < 0 || titleEnd < 0 || sourceStart < 0) return null;
        String title = evidence.substring(titleStart + 3, titleEnd).trim();
        String body = evidence.substring(titleEnd + 2, sourceStart).trim();
        String source = evidence.substring(sourceStart + 1).trim();
        if (title.isEmpty() || body.isEmpty()) return null;
        return "از کتابخانه دانش آفلاین: " + title + " — " + body + " (" + source + ")";
    }

    private static List<String> terms(String text) {
        Set<String> result = new LinkedHashSet<>();
        Matcher m = Pattern.compile("[\\p{L}\\p{N}]{2,}").matcher(normalize(text));
        while(m.find()) result.add(m.group());
        return new ArrayList<>(result);
    }

    /**
     * Expands common Persian wording variants locally. Original query terms
     * remain the strongest ranking signals; expansion is only a recall aid.
     */
    private static List<String> expandSearchTerms(List<String> original) {
        Set<String> expanded = new LinkedHashSet<>(original);
        for (String term : original) {
            for (String alias : aliasesFor(term)) {
                if (expanded.size() >= 24) break;
                if (alias != null && alias.length() >= 2) expanded.add(normalize(alias));
            }
        }
        return new ArrayList<>(expanded);
    }

    private static String[] aliasesFor(String term) {
        switch (term) {
            case "گوشی": case "موبایل": return new String[]{"تلفن", "همراه"};
            case "تلفن": case "همراه": return new String[]{"گوشی", "موبایل"};
            case "رم": return new String[]{"ram", "حافظه"};
            case "حافظه": return new String[]{"رم", "ذخیره سازی"};
            case "ماشین": case "اتومبیل": return new String[]{"خودرو"};
            case "خودرو": return new String[]{"ماشین", "اتومبیل"};
            case "درصد": case "درصدی": return new String[]{"نسبت"};
            case "پول": return new String[]{"هزینه", "قیمت", "مبلغ"};
            case "قیمت": return new String[]{"هزینه", "مبلغ"};
            case "هوا": return new String[]{"هواشناسی", "اقلیم"};
            case "نور": return new String[]{"روشنایی"};
            case "روشنایی": return new String[]{"نور"};
            case "امنیت": return new String[]{"ایمنی", "حفاظت"};
            case "ایمنی": return new String[]{"امنیت", "حفاظت"};
            case "پسورد": return new String[]{"گذرواژه", "رمز"};
            case "گذرواژه": return new String[]{"پسورد", "رمز عبور"};
            case "رمز": return new String[]{"گذرواژه", "پسورد"};
            case "میانگین": return new String[]{"متوسط"};
            case "متوسط": return new String[]{"میانگین"};
            case "گیاه": return new String[]{"فتوسنتز", "گیاهان"};
            case "اتم": return new String[]{"پروتون", "نوترون", "الکترون"};
            case "باتری": return new String[]{"شارژ"};
            case "شارژ": return new String[]{"باتری"};
            case "موتور": return new String[]{"پیشرانه"};
            case "روغن": return new String[]{"روانکار"};
            default: return new String[0];
        }
    }

    private static String sha256(String value) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            return out.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private static String normalize(String value) {
        String s=Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKC)
                .replace('ي','ی').replace('ك','ک').replace('ۀ','ه').replace('ة','ه');
        s=s.replaceAll("[\\u064B-\\u065F\\u0670]", "").toLowerCase(Locale.ROOT);
        return s.replaceAll("[\\u200c\\s]+", " ").trim();
    }
}
