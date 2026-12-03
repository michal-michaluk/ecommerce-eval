# Mock provider — the upstream contract the slice reads (element 09)

The simulation D8 chose: one HTTP provider that answers an offer, and the delivery-time-configuration the
estimate walks. The slice reads nothing else. Nothing here is a real catalog or a real carrier — it is
the seeded stand-in that makes the page and the calculation runnable, and whose goldens pin the wire
shape the real integration must satisfy later.

```bash
prove validate prototypes/mock-provider.prove.md
prove run prototypes/mock-provider.prove.md --config prototypes/prove.yaml --env local --format json
```

**vars:**
- base_url: http://127.0.0.1:8090

## 1. An offer is answered whole

**HTTP request: GET {{base_url}}/offers/17215270927**

**response:**
Status: 200

```json response
{
  "identity": {
    "offer_number": "17215270927",
    "title": "UGREEN Hub Adapter Stacja Revodok USB-C Do 3xUSB USB-C HDMI 4K 30Hz PD 100W",
    "brand": { "name": "UGREEN", "verified": false },
    "condition": "new",
    "breadcrumb": ["Allegro", "Elektronika", "Komputery", "Urządzenia sieciowe", "Huby USB"]
  },
  "variants": {
    "attributes": ["Kolor/Wzór", "Liczba portów"],
    "selected": ["Kolor/Wzór#1", "Liczba portów#5"],
    "offered": 14
  },
  "price": { "current": "85,67", "prior": null, "badge": "SMART" },
  "availability": "available",
  "seller": { "name": "Oficjalny sklep UGREEN", "account_type": "company", "recommends": "99,5" },
  "fulfilment": { "warehouse": "WAW-1", "custom_order": false }
}
```

## 2. An out-of-stock offer is answered, not refused

**HTTP request: GET {{base_url}}/offers/OUT-0001**

**response:**
Status: 200

```json response
{
  "identity": { "offer_number": "OUT-0001", "title": "seeded out-of-stock offer" },
  "price": { "current": "19,99", "prior": null, "badge": null },
  "availability": "outOfStock",
  "seller": { "name": "seeded seller", "account_type": "company", "recommends": null },
  "fulfilment": { "warehouse": "WAW-1", "custom_order": false }
}
```

## 3. An unknown offer is refused, not invented

**HTTP request: GET {{base_url}}/offers/does-not-exist**

**response:**
Status: 404

```json response
{ "code": "OFFER_NOT_FOUND", "offer_number": "does-not-exist" }
```

## 4. The configuration is answered as configuration, never as a measurement

**HTTP request: GET {{base_url}}/delivery-time-configuration?country=PL**

**response:**
Status: 200

```json response
{
  "version": 1,
  "country": "PL",
  "time_zone": "Europe/Warsaw",
  "granularity": "calendar_date",
  "quantile": "p50",
  "cap": "none",
  "weekend_days": ["SAT", "SUN"],
  "holidays": ["2026-11-11", "2026-12-24", "2026-12-25", "2026-12-26"],
  "default_lane": { "carrier": "DPD", "service": "standard" },
  "default_delivery_zone": "PL-domestic",
  "cutoffs": [
    { "warehouse": "WAW-1", "carrier": "DPD", "service": "standard", "time": "17:50" },
    { "warehouse": "WAW-1", "carrier": "DPD", "service": "smart", "time": "18:00" },
    { "warehouse": "KRK-1", "carrier": "INPOST", "service": "locker", "time": "15:00" }
  ],
  "transit": [
    { "carrier": "DPD", "service": "standard", "delivery_zone": "PL-domestic", "days": 1, "source": "configuration" },
    { "carrier": "DPD", "service": "smart", "delivery_zone": "PL-domestic", "days": 1, "source": "configuration" },
    { "carrier": "INPOST", "service": "locker", "delivery_zone": "PL-domestic", "days": 2, "source": "configuration" },
    { "carrier": "DPD", "service": "standard", "delivery_zone": "PL-remote", "days": 2, "source": "configuration" }
  ]
}
```

## 5. An unconfigured country is refused with a reason the estimate can carry

**HTTP request: GET {{base_url}}/delivery-time-configuration?country=XX**

**response:**
Status: 404

```json response
{ "code": "NO_CONFIGURATION", "country": "XX" }
```
