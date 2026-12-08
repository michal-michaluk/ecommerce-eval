#!/usr/bin/env python3
"""Preflight: every answer the video claims, read through the same viewer the recording uses.

A `401` where a `200` is expected means the customer token expired — run `run-apps auth`,
never record over it. The viewer's own page is always 200; the cluster's status is the badge
it renders.
"""

import html
import re
import sys
import urllib.request

VIEWER = sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8099"
SHOPPING = "/api?p="
ANON = "/anon?p="
PROVIDER = "/provider?p="

CHECKS = [
    (SHOPPING + "%2Fcatalog%2Felektronika%3Fpage%3D1%26sort%3Drelevance", 200,
     ['"total": 2000', '"pages": 34', '"item_count": 2']),
    (SHOPPING + "%2Fcatalog%2Felektronika%3Fpage%3D1%26sort%3Dmost-liked", 200,
     ['"state": "listed_default_order"']),
    (SHOPPING + "%2Fcatalog%2Felektronika%3Fpage%3D1%26page_size%3D120", 200, ['"pages": 17']),
    (SHOPPING + "%2Fcatalog%2Felektronika%3Fpage%3D99", 404, ['"error": "PAGE_OUT_OF_RANGE"']),
    (ANON + "%2Fcatalog%2Felektronika%3Fpage%3D1", 401, []),
    (SHOPPING + "%2Fsearch%3Fq%3DiPhone%2Bcharger%26page%3D1%26sort%3Drelevance", 200,
     ['"total": 2000', '"query": "iPhone charger"']),
    (SHOPPING + "%2Fsearch%3Fq%3DiPhone%2Bcharger%26stan%3Dnowe%26page%3D1", 200,
     ['"total": 1916', '"value": "nowe"']),
    (SHOPPING + "%2Fsearch%3Fq%3DiPhone%2Bcharger%26stan%3Du%C5%BCywane%26page%3D1", 404,
     ['"error": "NO_RESULTS"', '"value": "używane"']),
    (SHOPPING + "%2Fsearch%3Fq%3D%26page%3D1", 422, ['"error": "QUERY_REQUIRED"']),
    (SHOPPING + "%2Foffers%2F17215270927%3Fconfirm_at%3D2026-12-02T17%3A40", 200,
     ['"eta_date": "2026-12-03"', '"line_shown": true', '"cutoff": "kup do 18:00"']),
    (SHOPPING + "%2Foffers%2F17215270927", 200, ['"eta_date": "2026-12-07"', '"line_shown": true']),
    (SHOPPING + "%2Foffers%2FOUT-0001", 200, ['"line_shown": false', '"reason": "OUT_OF_STOCK"']),
    (SHOPPING + "%2Foffers%2F00000000000", 404, ['"error": "OFFER_NOT_FOUND"']),
    (ANON + "%2Foffers%2F17215270927", 401, []),
    (PROVIDER + "%2Foffers%2FOUT-0001", 200, ['"units": 0', '"availability": "outOfStock"']),
    (PROVIDER + "%2Fdelivery-time-configuration%3Fcountry%3DXX", 404,
     ['"code": "NO_CONFIGURATION"']),
    (PROVIDER + "%2Fsearch%3Fq%3DiPhone%2Bcharger%26stan%3Dodnowione", 200, ['"total": 0']),
    ("/goldens", 200, ['"deliveryEstimate goldens": 13', '"eta_date \\"2026-12-03\\"": 10',
                       '"the retired range \\"today+2 … today+4\\"": 0']),
]

failures = 0
for path, status, needles in CHECKS:
    markup = urllib.request.urlopen(VIEWER + path, timeout=180).read().decode()
    badge = re.search(r'class="badge \w+">(\d+)<', markup)
    rendered = html.unescape(re.sub(r"<[^>]+>", "", markup))
    got = int(badge.group(1)) if badge else None
    missing = [needle for needle in needles if needle not in rendered]
    if got == status and not missing:
        print(f"ok   {path} -> {status}")
    else:
        failures += 1
        print(f"FAIL {path} -> {got}, expected {status}; missing {missing}")

runner = html.unescape(
    re.sub(r"<[^>]+>", "", urllib.request.urlopen(VIEWER + "/runner", timeout=180).read().decode())
)
steps = len(re.findall(r"http request (?:GET|PATCH|POST) \S+ \.\.\. ok", runner))
if runner.count("exit=0") == 1 and steps == 21:
    print("ok   /runner -> 21 steps ok, exit=0")
else:
    failures += 1
    print(f"FAIL /runner -> {steps} step lines ok, exit=0 seen {runner.count('exit=0')} times")

gate = html.unescape(
    re.sub(r"<[^>]+>", "", urllib.request.urlopen(VIEWER + "/gate", timeout=180).read().decode())
)
if gate.count("QUALITY GATE PASSED") == 1 and gate.count("exit=0") == 1 and "checking 9 stories" in gate:
    print("ok   /gate -> 9 stories, QUALITY GATE PASSED, exit=0")
else:
    failures += 1
    print("FAIL /gate -> the gate did not print QUALITY GATE PASSED over 9 stories with exit=0")

sys.exit(1 if failures else 0)
