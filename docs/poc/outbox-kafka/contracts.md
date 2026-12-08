# Outbox → Kafka — contracts (P5)

## 1. `outbox` table (owned by Liquibase, read by the relay)

Liquibase is the only owner of this DDL. The sidecar **checks** that the table and the publication
exist at start and exits with a quotable error otherwise — it never creates or alters either. Shape
after `0017`/`0006` (index) and `0018`/`0007` (`payload` nullable for tombstones):

```sql
CREATE TABLE IF NOT EXISTS outbox (
    id           BIGSERIAL PRIMARY KEY,
    topic        TEXT        NOT NULL,
    msg_key      TEXT        NOT NULL DEFAULT '',
    payload      BYTEA,          -- NULL = tombstone
    headers      JSONB       NOT NULL DEFAULT '{}',
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ,
    attempts     INT         NOT NULL DEFAULT 0,
    last_error   TEXT
);
CREATE INDEX IF NOT EXISTS outbox_latest_idx ON outbox (topic, msg_key, id DESC);
```

| Column | Meaning | Written by |
|---|---|---|
| `topic` | Kafka topic = aggregate name | service |
| `msg_key` | Kafka record key = aggregate id | service |
| `payload` | UTF-8 JSON of the `*Message`; **`NULL` = tombstone** | service |
| `headers` | reserved, `{}` | service |
| `published_at`, `attempts`, `last_error` | **vestigial** — the CDC sidecar acks with the slot's LSN, nothing writes them | nobody |

The row is **deleted in the same transaction that inserts it**: logical decoding carries both
records, so the WAL publishes the insert while the table stays empty. Nothing reads the table.

## 2. `KafkaIntegration` (one per write slice)

```java
@Component
class KafkaIntegration {

    static final String TOPIC = "basket";

    private final Outbox outbox;

    @EventListener
    public void handle(Basket snapshot) {
        if (snapshot.state() == BasketState.archived) {
            outbox.delete(TOPIC, snapshot.basketId().value());
            return;
        }
        outbox.append(TOPIC, snapshot.basketId().value(), BasketMessage.from(snapshot));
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

**The snapshot decides the record type**, not a second event: an `archived` snapshot is a tombstone
(`payload = NULL`), anything else is a snapshot record. A consumer therefore never sees
`state: "archived"` on the topic — the key is gone. "Changed" is decided in the aggregate: a re-read
that leaves the basket's content identical is not a change, even though the stored `readAt` moves.

## 3. Topics

| Service | Aggregate | Topic | Key | Value |
|---|---|---|---|---|
| fulfillment | `OrderFulfillmentProcess` | `fulfillment-process` | `processingId.value()` | `ProcessingMessage` |
| fulfillment | `ParcelEditor` | `parcel` | `parcelId.value()` | `ParcelMessage` |
| shopping | `BasketEditor` | `basket` | `basketId.value()` | `BasketMessage` |
| catalog | `OfferEditor` | `offer` | `offerId` | `OfferMessage` — **not in this increment**: the aggregate lives on `feat/catalog-service` |

All are declared with `cleanup.policy=compact`, `partitions=1` (one partition keeps per-key order
trivially; raise it and keys still co-locate).

## 4. Sidecar configuration (one file per service)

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
| replicas | exactly **one** sidecar per service database — a replication slot has a single active reader |
| topic existence | the sidecar does not create topics; they are declared in its config and must exist |
| failure | a publish error stops the process; the slot replays from the last ack on restart (at least once) |
| monitoring | replication lag from `pg_replication_slots.confirmed_flush_lsn` vs `pg_current_wal_lsn()` — the table is always empty, so it cannot report lag |
| tombstone | `payload IS NULL` → Kafka null value (`valueSize: -1`); an empty `payload` stays a normal empty record |
