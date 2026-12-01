#!/usr/bin/env python3
"""Walk checkout-api.prove.md steps 1-16 by hand and print every answer's status and refusal code.

Why this exists: a `prove` report carries statuses, not bodies. The single 24-step run asserts the
happy path, so `PAYMENT_UNAVAILABLE`, `PAYMENT_DECLINED`, `PAYMENT_AMOUNT_MISMATCH`, `PRICE_CHANGED`
and `DELIVERY_METHOD_NOT_FEASIBLE` reach it only under a fault profile, and reading *which* refusal
came back from the body is what the profile evidence needs (element 07 §Failure, 08 RULE-3, 09 M2).
The requests are the contract's own — same paths, same bodies, same order — so the statuses this
prints are the statuses the steps would see.

    python3 scripts/prove-fault-walk.py                     # against 127.0.0.1:8082
    python3 scripts/prove-fault-walk.py --base-url http://…  # another target
    python3 scripts/prove-fault-walk.py --retry <basket> <revision>   # DoD32's identical retry

`--retry` re-issues one confirm that a walk already refused, twice: the first answer is the order the
frozen `orderHash` creates, the second is fulfilment's `200 duplicate`. Same basket, same revision, so
the body is the stored one — that is DoD32's "byte-identical retry that follows" (element 12
§Idempotency, RULE-12), and the walk prints the `--retry` line to paste once the far side is back.

Tokens come from `.agents/runtime/tokens.env`, minted by `run-apps auth`. One process serves one
walk: the offer fixture answers from a per-read queue (`offer-fixture.yaml`, `reads: 9`), so restart
the deployment between two walks, exactly as between two contract runs.
"""
import argparse
import json
import pathlib
import sys
import urllib.error
import urllib.request

TOKENS = pathlib.Path(__file__).resolve().parents[3] / ".agents/runtime/tokens.env"

RECIPIENT = {
    "name": "Celina Klient",
    "phone": "+48504773082",
    "address": {"street": "Żwirki i Wigury 7/9", "city": "Wrocław", "postalCode": "54-621", "country": "PL"},
    "invoice": {"needed": True, "buyerName": "Bottega sp. z o.o.", "nip": "8992740123"},
}
POINT = {"kind": "PICKUP_POINT", "pointId": "POINT-WRO-001"}


def customer_token() -> str:
    for line in TOKENS.read_text().splitlines():
        if line.startswith("export SHOPPING_CUSTOMER_TOKEN="):
            return line.split("=", 1)[1].strip("'")
    raise SystemExit(f"no SHOPPING_CUSTOMER_TOKEN in {TOKENS} — run `run-apps auth`")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--base-url", default="http://127.0.0.1:8082")
    parser.add_argument("--retry", nargs=2, metavar=("BASKET", "REVISION"),
                        help="re-issue a refused confirm twice and print what each answer carries")
    options = parser.parse_args()
    base, token = options.base_url, customer_token()

    def call(method, path, body=None):
        data = None if body is None else json.dumps(body).encode()
        request = urllib.request.Request(base + path, data=data, method=method)
        request.add_header("Authorization", "Bearer " + token)
        if data is not None:
            request.add_header("Content-Type", "application/json")
        try:
            with urllib.request.urlopen(request, timeout=40) as response:
                return response.status, json.loads(response.read() or b"{}")
        except urllib.error.HTTPError as refusal:
            try:
                return refusal.code, json.loads(refusal.read() or b"{}")
            except ValueError:
                return refusal.code, {}

    def show(step, answer, keys=("error", "reasons", "missing", "methodCode", "confirmed", "total")):
        status, body = answer
        print(f"{step}: {status} {json.dumps({k: body[k] for k in keys if k in body}, ensure_ascii=False)}", flush=True)
        return body

    if options.retry:
        basket, revision = options.retry[0], int(options.retry[1])
        for attempt in ("retry 1", "retry 2"):
            status, body = call("POST", f"/checkouts/{basket}/confirmation", {"revision": revision})
            order = body.get("order", {})
            fulfilment = order.get("fulfilment", {})
            print(f"{attempt}: {status} orderHash={order.get('orderHash')} placedAt={order.get('placedAt')} "
                  f"processingId={fulfilment.get('processingId')} duplicate={fulfilment.get('duplicate')}", flush=True)
        return 0

    status, baskets = call("GET", "/baskets")
    if status != 200 or not baskets.get("baskets"):
        raise SystemExit(f"GET /baskets → {status}: the walk needs the basket step 1 creates")
    basket = baskets["baskets"][0]["basketId"]
    print(f"1: {status} basket={basket}", flush=True)

    show("2 clear", call("PATCH", f"/baskets/{basket}/items", {"scope": "all", "quantity": None}))
    show("3 add OF-1001", call("PATCH", f"/baskets/{basket}/items/OF-1001", {"quantity": 1}))
    show("4 add OF-1002", call("PATCH", f"/baskets/{basket}/items/OF-1002", {"quantity": 1}))
    revision = show("5 handover", call("PATCH", f"/baskets/{basket}/checkout"))["revision"]
    status, view = call("GET", f"/checkouts/{basket}")
    options = [{k: option[k] for k in ("methodCode", "feasible", "reason")} for option in view["deliveryOptions"]]
    print(f"6 view: {status} state={view.get('state')} options={json.dumps(options)}", flush=True)
    show("7 confirm unfinished", call("POST", f"/checkouts/{basket}/confirmation", {"revision": revision}))
    show("8 stale revision", call("POST", f"/checkouts/{basket}/confirmation", {"revision": 1}))
    show("9 no revision", call("POST", f"/checkouts/{basket}/confirmation", {}))
    show("10 unknown method", call("PATCH", f"/checkouts/{basket}/delivery",
                                  {"methodCode": "INPOST_LOCKER", "location": POINT}))
    show("11 point without id", call("PATCH", f"/checkouts/{basket}/delivery",
                                     {"methodCode": "ALLEGRO_ONE_BOX", "location": {"kind": "PICKUP_POINT"}}))
    show("12 choose delivery", call("PATCH", f"/checkouts/{basket}/delivery",
                                   {"methodCode": "ALLEGRO_ONE_BOX", "location": POINT}))
    show("13 invoice without nip", call("PATCH", f"/checkouts/{basket}/recipient",
                                       {**RECIPIENT, "invoice": {"needed": True, "buyerName": "Bottega sp. z o.o."}}))
    show("14 recipient without phone", call("PATCH", f"/checkouts/{basket}/recipient",
                                           {k: v for k, v in RECIPIENT.items() if k != "phone"}))
    show("15 recipient", call("PATCH", f"/checkouts/{basket}/recipient", RECIPIENT))
    show("16 confirm", call("POST", f"/checkouts/{basket}/confirmation", {"revision": revision}))
    print(f"retry when the far side is back: --retry {basket} {revision}", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
