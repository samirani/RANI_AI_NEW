# RANI Online Search Gateway

This is a small Cloudflare Worker that keeps Brave and Exa provider keys off the Android device and public repository.

## Required secrets

Create a Brave Search API key and an Exa API key (or configure only one provider initially). Then, from this directory:

```sh
npx wrangler login
npx wrangler secret put BRAVE_API_KEY
npx wrangler secret put EXA_API_KEY
npx wrangler secret put RANI_CLIENT_TOKEN
npx wrangler deploy
```

Use a long random value for `RANI_CLIENT_TOKEN` (at least 32 random bytes). Keep it private. After deployment, copy the Worker URL and the same client token into RANI's Settings → Online search gateway. RANI encrypts the token with Android Keystore before saving it.

## Protect the public endpoint

Before using the gateway, create a Cloudflare rate-limiting rule for this Worker route:

- Route: `/search*`
- Threshold: start at 30 requests per minute per source IP
- Action: block or managed challenge
- Keep the `/health` route available for a basic health check.

The Worker also requires Bearer-token authentication, caps query length/results, filters obvious personal data, times out each provider independently, and tries Exa if Brave fails or returns no usable results.

## API behavior

- `GET /health`: readiness metadata (does not reveal keys).
- `POST /search`: JSON body `{"query":"...","language":"fa","max_results":5}`.
- Response: `{"provider":"brave|exa","results":[{"title":"...","url":"https://...","snippet":"...","published":"..."}]}`.

Brave Search is primary. Exa Search is fallback. The Android app passes only the user's current safe query after local knowledge/model processing has not produced an adequate answer. Raw provider keys are never sent to the app.

## Deployment boundary

Committing these files does **not** deploy the Worker or create provider accounts/keys. A Cloudflare account and provider credentials are required. Do not paste provider API keys into GitHub, chat, source code, or the APK. The app gateway URL/token remain blank until the Worker is actually deployed.
