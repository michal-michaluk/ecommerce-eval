# 0608 — There is no resolve endpoint: the resume command is the close

**Zoom L4 — issues, hold and resume.** An issue is an append-only record with exactly one mutable fact, `closedAt`, and
that fact is written by the **resume command of the processing** — never by the dashboard, never by a warehouse or
carrier signal. The exception stream is therefore two commands: `POST …/issues` records the gap and holds the order,
`POST …/hold/resume` names the gaps it vouches for and lifts the hold only when nothing remains open.

```mermaid
flowchart TD
  REPORT["POST /processing/{id}/issues<br/>kind, productNumber"] --> H{"HoldDecision REPORT_ISSUE"}
  H -->|"H1 picking or packed"| GRANT["issue recorded<br/>heldState := state, state := onHold<br/>IssueReported + HoldPlaced"]
  H -->|"H2 already onHold"| SECOND["issue recorded<br/>no second hold event"]
  H -->|"H3 pending or assigned"| NS["409 NOT_STARTED"]
  H -->|"H4 readyForDelivery or delivered"| PH["409 PAST_HANDOVER"]
  RESUME["POST …/hold/resume<br/>closedIssueIds"] --> R{"HoldDecision RESUME_HOLD"}
  R -->|"H5 nothing left open"| LIFT["named issues get closedAt<br/>state := heldState<br/>OrderResumed"]
  R -->|"H6 something still open"| IR["409 ISSUES_REMAIN<br/>openIssues count"]
  R -->|"H7 not on hold"| NOOP["200, nothing changes"]
```

## The two commands, and the one field that moves

| Command | Body | Writes | Answers |
|---|---|---|---|
| report an issue | `kind`, `productNumber` — nothing else | a new immutable `FulfillmentIssue`, open; `IssueReported`; `HoldPlaced` when the hold is granted | `201` with the snapshot plus `issueId` |
| resume | `{ "closedIssueIds": ["ISS-2026-0031"] }` | `closedAt` on each **named** issue, `state := heldState`, `heldState := null`; `OrderResumed` | `200` with the snapshot plus `closedIssueIds` |

`services/fulfillment/src/main/java/shop/fulfillment/processing/ReportIssue.java:5`, `services/fulfillment/src/main/java/shop/fulfillment/processing/ResumeHold.java:7-11`,
`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderFulfillmentProcess.java:90-100`, `:204-211`, `services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingService.java:57-70`,
`services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingSnapshot.java:24-26`.

| Guard on the resume | Refusal |
|---|---|
| the named id must be an issue of **this** processing | `ISSUE_UNKNOWN` → `404` |
| the count left open after the closes decides the verdict | `409 ISSUES_REMAIN` |
| a named id already closed is simply not reported back | `closedIssueIds` lists only what this command closed |

`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderFulfillmentProcess.java:187-194`, `:229-234`, `services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingService.java:91-97`.

Two records of the same fact must agree: the aggregate closes only the **named** issues, the dashboard projection closes
**every** open issue of a resumed processing when it sees `OrderResumed`
(`services/fulfillment/src/main/java/shop/fulfillment/issues/IssueDashboardProjection.java:64-68`, `:79-83`).

## `409 ISSUES_REMAIN` carries the number, and the reason names travel as codes

```json
{ "error": "ISSUES_REMAIN", "openIssues": 1 }
```

The body is the advice's `Reason(error, reasons, openIssues)` with nulls dropped; the count is the remaining open set the
aggregate computed, not a second query (`services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:65-72`, `:98-100`,
`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderFulfillmentProcess.java:163-168`).

| Refusal code | Comes from | When |
|---|---|---|
| `NOT_STARTED` | `HoldDecision.Reason.NOT_STARTED`, rule H3 | an issue reported from `pending` / `assigned` — no source draws a hold there |
| `PAST_HANDOVER` | `HoldDecision.Reason.PAST_HANDOVER`, rule H4 | an issue reported from `readyForDelivery` / `delivered` |
| `ISSUES_REMAIN` | `HoldDecision.Reason.ISSUES_REMAIN`, rule H6 | a resume while at least one issue stays open |
| `ON_HOLD` | not a decision row — `WORK_IS_ON_HOLD` | a scan or a pack attempted while held |
| `NOT_READY` with `reasons: ["onHold"]` | `ReadyForDeliveryDecision.Reason.ON_HOLD` | readiness attempted while held |

`services/fulfillment/src/main/java/shop/fulfillment/processing/HoldDecision.java:24-28`, `:49-88`, `services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:35-43`, `:87-93`,
`docs/specs/fulfillment/11-fulfillment-http-api.md:100-111`. The code is the reason enum's own constant name;
`PAST_HANDOVER` also exists as a readiness reason, on another route and under another code (`NOT_READY`).

## The dashboard is a projection with one verb

| Property | Value | Evidence |
|---|---|---|
| routes | `GET /issues` only — no resolve, close, dismiss or acknowledge | `services/fulfillment/src/main/java/shop/fulfillment/issues/IssueDashboardController.java:11-29` |
| rows | open issues only, ordered by `reportedAt` then `issueId`, grouped per processing | `services/fulfillment/src/main/java/shop/fulfillment/issues/IssueDashboardProjection.java:70-92` |
| what a row carries | `processingId`, `orderState`, `assignee`, `issueId`, `kind`, product number + name, `reportedBy`, `reportedAt`, `ageSeconds` | `services/fulfillment/src/main/java/shop/fulfillment/issues/IssueDashboardEntry.java:6-30` |
| own tables | `issue_dashboard`, `issue_dashboard_order` — never the aggregate | `services/fulfillment/src/main/java/shop/fulfillment/issues/IssueDashboardProjection.java:123-143`, `services/fulfillment/src/main/java/shop/fulfillment/issues/IssueDashboardProjection.java:192-208` |
| no priority, no deadline, no escalation | `ageSeconds` is the only time value; the decision itself is clock-free | `docs/specs/fulfillment/09-hold-decision.md:102-104` |
| the kind set is open | four named codes, anything else stored verbatim | `services/fulfillment/src/main/java/shop/fulfillment/kernel/IssueKinds.java:3-11`, `docs/specs/fulfillment/04-fulfillment-issue.md:40-52` |

Who may report is not a role: the reporter must hold the order, or `ISSUE_NOT_REPORTED_BY_ASSIGNEE` becomes
`409 ACTOR_NOT_ALLOWED` (`services/fulfillment/src/main/java/shop/fulfillment/processing/OrderFulfillmentProcess.java:177-185`, `services/fulfillment/src/main/java/shop/fulfillment/FulfillmentErrorAdvice.java:38`).

## What the customer sees — and the two things he never sees

| Shown | Not shown | Evidence |
|---|---|---|
| `state` in the processing vocabulary, including `onHold` | `assignee` — the payload has no such field | `services/fulfillment/src/main/java/shop/fulfillment/customer/CustomerState.java:12-17`, `services/fulfillment/src/main/java/shop/fulfillment/customer/CustomerStateController.java:12-19` |
| the order's lines and delivery | the issue: no `issueId`, no kind, no reporter | `services/fulfillment/src/main/java/shop/fulfillment/customer/CustomerState.java:43-50` |
| the delivery legs reached, in order | any warehouse fact — the payload is `state`, `lines`, `delivery`, `legs` and nothing else | `services/fulfillment/src/main/java/shop/fulfillment/customer/CustomerState.java:12-17`, `:43-50` |
| a hold, as the state `onHold` | a reason for the hold | `services/fulfillment/src/main/java/shop/fulfillment/customer/CustomerStateProjection.java:241-263` |

The state is **recomputed** from stored facts, not copied, so the view names the seven states without reading the
aggregate; the route is a separate resource so `assignee` and `issue` are unreachable rather than filtered
(`services/fulfillment/src/main/java/shop/fulfillment/customer/CustomerStateProjection.java:236-267`, `docs/specs/fulfillment/11-fulfillment-http-api.md:145`). The order
carries no customer identity, so ownership is never checked — the scope is the only gate
(`docs/system/01-purpose-and-scope.md:22`).
