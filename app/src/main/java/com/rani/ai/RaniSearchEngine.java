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

        // Always check the installed/offline federated knowledge sources first,
        // including for current-news and price questions. Only a genuine offline miss
        // may proceed to public internet search adapters.
        for (String retrievalQuery : KnowledgeQueryPlanner.variants(userQuery)) {
            String knowledge = FederatedKnowledgeSources.search(retrievalQuery);
            if (hasEvidence(knowledge)) return knowledge;
        }

        String evidence = SearxngSearchClient.search(context, userQuery);
        if (hasEvidence(evidence)) return evidence;

        evidence = DuckDuckGoHtmlSearchClient.search(userQuery);
        if (hasEvidence(evidence)) return evidence;

        String translated = SearchQueryTranslator.translateKnown(userQuery);
        if (translated == null || translated.trim().isEmpty()) {
            translated = LocalLanguageEngine.translateSearchQuery(context, userQuery);
        }
        if (translated == null || translated.trim().isEmpty()) return null;

        evidence = BingHtmlSearchClient.search(translated);
        return hasEvidence(evidence) ? evidence : null;
    }

    static boolean hasEvidence(String evidence) {
        return evidence != null && !evidence.trim().isEmpty();
    }
}
