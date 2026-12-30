package com.rani.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public class DateQuestionResolverTest {
    @Test public void recognizesFullAndColloquialDateQuestions() {
        assertTrue(DateQuestionResolver.isDateQuestion("امروز چندمه؟"));
        assertTrue(DateQuestionResolver.isDateQuestion("امروز چه تاریخی؟"));
        assertTrue(DateQuestionResolver.isDateQuestion("تاریخ امروز چیه"));
        assertTrue(DateQuestionResolver.isDateQuestion("امروز تاریخ چنده؟"));
        assertTrue(DateQuestionResolver.isDateQuestion("تاریخ الان چنده؟"));
        assertTrue(DateQuestionResolver.isDateQuestion("امروز چه تاریخیه؟"));
        assertTrue(DateQuestionResolver.isDateQuestion("امروز چه روزیه؟"));
        assertTrue(DateQuestionResolver.isDateQuestion("چندمه؟"));
    }

    @Test public void doesNotClassifyUnrelatedQuestionsAsDateQuestions() {
        assertFalse(DateQuestionResolver.isDateQuestion("پایتخت ژاپن کجاست؟"));
        assertFalse(DateQuestionResolver.isDateQuestion("چند تا دختر دارم؟"));
    }

    @Test public void recognizesGreetingOnlyWhenTheUserActuallyGreets() {
        assertTrue(DateQuestionResolver.isGreetingQuestion("سلام رانی"));
        assertFalse(DateQuestionResolver.isGreetingQuestion("امروز چه تاریخی؟"));
    }

    @Test public void rejectsGenericGreetingAsAnAnswerToAnOrdinaryQuestion() {
        assertTrue(DateQuestionResolver.isGenericGreeting("سلام کاکو! رانی آماده‌ست؛ چی کار کنیم؟"));
        assertTrue(DateQuestionResolver.isGenericGreeting("سلام به روی ماهت ❤️"));
        assertFalse(DateQuestionResolver.isGenericGreeting("امروز چهارشنبه، ۱۰ دی ۱۴۰۵ است."));
        assertFalse(DateQuestionResolver.isGenericGreeting(null));
    }
    @Test public void colloquialGenericGreetingIsRejectedAsAnswerToQuestions() {
        assertTrue(DateQuestionResolver.isGenericGreeting("به به رانی آمادست بگو ببینم چه خبر"));
        assertTrue(DateQuestionResolver.isGenericGreeting("رانی آماده است، بگو ببینم چه خبر"));
        assertFalse(DateQuestionResolver.isGenericGreeting("قیمت طلای ۱۸ عیار امروز ..."));
    }

    @Test public void greetingMustBeStandaloneNotACommandPrefix() {
        assertTrue(DateQuestionResolver.isGreetingQuestion("سلام"));
        assertTrue(DateQuestionResolver.isGreetingQuestion("سلام رانی"));
        assertFalse(DateQuestionResolver.isGreetingQuestion("سلام، چراغ قوه را روشن کن"));
        assertFalse(DateQuestionResolver.isGreetingQuestion("درود، با نفس تماس بگیر"));
        assertFalse(DateQuestionResolver.isGreetingQuestion("سلام، راهنمای قابلیت‌ها را بگو"));
    }
    @Test public void smallTalkMustNotSwallowNewsQuestions() {
        assertTrue(DateQuestionResolver.isSmallTalkQuestion("چه خبر؟"));
        assertTrue(DateQuestionResolver.isSmallTalkQuestion("سلام، خوبی؟"));
        assertTrue(DateQuestionResolver.isSmallTalkQuestion("چطوری رانی"));
        assertFalse(DateQuestionResolver.isSmallTalkQuestion("امروز چه خبرهای مهمی هست؟"));
        assertFalse(DateQuestionResolver.isSmallTalkQuestion("آخرین اخبار امروز ایران چیست؟"));
        assertFalse(DateQuestionResolver.isSmallTalkQuestion("قیمت جدید طلا چنده؟"));
        assertFalse(OfflineBrain.requiresFreshWeb("امروز چه خبرهای مهمی هست؟") == false);
    }

}
