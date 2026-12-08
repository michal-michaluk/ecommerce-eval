# Outbox → Kafka — contracts (P5)

## 1. `outbox` table (owned by Liquibase, read by the relay)

Liquibase is the only owner of this DDL. The relay **checks** that the table exists at start
(`SELECT to_regclass('outbox')`) and exits with a quotable error if the service's migration has not
run — it never creates or alters the table. The shape is the library's, so the relay's queries work
against it unchanged:

```sql
CREATE TABLE IF NOT EXISTS outbox (
    id           BIGSERIAL PRIMARY KEY,
    topic        TEXT        NOT NULL,
    msg_key      TEXT        NOT NULL DEFAULT '',
    payload      BYTEA       NOT NULL,
    headers      JSONB       NOT NULL DEFAULT '{}',
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ,
    attempts     INT         NOT NULL DEFAULT 0,
    last_error   TEXT
);
CREATE INDEX IF NOT EXISTS outbox_pending_idx ON outbox (id) WHERE published_at IS NULL;
```

| Column | Meaning | Written by |
|---|---|---|
| `topic` | Kafka topic = aggregate name | service |
| `msg_key` | Kafka record key = aggregate id | service |
| `payload` | UTF-8 JSON of the `*Message` record | service |
| `headers` | reserved, `{}` | service |
| `published_at` | set by the relay in the same tx as the mark | relay |
| `attempts`, `last_error` | incremented by the relay on each failed publish | relay |

## 2. `KafkaIntegration` (one per write slice)

```java
@Component
class KafkaIntegration {

    static final String TOPIC = "basket";

    private final Outbox outbox;

    @EventListener
    public void on(Basket basket) {
        outbox.append(TOPIC, basket.basketId().value(), BasketMessage.from(basket));
    }

    record BasketMessage(String basketId, String customerId, String currency, String state,
                         List<Line> lines, long revision) {
        static BasketMessage from(Basket basket) { … }
        record Line(String offerId, int quantity, boolean selected) { … }
    }
}
```

Rules it obeys: adapter, not a service (`integration.publish-in-adapter`); synchronous, in the
caller's transaction (`integration.synchronous-in-transaction`); one row per changed save
(`integration.publish-only-on-change`); message carries everything a consumer needs
(`integration.payload-complete`); package-private, nested record, no banned name suffix.

## 3. Topics

| Service | Aggregate | Topic | Key | Value |
|---|---|---|---|---|
| fulfillment | `OrderFulfillmentProcess` | `fulfillment-process` | `processingId.value()` | `ProcessingMessage` |
| fulfillment | `ParcelEditor` | `parcel` | `parcelId.value()` | `ParcelMessage` |
| shopping | `BasketEditor` | `basket` | `basketId.value()` | `BasketMessage` |
| catalog | `OfferEditor` | `offer` | `offerId` | `OfferMessage` — **not in this increment**: the aggregate lives on `feat/catalog-service` |

All are declared with `cleanup.policy=compact`, `partitions=1` (one partition keeps per-key order
trivially; raise it and keys still co-locate).

## 4. Relay configuration (one file per service)

```yaml
dsn: postgres://…/<service database>
brokers: catalog-kafka.catalog.svc.cluster.local:9092
batch: 100
interval: 1s
topics:
  - name: fulfillment-process
    partitions: 1
  - name: parcel
    partitions: 1
```

## 5. Operational contract

| Concern | Rule |
|---|---|
| replicas | exactly **one** relay per service — the library's order guarantee is per instance |
| topic creation | the relay creates a missing topic at start; it never alters an existing one; a missing `outbox` table stops it before Kafka is touched |
| failure | a failed publish stops the batch (`StopOnError`), leaves the row unpublished, retries on the next tick |
| monitoring | `SELECT count(*) FROM outbox WHERE published_at IS NULL` is the lag; `max(attempts)` is the poison signal |
