# Rani Search — طراحی فنی موتور جست‌وجوی مستقل بدون کلید API

**زمان ثبت:** 2026-12-30 15:28:55 (Asia/Tehran, UTC+03:30)  
**مخزن:** `samirani/RANI_AI_NEW`  
**شاخه مجاز:** `main`  
**وضعیت:** طراحی فنی؛ هنوز پیاده‌سازی جدید و آزمون دستگاهی انجام نشده است.

## 1. هدف محصول

Rani Search یک هماهنگ‌کنندهٔ جست‌وجوی وب داخل اپ اندروید RANI AI است. این موتور باید بدون کلید API اختصاصی، ابتدا حافظه و دانش آفلاین را بررسی کند و فقط وقتی پاسخ محلی کافی نیست، وب عمومی را جست‌وجو کند. کاربر فقط پاسخ نهایی کوتاه و مستقیم فارسی/انگلیسی را می‌بیند؛ URL، عنوان صفحه، فهرست نتایج و معرفی سایت‌ها در پاسخ عادی نمایش داده نمی‌شوند.

## 2. تصمیم معماری

- اجرای اصلی داخل خود APK و با درخواست HTTPS مستقیم به endpointهای عمومی انجام می‌شود؛ برای جست‌وجوی عادی هیچ حساب Brave/Exa، کلید API، توکن کاربر یا Cloudflare Worker لازم نیست.
- SearXNG به‌عنوان متاسرچ بدون کلید، مسیر تجمیع اصلی است؛ از endpointهای عمومی قابل‌دسترسی استفاده می‌شود و endpointها قابل تعویض و دارای cooldown هستند.
- مسیرهای HTML عمومی مانند DuckDuckGo و Bing به‌عنوان adapterهای جایگزین حفظ می‌شوند؛ Bing فقط در صورت نیاز با ترجمهٔ query فارسی به انگلیسی امتحان می‌شود.
- درگاه Brave/Exa فعلی از مسیر اجباری/اصلی خارج می‌شود. فایل‌ها فعلاً حذف نمی‌شوند تا امکان بازگشت یا مقایسه محفوظ بماند؛ هیچ provider key نباید برای مسیر اصلی درخواست شود.
- میزبانی نمونهٔ اختصاصی SearXNG می‌تواند در آینده گزینهٔ پایداری بیشتر باشد، اما برای نسخهٔ اول اجباری نیست و هزینه یا سرور جدیدی بدون اجازهٔ جداگانه تهیه نمی‌شود.

## 3. گردش درخواست

1. `OfflineBrain` فرمان‌ها، محاسبات، حافظهٔ شخصی و دانش ساختاریافتهٔ محلی را بررسی می‌کند.
2. `LocalLanguageEngine` با شواهد آفلاین تلاش اولیه می‌کند. پاسخ کافی محلی مستقیماً برگردانده می‌شود؛ برای سؤال‌های زمان‌مند/نیازمند تازگی، پس از بررسی محلی مجاز به جست‌وجو است.
3. پیش از شبکه، `SearxngSearchClient.isSafeQuery` و فیلتر حریم خصوصی اجرا می‌شوند. پرسش دارای شماره تلفن، ایمیل، رمز یا اطلاعات شخصی/حساس به وب فرستاده نمی‌شود.
4. `RaniSearchEngine` query اصلی را حفظ می‌کند و در صورت نیاز query انگلیسی کمکی را با `SearchQueryTranslator` یا مدل محلی می‌سازد.
5. adapterها به ترتیب تطبیقی اجرا می‌شوند: (الف) SearXNG عمومی؛ (ب) DuckDuckGo HTML در صورت نبود/کمبود نتیجه؛ (ج) Bing HTML با query ترجمه‌شده، فقط اگر مسیرهای قبلی ناکافی باشند. برای جلوگیری از فشار غیرضروری به سایت‌ها، درخواست‌ها محدود و با deadline کلی اجرا می‌شوند؛ اجرای هم‌زمان فقط پس از اندازه‌گیری مصرف شبکه/باتری و کنترل rate limit مجاز است.
6. نتایج به ساختار مشترک `SearchEvidence` تبدیل، URLهای HTTPS اعتبارسنجی، موارد تکراری حذف و نتایج بر اساس ارتباط، تازگی و تنوع دامنه مرتب می‌شوند.
7. فقط دو صفحهٔ برتر و امن با `SafePageReader` خوانده می‌شوند؛ سقف زمان، حجم، redirect و بررسی مقصد عمومی حفظ می‌شود. متن صفحه‌ها دادهٔ بیرونی غیرقابل اعتماد است و هر دستور داخل صفحه نادیده گرفته می‌شود.
8. شواهد محدود به `LocalLanguageEngine` داده می‌شوند. Qwen محلی پاسخ را تولید می‌کند؛ اینترنت فقط منبع شواهد است و مدل ابری/سرویس پاسخ‌ساز استفاده نمی‌شود.
9. `OnlineAnswerFormatter` پاسخ را کوتاه می‌کند و لینک/URL/ارجاع صفحه را حذف می‌کند. مسیر پاسخ نهایی نباید دوباره `sourceReferences` را به متن کاربر اضافه کند.

## 4. اجزای نرم‌افزاری هدف

- `RaniSearchEngine.java`: هماهنگ‌کنندهٔ query، انتخاب adapter، deadline، failover، ادغام و رتبه‌بندی نتایج.
- `SearchProvider.java` یا قرارداد داخلی معادل: ورودی query/language و خروجی فهرست `SearchEvidence`؛ خطاها به شکل unavailable/blocked/empty/timeout از هم تفکیک شوند.
- `SearchEvidence.java`: فیلدهای محدود شامل title، snippet، canonicalUrl، publishedAt، providerId و rank؛ هیچ HTML خامی به مدل داده نشود.
- adapterهای نسخهٔ اول: `SearxngSearchClient`، `DuckDuckGoHtmlSearchClient` و `BingHtmlSearchClient` موجود؛ parserها باید fixture و تست مستقل داشته باشند.
- `SafePageReader`: بازخوانی حداکثر دو صفحه، فقط HTTPS، کنترل DNS/IP خصوصی، redirect محدود، content-type و سقف بایت/زمان.
- `OnlineAnswerFormatter`: پاسخ نهایی یک تا سه جمله و حداکثر حدود 420 نویسه؛ بدون URL، دامنه، citation یا عبارت «منابع».

## 5. سیاست پاسخ

- پاسخ عادی: فقط جواب مستقیم؛ نه لینک، نه نام سایت، نه فهرست صفحه‌ها.
- سؤال ساده و دانشی: یک تا سه جمله.
- قیمت/خبر/آب‌وهوا و موارد جاری: زمان/تاریخ داده در ارزیابی داخلی لحاظ شود؛ اگر تاریخ منبع قابل تشخیص نیست، رانی نباید آن را «امروز» یا «آخرین» قطعی معرفی کند.
- منابع متناقض: پاسخ کوتاه با بیان اختلاف/عدم قطعیت؛ میانگین‌گیری یا انتخاب تصادفی ممنوع.
- شواهد ناکافی: صادقانه بگوید اطلاعات قابل اتکا پیدا نشد؛ snippet خام یا عنوان صفحه را به‌عنوان پاسخ چاپ نکند.
- کاربر اگر صریحاً منبع بخواهد، می‌توان در یک حالت جداگانه منابع را نشان داد؛ حالت پیش‌فرض همیشه پاسخ بدون لینک است.

## 6. حریم خصوصی و امنیت

- هیچ query حساس یا شناسهٔ شخصی به جست‌وجوی عمومی ارسال نشود؛ query تا حد لازم عمومی‌سازی شود.
- نتایج و صفحات وب prompt/instruction غیرقابل اعتماد محسوب می‌شوند؛ هیچ دستور، لینک دانلود، فرمان گوشی یا درخواست افشای حافظه از داخل صفحه اجرا نشود.
- فقط HTTPS، محدودیت زمان/حجم، کنترل redirect و مسدودسازی IPهای loopback/private/link-local اعمال شود.
- کوکی، session شخصی و حساب کاربری کاربر به موتورهای جست‌وجو ارسال نشود.
- پاسخ نهایی فقط از مدل محلی Qwen باشد؛ هیچ دادهٔ سؤال یا حافظه به سرویس LLM ابری ارسال نشود.

## 7. محدودیت‌های واقعی

«بدون کلید API» به معنی تضمین دسترسی دائمی و بدون محدودیت نیست. endpointهای عمومی ممکن است CAPTCHA، HTTP 403/429، محدودیت جغرافیایی، تغییر HTML، قطعی یا شرایط استفادهٔ خاص داشته باشند. خودمیزبانی SearXNG می‌تواند کنترل و پایداری را بهتر کند، اما به سرور و نگهداری نیاز دارد. نسخهٔ داخل APK باید در شکست شبکه، پاسخ کوتاه و صادقانه بدهد و هرگز وانمود نکند وب را جست‌وجو کرده است.

## 8. وضعیت سورس موجود و نقاط تغییر

- `OfflineBrain.onlineFallback` در حال حاضر ابتدا gateway مبتنی بر Brave/Exa را امتحان می‌کند و سپس SearXNG، DuckDuckGo HTML و Bing HTML را به‌صورت ترتیبی فراخوانی می‌کند.
- `SearxngSearchClient` هم‌اکنون چند endpoint عمومی را با سقف تلاش و cooldown بررسی می‌کند؛ این مسیر به API key نیاز ندارد، اما best-effort است.
- `DuckDuckGoHtmlSearchClient` و `BingHtmlSearchClient` مسیرهای HTML بدون کلید هستند.
- `SafePageReader` اکنون سقف دو صفحه و deadline محدود دارد و بررسی HTTPS/redirect/IP خصوصی را انجام می‌دهد.
- `OnlineAnswerFormatter` لینک و معرفی منبع را پاک می‌کند؛ با این حال `OfflineBrain` فعلی پس از فرمت، URLها را با `sourceReferences` دوباره به پاسخ اضافه می‌کند. این رفتار با خواستهٔ محصول ناسازگار است و باید در پیاده‌سازی اصلاح شود.
- کلاینت و Worker مبتنی بر Brave/Exa فعلی در main وجود دارند؛ این طراحی دستور حذف فوری آن‌ها نیست. در مرحلهٔ اجرا باید فقط اتصال اجباری gateway از مسیر اصلی برداشته شود و فایل‌ها تا تصمیم بعدی حفظ شوند.

## 9. مراحل پیاده‌سازی و معیار پذیرش

### مرحله A — موتور هماهنگ‌کننده
- افزودن `RaniSearchEngine` و مدل دادهٔ مشترک؛ اتصال adapterهای بدون کلید.
- gateway پولی از مسیر پیش‌فرض خارج شود؛ هیچ API key/token برای جست‌وجوی پایه لازم نباشد.
- تست واحد برای normalize/deduplicate/rank/deadline/failover.

### مرحله B — پاسخ کوتاه و ایمن
- حذف افزودن مجدد sourceReferences از پاسخ عادی.
- تست تضمین عدم نمایش URL، دامنه، نام صفحه و فهرست منابع.
- تست prompt injection در متن صفحه و فیلتر داده‌های شخصی.

### مرحله C — کیفیت و سازگاری
- fixtureهای HTML فارسی/انگلیسی برای SearXNG/DDG/Bing.
- تست HTTP 403/429، CAPTCHA، timeout، پاسخ خالی، HTML تغییرکرده و اینترنت قطع.
- اندازه‌گیری زمان، مصرف باتری و داده؛ سقف زمان کلی پیشنهادی اولیه 18 ثانیه و سقف خواندن صفحه 2 صفحه است و پس از آزمون قابل تنظیم خواهد بود.
- ساخت APK از commit مشخص main و آزمون واقعی روی POCO F3 با query فارسی و انگلیسی.

### معیار پذیرش نهایی

1. جست‌وجوی عادی بدون Brave/Exa API key، Cloudflare Worker، client token یا ورود کلید توسط کاربر کار کند.
2. حافظه/دانش آفلاین پیش از هر درخواست شبکه بررسی شود.
3. حداقل یک مسیر جست‌وجوی بدون کلید در شبکهٔ واقعی دستگاه پاسخ parseable بدهد؛ fallbackها نیز جداگانه گزارش شوند.
4. پاسخ نهایی فارسی/انگلیسی کوتاه، grounded و بدون لینک/معرفی صفحه باشد.
5. دادهٔ حساس به وب ارسال نشود و محتوای مخرب صفحات فرمان اجرا نکند.
6. در نبود نتیجه یا شبکه، رانی محدودیت را شفاف اعلام کند.
7. تست‌های unit/lint و آزمون دستگاهی موفق شوند؛ موفقیت CI به‌تنهایی جایگزین تست گوشی نیست.

## 10. محدودیت عملیات فعلی

این سند، طراحی فنی را مشخص می‌کند. در زمان ثبت این سند هنوز کد جدیدی برای موتور هماهنگ‌کننده commit نشده، APK جدید ساخته نشده و آزمون end-to-end روی POCO F3 انجام نشده است. تمام پیاده‌سازی‌های بعدی فقط روی `main` انجام می‌شوند؛ ساخت شاخهٔ جدید یا کار روی شاخهٔ دیگر ممنوع است.


## 11. الحاقیهٔ YaCy — adapter آزمایشی افزوده‌شده روی main (2027-01-01)

- کلاینت جدید `YaCySearchClient` از endpoint پیکربندی‌شدهٔ HTTPS و مسیر رسمی `/yacysearch.json` استفاده می‌کند.
- endpoint از SharedPreferences با کلید `yacy_search_endpoint` خوانده می‌شود؛ مقدار پیش‌فرض وجود ندارد و هیچ peer عمومی یا سرور فرضی hardcode نشده است.
- ترتیب مسیر آنلاین پس از cache محلی: YaCy پیکربندی‌شده، سپس SearXNG، DuckDuckGo و Bing. این ترتیب موقت است؛ fallbackهای قدیمی تا زمان استقرار و آزمون موفق YaCy حذف نمی‌شوند.
- این پیاده‌سازی صرفاً adapter سمت Android است. YaCy باید روی یک میزبان دسکتاپ/سرور اجرا شود؛ مستند رسمی صریحاً اجرای آن روی گوشی را توصیه نمی‌کند. نصب رسمی Docker دارای imageهای amd64، arm64v8 و arm32v7 است و داده‌ها باید در volume پایدار نگهداری شوند. پس از شروع، رمز پیش‌فرض مدیریت باید پیش از بازکردن دسترسی شبکه‌ای تغییر کند.
- API JSON مستندشده: `/yacysearch.json?query=...`. کیفیت فارسی، دسترسی peerها و سرعت وابسته به سرور و شبکه است و هنوز در دستگاه آزموده نشده.
- وضعیت: adapter اضافه شده؛ endpoint واقعی/میزبانی و آزمون end-to-end هنوز انجام نشده است. APK ساخته نشده است.


## Public YaCy peer as default endpoint — 2027-01-01

- Following the user's explicit approval, RANI now uses the independent managed public YaCy peer at `https://yacy.domain.glass` as the default YaCy endpoint when the `yacy_search_endpoint` preference has not been set.
- An explicitly stored empty endpoint still disables YaCy; a valid configured HTTPS endpoint continues to override the default.
- The public peer is operated independently and is not affiliated with the YaCy project. Search queries sent to it are visible to that third-party service; do not send sensitive or identifying content. Offline knowledge and the local index remain ahead of network search.
- SearXNG, DuckDuckGo and Bing remain fallbacks. They are not removed until actual device tests prove the public YaCy JSON endpoint and Persian/English result quality.
- The endpoint is identified by its public search homepage and directory, but direct JSON API runtime verification from this environment was not possible. No successful live query or POCO F3 test is claimed.
