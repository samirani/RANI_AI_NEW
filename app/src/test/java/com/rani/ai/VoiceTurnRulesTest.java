package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class VoiceTurnRulesTest {
    @Test public void duckDuckGoParserExtractsTitlesSnippetsAndSafeHttpsLinks() {
        String html = "<div class='result'>"
                + "<a class='result__a' href='https://example.com/a'>Example &amp; Test</a>"
                + "<a class='result__snippet'>Useful &amp; public snippet</a></div>";
        String parsed = DuckDuckGoHtmlSearchClient.parseResults(html);
        assertNotNull(parsed);
        assertTrue(parsed.contains("Example & Test"));
        assertTrue(parsed.contains("https://example.com/a"));
        assertTrue(parsed.contains("Useful & public snippet"));
    }

    @Test public void pageReaderRejectsInsecureAndPrivateTargets() {
        assertFalse(SafePageReader.isSyntacticallySafeUrl("http://example.com"));
        assertFalse(SafePageReader.isSyntacticallySafeUrl("https://localhost/page"));
        assertFalse(SafePageReader.isSyntacticallySafeUrl("https://127.0.0.1/page"));
        assertFalse(SafePageReader.isSyntacticallySafeUrl("https://192.168.1.1/page"));
        assertTrue(SafePageReader.isSyntacticallySafeUrl("https://example.com/page"));
    }

    @Test public void offlineKnowledgeQueryIsNormalizedAndSafeForFts() {
        assertEquals("تهران* AND ایران*", OfflineKnowledgeStore.buildMatchQuery("تهران، ایران کجاست"));
        assertNull(OfflineKnowledgeStore.buildMatchQuery("این چیست و کجا"));
        assertNull(OfflineKnowledgeStore.buildMatchQuery(") *"));
    }

    @Test public void searxngTimeoutNeverExceedsRemainingBudgetOrConfiguredCap() {
        assertEquals(0, SearxngSearchClient.boundedTimeoutMs(0L, 7000));
        assertEquals(0, SearxngSearchClient.boundedTimeoutMs(-1L, 7000));
        assertEquals(900, SearxngSearchClient.boundedTimeoutMs(900L, 7000));
        assertEquals(7000, SearxngSearchClient.boundedTimeoutMs(25000L, 7000));
        assertEquals(10000, SearxngSearchClient.boundedTimeoutMs(25000L, 10000));
    }

    @Test public void searxngCooldownEndpointsDoNotConsumeAttemptBudget() {
        long now = 1_000_000L;
        assertTrue(SearxngSearchClient.isEndpointInCooldown(now + 1L, now));
        assertTrue(SearxngSearchClient.isEndpointInCooldown(Long.MAX_VALUE, now));
        assertFalse(SearxngSearchClient.isEndpointInCooldown(now, now));
        assertFalse(SearxngSearchClient.isEndpointInCooldown(now - 1L, now));
        // Only endpoints not in cooldown should reach the request/counting path.
    }

    @Test public void searxngResponseChunkLimitIsCheckedBeforeBuffering() {
        assertTrue(SearxngSearchClient.responseChunkFitsLimit(0L, 8192, 700000L));
        assertTrue(SearxngSearchClient.responseChunkFitsLimit(691808L, 8192, 700000L));
        assertTrue(SearxngSearchClient.responseChunkFitsLimit(699999L, 1, 700000L));
        assertFalse(SearxngSearchClient.responseChunkFitsLimit(699999L, 2, 700000L));
        assertFalse(SearxngSearchClient.responseChunkFitsLimit(700001L, 0, 700000L));
        assertFalse(SearxngSearchClient.responseChunkFitsLimit(-1L, 1, 700000L));
    }

    @Test public void accessibilityButtonReflectsActualVoiceServiceState() {
        assertEquals(AccessibilityButtonState.OFF, AccessibilityButtonState.resolve(false, "off"));
        assertEquals(AccessibilityButtonState.OFF, AccessibilityButtonState.resolve(false, "ready"));
        assertEquals(AccessibilityButtonState.STARTING, AccessibilityButtonState.resolve(true, "starting"));
        assertEquals(AccessibilityButtonState.STARTING, AccessibilityButtonState.resolve(true, "loading_asr"));
        assertEquals(AccessibilityButtonState.READY, AccessibilityButtonState.resolve(true, "ready"));
    }

    @Test public void acceptsOnlyMamnunAtEnd() {
        assertTrue(VoiceTurnRules.endsWithOk("دوربین رو باز کن، ممنون"));
        assertTrue(VoiceTurnRules.endsWithOk("ممنون"));
        assertTrue(VoiceTurnRules.endsWithOk("دوربین رو باز کن اوکی"));
        assertTrue(VoiceTurnRules.endsWithOk("دوربین رو باز کن اکی"));
        assertTrue(VoiceTurnRules.endsWithOk("اوکی"));
        assertTrue(VoiceTurnRules.endsWithOk("اکی"));
        assertTrue(VoiceTurnRules.endsWithOk("چراغ را روشن کن، اوکی!"));
        assertTrue(VoiceTurnRules.endsWithOk("در را باز کن؛ اکی؟"));
        assertFalse(VoiceTurnRules.endsWithOk("ممنونم"));
        assertFalse(VoiceTurnRules.endsWithOk("ممنون دوربین رو باز کن"));
        assertFalse(VoiceTurnRules.endsWithOk("دوربین رو باز کن ممنون بعد چراغ رو روشن کن"));
        assertFalse(VoiceTurnRules.endsWithOk("اوکی چراغ را روشن کن"));
        assertFalse(VoiceTurnRules.endsWithOk("چراغ را روشن کن اوکی بعد در را ببند"));
    }

    @Test public void stripsOnlyExactTrailingMamnunConfirmation() {
        assertEquals("دوربین رو باز کن", VoiceTurnRules.stripTrailingOk("دوربین رو باز کن، ممنون"));
        assertEquals("", VoiceTurnRules.stripTrailingOk("ممنون"));
        assertEquals("دوربین رو باز کن", VoiceTurnRules.stripTrailingOk("دوربین رو باز کن اوکی"));
        assertEquals("دوربین رو باز کن", VoiceTurnRules.stripTrailingOk("دوربین رو باز کن اکی!"));
        assertEquals("", VoiceTurnRules.stripTrailingOk("اوکی"));
        assertEquals("", VoiceTurnRules.stripTrailingOk("اکی"));
        assertEquals("ممنونم", VoiceTurnRules.stripTrailingOk("ممنونم"));
        assertEquals("ممنون دوربین رو باز کن", VoiceTurnRules.stripTrailingOk("ممنون دوربین رو باز کن"));
    }

    @Test public void sleepTurnDoesNotRequireConfirmationToken() {
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی"));
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی ممنون"));
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی اوکی"));
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی اکی"));
        assertFalse(VoiceTurnRules.isSleepTurn("شب خوش رانی ممنونم"));
        assertFalse(VoiceTurnRules.isSleepTurn("ممنون شب خوش رانی"));
    }

    @Test public void acceptsOnlyExactMamnunAtEndAsAdditionalConfirmation() {
        assertTrue(VoiceTurnRules.endsWithOk("دوربین رو باز کن، ممنون"));
        assertTrue(VoiceTurnRules.endsWithOk("دوربین رو باز کن اوکی"));
        assertTrue(VoiceTurnRules.endsWithOk("دوربین رو باز کن اکی"));
        assertTrue(VoiceTurnRules.endsWithOk("ممنون"));
        assertTrue(VoiceTurnRules.endsWithOk("اوکی"));
        assertTrue(VoiceTurnRules.endsWithOk("اکی"));
        assertFalse(VoiceTurnRules.endsWithOk("ممنونم"));
        assertFalse(VoiceTurnRules.endsWithOk("ممنون دوربین رو باز کن"));
        assertFalse(VoiceTurnRules.endsWithOk("دوربین رو باز کن ممنون بعد چراغ رو روشن کن"));
    }

    @Test public void sleepTurnAcceptsOptionalTrailingConfirmation() {
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی"));
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی ممنون"));
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی اوکی"));
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی اکی"));
        assertFalse(VoiceTurnRules.isSleepTurn("شب خوش رانی ممنونم"));
        assertFalse(VoiceTurnRules.isSleepTurn("ممنون شب خوش رانی"));
    }

    @Test public void smartCommandEngineUnderstandsNaturalPersianDeviceReferences() {
        assertEquals("چراغ قوه روشن کن",
                SmartCommandEngine.normalize("اون چراغ پشت گوشی رو روشن کن"));
        assertEquals("چراغ قوه خاموش کن",
                SmartCommandEngine.normalize("فلاش موبایل رو خاموش کن"));
        assertEquals("وای فای رو روشن کن",
                SmartCommandEngine.normalize("اینترنت بی سیم رو فعال کن"));
        assertEquals("بلوتوث رو خاموش کن",
                SmartCommandEngine.normalize("بلو توث رو قطع کن"));
        assertEquals("دوربین رو باز کن",
                SmartCommandEngine.normalize("دوربین رو بیار بالا"));
    }

    @Test public void normalizationPreservesRaniAndNormalizesStandaloneRa() {
        assertEquals("رانی", PersianLanguage.normalize("رانی"));
        assertEquals("سلام رانی", PersianLanguage.normalize("سلام رانی"));
        assertEquals("کتاب رو بده", PersianLanguage.normalize("کتاب را بده"));
    }

    @Test public void memoryCommandsRequireExplicitPhrases() {
        assertEquals(MemoryCommandParser.Action.REMEMBER, MemoryCommandParser.parse("یادت باشه من قهوه دوست دارم").action);
        assertEquals("من قهوه دوست دارم", MemoryCommandParser.parse("یادت باشه من قهوه دوست دارم").value);
        assertEquals(MemoryCommandParser.Action.LIST, MemoryCommandParser.parse("چی یادت هست").action);
        assertEquals(MemoryCommandParser.Action.FORGET_ALL, MemoryCommandParser.parse("حافظه رانی رو پاک کن").action);
        assertEquals(MemoryCommandParser.Action.NONE, MemoryCommandParser.parse("سلام رانی").action);
    }

    @Test public void raniSearchCoordinatorRejectsEmptyEvidenceAndUnsafeQueries() {
        assertFalse(RaniSearchEngine.hasEvidence(null));
        assertFalse(RaniSearchEngine.hasEvidence("  "));
        assertTrue(RaniSearchEngine.hasEvidence("نتیجهٔ جست‌وجو"));
    }

    @Test public void onlineSearchRejectsPersonalOrSensitiveQueries() {
        assertTrue(SearxngSearchClient.isSafeQuery("current weather in Shiraz"));
        assertFalse(SearxngSearchClient.isSafeQuery("شماره تلفن من 09123456789"));
        assertFalse(SearxngSearchClient.isSafeQuery("داروی بیماری من چیست"));
        assertFalse(SearxngSearchClient.isSafeQuery("my private email test@example.com"));
        assertFalse(SearxngSearchClient.isSafeQuery("weather near me"));
        assertFalse(SearxngSearchClient.isSafeQuery("my car model"));
    }

    @Test public void parsesExplicitRelativeReminderCommands() {
        long now = 1000000L;
        ReminderCommandParser.Parsed p = ReminderCommandParser.parse("یادآوری کن ۱۰ دقیقه دیگه آب بخور", now);
        assertEquals(ReminderCommandParser.Action.CREATE, p.action);
        assertEquals("آب بخور", p.text);
        assertEquals(now + 600000L, p.triggerAtMillis);
        assertEquals(ReminderCommandParser.Action.LIST, ReminderCommandParser.parse("یادآوری هام چیه", now).action);
        assertEquals(ReminderCommandParser.Action.LIST, ReminderCommandParser.parse("یادآوری هام چی است", now).action);
        assertEquals(ReminderCommandParser.Action.CLEAR, ReminderCommandParser.parse("یادآوری ها رو پاک کن", now).action);
        assertEquals(ReminderCommandParser.Action.NONE, ReminderCommandParser.parse("سلام رانی", now).action);
        ReminderCommandParser.Parsed colloquial = ReminderCommandParser.parse("یادم بنداز ۵ دقیقه دیگه استراحت کن", now);
        assertEquals("استراحت کن", colloquial.text);
        assertEquals(now + 300000L, colloquial.triggerAtMillis);
        java.util.Calendar expected = java.util.Calendar.getInstance();
        expected.setTimeInMillis(now);
        expected.set(java.util.Calendar.HOUR_OF_DAY, 18);
        expected.set(java.util.Calendar.MINUTE, 30);
        expected.set(java.util.Calendar.SECOND, 0);
        expected.set(java.util.Calendar.MILLISECOND, 0);
        if (expected.getTimeInMillis() <= now) expected.add(java.util.Calendar.DAY_OF_YEAR, 1);
        ReminderCommandParser.Parsed clock = ReminderCommandParser.parse("یادآوری کن ساعت 18:30 خرید نان", now);
        assertEquals("خرید نان", clock.text);
        assertEquals(expected.getTimeInMillis(), clock.triggerAtMillis);
    }

    @Test public void sleepPhraseIsIndependentAndExact() {
        assertTrue(VoiceTurnRules.isSleepPhrase("شب خوش"));
        assertTrue(VoiceTurnRules.isSleepPhrase("شب خوش رانی"));
        assertTrue(VoiceTurnRules.isSleepPhrase("شب‌خوش رانی"));
        assertFalse(VoiceTurnRules.isSleepPhrase("بهش گفتم شب خوش رانی"));
        assertFalse(VoiceTurnRules.isSleepPhrase("شب خوش رانی، دوربین رو باز کن"));
        assertFalse(VoiceTurnRules.isSleepPhrase("شب خوش، بعداً صحبت می‌کنیم"));
    }

    @Test public void sleepTurnEndsOnExactPhraseWithoutConfirmation() {
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش"));
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی"));
        assertFalse(VoiceTurnRules.isSleepTurn("شب خوش رانی بعداً"));
        assertTrue(VoiceTurnRules.isSleepTurn("شب خوش رانی ممنون"));
        assertTrue(VoiceTurnRules.isSleepTurn("شب‌خوش رانی، اوکی!"));
    }

    @Test public void idleSleepUsesThreeMinutesOfMonotonicIdleTime() {
        assertFalse(IdleSleepPolicy.hasExpired(0L, 999999L));
        assertFalse(IdleSleepPolicy.hasExpired(1000L, 180999L));
        assertTrue(IdleSleepPolicy.hasExpired(1000L, 181000L));
        assertFalse(IdleSleepPolicy.hasExpired(5000L, 4999L));
        assertEquals(180000L, IdleSleepPolicy.IDLE_TIMEOUT_MS);
    }

    @Test public void commonPersianBitcoinPriceQuestionRequiresLiveWeb() {
        assertTrue(OfflineBrain.requiresFreshWeb("امروز قیمت بیت کوین چند دلار است؟"));
        assertTrue(OfflineBrain.requiresFreshWeb("قیمت بیت‌کوین الان چند دلاره؟"));
        assertTrue(OfflineBrain.requiresFreshWeb("Bitcoin price today in USD"));
        assertFalse(OfflineBrain.requiresFreshWeb("بیت کوین چیست؟"));
        assertFalse(OfflineBrain.requiresFreshWeb("سلام رانی"));
    }

    @Test public void newGoldPriceWordingMustReachLiveSearch() {
        assertTrue(OfflineBrain.requiresFreshWeb("قیمت جدید طلا"));
        assertTrue(OfflineBrain.requiresFreshWeb("قیمت جدید طلای ۱۸ عیار چنده؟"));
        assertTrue(OfflineBrain.requiresFreshWeb("آخرین نرخ طلا"));
        assertFalse(OfflineBrain.requiresFreshWeb("طلا چیست؟"));
        assertEquals("Iran 18 karat gold price today",
                SearchQueryTranslator.translateKnown("قیمت جدید طلا"));
        assertEquals("Iran 18 karat gold price today",
                SearchQueryTranslator.translateKnown("قیمت جدید طلای ۱۸ عیار چنده؟"));
        assertEquals("Iran 18 karat gold price today",
                SearchQueryTranslator.translateKnown("آخرین نرخ طلا"));
    }

    @Test public void bitcoinPriceQueryHasKnownEnglishSearchTranslation() {
        assertEquals("Bitcoin BTC price USD today",
                SearchQueryTranslator.translateKnown("امروز قیمت بیت کوین چند دلار است؟"));
    }

    @Test public void onlineFallbackRequiresEnabledSafeQueryAndLocalFailure() {
        assertFalse(OnlineFallbackPolicy.shouldSearch(false, true, false));
        assertFalse(OnlineFallbackPolicy.shouldSearch(true, false, false));
        assertFalse(OnlineFallbackPolicy.shouldSearch(true, true, true));
        assertTrue(OnlineFallbackPolicy.shouldSearch(true, true, false));
        assertEquals("نمی‌دونم.", OnlineFallbackPolicy.unavailableMessage());
        assertTrue(OnlineFallbackPolicy.isExecutionFailure("این برنامه روی گوشی پیدا نشد."));
        assertTrue(OnlineFallbackPolicy.isExecutionFailure("نتونستم این فرمان رو اجرا کنم."));
        assertTrue(OnlineFallbackPolicy.isExecutionFailure("برای کنترل چراغ‌قوه، اجازه دوربین لازم است."));
        assertFalse(OnlineFallbackPolicy.isExecutionFailure("چراغ‌قوه روشن شد."));
        assertFalse(OnlineFallbackPolicy.isExecutionFailure("شماره‌گیر باز شد تا خودت تماس را آغاز کنی."));
    }

    @Test public void outgoingCallUsesShortNumberFreeAnnouncementAfterSpeechMarker() {
        String contact = "__RANI_CALL_AFTER_SPEECH__:contact";
        String directNumber = "__RANI_CALL_AFTER_SPEECH__:number";
        assertTrue(DeviceActions.isCallAfterSpeechResult(contact));
        assertTrue(DeviceActions.isCallAfterSpeechResult(directNumber));
        assertFalse(DeviceActions.isCallAfterSpeechResult("مخاطب رو پیدا کردم"));
        assertEquals("مخاطب رو پیدا کردم", DeviceActions.callAnnouncement(contact));
        assertEquals("شماره رو دریافت کردم", DeviceActions.callAnnouncement(directNumber));
        assertFalse(DeviceActions.callAnnouncement(contact).matches(".*[0-9۰-۹٠-٩].*"));
        assertFalse(DeviceActions.callAnnouncement(directNumber).matches(".*[0-9۰-۹٠-٩].*"));
    }

    @Test public void offlineKnowledgeQueryDropsPersianQuestionFillersAndHasRelaxedFallback() {
        assertEquals("شیراز*", OfflineKnowledgeStore.buildMatchQuery("شیراز در کدام کشور قرار دارد؟"));
        assertEquals("تهران* AND ایران*", OfflineKnowledgeStore.buildMatchQuery("تهران، ایران کجاست"));
        assertEquals("تهران* OR ایران*", OfflineKnowledgeStore.buildFallbackMatchQuery("تهران و ایران کجاست"));
        assertNull(OfflineKnowledgeStore.buildFallbackMatchQuery("این چیست و کجا"));
    }

    @Test public void offlineKnowledgeRunsForCommonPersianParaphrases() {
        assertNotNull(OfflineKnowledge.answer("دمای جوش آب چنده؟"));
        assertNotNull(OfflineKnowledge.answer("نقطه جوش آب در سطح دریا چند درجه است؟"));
        assertNotNull(OfflineKnowledge.answer("آب خالص در فشار معمول سطح دریا چند درجه میجوشه؟"));
        assertTrue(OfflineKnowledge.answer("آب خالص در فشار معمول سطح دریا چند درجه میجوشه؟").contains("۱۰۰"));

        // Regression coverage for the short everyday wording that previously returned "نمی‌دانم".
        assertNotNull(OfflineKnowledge.answer("آب کی میجوشه؟"));
        assertNotNull(OfflineKnowledge.answer("آب کی می جوشه؟"));
        assertNotNull(OfflineKnowledge.answer("آب کی می‌جوشه؟"));
        assertTrue(OfflineKnowledge.answer("آب کی میجوشه؟").contains("۱۰۰"));
    }

    @Test public void rememberSuffixStoresOnlyContentBeforeExactTerminalPhrase() {
        MemoryCommandParser.Parsed parsed = MemoryCommandParser.parse("من سامانم و دو دختر دارم به یاد داشته باش ممنون");
        assertEquals(MemoryCommandParser.Action.REMEMBER, parsed.action);
        assertEquals("من سامانم و دو دختر دارم", parsed.value);
        assertEquals(MemoryCommandParser.Action.NONE, MemoryCommandParser.parse("به یاد داشته باش ممنون").action);
        assertEquals(MemoryCommandParser.Action.REMEMBER,
                MemoryCommandParser.parse("به یاد داشته باش من قهوه دوست دارم ممنون").action);
        assertEquals("من قهوه دوست دارم",
                MemoryCommandParser.parse("به یاد داشته باش من قهوه دوست دارم ممنون").value);
        assertEquals(MemoryCommandParser.Action.NONE,
                MemoryCommandParser.parse("من سامانم به یاد داشته باش بعداً ادامه میدم").action);
    }

    @Test public void currentAndLatestQueriesMustUseLiveSearch() {
        assertTrue(OfflineBrain.requiresFreshWeb("آخرین اخبار امروز ایران چیست"));
        assertTrue(OfflineBrain.requiresFreshWeb("قیمت امروز دلار"));
        assertTrue(OfflineBrain.requiresFreshWeb("مهم‌ترین خبرهای امروز"));
        assertTrue(OfflineBrain.requiresFreshWeb("مهمترین خبرهای امروز"));
        assertTrue(OfflineBrain.requiresFreshWeb("خبر مهم امروز"));
        assertTrue(OfflineBrain.requiresFreshWeb("latest news today"));
        assertFalse(OfflineBrain.requiresFreshWeb("دمای جوش آب چنده"));
    }

    @Test public void freshInformationNeverReturnsGenericLocalModelAnswer() {
        assertFalse(OfflineBrain.shouldReturnLocalAnswer(true,
                "سلام به روی ماهت، من اینجام؛ چه کمکی ازم برمیاد؟"));
        assertFalse(OfflineBrain.shouldReturnLocalAnswer(true, "یک پاسخ قدیمی مدل محلی"));
        assertTrue(OfflineBrain.shouldReturnLocalAnswer(false, "پایتخت ایران تهران است."));
        assertFalse(OfflineBrain.shouldReturnLocalAnswer(false, null));
    }

    @Test public void searxngHtmlFallbackExtractsOnlySafeResultLinks() {
        String html = "<article class='result'><h3 class='result_header'>"
                + "<a href='https://example.com/a'>Example &amp; Test</a></h3>"
                + "<p class='content'>Useful &amp; public snippet</p></article>";
        String parsed = SearxngSearchClient.parseHtmlResults(html);
        assertNotNull(parsed);
        assertTrue(parsed.contains("Example & Test"));
        assertTrue(parsed.contains("Useful & public snippet"));
        assertTrue(parsed.contains("https://example.com/a"));

        String unsafe = "<article class='result'><h3><a href='http://127.0.0.1/admin'>Local</a></h3></article>";
        assertNull(SearxngSearchClient.parseHtmlResults(unsafe));
    }

    @Test public void cameraCaptureCommandRequiresRecognizedCameraSurface() {
        assertTrue(RaniAccessibilityService.isCaptureRequest("عکس بگیر"));
        assertTrue(RaniAccessibilityService.isCaptureRequest("take a photo"));
        assertTrue(RaniAccessibilityService.isCameraPackageName("com.android.camera"));
        assertTrue(RaniAccessibilityService.isCameraPackageName("com.google.android.GoogleCamera"));
        assertFalse(RaniAccessibilityService.isCameraPackageName("com.android.settings"));
        assertFalse(RaniAccessibilityService.isCameraPackageName(null));
    }

    @Test public void knownPersianSearchQueriesTranslateToEnglish() {
        assertEquals("latest news today Iran",
                SearchQueryTranslator.translateKnown("آخرین اخبار امروز ایران چیست"));
        assertEquals("major world news today",
                SearchQueryTranslator.translateKnown("مهم‌ترین خبرهای امروز"));
        assertEquals("latest technology news today",
                SearchQueryTranslator.translateKnown("آخرین خبرهای فناوری امروز"));
        assertEquals("latest world news today",
                SearchQueryTranslator.translateKnown("خبرهای امروز"));
        assertEquals("Iran dollar exchange rate today",
                SearchQueryTranslator.translateKnown("قیمت دلار امروز"));
        assertNull(SearchQueryTranslator.translateKnown("یک سؤال نامرتبط"));
    }

    @Test public void bingHtmlParserExtractsSafeSearchEvidence() {
        String html = "<li class='b_algo'><h2><a href='https://news.example/story'>"
                + "Iran News &amp; Update</a></h2><p>Latest public news snippet.</p></li>";
        String parsed = BingHtmlSearchClient.parseHtmlResults(html);
        assertNotNull(parsed);
        assertTrue(parsed.contains("Iran News & Update"));
        assertTrue(parsed.contains("Latest public news snippet."));
        assertTrue(parsed.contains("https://news.example/story"));

        String unsafe = "<li class='b_algo'><h2><a href='http://127.0.0.1/admin'>Local</a></h2></li>";
        assertNull(BingHtmlSearchClient.parseHtmlResults(unsafe));
    }
    @Test public void offlineEvidenceMustBeRequiredBeforeLocalModelCanAnswer() {
        assertFalse(OfflineBrain.hasOfflineEvidence(null));
        assertFalse(OfflineBrain.hasOfflineEvidence("  "));
        assertTrue(OfflineBrain.hasOfflineEvidence("محتوای بازیابی‌شده از پایگاه دانش"));
    }

    @Test public void missingOfflineAndOnlineEvidenceMustReturnDontKnow() {
        assertEquals("نمی‌دونم.", OnlineFallbackPolicy.unavailableMessage());
        assertFalse(OnlineFallbackPolicy.shouldSearch(true, true, true));
        assertTrue(OnlineFallbackPolicy.shouldSearch(true, true, false));
    }

}
