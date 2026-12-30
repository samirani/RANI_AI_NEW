/**
 * RANI Online Search Gateway (Cloudflare Worker)
 *
 * Required Worker secrets:
 *   BRAVE_API_KEY
 *   EXA_API_KEY
 *   RANI_CLIENT_TOKEN
 *
 * Deploy this Worker separately; never put provider keys in the Android app or repository.
 * Add a Cloudflare rate-limiting rule for /search (recommended: 30 requests/minute per IP).
 */
const JSON_HEADERS = { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" };

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") {
      return json({ ok: true, service: "rani-online-gateway", providers: ["brave", "exa"] }, 200);
    }
    if (url.pathname !== "/search" || request.method !== "POST") {
      return json({ error: "not_found" }, 404);
    }
    if (!env.RANI_CLIENT_TOKEN || !env.BRAVE_API_KEY && !env.EXA_API_KEY) {
      return json({ error: "gateway_not_configured" }, 503);
    }
    const authorization = request.headers.get("authorization") || "";
    if (!constantTimeEqual(authorization, "Bearer " + env.RANI_CLIENT_TOKEN)) {
      return json({ error: "unauthorized" }, 401);
    }
    let body;
    try { body = await request.json(); } catch { return json({ error: "invalid_json" }, 400); }
    const query = typeof body.query === "string" ? body.query.trim() : "";
    if (!query || query.length > 500 || query.split(/\s+/).length > 75) {
      return json({ error: "invalid_query" }, 400);
    }
    if (looksSensitive(query)) return json({ error: "privacy_filter" }, 422);
    const maxResults = Math.max(1, Math.min(5, Number(body.max_results) || 5));
    const language = body.language === "fa" ? "fa" : "en";
    let results = [];
    let provider = "";
    if (env.BRAVE_API_KEY) {
      results = await attempt(signal => braveSearch(query, language, maxResults, env.BRAVE_API_KEY, signal));
      if (results.length) provider = "brave";
    }
    // A provider timeout, 4xx/5xx, malformed payload, or empty result set must not block Exa.
    if (!results.length && env.EXA_API_KEY) {
      results = await attempt(signal => exaSearch(query, maxResults, env.EXA_API_KEY, signal));
      if (results.length) provider = "exa";
    }
    if (!results.length) return json({ error: "no_results", provider: "none", results: [] }, 502);
    return json({ provider, results }, 200);
  }
};

async function attempt(operation) {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 8000);
  try { return await operation(controller.signal); }
  catch { return []; }
  finally { clearTimeout(timeout); }
}

async function braveSearch(query, language, count, key, signal) {
  const endpoint = new URL("https://api.search.brave.com/res/v1/web/search");
  endpoint.searchParams.set("q", query);
  endpoint.searchParams.set("count", String(count));
  endpoint.searchParams.set("search_lang", language);
  endpoint.searchParams.set("country", language === "fa" ? "IR" : "ALL");
  const response = await fetch(endpoint, {
    headers: { "Accept": "application/json", "X-Subscription-Token": key },
    signal
  });
  if (!response.ok) return [];
  const data = await response.json();
  const items = data && data.web && Array.isArray(data.web.results) ? data.web.results : [];
  return items.slice(0, count).map(item => ({
    title: clean(item.title, 220),
    url: safeUrl(item.url),
    snippet: clean(item.description, 1000),
    published: clean(item.page_age || item.age || "", 80)
  })).filter(item => item.title && item.url && item.snippet);
}

async function exaSearch(query, count, key, signal) {
  const response = await fetch("https://api.exa.ai/search", {
    method: "POST",
    headers: { "content-type": "application/json", "x-api-key": key },
    body: JSON.stringify({ query, type: "auto", numResults: count, contents: { highlights: true } }),
    signal
  });
  if (!response.ok) return [];
  const data = await response.json();
  const items = Array.isArray(data.results) ? data.results : [];
  return items.slice(0, count).map(item => ({
    title: clean(item.title, 220),
    url: safeUrl(item.url),
    snippet: clean(Array.isArray(item.highlights) ? item.highlights.join(" ") : item.text || "", 1000),
    published: clean(item.publishedDate || "", 80)
  })).filter(item => item.title && item.url && item.snippet);
}

function safeUrl(value) {
  try {
    const u = new URL(value);
    if (u.protocol !== "https:" || u.username || u.password || isPrivateHost(u.hostname)) return "";
    return u.toString();
  } catch { return ""; }
}
function isPrivateHost(host) {
  const h = host.toLowerCase();
  return h === "localhost" || h.endsWith(".localhost") || h === "127.0.0.1" ||
    h === "::1" || /^10\./.test(h) || /^192\.168\./.test(h) ||
    /^172\.(1[6-9]|2\d|3[01])\./.test(h);
}
function looksSensitive(q) {
  return /(?:\+?\d[\d\s().-]{8,}\d)|[\w.+-]+@[\w.-]+\.[A-Za-z]{2,}|(?:my private|my password|شماره تلفن من|رمز عبور من|اطلاعات شخصی من)/i.test(q);
}
function clean(value, max) {
  return String(value || "").replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").trim().slice(0, max);
}
function constantTimeEqual(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}
function json(value, status) {
  return new Response(JSON.stringify(value), { status, headers: JSON_HEADERS });
}
