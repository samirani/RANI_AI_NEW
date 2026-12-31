package com.rani.ai;

import android.content.Context;
import android.os.BatteryManager;
import android.content.Intent;
import android.content.IntentFilter;
import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Router for deterministic local answers, safe phone actions, and the on-device LiteRT language model.
 */
public final class OfflineBrain {
    private OfflineBrain() {}

    public static String respond(Context context, String raw) {
        String command = VoiceTurnRules.stripTrailingOk(normalize(raw));
        if (command.isEmpty()) return "نمی‌توانم.";
        // Snapshot Android's validated internet state once per turn. Offline routing remains first;
        // this snapshot is consulted only if the turn eventually needs the web fallback.
        boolean internetAvailable = InternetConnectionStatus.isValidatedInternet(context);
        if (has(command, "آنلاین شو", "آنلاین بشو", "جستجوی آنلاین را روشن کن")) {
            context.getSharedPreferences("rani_settings", Context.MODE_PRIVATE).edit().putBoolean("online_search_enabled", true).apply();
            return "حالت جست‌وجوی آنلاین روشن شد؛ اگر نمونه‌های جست‌وجو در دسترس نباشند، پاسخ‌گویی آفلاین ادامه پیدا می‌کند.";
        }
        if (has(command, "آفلاین شو", "آفلاین بشو", "جستجوی آنلاین را خاموش کن")) {
            context.getSharedPreferences("rani_settings", Context.MODE_PRIVATE).edit().putBoolean("online_search_enabled", false).apply();
            return "حالت جست‌وجوی آنلاین خاموش شد؛ از این به بعد درخواست جست‌وجوی تازه‌ای ارسال نمی‌شود.";
        }

        String reminderResponse = ReminderManager.handleCommand(context, raw);
        if (reminderResponse != null) return reminderResponse;

        String memoryResponse = LocalMemoryStore.handleCommand(context, raw);
        if (memoryResponse != null) return memoryResponse;

        String action = CommandExecutor.execute(context, command);
        if (action != null) {
            if (OnlineFallbackPolicy.isExecutionFailure(action)) return onlineFallback(context, command, internetAvailable);
            return action;
        }

        String math = calculate(command);
        if (math != null) return math;

        // Deterministic date questions must be resolved before greeting or model routing.
        if (DateQuestionResolver.isDateQuestion(command)) {
            return DateQuestionResolver.today();
        }

        // Built-in local facts are a deterministic first-line offline knowledge source.
        String knowledge = OfflineKnowledge.answer(command);
        if (knowledge != null) return knowledge;
        if (has(command, "پایتخت ایران", "پایتخت کشور ایران")) return "پایتخت ایران، تهران است.";
        if (has(command, "شیراز کجاست", "درباره شیراز", "شیراز چه شهری")) {
            return "شیراز مرکز استان فارس در جنوب ایران است؛ شهری تاریخی با جاهایی مثل حافظیه، سعدیه، ارگ کریم‌خان و باغ ارم.";
        }

        // Greeting is a standalone conversational intent, never a catch-all substring.
        // This prevents commands that contain a greeting from being swallowed by the greeting response.
        if (DateQuestionResolver.isGreetingQuestion(command)) {
            return choose(command, "سلام به روی ماهت ❤️ من اینجام، بگو ببینم چه کمکی ازم برمیاد؟",
                    "سلام کاکو! رانی آماده‌ست؛ چی کار کنیم؟",
                    "به‌به! سلام. بگو ببینم چه خبر؟");
        }
        if (DateQuestionResolver.isSmallTalkQuestion(command)) {
            return "من خوبم، ممنون که پرسیدی ❤️ تو چطوری؟ کاری هست با هم انجام بدیم؟";
        }
        if (has(command, "ممنون", "مرسی", "دمت گرم", "دستت درد نکنه")) {
            return "قربون محبتت کاکو؛ هر وقت کاری داشتی من هستم.";
        }
        if (has(command, "خداحافظ", "فعلا", "شب خوش", "می رم", "میرم")) {
            return "فعلاً کاکو، مراقب خودت باش. هر وقت صدام کنی برمی‌گردم.";
        }
        if (has(command, "دوستت دارم", "عاشقتم")) {
            return "چه مهربونی تو ❤️ منم خوشحالم که می‌تونم همراهت باشم.";
        }
        if (has(command, "خسته ام", "خستم", "خیلی خسته", "از کار خسته")) {
            return "خسته نباشی کاکو. اگه می‌تونی چند دقیقه بشین، یه کم آب بخور و به چشم‌هات استراحت بده. لازم نیست همه کارها رو یک‌جا انجام بدی.";
        }
        if (has(command, "حوصله ام سر رفته", "حوصلم سر رفته", "بی حوصله ام")) {
            return "بیا یه کاری کنیم حوصله‌ات سر نره! می‌تونیم معما بازی کنیم، لطیفه بگم یا چند دقیقه گپ بزنیم. کدوم رو دوست داری؟";
        }
        if (has(command, "تو کی هستی", "اسمت چیه", "اسم تو چیه", "خودتو معرفی کن")) {
            return "من رانی‌ام؛ دستیار فارسی آفلاین تو. صدات رو با مدل گفتار فارسی تشخیص می‌دم، فرمان‌های پشتیبانی‌شده رو روی گوشی اجرا می‌کنم و با صدای فارسی جواب می‌دم.";
        }
        if (has(command, "چه کارهایی بلدی", "چه کار می کنی", "قابلیت هات", "چه قابلیت هایی داری", "راهنما", "کمک")) {
            return capabilities();
        }
        if (has(command, "باتری", "شارژ گوشی", "چند درصد شارژ")) {
            return battery(context);
        }
        if (DateQuestionResolver.isDateQuestion(command)) return DateQuestionResolver.today();
        if (has(command, "ساعت چنده", "الان ساعت", "ساعت رو بگو")) {
            return "الان ساعت " + new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()) + " است.";
        }
        if (has(command, "لطیفه", "جوک", "یه چیزی بگو بخندم")) {
            return "یه گوشی به شارژر گفت: بدون تو خاموش می‌شم! شارژر گفت: پس این‌قدر به من وابسته نباش، برو پاوربانک پیدا کن! 😄";
        }
        if (has(command, "معما", "چیستان")) {
            return "چیستان: اون چیه که هرچی ازش برداری بزرگ‌تر می‌شه؟ جوابش رو خودت حدس بزن؛ اگه خواستی می‌گم!";
        }
        if (has(command, "جواب معما", "جواب چیستان")) return "جواب: چاله! هرچی ازش خاک برداری بزرگ‌تر می‌شه.";
        if (has(command, "اینترنت داری", "آنلاینی", "به اینترنت وصلی")) {
            return context.getSharedPreferences("rani_settings", Context.MODE_PRIVATE).getBoolean("online_search_enabled", true)
                    ? "هستهٔ هوشمند رانی روی گوشی اجرا می‌شود و فقط برای پرسش‌های نیازمند وب، جست‌وجوی اختیاری SearXNG را امتحان می‌کند."
                    : "حالت جست‌وجوی آنلاین خاموش است؛ رانی در حال حاضر فقط از قابلیت‌ها و دانش محلی استفاده می‌کند.";
        }
        if (has(command, "فارسی", "زبانت")) {
            return "زبان اصلی من فارسیه و تلاش می‌کنم محاوره‌ای و روشن جواب بدم.";
        }

        String userText = command;

        // Search installed open-data packages before asking the local model when enabled.
        // Retrieved records are private evidence only; assess relevance internally and never expose source names, links, or page details.
        boolean offlineKnowledgeEnabled = context.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                .getBoolean("offline_knowledge_enabled", true);
        String structuredOfflineAnswer = null;
        java.util.List<String> retrievalQueries = KnowledgeQueryPlanner.variants(
                userText, recentUserContext(context, userText));
        if (offlineKnowledgeEnabled) {
            for (String retrievalQuery : retrievalQueries) {
                structuredOfflineAnswer = OfflineKnowledgeStore.answer(context, retrievalQuery);
                if (structuredOfflineAnswer != null) return structuredOfflineAnswer;
            }
        }

        // Personal memory is a first-class offline knowledge source. Search it
        // before the language model so a generic answer cannot hide saved facts.
        String rememberedFact = LocalMemoryStore.findRelevant(context, userText);
        if (rememberedFact != null) return "این رو به خاطر سپرده بودم: " + rememberedFact;

        StringBuilder offlineEvidenceBuilder = new StringBuilder();
        if (offlineKnowledgeEnabled) {
            for (String retrievalQuery : retrievalQueries) {
                String evidence = OfflineSourceManager.search(context, retrievalQuery);
                if (evidence == null || evidence.trim().isEmpty()) continue;
                if (offlineEvidenceBuilder.length() > 0) offlineEvidenceBuilder.append('\n');
                offlineEvidenceBuilder.append(evidence);
                if (offlineEvidenceBuilder.length() >= 9000) break;
            }
        }
        String offlineEvidence = offlineEvidenceBuilder.length() == 0
                ? null : offlineEvidenceBuilder.toString().substring(0, Math.min(9000, offlineEvidenceBuilder.length()));

        // Strict knowledge-first routing: the local model may answer only when
        // installed offline sources actually supplied evidence. Without evidence,
        // continue to online search instead of allowing a generic model guess/greeting.
        if (hasOfflineEvidence(offlineEvidence)) {
            String localDecision = LocalLanguageEngine.respond(context, userText, offlineEvidence);
            String localAnswer = handleAiDecision(context, localDecision);
            if (DateQuestionResolver.isGenericGreeting(localAnswer)
                    && !DateQuestionResolver.isGreetingQuestion(command)) {
                localAnswer = null;
            }
            if (localAnswer != null) return localAnswer;
        }

        // Offline sources had no usable answer (or could not be summarized): try the web.
        return onlineFallback(context, userText, internetAvailable);
    }

    /**
     * Supplies only recent user utterances for resolving short references such as
     * "اون دما چنده؟". Assistant text is deliberately excluded to avoid self-reinforcement.
     */
    private static String recentUserContext(Context context, String currentUserText) {
        JSONArray history = ChatMessageStore.load(context);
        StringBuilder recent = new StringBuilder();
        int added = 0;
        for (int i = history.length() - 1; i >= 0 && added < 3; i--) {
            JSONObject item = history.optJSONObject(i);
            if (item == null || !"user".equals(item.optString("role", ""))) continue;
            String text = item.optString("text", "").trim();
            if (text.isEmpty() || text.equals(currentUserText)) continue;
            if (recent.length() > 0) recent.insert(0, " ");
            recent.insert(0, text.length() > 180 ? text.substring(0, 180) : text);
            added++;
        }
        return recent.toString();
    }

    static boolean hasOfflineEvidence(String evidence) {
        return evidence != null && !evidence.trim().isEmpty();
    }

    /** Kept as a pure routing guard for regression coverage. */
    static boolean shouldReturnLocalAnswer(boolean freshWebRequest, String localAnswer) {
        return localAnswer != null && !freshWebRequest;
    }

    static boolean requiresFreshWeb(String command) {
        String q = IntentNormalizer.normalize(command == null ? "" : command);
        if (has(q, "آخرین اخبار", "اخبار امروز", "خبرهای امروز", "جدیدترین اخبار",
                "مهم‌ترین خبرهای امروز", "مهمترین خبرهای امروز", "مهم‌ترین خبر امروز",
                "خبر مهم امروز", "اخبار مهم امروز", "خبرهای تازه امروز", "آخرین خبرهای امروز",
                "آخرین وضعیت", "قیمت امروز", "نرخ امروز", "امروز چند", "امروز چه خبر",
                "latest news", "today's news", "current news", "latest price", "current price")) return true;

        // Natural Persian price phrasing: "امروز قیمت بیت‌کوین چند دلار است؟"
        boolean current = has(q, "امروز", "الان", "در حال حاضر", "فعلی", "جدید", "جدیدترین",
                "آخرین", "لحظه ای", "لحظه‌ای", "به روز", "به‌روز", "live", "latest", "current", "today", "now");
        boolean price = has(q, "قیمت", "نرخ", "چند دلار", "چند تومان", "price", "rate", "worth");
        boolean asset = has(q, "بیت کوین", "بیتکوین", "bitcoin", "btc", "دلار", "طلا", "سکه", "اتریوم", "ethereum");
        return current && price && asset;
    }

    private static String onlineFallback(Context context, String userText, boolean internetAvailable) {
        boolean onlineEnabled = context.getSharedPreferences("rani_settings", Context.MODE_PRIVATE)
                .getBoolean("online_search_enabled", true);
        if (!onlineEnabled || !internetAvailable) return OnlineFallbackPolicy.unavailableMessage();
        boolean safeForWeb = SearxngSearchClient.isSafeQuery(userText);
        if (!safeForWeb) return "برای حفظ حریم خصوصی، این درخواست به موتور جست‌وجوی آنلاین ارسال نشد.";
        if (!OnlineFallbackPolicy.shouldSearch(onlineEnabled, safeForWeb, false)) {
            return OnlineFallbackPolicy.unavailableMessage();
        }
        // The shared flow makes the real search -> safe evidence -> local model path
        // independently testable. Raw snippets and URLs are never returned to the UI.
        return OnlineSearchFlow.resolve(
                userText,
                query -> RaniSearchEngine.search(context, query),
                evidence -> SafePageReader.enrich(context, evidence),
                (query, evidence) -> {
                    String decision = LocalLanguageEngine.respond(context, query, evidence);
                    String answer = handleAiDecision(context, decision);
                    if (DateQuestionResolver.isGenericGreeting(answer)
                            && !DateQuestionResolver.isGreetingQuestion(query)) {
                        return null;
                    }
                    String concise = OnlineAnswerFormatter.concise(answer);
                    return concise.isEmpty() ? null : concise;
                });
    }

    private static String sourceReferences(String evidence) {
        if (evidence == null || evidence.isEmpty()) return "";
        Matcher matcher = Pattern.compile("(?im)^\\s*(?:منبع|نشانی):\\s*(https://[^\\s]+)").matcher(evidence);
        java.util.LinkedHashSet<String> urls = new java.util.LinkedHashSet<>();
        while (matcher.find() && urls.size() < 3) urls.add(matcher.group(1).replaceAll("[),.؛]+$", ""));
        return android.text.TextUtils.join(" | ", urls);
    }

    private static String handleAiDecision(Context context, String output) {
        try {
            String clean = output.replace("```json", "").replace("```", "").trim();
            int start = clean.indexOf('{');
            int end = clean.lastIndexOf('}');
            if (start >= 0 && end > start) clean = clean.substring(start, end + 1);
            JSONObject decision = new JSONObject(clean);
            String kind = decision.optString("kind", "");
            String value = decision.optString("value", "").trim();
            if (value.isEmpty()) return null;
            if ("command".equals(kind)) {
                String reminder = ReminderManager.handleCommand(context, value);
                if (reminder != null) return reminder;
                String memory = LocalMemoryStore.handleCommand(context, value);
                if (memory != null) return memory;
                String result = CommandExecutor.execute(context, value);
                if (result == null || OnlineFallbackPolicy.isExecutionFailure(result)) return null;
                return result;
            }
            if ("unsupported".equals(kind)) return null;
            if ("clarify".equals(kind)) return value;
            if ("reply".equals(kind)) return value;
        } catch (Exception ignored) { }
        return null;
    }

    public static String capabilities() {
        return "قابلیت‌های فعلی رانی و فرمان‌های قابل استفاده:\\n"
                + "• باز کردن برنامه‌ها و تنظیمات وای‌فای، بلوتوث، صدا، نمایشگر، باتری و مکان\\n"
                + "• نمایش خلاصه اعلان‌های اخیر پس از فعال‌سازی دسترسی اعلان‌ها\\n"
                + "• کنترل صفحه: بازگشت، خانه، پنل اعلان، تنظیمات سریع، کلیک روی متن، اسکرول، سوایپ و تایپ در فیلد فعال\\n"
                + "• کنترل چراغ‌قوه و صدای رسانه، تنظیم تایمر و زنگ ساعت\\n"
                + "• یادآوری‌های محلی زمان‌دار، نمایش و پاک‌کردن یادآوری‌ها\\n"
                + "• حافظهٔ شخصی اختیاری و رمزنگاری‌شده؛ فقط با فرمان صریح «یادت باشه»\\n"
                + "• تماس صوتی با مخاطب یا شماره پس از تأیید گفتاری و اجازه تماس؛ در صورت ندادن مجوز، گزینه شماره‌گیر دستی در دسترس است\\n"
                + "• بازکردن صفحه پیامک با شماره یا مخاطب؛ ارسال نهایی با تأیید خودت\\n"
                + "• جست‌وجوی شماره مخاطب با مجوز مخاطبین\\n"
                + "• بازکردن مسیر در نقشه، فرم رویداد تقویم و انتخاب‌گر فایل\\n"
                + "• بازکردن تنظیمات دسترس‌پذیری، اعلان‌ها و مجوزهای خود رانی\\n"
                + "• ساعت، تاریخ، باتری و محاسبات\\n"
                + "• فرمان صوتی پس از گفتن «سلام رانی»\\n"
                + "برخی دسترسی‌ها باید در تنظیمات اندروید فعال شوند و همه عملیات سیستمی توسط اندروید محدود می‌شوند.";
    }

    private static String battery(Context context) {
        try {
            BatteryManager manager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
            int level = manager != null ? manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) : -1;
            if (level < 0 || level > 100) {
                Intent status = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (status != null) {
                    int current = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                    if (current >= 0 && scale > 0) level = Math.round(current * 100f / scale);
                }
            }
            return level >= 0 ? "شارژ باتری گوشی " + level + " درصده." : "الان نتونستم درصد باتری رو بخونم.";
        } catch (Exception e) {
            return "الان نتونستم وضعیت باتری رو بخونم.";
        }
    }

    private static String calculate(String text) {
        String expression = text
                .replace("حاصل", "").replace("حساب کن", "").replace("محاسبه کن", "")
                .replace("بعلاوه", "+").replace("به علاوه", "+").replace("به‌علاوه", "+")
                .replace("منهای", "-").replace("منها", "-")
                .replace("ضربدر", "*").replace("ضرب در", "*").replace("ضرب", "*")
                .replace("تقسیم بر", "/").replace("تقسیم", "/")
                .replace("×", "*").replace("÷", "/").replace("٫", ".").replace("،", ".");
        expression = toEnglishDigits(expression).replaceAll("[^0-9+*/().\\- ]", " ").trim();
        if (!expression.matches(".*\\d.*") || !expression.matches(".*[+*/\\-].*")) return null;
        try {
            double value = new MathParser(expression).parse();
            if (Double.isNaN(value) || Double.isInfinite(value) || Math.abs(value) > 1.0e15) return "نتیجه این محاسبه قابل نمایش نیست.";
            String result = Math.abs(value - Math.rint(value)) < 0.0000001
                    ? String.format(Locale.US, "%.0f", value)
                    : String.format(Locale.US, "%.4f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
            return "نتیجه می‌شه " + result + ".";
        } catch (Exception e) {
            return null;
        }
    }

    private static final class MathParser {
        private final String input;
        private int pos;
        MathParser(String input) { this.input = input; }
        double parse() {
            double value = expression();
            skip();
            if (pos != input.length()) throw new IllegalArgumentException();
            return value;
        }
        private double expression() {
            double value = term();
            while (true) {
                skip();
                if (eat('+')) value += term();
                else if (eat('-')) value -= term();
                else return value;
            }
        }
        private double term() {
            double value = factor();
            while (true) {
                skip();
                if (eat('*')) value *= factor();
                else if (eat('/')) {
                    double divisor = factor();
                    if (divisor == 0) throw new ArithmeticException();
                    value /= divisor;
                } else return value;
            }
        }
        private double factor() {
            skip();
            if (eat('+')) return factor();
            if (eat('-')) return -factor();
            if (eat('(')) {
                double value = expression();
                if (!eat(')')) throw new IllegalArgumentException();
                return value;
            }
            int start = pos;
            while (pos < input.length() && (Character.isDigit(input.charAt(pos)) || input.charAt(pos) == '.')) pos++;
            if (start == pos) throw new IllegalArgumentException();
            return Double.parseDouble(input.substring(start, pos));
        }
        private void skip() { while (pos < input.length() && input.charAt(pos) == ' ') pos++; }
        private boolean eat(char c) { if (pos < input.length() && input.charAt(pos) == c) { pos++; return true; } return false; }
    }

    private static String choose(String source, String a, String b, String c) {
        int n = Math.abs(source.hashCode() % 3);
        return n == 0 ? a : n == 1 ? b : c;
    }
    private static boolean has(String s, String... terms) {
        for (String term : terms) if (s.contains(normalize(term))) return true;
        return false;
    }
    private static String normalize(String s) {
        // Use the semantic/colloquial device-command normalizer before routing.
        // This layer resolves natural variants such as "چراغ پشت گوشی" and
        // "وایرلس" into the canonical vocabulary understood by CommandExecutor.
        return SmartCommandEngine.normalize(toEnglishDigits(s == null ? "" : s));
    }
    private static String toEnglishDigits(String s) {
        char[] fa = "۰۱۲۳۴۵۶۷۸۹".toCharArray();
        char[] ar = "٠١٢٣٤٥٦٧٨٩".toCharArray();
        StringBuilder out = new StringBuilder();
        for (int i=0;i<s.length();i++) {
            char c=s.charAt(i); boolean found=false;
            for(int j=0;j<10;j++) if(c==fa[j] || c==ar[j]) { out.append((char)('0'+j)); found=true; break; }
            if(!found) out.append(c);
        }
        return out.toString();
    }
}
