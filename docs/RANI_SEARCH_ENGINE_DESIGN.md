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

# 12. معماری فهم مفهوم و بازیابی ترکیبی با الگوی دستیارهای مکالمه‌ای — 2027-01-01

## هدف محصول
RANI باید ابتدا منظور کاربر و زمینهٔ گفتگو را بفهمد، سپس شواهد مرتبط را از دانش محلی یا وب پیدا کند و فقط بر پایهٔ شواهد کافی پاسخ بسازد. هدف، تقلید رابط یا ادعای برابری با مدل ChatGPT نیست؛ این معماری، الگوی گردش‌کار جست‌وجو، ارزیابی و پاسخ‌سازی آن را برای اجرای محلی و محدودیت‌های POCO F3 اقتباس می‌کند.

## خط لولهٔ هدف هر نوبت
1. پاک‌سازی گفتار و متن: یکسان‌سازی حروف فارسی/عربی، فاصله، نیم‌فاصله، اعداد، علائم و خطاهای محتمل ASR؛ متن اصلی همیشه حفظ شود.
2. فهم درخواست: تشخیص سؤال دانشی، درخواست جاری/زمان‌حساس، فرمان دستگاه، ادامهٔ موضوع قبلی، ضمیر/ارجاع، زبان و نیاز به شفاف‌سازی. فرمان دستگاه هرگز با جست‌وجوی دانش اشتباه نشود.
3. بازسازی زمینه: استفاده از چند پیام اخیر کاربر برای حل «اون»، «همون»، «پس چرا؟» و «اگه این‌طور باشه چی؟». متن پاسخ قبلی دستیار به‌تنهایی نباید به‌عنوان حقیقت یا پرسش کاربر وارد بازیابی شود.
4. ساخت پرس‌وجوهای مفهومی: تولید چند عبارت هم‌معنی، صورت محاوره‌ای، شکل اصلاح‌شدهٔ گفتار، نام مفهوم علمی و پرسش مستقل. گسترش باید محدود، قابل‌ردیابی و همراه با متن اصلی باشد؛ اصلاح حدسی نباید معنای سؤال را عوض کند.
5. بازیابی آفلاین ترکیبی: جست‌وجو در همهٔ بانک‌های نصب و ایندکس‌شده با ترکیب lexical/FTS یا BM25 و semantic embeddings؛ جست‌وجوی عنوان، متن، مترادف، موجودیت و روابط. هیچ بانک نصب‌شده‌ای از قلم نیفتد.
6. رتبه‌بندی و سنجش کفایت: ادغام نتایج تکراری، رتبه‌بندی بر اساس شباهت معنایی، پوشش سؤال، کیفیت/اعتبار منبع و تازگی در موضوعات متغیر. آستانهٔ confidence و فاصلهٔ نتیجهٔ اول و دوم تعیین کند آیا شواهد برای پاسخ کافی‌اند. تطبیق یک واژه به‌تنهایی پاسخ معتبر محسوب نشود.
7. پاسخ آفلاین در صورت کفایت: مدل زبانی محلی فقط شواهد بازیابی‌شده را به پاسخ طبیعی و کوتاه تبدیل کند؛ مدل نباید جای خالی شواهد را با حدس پر کند.
8. جست‌وجوی وب در صورت نبود کفایت: ابتدا تشخیص نیاز به اطلاعات جدید؛ سپس چند مسیر مستقل بدون کلید کاربر (YaCy عمومیِ تأییدشده، SearXNG، DuckDuckGo و Bing تا زمان اعتبارسنجی). برای هر provider deadline، timeout، سقف نتیجه، parser و failover مستقل باشد.
9. فهم و پالایش نتایج وب: حذف تکراری‌ها، بررسی تاریخ و سازگاری نتایج، بازخوانی محدود صفحات امن در صورت نیاز، و بی‌اعتماد دانستن متن صفحات و دستورهای داخل آن‌ها. query حساس یا دارای اطلاعات هویتی نباید به سرویس عمومی ارسال شود.
10. پاسخ نهایی grounded: مدل محلی پاسخ را با تفکیک واقعیت، استنباط و عدم قطعیت بسازد. پیش‌فرض یک تا سه جملهٔ فارسی روشن، بدون لینک/فهرست منبع؛ در صورت درخواست کاربر، منابع جداگانه نمایش داده شوند.
11. یادگیری از تعامل، نه جذب کورکورانهٔ وب: پاسخ یا صفحهٔ وب خودکار به بانک حقیقت تبدیل نشود. ذخیره در دانش محلی فقط پس از اعتبارسنجی، deduplication، provenance و سیاست نگهداری مجاز باشد.
12. شفافیت شکست: اگر شواهد آفلاین کافی نیست، وب در دسترس نیست یا نتایج متناقض‌اند، رانی باید صادقانه بگوید نمی‌داند/اطمینان کافی ندارد.

## معماری اجزای پیشنهادی
- ConversationContextResolver: حل ارجاع‌ها و موضوع فعال از پیام‌های کاربر.
- QueryUnderstanding: طبقه‌بندی نیت و تشخیص نیاز به اطلاعات جاری.
- SemanticQueryPlanner: گسترش مفهومی و اصلاح محافظه‌کارانهٔ گفتار.
- HybridKnowledgeRetriever: آداپتور یکپارچه برای همهٔ بانک‌ها؛ lexical + vector retrieval.
- EvidenceRanker: رتبه‌بندی، ادغام و محاسبهٔ confidence.
- RetrievalDecisionPolicy: تصمیم آفلاین کافی است یا وب لازم است.
- RaniSearchEngine: هماهنگ‌کنندهٔ providerهای وب با failover و deadline.
- EvidenceVerifier: سنجش تازگی، تعارض، اعتبار و ایمنی شواهد.
- GroundedAnswerComposer: تولید پاسخ فقط با evidence و زمینهٔ مکالمه.
- AnswerQualityGuard: جلوگیری از پاسخ بی‌ربط، لینک ناخواسته، منبع‌سازی و قطعیت بی‌پایه.

## نکتهٔ مهم دربارهٔ مدل
نسخهٔ فعلی محلی Qwen3-0.6B LiteRT-LM کوچک‌تر از مدل‌های مکالمه‌ای بزرگ است و به‌تنهایی هم‌سطح ChatGPT نخواهد شد. بازیابی معنایی خوب می‌تواند کیفیت دسترسی به دانش را بسیار بهتر کند، اما استدلال و زبان مدل همچنان محدودیت دارد. برای vector retrieval باید ابتدا مدل embedding چندزبانه/فارسی کم‌حجم، سازگار با Android/ARM64 و مجوز آزاد ارزیابی شود؛ تا قبل از benchmark واقعی، هیچ مدل یا حجم مصرفی به‌عنوان انتخاب قطعی ثبت نشود. اگر embedding مناسب روی POCO F3 عملی نبود، fallback ترکیبی BM25 + گسترش query + reranker سبک حفظ شود.

## ترتیب اجرا و دروازه‌های ایمنی
- فاز ۱: تست‌های characterization برای رفتار فعلی OfflineBrain، بانک‌ها، query planner و مسیرهای وب؛ بدون تغییر داده یا schema بانک‌ها.
- فاز ۲: اضافه‌کردن context resolver و semantic query planning با تست‌های فارسی محاوره‌ای و ASR؛ مقایسه با baseline فعلی.
- فاز ۳: ارزیابی embeddingهای آزاد و چندزبانه با مجموعهٔ سؤال واقعی فارسی؛ معیارهای Recall@5، MRR، latency، RAM و مصرف باتری روی ARM64.
- فاز ۴: hybrid retriever و ranker پشت interface جدید؛ بانک‌های فعلی بدون مهاجرت یا حذف باقی بمانند.
- فاز ۵: evidence gate و grounded answer؛ عدم کفایت آفلاین باید به وب برود، نه پاسخ حدسی مدل.
- فاز ۶: وب multi-provider با YaCy و fallbackها؛ تست JSON واقعی فارسی/انگلیسی، timeout، 403/429، قطعی و پاسخ مخرب.
- فاز ۷: آزمون end-to-end روی گوشی و regression کامل فرمان‌ها، حافظه، صدا، خواب/بیدارباش و بانک‌ها.

## معیار پذیرش
- صورت‌بندی‌های مختلف یک مفهوم (رسمی، محاوره‌ای، غلط ASR، اشارهٔ غیرمستقیم) به شواهد مرتبط واحد برسند.
- پرسش پیرو با ضمیر بدون تکرار موضوع درست resolve شود.
- وقتی شواهد آفلاین کافی است هیچ درخواست اینترنتی فرستاده نشود.
- وقتی شواهد آفلاین ناکافی است وب به‌صورت واقعی و قابل مشاهده فراخوانی شود.
- پاسخ نهایی از evidence پشتیبانی شود؛ در تعارض یا نبود شواهد، عدم قطعیت اعلام شود.
- دادهٔ حساس به provider عمومی ارسال نشود و هیچ دستور داخل صفحهٔ وب اجرا نشود.
- تمام تست‌های موجود و آزمون‌های بازگشتی موفق بمانند؛ قابلیت‌های سالم قبلی حذف نشوند.

## وضعیت
این الحاقیه معماری هدف است، نه ادعای پیاده‌سازی. در زمان ثبت، کد فعلی KnowledgeQueryPlanner عمدتاً rule-based است، InternetSearchIndex از شرط AND واژه‌ها استفاده می‌کند و OfflineBrain چند مسیر retrieval جداگانه دارد. هنوز embedding/vector index، ranker مشترک و confidence gate کامل وجود ندارند. هیچ کد اجرایی یا بانک داده در این مرحله تغییر نمی‌کند؛ اجرای فازها باید کوچک، قابل‌بازگشت و فقط روی main باشد.

## 13. ارزیابی نامزدهای embedding برای Android/فارسی — 2027-01-01 01:05:00 (Asia/Tehran, UTC+03:30)

### نامزدهای benchmark
- **Farabase FA-EN MiniLM L6 v2** — Apache-2.0، 26.2M پارامتر، 6 لایه، وزن FP32 حدود 103MB، خروجی Matryoshka در ابعاد 384/256/128 و تمرکز مشخص فارسی/انگلیسی. مخزن فعلی Safetensors دارد؛ export به ONNX و اعتبارسنجی tokenizer/runtime موبایل لازم است. benchmarkهای منتشرشده توسط سازنده هنوز باید مستقل تکرار شوند.  
  https://huggingface.co/farabase/fa-en-minilm-l6-v2
- **intfloat/multilingual-e5-small** — MIT، 94 زبان، 12 لایه و 384 بُعد؛ ONNX quantized حدود 118MB موجود است. نیازمند prefixهای query:/passage: است. فایل quantized فعلی AVX512-VNNI نام دارد؛ سازگاری و کارایی ARM64 باید جداگانه ثابت شود.  
  https://huggingface.co/intfloat/multilingual-e5-small
- **JibayAI Embedding 1 Medium** — Apache-2.0 و 8.4M پارامتر/4 لایه/256 بُعد؛ ولی نمونه بارگذاری به custom code نیاز دارد و artifact موبایلی ONNX تأییدشده در بررسی حاضر پیدا نشد؛ فعلاً نامزد فرعی است.  
  https://huggingface.co/Jibay-Ai/jibay-embedding-1-medium

### تصمیم
هیچ وزن یا runtime هنوز به برنامه افزوده نمی‌شود. Farabase و E5-small به‌عنوان دو نامزد benchmark نگه داشته می‌شوند؛ انتخاب بر اساس Recall@k/MRR و false-positive روی مجموعه پرسش‌های فارسی، سپس RAM/cold-start/latency روی ARM64 انجام می‌شود. benchmarkهای سازنده یا موفقیت اجرای مدل روی x86 جایگزین تست POCO F3 نیستند.

### دروازه‌های پذیرش
1. ساخت مجموعه آزمون فارسی متنوع از تمام حوزه‌های بانک‌های فعلی، با paraphrase، گفتار محاوره‌ای، خطای ASR، سؤال پیرو و موارد منفی.
2. مقایسه با baseline فعلی FTS و KnowledgeQueryPlanner.
3. تأیید export/tokenizer و inference دقیق روی ARM64.
4. index برداری مشتق و نسخه‌دار؛ داده اصلی و FTS دست‌نخورده بمانند.
5. confidence gate باید از نتیجه‌گیری بر پایه شباهت ضعیف جلوگیری کند.
6. حفظ ترتیب دانش آفلاین پیش از اینترنت و پاسخ کوتاه «نمی‌دونم» در صورت نبود شواهد معتبر.


## 14. artifact ARM64 و آزمون آنلاین واقعی — 2027-01-01 01:16:15 (Asia/Tehran, UTC+03:30)

- E5 qint8_arm64.onnx در refs/pr/11 مخزن upstream مدل مشاهده شده؛ این فایل candidate است، نه artifact تأییدشده برای انتشار. تا pinning و تست runtime روی Android/ARM64، وارد برنامه نشود.
- qint8_avx512_vnni موجود در شاخه اصلی E5 برای ARM64 فرضاً سازگار نیست. Xenova model_int8.onnx نیز candidate جایگزین است.
- YaCy API رسمی از /yacysearch.json استفاده می‌کند. در RANI مسیر YaCy پس از InternetSearchIndex و پیش از SearXNG قرار دارد؛ SearXNG تا تست end-to-end موفق باید fallback بماند.
- آزمون end-to-end پذیرش: درخواست فارسی و انگلیسی از خود RANI، بررسی status/JSON/parser/evidence/latency، سپس پاسخ خلاصه و grounded؛ در شکست YaCy مسیر بعدی امتحان شود. آزمون مرورگر فعلی API JSON را باز نکرد، پس endpoint هنوز end-to-end تأیید نشده است.
- CI روی HEAD فعلی در این مرحله تأیید نشد؛ برای سه commit مستندسازی اخیر هیچ push workflow/status check بازنگشت.
- داده حساس به peer عمومی ارسال نشود. ترتیب آفلاین-اول و تمام بانک‌ها/FTS موجود حفظ شوند.


## 15. ادغام رگرسیون مفهومی و بررسی امکان inference embedding — 2027-01-01 01:19:49 (Asia/Tehran, UTC+03:30)

### تغییر کوچک ادغام‌شده
- KnowledgeQueryPlanner اکنون هر دو صورت «یخ میبنده» و «یخ می بنده» را در گسترش مفهوم انجماد آب می‌شناسد؛ این اصلاح با حفظ query اصلی انجام می‌شود.
- پنج regression test جدید افزوده شد: انجماد محاوره‌ای، چگالی با کنترل عدم گسترش اشتباه نقطه جوش، باران محاوره‌ای، عدم استفاده از زمینهٔ نامرتبط در سؤال مستقل، و حفظ عبارت اصلی.
- این تغییر به معنای semantic retrieval عمومی نیست؛ planner همچنان deterministic و محدود به الگوهای کدنویسی‌شده است.

### دروازهٔ فنی مدل embedding
- وابستگی‌های فعلی app شامل litertlm-android و sherpa-onnx هستند؛ generic ONNX Runtime Android در فایل app/build.gradle مشاهده نشد.
- مدل E5 در قالب ONNX صرفاً با داشتن فایل قابل اجرا نمی‌شود. باید tokenizer دقیق، input tensorها، pooling، normalization، output dimension، license و artifact hash pin شوند؛ سپس runtime ARM64 با یک نمونهٔ کوچک روی دستگاه/runner آزموده شود.
- از آنجا که artifact qint8_arm64 در upstream هنوز در مسیر PR/candidate بوده و runtime مناسب در برنامه تأیید نشده، افزودن وزن ۱۱۸MB یا dependency جدید در این مرحله پرریسک است و انجام نشد.
- Farabase نیز تا زمان export ONNX سازگار، tokenizer و آزمون inference موبایل فقط candidate باقی می‌ماند.

### وضعیت CI و آنلاین
- workflow .github/workflows/build.yml روی push در app/** unit tests و lint را بدون assemble APK اجرا می‌کند. برای commit 63597cb82fc8927aa6d3ad12849e8d391d0ef5fb، run شمارهٔ ۷۵۶ پیدا شد؛ وضعیت و نتایج تفصیلی در الحاقیهٔ بخش ۱۶ ثبت شده‌اند.
- آزمون آنلاین YaCy از محیط فعلی به endpoint زنده انجام نشده؛ SearXNG/DDG/Bing به‌عنوان fallback حفظ شده‌اند. هیچ ادعای کارکرد end-to-end یا پاسخ فارسی معتبر ثبت نمی‌شود.

### وضعیت ادغام
- commitهای main: 34aaa7aed280af5c7ea18b0e3468b73df8883ecc و 63597cb82fc8927aa6d3ad12849e8d391d0ef5fb.
- هیچ شاخه یا PR جدیدی ساخته نشد؛ تغییرات مستقیم روی main ادغام شده‌اند.
- بانک‌ها، داده‌ها و ایندکس‌ها دست‌نخورده‌اند؛ APK جدید ساخته نشده است.


## 16. benchmark فارسی و شواهد عملیاتی — 2027-01-01 01:24:30 (Asia/Tehran, UTC+03:30)
- seed benchmark با ۳۰ utterance فارسی در `docs/benchmarks/persian_semantic_retrieval_v1.json` اضافه شد. حوزه‌ها شامل آب/علوم/هواشناسی/جغرافیا/تاریخ و یک سؤال پیرو هستند. این seed هنوز gold set نهایی نیست؛ باید با پرسش‌های واقعی از پوشش بانک‌های نصب‌شده، paraphraseهای بیشتر، خطاهای ASR و distractorهای سخت توسعه یابد.
- سنجه‌های مرحلهٔ بعد: Recall@1/5، MRR، false-positive rate، زمان retrieval و مقایسه با FTS/planner baseline. هیچ امتیازی تا اجرای واقعی benchmark اعلام نمی‌شود.
- CI run 756 (`53043817369`) برای commit `63597cb82fc8927aa6d3ad12849e8d391d0ef5fb` در حال اجراست؛ gateway unit tests موفق شده‌اند، اما Gradle setup هنوز in progress و unit tests/lint هنوز pending هستند.
- شبکهٔ GitHub runner: probe تعداد ۰/۱۶ provider را برای پاسخ parseable در هر دو زبان فارسی و انگلیسی تأیید کرد. بسیاری از SearXNGها 403/429 یا پاسخ غیر JSON دادند؛ DDG CAPTCHA؛ Bing فقط انگلیسی parse شد. این نتیجهٔ runner است، نه آزمون گوشی. به علت continue-on-error، موفق بودن job probe را نباید موفقیت provider تفسیر کرد.
- هیچ سرویس عمومی به‌عنوان جایگزین قطعی انتخاب نشد و هیچ fallback کدی حذف نشد.


## 17. پیگیری شکست آزمون نرمال‌سازی و CI — 2027-01-01 01:28:36 (Asia/Tehran, UTC+03:30)
- run 756 در ۱۲۴ unit test یک failure داشت: تست حفظ variant اصلی، متن خام شامل نیم‌فاصله و علامت سؤال را با variant نرمال‌شده مقایسه می‌کرد. قرارداد planner حفظ utterance کامل پس از normalize است، نه حفظ بایت‌به‌بایت ورودی خام.
- فقط assertion تست اصلاح شد تا صورت نرمال‌شدهٔ کامل را بررسی کند؛ منطق planner و مسیرهای retrieval تغییر نکردند.
- اصلاح روی main با commit `adcb960bb0349bba8a33cc59d511919bcfcf2052` ثبت شد. run 757 روی این commit ایجاد شد و در لحظهٔ ثبت queued بود؛ تا دریافت نتیجه، unit tests و lint را پاس‌شده فرض نکنید.
- probe قبلی ۰/۱۶ provider قابل‌قبول داشت؛ جست‌وجوی آنلاین end-to-end هنوز تأیید نشده و fallbackها حذف نمی‌شوند.
- بانک‌ها و indexها دست‌نخورده باقی ماندند؛ هیچ مدل یا runtime جدیدی اضافه نشد.


## 18. وضعیت واقعی CI پس از اصلاح assertion — 2027-01-01 01:30:10 (Asia/Tehran, UTC+03:30)
- run 757 (`53044879573`) روی commit `adcb960bb0349bba8a33cc59d511919bcfcf2052` با failure تمام شد.
- ۱۲۴ unit test اجرا شد و فقط `KnowledgeQueryPlannerTest.keepsOriginalQueryWhenAddingConceptVariants` در خط ۱۰۲ شکست خورد (`ComparisonFailure`). log مقادیر expected/actual را نمایش نمی‌دهد؛ علت دقیق اختلاف تا بررسی XML/JUnit report نامشخص است.
- کامپایل Kotlin/Java و gateway tests موفق بودند. به‌دلیل failure تست واحد، lint به نتیجهٔ موفق نرسید.
- probe آنلاین واقعی در runner: صفر از ۱۶ provider برای هر دو زبان فارسی و انگلیسی تأیید شد. job سبز صرفاً informational است و نتیجهٔ providerها را green نمی‌کند.
- هنوز هیچ مدل embedding یا runtime جدیدی انتخاب/ادغام نشده؛ بانک‌ها و indexهای نصب‌شده محفوظ‌اند. آزمون روی گوشی و اتصال اینترنتی end-to-end همچنان انجام نشده است.
- گام بعد: استخراج failure details از گزارش JUnit، اصلاح تست فقط بر مبنای خروجی واقعی، سپس اجرای مجدد unit tests و lint.


## 19. اصلاح علت failure آزمون و CI شمارهٔ ۷۵۸ — 2027-01-01 01:31:34 (Asia/Tehran, UTC+03:30)
- علت دقیق `ComparisonFailure` در run 757 مشخص شد: تابع normalize نیم‌فاصلهٔ فارسی را به فاصلهٔ معمولی تبدیل می‌کند، اما expected string در آزمون هنوز نیم‌فاصله داشت.
- فقط expected string در `KnowledgeQueryPlannerTest.keepsOriginalQueryWhenAddingConceptVariants` اصلاح شد؛ کد اجرایی planner دست‌نخورده است.
- commit روی main: `bcdcfea77404742e5b98fe6ac08af48818abb67b`.
- run 758 با شناسهٔ `53045230048` روی این commit در لحظهٔ ثبت queued است؛ نتیجهٔ unit tests و lint هنوز معلوم نیست.
- هیچ پایگاه دانش، index، مدل یا dependency تغییر نکرد؛ APK ساخته نشد.


### الحاقیهٔ وضعیت اجرای CI ۷۵۸ — 2027-01-01 01:32:02 (Asia/Tehran, UTC+03:30)
- وضعیت run 758 از queued به `in_progress` تغییر کرد؛ job `checks` هنوز در حال اجرای Gradle است و نتیجهٔ unit tests/lint اعلام نشده.
- job `search_probe` پایان یافت؛ خروجی واقعی همچنان `0/16` provider برای هر دو زبان فارسی و انگلیسی است. سبز بودن job به‌علت informational/continue-on-error بودن آن به معنی موفقیت providerها نیست.

## 20. مسیر پشتیبان دانشنامه‌ای بدون کلید — Wikimedia MediaWiki API — 2027-01-01 01:38:33 (Asia/Tehran, UTC+03:30)

- برای کاهش وابستگی به public metasearch/HTML endpoints که در probe قبلی 0/16 provider قابل‌قبول داشتند، adapter مستقل `WikimediaSearchClient` افزوده شد.
- بر پایهٔ مستند MediaWiki Action API: `action=query&list=search&srsearch=...&format=json`. ابتدا `fa.wikipedia.org/w/api.php` و در صورت نبود نتیجه و موجود بودن ترجمه، `en.wikipedia.org/w/api.php` فراخوانی می‌شود. هیچ API key یا حساب کاربری لازم نیست. مستند: https://www.mediawiki.org/wiki/API:Tutorial و https://www.mediawiki.org/wiki/API:Search
- محدودیت‌ها: deadline کلی 7.5s، اتصال/خواندن محدود، سقف 450KB و حداکثر پنج نتیجه. خروجی به شواهد بیرونی محدود می‌شود و مدل محلی باید آن را خلاصه کند.
- اتصال در `RaniSearchEngine` بعد از Bing است؛ تمام مسیرهای موجود حفظ شده‌اند. این adapter دانشنامه‌ای است و پوشش وب عمومی/خبرهای لحظه‌ای را تضمین نمی‌کند.
- تست parser برای ساختار JSON فارسی/انگلیسی و ورودی خالی/خراب/بدون نتیجه اضافه شده است؛ CI نهایی و تست دستگاهی هنوز pending هستند.
- هر provider عمومی می‌تواند قطع، محدود یا مسدود شود؛ uptime تضمینی وجود ندارد. هدف این تغییر افزایش استقلال و fallback است، نه ادعای اتصال همیشگی.
- هیچ index/بانک دانش، مدل یا dependency تغییر نکرد؛ APK ساخته نشد.
- گزارش ممیزی: `docs/RANI_AUDIT_2027-01-01_55.md`.
## الحاقیهٔ پیگیری CI و پایش زنده — 2027-01-01 01:39:43 (Asia/Tehran, UTC+03:30)

- run 759 (`53045998254`) شکست خورد، اما علت آن race در ترتیب commitها بود: این run روی commit `0a689625...` اجرا شد که ارجاع به `WikimediaSearchClient` داشت ولی فایل adapter هنوز در آن commit اضافه نشده بود. خطای کامپایل `cannot find symbol WikimediaSearchClient` بود؛ این run، adapter نهایی را آزمایش نمی‌کند.
- اصلاح newlineهای Java در commit `4e93b339...` انجام شد و guard مسیر Persian Wikipedia اصلاح شد تا در نبود ترجمهٔ انگلیسی نیز endpoint فارسی امتحان شود (`5f0cf057...`).
- run 762 (`53046098373`) روی commit `4e93b339...` در حال اجرای Gradle بود؛ run 763 (`53046201232`) روی commit `5f0cf057...` pending بود. نتیجهٔ نهایی این دو هنوز نامشخص است.
- اسکریپت `tools/probe_wikimedia.py` اضافه شد تا endpointهای فارسی و انگلیسی را با query واقعی، HTTP status، JSON parse و وجود نتیجه آزمایش کند. این probe informational است؛ شکست شبکه نباید تست کد را بی‌دلیل fail کند، ولی نتیجهٔ واقعی باید در log بررسی شود.
- workflow `build.yml` یک گام برای اجرای probe Wikimedia در کنار probe SearXNG گرفت. سبز بودن job فقط اجرای موفق workflow را نشان می‌دهد؛ خروجی 2/2 زبان باید از log خوانده شود.
- commitهای جدید: probe `4072e612705b1fec58bf0c5dbfafd6734d95e39f`؛ تغییر workflow `6a098aa74cd46bd818236d202d552670154e4077`.
- هنوز CI منطبق با آخرین تغییر workflow و آزمون زندهٔ POCO F3 نهایی نشده است. APK ساخته نشده و بانک‌ها/indexها دست‌نخورده‌اند.
## الحاقیهٔ نتیجهٔ probe زنده و اصلاح آزمون parser — 2027-01-01 01:40:47 (Asia/Tehran, UTC+03:30)

- run 762 (`53046098373`) روی commit `4e93b339...` به‌علت دو failure جدید در `WikimediaSearchClientTest` شکست خورد؛ 127 تست اجرا شد و فقط دو تست parser فارسی/انگلیسی شکست داشتند. هر دو در مرحلهٔ parse، evidence برابر null گرفتند.
- علت ریشه‌ای: parser برای ساخت URL صفحه از `android.net.Uri.encode` استفاده می‌کرد؛ Android stub در JVM unit tests قابل استفاده نیست و exception توسط parser به null تبدیل می‌شد. این وابستگی در parser با `java.net.URLEncoder` استاندارد Java جایگزین شد؛ encode درخواست شبکه همچنان در مسیر Android باقی است. اصلاح commit: `56d37907a2161a6d7f4357b6b25e24bb1641df8d`.
- run 764 (`53046245560`) روی commit workflow/probe به‌صورت زنده هر دو endpoint Wikimedia را از GitHub runner آزمود: `fa: PASS; parsed_results=5` و `en: PASS; parsed_results=5`؛ جمع‌بندی 2/2 زبان موفق. این شواهد فقط از runner است و دسترسی از POCO F3/شبکهٔ کاربر را اثبات نمی‌کند.
- همان run دوباره نشان داد موتورهای عمومی SearXNG/DDG/Bing در probe قبلی 0/16 provider قابل‌قبول برای هر دو زبان دارند. Wikimedia در این probe مستقل و parseable بود.
- run 764 بخش search_probe را با موفقیت تمام کرد، اما Gradle checks هنوز در حال اجرا بود. run 765 (`53046362793`) برای اصلاح parser روی commit `56d37907...` pending است؛ تا دریافت نتیجه، unit tests/lint را موفق اعلام نمی‌کنیم.
- آزمون زنده نشان‌دهندهٔ دسترس‌پذیری همین لحظه است، نه تضمین uptime دائمی. برای پایداری بیشتر، health probe در CI اضافه شده تا وضعیت فارسی/انگلیسی به‌طور تکرارپذیر دیده شود.
## الحاقیهٔ وضعیت run 764 و CI اصلاح parser — 2027-01-01 01:41:30 (Asia/Tehran, UTC+03:30)

- run 764 (`53046245560`) تکمیل شد و کل workflow failure شد؛ علت checks همان دو failure parser در commit قبل از اصلاح JVM URI encoder است. search_probe در همان run موفق شد و probe Wikimedia نتیجهٔ 2/2 داد؛ بنابراین probe شبکه‌ای موفق است، ولی این run تست کد را پاس نکرد.
- اصلاح URLEncoder در commit `56d37907a2161a6d7f4357b6b25e24bb1641df8d` روی main قرار دارد.
- run 765 (`53046362793`) برای همین commit در وضعیت queued است. این run معیار اصلی تأیید unit tests و lint برای parser اصلاح‌شده خواهد بود.
- هیچ APK ساخته نشده و بانک‌های دانش/indexها تغییر نکرده‌اند.
## الحاقیهٔ run 765 — probe موفق و انتظار برای Gradle — 2027-01-01 01:42:15 (Asia/Tehran, UTC+03:30)

- run 765 (`53046362793`) روی commit اصلاح parser `56d37907a2161a6d7f4357b6b25e24bb1641df8d` در حال اجراست.
- job `search_probe` تکمیل شد: SearXNG همچنان 0/16 provider؛ Wikimedia فارسی و انگلیسی هر دو PASS و مجموع 2/2 endpoint دارای JSON و نتیجهٔ قابل‌parse.
- job `checks`: gateway tests و setupهای Node/Java/Gradle موفق؛ مرحلهٔ `:app:testDebugUnitTest :app:lintDebug` هنوز در حال اجراست و نتیجهٔ نهایی نامشخص است.
- تا دریافت conclusion نهایی، آزمون‌های Unit Test و Lint را پاس‌شده اعلام نمی‌کنیم. APK ساخته نشده است.
## الحاقیهٔ شکست کامپایل run 765 و اصلاح نهایی line break — 2027-01-01 01:42:43 (Asia/Tehran, UTC+03:30)

- run 765 (`53046362793`) probe زنده را با موفقیت انجام داد: Wikimedia fa/en هر دو PASS و 2/2؛ SearXNG همچنان 0/16.
- Gradle checks در همان run شکست خورد؛ علت دقیق کامپایل در `WikimediaSearchClient.java:102` یک توالی literal `\\n` שנכנסה בין دو دستور Java هنگام اصلاح قبلی بود (`illegal character: '\\'`). این failure مربوط به line break در source است، نه API response یا الگوریتم parser.
- line break به newline واقعی در سورس تبدیل شد. اصلاح روی main با commit `315907d178ab63ce4a96c7863c25b6b75231dc95` ثبت شد.
- اجرای CI جدید برای commit فوق باید compile، تمام 127 unit test و lint را دوباره بررسی کند؛ تا آن زمان وضعیت build تأییدنشده است.
- APK ساخته نشده؛ بانک‌ها/indexها و dependencyها دست‌نخورده باقی مانده‌اند.
## الحاقیهٔ run 766 — تأیید مجدد دسترسی Wikimedia — 2027-01-01 01:43:56 (Asia/Tehran, UTC+03:30)

- run 766 (`53046634559`) روی commit اصلاح line break `315907d178ab63ce4a96c7863c25b6b75231dc95` اجرا شد.
- job جست‌وجو کامل شد: Wikimedia فارسی و انگلیسی هر دو PASS با پنج نتیجهٔ parseable برای هر endpoint (2/2). SearXNG همچنان 0/16 است.
- job checks پس از Setup Gradle وارد اجرای `:app:testDebugUnitTest :app:lintDebug` شده و در زمان ثبت هنوز in_progress بود؛ نتیجهٔ نهایی کامپایل، unit tests و lint هنوز اعلام نشده است.
- آزمون زنده از GitHub runner است و به‌تنهایی دسترسی گوشی POCO F3 را اثبات نمی‌کند.
## الحاقیهٔ run 766 و اصلاح محیط آزمون JVM — 2027-01-01 01:46:20 (Asia/Tehran, UTC+03:30)

- run 766 (53046634559) روی commit `315907d178ab63ce4a96c7863c25b6b75231dc95` تکمیل شد و کل workflow شکست خورد.
- لاگ Gradle نشان داد کامپایل Kotlin و Java موفق بوده است؛ `:app:testDebugUnitTest` شکست خورد: 127 تست اجرا شد و دو تست `WikimediaSearchClientTest` در assertionهای خط 17 و 28 ناموفق شدند. به‌علت fail شدن unit test، اجرای کامل lint به‌عنوان موفق تأیید نشد.
- علت محتملِ مبتنی بر تنظیمات پروژه: `app/build.gradle` فقط JUnit را برای تست JVM تعریف کرده بود و پیاده‌سازی مستقل JSON برای اجرای parser مبتنی بر `org.json` در JVM وجود نداشت؛ Android unit-test stubs برای این مسیر قابل اتکا نیستند.
- اصلاح محدود روی main در commit `2667429fec7edb49f8d957077e1123075f6ecb72`: افزودن `testImplementation 'org.json:json:20240303'` فقط به classpath تست. کد runtime، ترتیب offline-first، بانک‌های دانش و indexها تغییر نکردند.
- read-after-write فایل `app/build.gradle` انجام شد و dependency جدید تأیید شد (blob SHA: `3ef25316c4f67f74a9d29b4e39ba9301cea90907`).
- تا زمان این ثبت، run جدیدی برای commit اصلاح دیده نشده است؛ بنابراین هیچ ادعایی دربارهٔ پاس شدن تست‌ها یا lint مطرح نمی‌شود. گام بعدی دریافت run جدید و بررسی log کامل است.
- probe قبلی Wikimedia از GitHub runner همچنان 2/2 بود؛ این موضوع دسترسی گوشی POCO F3 را اثبات نمی‌کند. SearXNG همچنان در probe قبلی 0/16 بوده است.
- فقط main استفاده شد؛ APK ساخته نشد؛ بانک‌ها/indexها و dependencyهای runtime دست‌نخورده‌اند.

## نتیجهٔ نهایی run 767 — اصلاح تست‌های Wikimedia parser تأیید شد — 2027-01-01 01:59:32 (Asia/Tehran, UTC+03:30)

- run 767 (`53047059105`) روی commit `2667429fec7edb49f8d957077e1123075f6ecb72` با conclusion=success پایان یافت.
- job `checks`: موفق؛ `compileDebugKotlin`، `compileDebugJavaWithJavac`، `:app:testDebugUnitTest` و `:app:lintDebug` همگی اجرا و بدون خطا تکمیل شدند. Gradle صریحاً `BUILD SUCCESSFUL` گزارش کرد.
- job `search_probe`: در سطح job موفق، اما مرحلهٔ SearXNG/DuckDuckGo همچنان 0/16 provider قابل‌قبول برای هر دو زبان را گزارش کرد و به‌صورت informational/continue-on-error باقی مانده است. این را موفقیت موتور عمومی تلقی نمی‌کنیم.
- Wikimedia live probe: فارسی PASS با 5 نتیجهٔ parseable؛ انگلیسی PASS با 5 نتیجهٔ parseable؛ مجموع 2/2.
- نتیجه فقط از GitHub runner است؛ دسترسی و عملکرد روی گوشی POCO F3 و شبکهٔ کاربر هنوز end-to-end تأیید نشده است.
- یک هشدار deprecation در `VoiceService.java` و هشدار قدیمی بودن Gradle ثبت شد؛ هیچ‌کدام build را fail نکردند و در این مرحله تغییرشان داده نشد.
- وضعیت: اصلاح classpath تست JVM با افزودن وابستگی test-only تأیید CI شد. موتور جست‌وجوی عمومی هنوز آماده/تضمین‌شده نیست؛ Wikimedia fallback دانشنامه‌ای قابل‌دسترسی از runner است، نه جایگزین کامل وب.
- هیچ APK ساخته نشد؛ هیچ بانک دانش یا index تغییر نکرد؛ فقط main استفاده شد.
- گام بعدی برای تأیید محصول: فقط پس از درخواست صریح کاربر APK تستی بسازیم و روی گوشی نصب‌شده، ابتدا offline-first و سپس پرسش نمونهٔ «نقطه جوش آب چنده؟» و قطع اینترنت را end-to-end بیازماییم.
