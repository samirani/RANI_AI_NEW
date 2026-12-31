package com.rani.ai;

/**
 * Testable online fallback boundary: search evidence must reach the on-device answerer.
 * No raw evidence is returned to the UI when search or answer generation fails.
 */
final class OnlineSearchFlow {
    interface SearchProvider { String search(String query) throws Exception; }
    interface EvidenceEnricher { String enrich(String evidence) throws Exception; }
    interface AnswerGenerator { String answer(String query, String evidence) throws Exception; }

    private OnlineSearchFlow() {}

    static String resolve(String query, SearchProvider search, EvidenceEnricher enricher,
                          AnswerGenerator answerer) {
        if (query == null || query.trim().isEmpty() || search == null || answerer == null) {
            return OnlineFallbackPolicy.unavailableMessage();
        }
        final String evidence;
        try {
            evidence = search.search(query);
        } catch (Exception ignored) {
            return OnlineFallbackPolicy.unavailableMessage();
        }
        if (!RaniSearchEngine.hasEvidence(evidence)) {
            return OnlineFallbackPolicy.unavailableMessage();
        }

        String enriched = evidence;
        if (enricher != null) {
            try {
                String candidate = enricher.enrich(evidence);
                if (RaniSearchEngine.hasEvidence(candidate)) enriched = candidate;
            } catch (Exception ignored) {
                // Keep the already-valid search evidence if optional page enrichment fails.
            }
        }
        try {
            String answer = answerer.answer(query, enriched);
            return answer == null || answer.trim().isEmpty()
                    ? OnlineFallbackPolicy.unavailableMessage() : answer.trim();
        } catch (Exception ignored) {
            return OnlineFallbackPolicy.unavailableMessage();
        }
    }
}
