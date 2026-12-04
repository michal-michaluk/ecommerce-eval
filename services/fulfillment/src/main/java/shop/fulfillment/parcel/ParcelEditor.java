package shop.fulfillment.parcel;

import lombok.AllArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import shop.fulfillment.kernel.CarrierIdentity;
import shop.fulfillment.kernel.CollectionHandle;
import shop.fulfillment.kernel.DomainEvent;
import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.Leg;
import shop.fulfillment.kernel.LegObservation;
import shop.fulfillment.kernel.LegReached;
import shop.fulfillment.kernel.LegState;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ParcelId;
import shop.fulfillment.kernel.ParcelReference;
import shop.fulfillment.kernel.ParcelSequence;
import shop.fulfillment.kernel.ParcelState;
import shop.fulfillment.kernel.Registration;
import shop.fulfillment.kernel.RegistrationRequest;

@AllArgsConstructor
class ParcelEditor {

    final ParcelId parcelId;

    final List<DomainEvent> events;

    private final OrderProcessingId processingId;
    private final ParcelReference reference;
    private final int weightGrams;
    private final String serviceCode;
    private final ParcelSequence sequence;
    private final CarrierIdentity carrierIdentity;
    private final List<LegReached> legs;
    private final List<String> unmappedPayloads;
    private LegState legState;
    private CollectionHandle collectionHandle;

    static ParcelEditor registerFor(ParcelId parcelId, OrderProcessingId processingId,
                                    RegistrationRequest request, Registration registration, Instant registeredAt) {
        ensureSingleParcel(processingId, registration.sequence());
        ensureReferencesMatch(request.reference(), registration.reference());
        List<LegReached> legs = new ArrayList<>();
        legs.add(new LegReached(Leg.L1, registeredAt));
        ParcelEditor parcel = new ParcelEditor(parcelId, new ArrayList<>(), processingId, request.reference(),
                request.weightGrams(), request.serviceCode(), registration.sequence(),
                registration.carrierIdentity(), legs, new ArrayList<>(), LegState.PARCEL_REGISTERED, null);
        parcel.events.add(new DomainEvent.DeliveryNumberGenerated(parcelId, registration.carrierIdentity()));
        return parcel;
    }

    void markReady(CollectionHandle handle) {
        Objects.requireNonNull(handle, "handle");
        if (legState != LegState.PARCEL_REGISTERED) {
            return;
        }
        collectionHandle = handle;
        legState = LegState.PARCEL_READY;
        events.add(new DomainEvent.CollectionRequested(parcelId, handle));
    }

    void applyNotification(LegObservation observation) {
        Objects.requireNonNull(observation, "observation");
        if (observation.leg() == null) {
            rememberUnmappedStatus(observation);
            return;
        }
        applyLeg(observation);
    }

    ParcelState toParcelState() {
        ParcelState state = new ParcelState(parcelId, reference, carrierIdentity, legState);
        return state;
    }

    Parcel toSnapshot() {
        return new Parcel(parcelId, processingId, reference, carrierIdentity, sequence, serviceCode, weightGrams,
                orderedLegs(), legState, collectionHandle, List.copyOf(unmappedPayloads));
    }

    private List<LegReached> orderedLegs() {
        return legs.stream()
                .sorted(Comparator.comparingInt(reached -> reached.leg().ordinal()))
                .toList();
    }

    private static void ensureSingleParcel(OrderProcessingId processingId, ParcelSequence sequence) {
        if (sequence.ofTotal() != 1) {
            throw new FulfillmentException(FulfillmentException.Error.PARCEL_SPLIT_UNSUPPORTED,
                    processingId, sequence.ofTotal());
        }
    }

    private static void ensureReferencesMatch(ParcelReference asked, ParcelReference answered) {
        if (!Objects.equals(asked, answered)) {
            throw new FulfillmentException(
                    FulfillmentException.Error.PARCEL_REFERENCE_MISMATCH, answered, asked);
        }
    }

    private void rememberUnmappedStatus(LegObservation observation) {
        if (!unmappedPayloads.contains(observation.rawPayload())) {
            unmappedPayloads.add(observation.rawPayload());
            events.add(new DomainEvent.DeliveryStatusUnrecognised(
                    parcelId, observation.carrierStatus(), observation.rawPayload()));
        }
    }

    private void applyLeg(LegObservation observation) {
        LegState reached = observation.leg().legState();
        boolean recorded = legs.stream().anyMatch(leg -> leg.leg() == observation.leg());
        if (!recorded && reached.ordinal() >= legState.ordinal()) {
            legs.add(new LegReached(observation.leg(), observation.carrierTimestamp()));
            legState = reached;
            events.add(new DomainEvent.DeliveryStateNotified(
                    parcelId, observation.leg(), observation.carrierStatus()));
        }
    }
}
