# Scenarios — business decisions as data, asserted by the tests that own them

| File | What it is | Read by |
|---|---|---|
| `ready-for-delivery.md` | element 08's decision table (DT-08) as ten cases: the order's state, whether everything is in the box, whether a carrier identity exists, and the verdict the table answers | `ReadyForDeliveryDecisionTest` (JUnit 5 `@ParameterizedTest`) |

A file here is **not** an HTTP scenario. It is a decision table written as data: the rows a business person would read, in
the service's own words (`noParcel`, `notPacked`, `onHold`, `positionsOpen`, `pastHandover`, `grant`, `noOp`). The Java test
carries the cases into the decision and asserts one verdict per case — the table is the specification, the test is the runner,
and neither restates the other.

That split is why a pure decision belongs here rather than on a route: **two of DT-08's rows cannot be reached by a running
order** (`positionsOpen` exists only in a test, `pastHandover` needs the carrier's last leg), and a data document states what
a service cannot construct.

## Running

```bash
./gradlew test                                        # the whole suite, this test included — no flags
./gradlew test --tests '*ReadyForDeliveryDecisionTest*' -Pprove=/path/to/prove   # only to override the binary
```

`prove` is this service's dependency the way `hurl`, `mvn` and `npm` are: install it once (`cargo install --path
cli/prove --locked` in this workspace) and the suite takes it from `PATH`. `ProveBinary` names the binary it used in every
failure; `PROVE_BIN` and `-Pprove=<path>` (forwarded as `-Dfulfillment.prove.binary`) are the overrides.

`docs/scenarios/` is a declared input of the `test` task: editing a table re-runs the suite instead of leaving it up-to-date.
A non-zero `prove cases` exit, an unreadable envelope or an empty `data` array fails the class — a table that stopped being
read is never a silently green suite.

## Writing one

- One `**example …:**` holds the shape of a case (state, allPacked, parcel), one `**cases of …:**` lists the rows, and one
  `**expected:**` table states the answer per case — prove's data-driven labels, not a second copy of the table.
- State the order's state in the wire's words (`readyForDelivery`), not the enum's; the runner maps them once, in one place.
- Prose that is not a case belongs to no step: keep it in the file's `# ` title block, and keep a step as the case set's
  carrier.
- Cover **every** row of the table, including the ones a running service cannot reach, and say in the row's description why
  the row exists.
