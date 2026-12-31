#!/usr/bin/env python3
"""Informational live probe for the no-key Persian/English Wikimedia search fallback."""
import json
import sys
import urllib.parse
import urllib.request

CASES = [
    ("fa", "https://fa.wikipedia.org/w/api.php", "نقطه جوش آب"),
    ("en", "https://en.wikipedia.org/w/api.php", "boiling point of water"),
]


def probe(language: str, endpoint: str, query: str) -> bool:
    params = {
        "action": "query",
        "list": "search",
        "srsearch": query,
        "format": "json",
        "formatversion": "2",
        "utf8": "1",
        "srlimit": "5",
    }
    url = endpoint + "?" + urllib.parse.urlencode(params)
    request = urllib.request.Request(
        url,
        headers={
            "Accept": "application/json",
            "User-Agent": "RANI-AI/1.0 (GitHub Actions diagnostic probe)",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=8) as response:
            if response.status != 200:
                print(f"{language}: HTTP {response.status}")
                return False
            payload = json.loads(response.read(450_001).decode("utf-8"))
        results = payload.get("query", {}).get("search", [])
        valid = any(
            isinstance(item, dict)
            and (str(item.get("title", "")).strip() or str(item.get("snippet", "")).strip())
            for item in results
        )
        print(f"{language}: {'PASS' if valid else 'FAIL'}; parsed_results={len(results)}")
        return valid
    except Exception as exc:  # Network/provider failures are diagnostic, not CI code failures.
        print(f"{language}: ERROR {type(exc).__name__}: {exc}")
        return False


def main() -> int:
    outcomes = [probe(*case) for case in CASES]
    passed = sum(outcomes)
    print(f"Wikimedia live probe: {passed}/{len(CASES)} language endpoints returned parseable results.")
    return 0 if passed == len(CASES) else 1


if __name__ == "__main__":
    sys.exit(main())
