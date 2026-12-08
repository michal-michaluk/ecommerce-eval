# 0601 — Money: an integer one digit finer than the currency, and a total that never subtracts a discount

**Zoom L4 — money and pricing.** Money in this domain is **not** a decimal, never negative, never converted and
never rounded inside a calculation. It is a `long` count of units **one digit finer than the currency's minor
unit** — for PLN, a tenth of a grosz, so `99,89 zł` is `99890`. The extra digit exists so a discount can be
computed without losing precision; nothing is rounded until an amount leaves the service.

```mermaid
flowchart TD
  subgraph IN["one row of a basket — LastKnown"]
    CP["currentPrice<br/>already net of the percentage<br/>(catalogue flattened it)"]
    DS["discount<br/>a positive amount, Kind.discount<br/>reported beside the price"]
  end

  COUNTED{"counted?<br/>selected AND<br/>availability != unavailable"}

  subgraph CALC["BasketPriceCalculation.calculate(basket, channel)"]
    PV["productValue = Σ currentPrice × quantity"]
    DV["discountValue = Σ discount × quantity"]
    DEL["delivery = rateFor(channel) × distinct sellers<br/>zero when nothing is counted"]
    TOT["totalWithDelivery = productValue + delivery"]
  end

  CP --> COUNTED
  COUNTED -->|yes| PV
  COUNTED -->|yes| DV
  COUNTED -->|yes| DEL
  PV --> TOT
  DEL --> TOT
  PV --> OUT["Totals(productValue, discountValue,<br/>delivery, totalWithDelivery)"]
  DV --> OUT
  TOT --> OUT
```

## The four amounts, and the one that does not enter the total

| Amount | How it is computed | Where it appears |
|---|---|---|
| `productValue` | Σ `currentPrice × quantity` over **counted** rows | reported |
| `discountValue` | Σ `discount × quantity` over counted rows, carried as `Kind.discount` | reported **beside** the product value |
| `delivery` | one rate per **distinct seller** among counted rows; `0` when nothing is counted | reported |
| `totalWithDelivery` | `productValue + delivery` | the number the basket is worth |

```java
return new Totals(productValue, discountValue, deliveryValue, productValue.plus(deliveryValue));
```

`services/shopping/src/main/java/shop/shopping/basket/BasketPriceCalculation.java:18-43`

Consequence a reader will get wrong: **the server never subtracts the discount**. `discountValue` is a fact about
the rows — the catalogue already flattened the percentage into `currentPrice` — so adding the two would double
count it. The "struck price" is a rendering decision, not an arithmetic one.

## The invariants that make the amount safe

| Invariant | What it refuses | Evidence |
|---|---|---|
| amounts are `long`, never floating point | a rounding error is not representable | `services/shopping/src/main/java/shop/shopping/money/Money.java:9` |
| an amount is never negative | `AMOUNT_NEGATIVE` on construction | `services/shopping/src/main/java/shop/shopping/money/Money.java:22-25` |
| `charge` and `discount` are different kinds | `plus` refuses to add across kinds through `ensureSameKind` — a discount is never a negative charge | `services/shopping/src/main/java/shop/shopping/money/Money.java:56-66`, `services/shopping/src/main/java/shop/shopping/money/Money.java:115-119` |
| one currency per basket | an offer in another currency is refused, never converted; the basket's currency is decided once | `services/shopping/src/main/resources/application.yml:28-33` |
| multiplication is checked | `AMOUNT_OUT_OF_RANGE`, never a silent overflow | `services/shopping/src/main/java/shop/shopping/money/Money.java:48-56` |
| a quantity below 1 is refused | `QUANTITY_NOT_POSITIVE` | `services/shopping/src/main/java/shop/shopping/money/Money.java:44-46` |

## Delivery: a rate per seller, not per basket

```mermaid
flowchart LR
  ROWS["counted rows"] --> SELLERS["distinct sellers<br/>(a shipment per seller)"]
  SELLERS --> N["n shipments"]
  N --> RATE["rateFor(channel, currency)<br/>default 9990 = 9,99 zł"]
  RATE --> MUL["rate × n"]
  CH["channel"] -->|"SMART"| FREE["0 — the only thing that makes<br/>delivery free is how the customer arrived"]
  FREE --> MUL
  MUL --> DELIVERY["delivery amount"]
```

- there is **no free-delivery threshold**: `docs/shopping/business/02-glossary.md:58-63`.
- the default rate is **9 990 fine units per seller shipment = 9,99 zł**, free on the SMART channel — one unit is a
  tenth of a grosz, so 9 990 / 1 000 = 9,99: `services/shopping/src/main/resources/application.yml:38-42`,
  `services/shopping/src/main/java/shop/shopping/money/Money.java:40-42`.
- the browsing page and the basket consume **one** rate table, so they cannot quote two prices:
  `services/shopping/src/main/resources/application.yml:34-37`.
- the **checkout has a second table** and it wins: the chosen method's charge replaces the handover's delivery rate —
  `ALLEGRO_ONE_BOX` `0` (struck `10 490`), `COURIER` `14 990` = 14,99 zł:
  `services/shopping/src/main/resources/application.yml:50-64`,
  `services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:21-29`.

## The three places money changes shape downstream

| Step | What happens to the amount | Evidence |
|---|---|---|
| handover | the four totals cross as **stored content**, part of the digest — a handover of unchanged content keeps its revision | `services/shopping/src/main/java/shop/shopping/handover/Handover.java:65-74` |
| delivery choice | the chosen method's charge **replaces** the handover's delivery rate; the movement is reported as a difference (`same`/`cheaper`/`dearer`), never as a refusal | `services/shopping/src/main/java/shop/shopping/checkout/CheckoutRepricing.java:21-29` |
| payment | the confirmation's amount is compared with the checkout's total in **fine units, exactly**; only the method crosses into the order | `docs/shopping/business/02-glossary.md:229-231` |
| fulfilment | **nothing**: the order carries no money, and no amount field exists in its kernel | `docs/system/01-purpose-and-scope.md:21` |