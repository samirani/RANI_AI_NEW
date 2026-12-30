#!/usr/bin/env python3
"""Probe the same SearXNG JSON/HTML and DuckDuckGo paths used by RANI.

Results describe only the GitHub runner network. A passing result is not proof
that the user's phone or mobile carrier can reach the same public endpoints.
"""
from __future__ import annotations

import html
import json
import re
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

CANDIDATES = (
    "https://search.chocolatemoo53.com",
    "https://search.lumy.live",
    "https://search.pi.vps.pw",
    "https://search.canine.tools",
    "https://searxng.canine.tools",
    "https://searx.oloke.xyz",
    "https://searxng.website",
    "https://opnxng.com",
    "https://searx.party",
    "https://searx.ononoki.org",
)
QUERIES = (
    ("fa", "آزمایش موتور جستجوی رانی"),
    ("en", "SearXNG JSON search API test"),
)
TIMEOUT_SECONDS = 6


def parse_searx_html(payload: bytes) -> int:
    text = payload.decode("utf-8", errors="replace")
    if any(marker in text.lower() for marker in ("anomaly-modal", "challenge-form", "captcha")):
        return 0
    articles = re.findall(
        r"""(?is)<article\b[^>]*class=['"][^'"]*result[^'"]*['"][^>]*>(.*?)</article>""",
        text,
    )
    count = 0
    for article in articles:
        for href, title in re.findall(
            r"""(?is)<a\b[^>]*href=['"]([^'"]+)['"][^>]*>(.*?)</a>""",
            article,
        ):
            clean_title = html.unescape(re.sub(r"(?is)<[^>]+>", " ", title)).strip()
            if href.startswith("https://") and clean_title:
                count += 1
                break
    return count


def probe_instance(base_url: str) -> tuple[bool, list[str]]:
    messages: list[str] = []
    successful_queries = 0
    for language, query in QUERIES:
        started = time.monotonic()
        params = urlencode({"q": query, "format": "json", "language": language, "safesearch": 1})
        json_url = f"{base_url.rstrip('/')}/search?{params}"
        json_ok = False
        try:
            request = Request(
                json_url,
                headers={"Accept": "application/json", "User-Agent": "RANI-AI-SearXNG-preflight/1.0"},
            )
            with urlopen(request, timeout=TIMEOUT_SECONDS) as response:
                data = json.loads(response.read(2_000_000).decode("utf-8"))
            results = data.get("results") if isinstance(data, dict) else None
            if isinstance(results, list) and results:
                messages.append(f"{language}: JSON OK, {len(results)} results")
                json_ok = True
        except HTTPError as exc:
            messages.append(f"{language}: JSON HTTP {exc.code}")
        except (URLError, TimeoutError) as exc:
            messages.append(f"{language}: JSON network error: {exc}")
        except (UnicodeDecodeError, json.JSONDecodeError, ValueError) as exc:
            messages.append(f"{language}: JSON unavailable: {exc}")
        except Exception as exc:
            messages.append(f"{language}: JSON probe error: {type(exc).__name__}: {exc}")

        if json_ok:
            successful_queries += 1
            continue

        # Public instances often disable JSON but still provide normal HTML.
        html_url = f"{base_url.rstrip('/')}/search?" + urlencode(
            {"q": query, "language": language, "safesearch": 1}
        )
        try:
            request = Request(
                html_url,
                headers={
                    "Accept": "text/html,application/xhtml+xml",
                    "User-Agent": "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36",
                },
            )
            with urlopen(request, timeout=TIMEOUT_SECONDS) as response:
                count = parse_searx_html(response.read(2_000_000))
            if count:
                successful_queries += 1
                messages.append(f"{language}: HTML fallback OK, {count} results")
            else:
                messages.append(f"{language}: HTML fallback had no parseable safe results")
        except HTTPError as exc:
            messages.append(f"{language}: HTML fallback HTTP {exc.code}")
        except (URLError, TimeoutError) as exc:
            messages.append(f"{language}: HTML fallback network error: {exc}")
        except Exception as exc:
            messages.append(f"{language}: HTML fallback probe error: {type(exc).__name__}: {exc}")
        elapsed = time.monotonic() - started
        if elapsed > TIMEOUT_SECONDS * 2 + 1:
            messages.append(f"{language}: exceeded expected time budget ({elapsed:.1f}s)")
    return successful_queries == len(QUERIES), messages


def probe_duckduckgo() -> tuple[bool, list[str]]:
    messages: list[str] = []
    passed = 0
    for language, query in QUERIES:
        address = "https://html.duckduckgo.com/html/?" + urlencode({"q": query, "kl": "wt-wt"})
        request = Request(
            address,
            headers={
                "User-Agent": "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36",
                "Accept": "text/html,application/xhtml+xml",
                "Accept-Language": "fa-IR,fa;q=0.9,en;q=0.8",
                "Referer": "https://html.duckduckgo.com/",
            },
        )
        try:
            with urlopen(request, timeout=TIMEOUT_SECONDS) as response:
                text = response.read(650_000).decode("utf-8", errors="replace")
            if any(marker in text.lower() for marker in ("anomaly-modal", "challenge-form", "captcha")):
                messages.append(f"{language}: challenge/captcha")
                continue
            anchors = re.findall(
                r"""(?is)<a\b([^>]*)href=['"]([^'"]+)['"][^>]*>(.*?)</a>""",
                text,
            )
            results = [item for item in anchors if "result__a" in item[0] and item[1].startswith("https://")]
            if results:
                passed += 1
                messages.append(f"{language}: HTML OK, {len(results)} results")
            else:
                messages.append(f"{language}: no parseable result links")
        except HTTPError as exc:
            messages.append(f"{language}: HTTP {exc.code}")
        except (URLError, TimeoutError) as exc:
            messages.append(f"{language}: network error: {exc}")
        except Exception as exc:
            messages.append(f"{language}: probe error: {type(exc).__name__}: {exc}")
    return passed == len(QUERIES), messages



ALT_PROVIDERS = (
    ("Bing", "https://www.bing.com/search?", "q", r"""(?is)<li\b[^>]*class=['"][^'"]*b_algo[^'"]*['"][^>]*>(.*?)</li>"""),
    ("Yahoo", "https://search.yahoo.com/search?", "p", r"""(?is)<div\b[^>]*class=['"][^'"]*algo[^'"]*['"][^>]*>(.*?)</div>"""),
    ("Google", "https://www.google.com/search?", "q", r"""(?is)<div\b[^>]*class=['"][^'"]*MjjYud[^'"]*['"][^>]*>(.*?)</div>"""),
    ("Brave", "https://search.brave.com/search?", "q", r"""(?is)<div\b[^>]*class=['"][^'"]*snippet[^'"]*['"][^>]*>(.*?)</div>"""),
    ("Mojeek", "https://www.mojeek.com/search?", "q", r"""(?is)<li\b[^>]*class=['"][^'"]*result[^'"]*['"][^>]*>(.*?)</li>"""),
)


def probe_alternative_html() -> tuple[int, list[str]]:
    messages: list[str] = []
    passed = 0
    for name, endpoint, query_param, block_pattern in ALT_PROVIDERS:
        language_passes = 0
        for language, query in QUERIES:
            address = endpoint + urlencode({query_param: query})
            request = Request(
                address,
                headers={
                    "User-Agent": "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131.0 Safari/537.36",
                    "Accept": "text/html,application/xhtml+xml",
                    "Accept-Language": "fa-IR,fa;q=0.9,en;q=0.8",
                },
            )
            try:
                with urlopen(request, timeout=TIMEOUT_SECONDS) as response:
                    page = response.read(1_500_000).decode("utf-8", errors="replace")
                lower = page.lower()
                if any(marker in lower for marker in ("captcha", "unusual traffic", "automated queries", "verify you are human")):
                    messages.append(f"{name}/{language}: challenge or captcha")
                    continue
                blocks = re.findall(block_pattern, page)
                found = False
                for block in blocks:
                    anchors = re.findall(
                        r"""(?is)<a\b[^>]*href=['"]([^'"]+)['"][^>]*>(.*?)</a>""",
                        block,
                    )
                    for href, title in anchors:
                        clean_title = html.unescape(re.sub(r"(?is)<[^>]+>", " ", title)).strip()
                        if href.startswith("https://") and clean_title:
                            found = True
                            break
                    if found:
                        break
                if found:
                    language_passes += 1
                    messages.append(f"{name}/{language}: HTML results parsed")
                else:
                    messages.append(f"{name}/{language}: no parseable result block")
            except HTTPError as exc:
                messages.append(f"{name}/{language}: HTTP {exc.code}")
            except (URLError, TimeoutError) as exc:
                messages.append(f"{name}/{language}: network error: {exc}")
            except Exception as exc:
                messages.append(f"{name}/{language}: probe error: {type(exc).__name__}: {exc}")
        if language_passes == len(QUERIES):
            passed += 1
    return passed, messages

def main() -> int:
    passed = 0
    print("SearXNG JSON/HTML and DuckDuckGo pre-integration probe — GitHub runner network only")
    for base_url in CANDIDATES:
        ok, messages = probe_instance(base_url)
        print(f"\n[{'PASS' if ok else 'FAIL'}] {base_url}")
        for message in messages:
            print(f"  - {message}")
        passed += int(ok)
    ddg_ok, ddg_messages = probe_duckduckgo()
    print(f"\n[{'PASS' if ddg_ok else 'FAIL'}] DuckDuckGo HTML fallback")
    for message in ddg_messages:
        print(f"  - {message}")
    passed += int(ddg_ok)
    alternative_passed, alternative_messages = probe_alternative_html()
    print(f"\nAlternative HTML engines: {alternative_passed}/{len(ALT_PROVIDERS)} passed both languages")
    for message in alternative_messages:
        print(f"  - {message}")
    passed += alternative_passed
    print(f"\nSummary: {passed}/{len(CANDIDATES) + 1 + len(ALT_PROVIDERS)} providers passed both Persian and English probes.")
    print("This is GitHub-runner evidence only; repeat from the target phone/network.")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
