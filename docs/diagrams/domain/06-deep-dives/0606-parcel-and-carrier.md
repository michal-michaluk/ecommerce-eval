# 0606 — The parcel is born inside somebody else's command, and after that it is only ever told what happened

**Zoom L4 — the parcel and the carrier.** The parcel has no command of its own. It is registered by the **first accepted
scan**, inside that scan's transaction, which is why the parcel shares an aggregate boundary with the process; afterwards
nothing here decides a fact about it — the carrier identity is only ever assigned from a response, the legs we own stop
at L2 and only the carrier moves it past L2, and the label is served back byte for byte as the carrier printed it.

```mermaid
sequenceDiagram
  autonumber
  participant EMP as Warehouse employee
  participant PC as ProcessingCommandController
  participant PS as ProcessingService
  participant AGG as OrderFulfillmentProcess
  participant PR as ParcelService implements Parcels
  participant CAR as CarrierPort adapter
  EMP->>PC: POST /processing/{id}/positions/{productNumber}
  PC->>PS: pick(id, productNumber, caller)
  PS->>AGG: pickingStarts := state == ASSIGNED
  PS->>AGG: pick(...) becomes PICKING, PositionPicked
  PS->>PR: register(id, delivery) - same transaction
  PR->>CAR: register(RegistrationRequest)
  CAR-->>PR: Registration(reference, carrierIdentity, sequence)
  PR->>PR: parcel row, leg L1, DeliveryNumberGenerated
```

| Fact that forces the coupling | Evidence |
|---|---|
| the registration is decided *before* the pick and executed *after* it, in one `@Transactional` service method; `ParcelService` adds no commit of its own | `services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingService.java:34-40`, `:17-19`, `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelService.java:22-24` |
| a registered parcel is found again by `processing_id`, so the parcel row carries the process's identity | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelService.java:47-52` |
| the process asks only through the kernel port — it never sees a parcel type | `services/fulfillment/src/main/java/shop/fulfillment/kernel/Parcels.java:5-11` |
| a repeat scan re-registers nothing: `register` returns the existing parcel id | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelService.java:49-51` |
| no carrier token means no adapter, so the **first scan** is refused `CARRIER_NOT_WIRED` | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelService.java:81-84`, `docs/system/14-gaps.md:22` |

## Two identities, and only one of them is ever assigned

| Identity | Owner | How it enters the record |
|---|---|---|
| `reference` | us | `OP-YYYY-NNNN-1`, minted from the processing id and the first-parcel index — never derived from the carrier |
| `carrierIdentity` | the carrier | copied out of `Registration`, checked non-blank, and refused `PARCEL_REFERENCE_MISMATCH` if the carrier answers another reference |

`services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelService.java:77-79`,
`services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelEditor.java:45-56`, `:100-105`,
`services/fulfillment/src/main/java/shop/fulfillment/kernel/CarrierIdentity.java:3-9`. Nothing parses the identity back:
the `Parcel` record holds it, the snapshot flattens it to `waybill`
(`services/fulfillment/src/main/java/shop/fulfillment/processing/ProcessingSnapshot.java:39-45`), and no path invents one
or reads one off paper (`docs/specs/fulfillment/03-parcel.md:66-67`).

## One parcel per processing, and a split is refused

| Attempt | Answer |
|---|---|
| the carrier answers `ofTotal = 1` — we always send `1` | accepted; `sequence.index` is 1 for ever |
| the carrier answers `ofTotal > 1` | `PARCEL_SPLIT_UNSUPPORTED` — refused, never approximated; a split is never asked for (`services/fulfillment/src/main/java/shop/fulfillment/parcel/CarrierRegistration.java:22-34`) |
| a second parcel for the same processing | impossible twice over: unique index `parcel_processing_idx`, and `register` returns the first parcel's id |

`services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelEditor.java:93-98`,
`services/fulfillment/src/main/resources/db/changelog/0006-parcel.yaml:52-58` — the guard reads
`registration.sequence()`, the carrier's **answer**, not our request
(`services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelEditor.java:45-48`).

## Legs move forward only, and nobody pushes them

```mermaid
flowchart LR
  L1["L1 parcelRegistered<br/>registration answered"] --> L2["L2 parcelReady<br/>collection booked"]
  L2 --> L3["L3 assignedToPickup"]
  L3 --> L4["L4 pickedUp"]
  L4 --> L5["L5 inSortingFacility"]
  L5 --> L6["L6 deliveredToCustomer"]
  POLL["CarrierPollingIntegration<br/>fixedDelay 60s"] -->|"CarrierPort.status"| OBS["LegObservation per leg"]
  OBS --> GUARD{"leg not recorded yet<br/>and leg state at least current"}
  GUARD -->|yes| ADV["append LegReached<br/>DeliveryStateNotified"]
  GUARD -->|no| DROP["nothing moves"]
```

| Fact | Value | Evidence |
|---|---|---|
| poll cadence | `60s`, and the first delay is the same value | `services/fulfillment/src/main/resources/application.yml:40-41` |
| who is polled | every parcel whose `legState` is not `deliveredToCustomer` | `services/fulfillment/src/main/java/shop/fulfillment/parcel/DocumentParcelRepository.java:53-58` |
| the carrier pushes nothing | the port offers `status` and no callback; the event is one *we* raise after reading | `services/fulfillment/src/main/java/shop/fulfillment/kernel/CarrierPort.java:5-13`, `docs/specs/fulfillment/14-carrier-port.md:79-92` |
| forward-only and idempotent | recorded only if unrecorded **and** `ordinal >= legState.ordinal()`, so a repeated leg changes nothing | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelEditor.java:115-124` |
| unmappable status | raw payload stored, `DeliveryStatusUnrecognised` raised, leg state untouched | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelEditor.java:107-113` |
| L1 and L2 are ours | registration answers L1, a booked collection answers L2 — no poll needed | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelEditor.java:49-53`, `:58-66` |
| the order hears one leg | only `L6` closes the order, and only from `readyForDelivery` | `services/fulfillment/src/main/java/shop/fulfillment/processing/OrderFulfillmentProcess.java:111-117` |

## The label is a stored document, not a read model

| Property | Behaviour | Evidence |
|---|---|---|
| first request | bytes fetched from the carrier, then stored under `parcel_label.document` | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelLabelProjection.java:29-42`, `services/fulfillment/src/main/resources/db/changelog/0006-parcel.yaml:62-85` |
| every later request | the stored bytes are served; no carrier call, no re-registration, no number consumed | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelLabelProjection.java:33`, `services/fulfillment/src/main/java/shop/fulfillment/parcel/DocumentParcelRepository.java:73-83` |
| wire | `GET /processing/{processingId}/documents/label`, `application/pdf`, exact bytes — and no `ETag` or `Cache-Control` is set anywhere in the service, so nothing revalidates the document | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelLabelController.java:24-27` |
| request shape | `format = PDF`, `layout = A4`; a reprint never changes the parcel | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelLabelProjection.java:18-19`, `:36-42` |
| no parcel yet | `404 PROCESSING_NOT_FOUND` rather than an empty document | `services/fulfillment/src/main/java/shop/fulfillment/parcel/ParcelLabelProjection.java:29-34` |
