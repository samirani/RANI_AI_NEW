package com.rani.ai;

import android.content.Context;

/**
 * Local-first, no-provider-key online search coordinator.
 *
 * Search adapters are deliberately isolated here so a single provider failure does not
 * prevent the remaining public search paths from being attempted. Results are untrusted
 * evidence and must be summarized by the on-device language model before being shown.
 */
public final class RaniSearchEngine {
    private RaniSearchEngine() {}

    /** Returns compact search evidence, or null when every public path is unavailable. */
    public static String search(Context context, String userQuery) {
        if (context == null || userQuery == null || userQuery.trim().isEmpty()) return null;
        if (!SearxngSearchClient.isSafeQuery(userQuery)) return null;

        // Offline knowledge has already been checked by OfflineBrain. Search the
        // persistent on-device public-page index first; it avoids network latency
        // for material RANI has already fetched and safely indexed.
        String evidence = null;
        try {
            evidence = InternetSearchIndex.search(context, userQuery);
        } catch (Exception ignored) { }
        if (hasEvidence(evidence)) return evidence;

        // Optional self-hosted YaCy peer. It is tried first when a valid HTTPS
        // endpoint has been configured; no fictitious/default server is assumed.
        evidence = YaCySearchClient.search(context, userQuery);
        if (hasEvidence(evidence)) return evidence;

        // Keep the existing public no-key adapters as temporary fallback until
        // a real YaCy server is deployed and its Persian results are validated.
        evidence = SearxngSearchClient.search(context, userQuery);
        if (hasEvidence(evidence)) return evidence;

        evidence = DuckDuckGoHtmlSearchClient.search(userQuery);
        if (hasEvidence(evidence)) return evidence;

        String translated = SearchQueryTranslator.translateKnown(userQuery);
        if (translated == null || translated.trim().isEmpty()) {
            translated = LocalLanguageEngine.translateSearchQuery(context, userQuery);
        }
        if (translated != null && !translated.trim().isEmpty()) {
            evidence = BingHtmlSearchClient.search(translated);
            if (hasEvidence(evidence)) return evidence;
        }

        // Always allow the Persian encyclopedia path even when local query translation
        // is unavailable; English Wikipedia is attempted only when translation exists.
        evidence = WikimediaSearchClient.search(userQuery, translated);
        return hasEvidence(evidence) ? evidence : null;
    }

    static boolean hasEvidence(String evidence) {
        return evidence != null && !evidence.trim().isEmpty();
    }
}
