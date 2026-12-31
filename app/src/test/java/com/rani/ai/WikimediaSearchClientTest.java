package com.rani.ai;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class WikimediaSearchClientTest {
    @Test
    public void parsesPersianMediaWikiSearchResultsIntoBoundedEvidence() {
        String json = "{\"query\":{\"search\":["
                + "{\"title\":\"آب\",\"snippet\":\"آب در دمای <b>۱۰۰ درجه</b> می‌جوشد.\"},"
                + "{\"title\":\"نقطه جوش\",\"snippet\":\"دمای جوش مایع.\"}]}}";
        String evidence = WikimediaSearchClient.parseSearchResponse(json, "fa");
        assertNotNull(evidence);
        assertTrue(evidence.contains("آب"));
        assertTrue(evidence.contains("۱۰۰ درجه"));
        assertTrue(evidence.contains("https://fa.wikipedia.org/wiki/"));
    }

    @Test
    public void parsesEnglishResultsWithEnglishWikiLinks() {
        String json = "{\"query\":{\"search\":[{\"title\":\"Boiling point\","
                + "\"snippet\":\"Temperature at which a liquid boils.\"}]}}";
        String evidence = WikimediaSearchClient.parseSearchResponse(json, "en");
        assertNotNull(evidence);
        assertTrue(evidence.contains("https://en.wikipedia.org/wiki/"));
    }

    @Test
    public void rejectsEmptyMalformedAndUnusableResults() {
        assertNull(WikimediaSearchClient.parseSearchResponse("", "fa"));
        assertNull(WikimediaSearchClient.parseSearchResponse("{bad json", "fa"));
        assertNull(WikimediaSearchClient.parseSearchResponse("{\"query\":{\"search\":[]}}", "fa"));
        assertFalse(RaniSearchEngine.hasEvidence(
                WikimediaSearchClient.parseSearchResponse("{\"query\":{\"search\":[{}]}}", "fa")));
    }
}
