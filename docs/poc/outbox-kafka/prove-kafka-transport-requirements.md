# What a Kafka transport in `prove` has to express

> **Resolved.** `prove` 1.1.x now ships a Kafka driver, and the publication contracts are back inside
> the `.prove.md` documents: there is no runner left: each document carries its own `prove run` line and the
> token is its only `--var` (14 steps across three documents). What is left of this note is the reasoning that produced the requirement —
> and the two constructs that were not obvious: a tombstone is the four bytes `null` (a `json` golden
> literally `null`, and an empty payload does **not** match it), and a step sees only records produced
> after the run's high watermark, so a document with several records must filter by body.

Written for the session adding `src/transport/kafka.rs` to `prove` (transport SPI,
`docs/specs/prove/13-transport-spi.md`). Every item below is a claim the ecommerce publication
contract already makes; the bash gate that used to live in `docs/specs/publishing/prototypes/` existed only because a prove
step could not say these; it is deleted.

## The claims, as they are made today

| Claim | Today (bash) | Wanted (prove) |
|---|---|---|
| a record landed on the aggregate's topic | `kafka-dump-log.sh --print-data-log` on the topic's segment, then text parsing (not the console consumer: it prints `null` for a tombstone *and* for an empty value, which is the distinction we need) | `**Kafka expect:** basket` with a body golden |
| its key is the aggregate id captured from the HTTP response | compare `Offset:<n>\t<key>\t<value>` field 2 with the prove capture | `**capture basketId:** $.baskets[0].basketId` then the step asserts `key == {{basketId}}` |
| its value is the whole designed document | byte compare of the value field | body golden, as HTTP already does |
| **the value is null** (a tombstone), not empty | `kafka-dump-log.sh` text, `valueSize: -1` vs `0` | the body golden must be able to say "null" and to distinguish it from `""` |
| an empty value is not a tombstone | same | same |
| the topic is compacted | `kafka-configs.sh --describe`, string match on `cleanup.policy` | `**Kafka expect:** basket` + a config assertion, or a separate `**Kafka config:**` step |
| a later save did not publish anything | offset baseline, then re-read the last offset | "no new record for key K since the previous step" — see below |
| the sidecar caught up before we read | poll until `outbox` has no unpublished row | a bounded wait: read with a timeout instead of sleeping in the test |

## The four properties that decide the design

1. **Reading is asynchronous.** The row commits, the WAL decodes, the sidecar publishes: ~1 s. A step
   must poll until the expected record appears, bounded by the step's `**timeout:**`, and fail with a
   quotable message when it does not. `**NATS expect:**` already has this problem and this bound.
2. **"No new record" needs a before/after.** `BAS-14/BAS-15` assert that an unchanged save published
   nothing. That is a comparison against the topic's previous state, not a single read: the step needs
   either an offset baseline captured earlier, or a statement like "no record for key K above offset N".
   Without it the claim degenerates into "a record exists", which is a false green.
3. **Null must be a first-class golden.** Kafka's tombstone is a null *value*; `""` is an empty
   document. A consumer that prints `null` for both would hide a real bug — the ecommerce transport
   distinguishes them end to end (`valueSize -1` vs `0`) and the contract must keep doing so.
4. **Compaction is topic config, not a record.** It belongs in a step that reads broker configuration
   and compares a key/value, not in a body golden.

## What would let us delete the bash gate

Minimum for the eight claims above:

- `**Kafka expect:** <topic> [key: {{var}}]` with a body golden, `**ignore:**` and `**capture:**` like
  HTTP, a bounded wait, and a way to express "null value";
- an offset/position baseline so a step can say "nothing new since step N";
- a config assertion (`cleanup.policy=compact`) — a separate verb or a modifier on the expect step;
- the broker address from `prove.yaml`'s environment (`env.<name>.drivers.kafka`), because the address
  is environment data, not document data.

With those, the publication contract becomes one document per aggregate, `prove run` is the runner,
and no runner script exists at all.
