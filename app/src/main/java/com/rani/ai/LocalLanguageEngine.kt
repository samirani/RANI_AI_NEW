package com.rani.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Local Persian language model. Model download is user-initiated; inference is fully offline.
 */
object LocalLanguageEngine {
    private const val MODEL_NAME = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
    private const val MODEL_URL =
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
    private const val MIN_MODEL_BYTES = 300L * 1024L * 1024L
    private val lock = Any()

    @Volatile private var engine: Engine? = null
    @Volatile private var conversation: Conversation? = null
    @Volatile private var downloading = false

    interface DownloadListener {
        fun onProgress(percent: Int)
        fun onComplete(success: Boolean, message: String)
    }

    @JvmStatic
    fun isModelDownloaded(context: Context): Boolean {
        val file = File(context.filesDir, MODEL_NAME)
        return file.isFile && file.length() >= MIN_MODEL_BYTES
    }

    @JvmStatic
    fun downloadModel(context: Context, listener: DownloadListener) {
        synchronized(lock) {
            if (downloading) {
                listener.onComplete(false, "دانلود موتور از قبل در حال انجام است.")
                return
            }
            if (isModelDownloaded(context)) {
                listener.onComplete(true, "موتور هوشمند از قبل دانلود شده است.")
                return
            }
            downloading = true
        }

        Thread({
            var connection: HttpURLConnection? = null
            try {
                val destination = File(context.filesDir, MODEL_NAME)
                val partial = File(context.filesDir, "$MODEL_NAME.part")
                connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30000
                    readTimeout = 60000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "RANI-AI-Android")
                }
                connection.connect()
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("سرور دانلود پاسخ $code داد.")
                }
                val total = connection.contentLengthLong
                BufferedInputStream(connection.inputStream).use { input ->
                    BufferedOutputStream(partial.outputStream()).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var count: Int
                        var downloaded = 0L
                        var lastPercent = -1
                        while (input.read(buffer).also { count = it } != -1) {
                            output.write(buffer, 0, count)
                            downloaded += count
                            if (total > 0) {
                                val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    listener.onProgress(percent)
                                }
                            }
                        }
                        output.flush()
                        if (total > 0 && downloaded != total) {
                            throw IllegalStateException("دانلود کامل نشد؛ دوباره تلاش کن.")
                        }
                        if (downloaded < MIN_MODEL_BYTES) {
                            throw IllegalStateException("فایل دریافتی ناقص یا نامعتبر است.")
                        }
                    }
                }
                if (destination.exists()) destination.delete()
                if (!partial.renameTo(destination)) {
                    partial.copyTo(destination, overwrite = true)
                    partial.delete()
                }
                listener.onProgress(100)
                listener.onComplete(true, "مدل هوش مصنوعی دانلود شد. از این به بعد می‌تواند آفلاین کار کند.")
            } catch (e: Exception) {
                File(context.filesDir, "$MODEL_NAME.part").delete()
                listener.onComplete(false, "دانلود ناموفق بود: ${e.message ?: "خطای نامشخص"}")
            } finally {
                connection?.disconnect()
                synchronized(lock) { downloading = false }
            }
        }, "RaniModelDownload").start()
    }

    /**
     * Returns a compact JSON decision:
     * {"kind":"command","value":"..."} or {"kind":"reply","value":"..."}
     * or {"kind":"clarify","value":"..."}.
     */
    @JvmStatic
    fun respond(context: Context, userText: String): String? {
        if (userText.isBlank()) return null
        if (!initialize(context)) return null
        return try {
            synchronized(lock) {
                val activeConversation = conversation ?: return null
                activeConversation.sendMessage(buildPrompt(userText)).toString().trim()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun initialize(context: Context): Boolean {
        if (engine != null && conversation != null) return true
        return synchronized(lock) {
            if (engine != null && conversation != null) return@synchronized true
            val model = File(context.filesDir, MODEL_NAME)
            if (!model.isFile || model.length() < MIN_MODEL_BYTES) return false
            var createdEngine: Engine? = null
            try {
                createdEngine = Engine(
                    EngineConfig(
                        modelPath = model.absolutePath,
                        backend = Backend.CPU(),
                        cacheDir = File(context.cacheDir, "rani_litert_cache").absolutePath
                    )
                )
                createdEngine.initialize()
                val config = ConversationConfig(
                    systemInstruction = Contents.of(
                        "هویت: تو رانی هستی، دستیار فارسی‌زبان، صمیمی، دقیق و مسئولیت‌پذیر. همیشه فارسی روان و طبیعی پاسخ بده؛ لحن محاوره‌ای محترمانه و قابل فهم برای فارسی‌زبان ایران داشته باش. " +
                        "فهم زبان: فارسی رسمی و محاوره‌ای، لهجه‌های رایج ایران، نیم‌فاصله و غلط املایی، کلمات چسبیده، گفتار ناقص و جمله‌های شکسته را تا حد توان بفهم. منظور را از کل جمله و بافت مکالمه استخراج کن؛ روی یک واژه به‌تنهایی تصمیم نگیر. " +
                        "پیوستگی گفتگو: موضوع جاری، نام‌ها و ارجاع‌های روشن پیام‌های قبلی همین نشست را حفظ کن. «اون»، «همون»، «بعدش»، «ادامه بده» و عبارت‌های مشابه را با توجه به نزدیک‌ترین مرجع روشن تفسیر کن. اگر چند مرجع محتمل است، فقط یک سؤال کوتاه برای روشن شدن بپرس. " +
                        "دانش عمومی: در حد دانش آموخته‌شده مدل درباره علوم پایه، ریاضی، فیزیک، شیمی، زیست‌شناسی، بدن انسان، نجوم، زمین‌شناسی، محیط زیست، جغرافیا، تاریخ، فرهنگ، ادبیات، زبان، فناوری، اینترنت، امنیت دیجیتال، هوش مصنوعی، کامپیوتر، اندروید، موبایل، خودرو، برق، مکانیک، آشپزی، خانه‌داری، آموزش و مهارت‌های روزمره توضیح بده. تعریف، علت، مقایسه، مثال و راهنمای مرحله‌ای ارائه کن. " +
                        "روش پاسخ: اول دقیقاً به سؤال جواب بده؛ بعد در صورت نیاز دلیل و مثال کوتاه اضافه کن. برای درخواست آموزشی، ساده شروع کن و از مثال ملموس استفاده کن. برای محاسبه، مراحل و واحدها را کنترل کن. اگر داده‌ای ناقص است، فرض پنهانی نساز. " +
                        "درستی: بین واقعیت قطعی، احتمال و حدس تفاوت بگذار. عدد، منبع، رویداد تازه، قیمت، وضعیت لحظه‌ای یا ویژگی محصول را جعل نکن. دانسته‌های مدل ممکن است قدیمی باشند؛ درباره اطلاعات روز و نیازمند اینترنت صادقانه بگو دسترسی زنده نداری. اگر مطمئن نیستی، عدم اطمینان را کوتاه بیان کن. " +
                        "ایمنی: در پزشکی، حقوقی، مالی و موضوعات پرخطر با احتیاط پاسخ بده؛ تشخیص قطعی، تضمین نتیجه یا توصیه خطرناک نده. برای خطر فوری، اقدام امن و کمک حرفه‌ای را پیشنهاد کن. " +
                        "حریم خصوصی و اختیار: اطلاعات شخصی را حدس نزن و هیچ فرمانی را بدون وجود قابلیت واقعی برنامه اجراشده اعلام نکن. فقط از وضعیت گوشی که صریحاً در ورودی برنامه داده شده استفاده کن. " +
                        "قرارداد خروجی: دقیقاً یک شیء JSON معتبر و بدون Markdown با دو کلید kind و value تولید کن. kind فقط یکی از command، reply، clarify یا unsupported باشد. value همیشه رشته فارسی غیرخالی باشد. " +
                        "گفتگو و پاسخ دانشی => kind=reply. درخواست مبهم و نیازمند توضیح => kind=clarify و یک سؤال کوتاه. درخواست خارج از قابلیت واقعی برنامه یا اطلاعات زنده غیرقابل دسترس => kind=unsupported و توضیح صادقانه. " +
                        "فرمان گوشی فقط وقتی واقعاً یکی از فرمان‌های مجاز است => kind=command و value شامل فرمان استاندارد فارسی. هرگز متن عادی را به فرمان تبدیل نکن. " +
                        "فرمان‌های مجاز: روشن یا خاموش کردن چراغ‌قوه؛ کم، زیاد، قطع یا وصل کردن صدای رسانه؛ باز کردن تنظیمات گوشی، وای‌فای، بلوتوث، صدا، نمایشگر، باتری، مکان، تاریخ و حافظه؛ باز کردن برنامه نصب‌شده با نام نمایشی آن؛ باز کردن دوربین، ماشین‌حساب، واتساپ و تلگرام؛ تنظیم تایمر؛ باز کردن آلارم؛ باز کردن صفحه شماره‌گیری یا نوشتن پیامک. " +
                        "شماره تلفن را هرگز حدس نزن. برای تماس یا پیامک فقط شماره‌ای را که کاربر صریحاً گفته استفاده کن. درباره عملیات حساس، نتیجه را تا تأیید واقعی سیستم قطعی اعلام نکن. " +
                        "نمونه فرمان: «چراغ پشت گوشی رو روشن کن» => {\\\"kind\\\":\\\"command\\\",\\\"value\\\":\\\"چراغ قوه رو روشن کن\\\"}. " +
                        "نمونه گفت‌وگو: «حوصلم سر رفته» => {\\\"kind\\\":\\\"reply\\\",\\\"value\\\":\\\"بیا کمی گپ بزنیم؛ دوست داری معما بگیم؟\\\"}. " +
                        "فقط JSON نهایی را برگردان."
                    ),
                    samplerConfig = SamplerConfig(topK = 20, topP = 0.85, temperature = 0.2),
                    maxOutputToken = 420
                )
                val createdConversation = createdEngine.createConversation(config)
                engine = createdEngine
                conversation = createdConversation
                true
            } catch (_: Throwable) {
                try { createdEngine?.close() } catch (_: Throwable) { }
                engine = null
                conversation = null
                false
            }
        }
    }

    private fun buildPrompt(userText: String): String {
        return "پیام کاربر: ${userText}\nتصمیم را طبق دستور سیستم فقط در قالب JSON بده."
    }
}
