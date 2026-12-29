#!/usr/bin/env python3
"""Probe public SearXNG JSON endpoints before RANI integration.

This checks reachability from the GitHub Actions runner, not from the POCO F3
or the user's Iranian mobile network. A passing result is only a candidate
for a later on-device/network-specific test.
"""
from __future__ import annotations

import json
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

CANDIDATES = (
    "https://priv.au",
    "https://search.rhscz.eu",
    "https://searx.rhscz.eu",
    "https://searx.ononoki.org",
    "https://searxng.eshnetwork.space",
    "https://anonsearch.win",
)
QUERIES = (
    ("fa", "آزمایش موتور جستجوی رانی"),
    ("en", "SearXNG JSON search API test"),
)
TIMEOUT_SECONDS = 12


def probe_instance(base_url: str) -> tuple[bool, list[str]]:
    messages: list[str] = []
    successful_queries = 0
    for language, query in QUERIES:
        params = urlencode({"q": query, "format": "json", "language": language, "safesearch": 1})
        url = f"{base_url.rstrip('/')}/search?{params}"
        request = Request(
            url,
            headers={
                "Accept": "application/json",
                "User-Agent": "RANI-AI-SearXNG-preflight/1.0",
            },
        )
        started = time.monotonic()
        try:
            with urlopen(request, timeout=TIMEOUT_SECONDS) as response:
                status = response.status
                content_type = response.headers.get("Content-Type", "")
                payload = response.read(2_000_000)
            elapsed = time.monotonic() - started
            if status != 200:
                messages.append(f"{language}: HTTP {status} ({elapsed:.1f}s)")
                continue
            data = json.loads(payload.decode("utf-8"))
            results = data.get("results") if isinstance(data, dict) else None
            if not isinstance(results, list):
                messages.append(f"{language}: response has no JSON results array ({content_type})")
                continue
            successful_queries += 1
            messages.append(f"{language}: JSON OK, {len(results)} results, {elapsed:.1f}s")
        except HTTPError as exc:
            messages.append(f"{language}: HTTP {exc.code}")
        except (URLError, TimeoutError) as exc:
            messages.append(f"{language}: network error: {exc}")
        except (UnicodeDecodeError, json.JSONDecodeError, ValueError) as exc:
            messages.append(f"{language}: invalid JSON: {exc}")
        except Exception as exc:  # report unexpected endpoint/probe failures
            messages.append(f"{language}: probe error: {type(exc).__name__}: {exc}")
    return successful_queries == len(QUERIES), messages


def main() -> int:
    passed = 0
    print("SearXNG pre-integration probe — GitHub runner network only")
    for base_url in CANDIDATES:
        ok, messages = probe_instance(base_url)
        print(f"\n[{ 'PASS' if ok else 'FAIL' }] {base_url}")
        for message in messages:
            print(f"  - {message}")
        passed += int(ok)
    print(f"\nSummary: {passed}/{len(CANDIDATES)} instances passed both Persian and English JSON probes.")
    print("Do not integrate based on this probe alone; repeat from the target phone/network.")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
