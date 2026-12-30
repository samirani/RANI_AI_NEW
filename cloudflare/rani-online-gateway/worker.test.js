import test from "node:test";
import assert from "node:assert/strict";
import worker from "./worker.js";

const originalFetch = globalThis.fetch;
const token = "test-client-token";

test.afterEach(() => { globalThis.fetch = originalFetch; });

test("health endpoint returns readiness without secrets", async () => {
  const response = await worker.fetch(new Request("https://worker.example/health"), {});
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.ok, true);
  assert.deepEqual(body.providers, ["brave", "exa"]);
  assert.equal("BRAVE_API_KEY" in body, false);
});

test("search rejects missing or invalid client token", async () => {
  const response = await worker.fetch(new Request("https://worker.example/search", {
    method: "POST", headers: { "content-type": "application/json" },
    body: JSON.stringify({ query: "weather today" })
  }), { RANI_CLIENT_TOKEN: token, BRAVE_API_KEY: "brave-key" });
  assert.equal(response.status, 401);
});

test("Brave is primary and returns normalized source data", async () => {
  let calls = 0;
  globalThis.fetch = async (input) => {
    calls++;
    assert.match(String(input), /api\.search\.brave\.com/);
    return new Response(JSON.stringify({ web: { results: [{
      title: "Weather today", url: "https://weather.example/today",
      description: "Current forecast", page_age: "2 hours ago"
    }] } }), { status: 200, headers: { "content-type": "application/json" } });
  };
  const response = await worker.fetch(new Request("https://worker.example/search", {
    method: "POST", headers: { authorization: "Bearer " + token, "content-type": "application/json" },
    body: JSON.stringify({ query: "weather today", language: "en", max_results: 5 })
  }), { RANI_CLIENT_TOKEN: token, BRAVE_API_KEY: "brave-key", EXA_API_KEY: "exa-key" });
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.provider, "brave");
  assert.equal(body.results[0].url, "https://weather.example/today");
  assert.equal(calls, 1);
});

test("Exa is used when Brave has no usable results", async () => {
  const hosts = [];
  globalThis.fetch = async (input) => {
    const host = new URL(String(input)).hostname;
    hosts.push(host);
    if (host === "api.search.brave.com") return new Response("{}", { status: 429 });
    return new Response(JSON.stringify({ results: [{
      title: "Search result", url: "https://exa.example/page", highlights: ["Relevant text"]
    }] }), { status: 200, headers: { "content-type": "application/json" } });
  };
  const response = await worker.fetch(new Request("https://worker.example/search", {
    method: "POST", headers: { authorization: "Bearer " + token, "content-type": "application/json" },
    body: JSON.stringify({ query: "public technology news", language: "en" })
  }), { RANI_CLIENT_TOKEN: token, BRAVE_API_KEY: "brave-key", EXA_API_KEY: "exa-key" });
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.provider, "exa");
  assert.deepEqual(hosts, ["api.search.brave.com", "api.exa.ai"]);
});

test("obvious private data is blocked before provider requests", async () => {
  let called = false;
  globalThis.fetch = async () => { called = true; throw new Error("must not call upstream"); };
  const response = await worker.fetch(new Request("https://worker.example/search", {
    method: "POST", headers: { authorization: "Bearer " + token, "content-type": "application/json" },
    body: JSON.stringify({ query: "شماره تلفن من 09123456789" })
  }), { RANI_CLIENT_TOKEN: token, BRAVE_API_KEY: "brave-key" });
  assert.equal(response.status, 422);
  assert.equal(called, false);
});
