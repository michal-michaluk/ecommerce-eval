package shop.fulfillment.parcel;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import shop.fulfillment.IntegrationTest;
import shop.fulfillment.RecordedEvents;
import shop.fulfillment.kernel.CarrierFixture;
import shop.fulfillment.kernel.DomainEvent;
import shop.fulfillment.kernel.Leg;
import shop.fulfillment.kernel.LegState;
import shop.fulfillment.kernel.ParcelId;
import shop.fulfillment.kernel.ProcessingFixture;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class DocumentParcelRepositoryTest {

    static final ParcelId PARCEL_ID = ProcessingFixture.PARCEL_ID;

    @Autowired
    DocumentParcelRepository parcels;
    @Autowired
    RecordedEvents emitted;
    @Autowired
    EntityManager entityManager;

    @Test
    void storesTheAggregateAndReadsItBackWithItsLegs() {
        parcels.save(ParcelFixture.aRegisteredParcel(PARCEL_ID));

        assertThat(parcels.get(PARCEL_ID)).get().satisfies(parcel -> {
            Parcel snapshot = parcel.toSnapshot();
            assertThat(snapshot.parcelId()).isEqualTo(PARCEL_ID);
            assertThat(snapshot.processingId()).isEqualTo(ProcessingFixture.PROCESSING_ID);
            assertThat(snapshot.reference()).isEqualTo(CarrierFixture.REFERENCE);
            assertThat(snapshot.carrierIdentity()).isEqualTo(CarrierFixture.IDENTITY);
            assertThat(snapshot.legs()).hasSize(1);
            assertThat(snapshot.legState()).isEqualTo(LegState.PARCEL_REGISTERED);
        });
        assertThat(parcels.findByProcessing(ProcessingFixture.PROCESSING_ID.value())).isPresent();
    }

    @Test
    void appliesALegToTheStoredAggregate() {
        parcels.save(ParcelFixture.aRegisteredParcel(PARCEL_ID));
        ParcelEditor stored = parcels.get(PARCEL_ID).orElseThrow();

        stored.applyNotification(CarrierFixture.aLegObservation(Leg.L3));
        parcels.save(stored);

        assertThat(parcels.get(PARCEL_ID).orElseThrow().toSnapshot().legState())
                .isEqualTo(LegState.ASSIGNED_TO_PICKUP);
    }

    @Test
    void mintsAnIdentityAndFindsTheParcelsStillOnTheirWay() {
        ParcelId minted = parcels.nextIdentity();

        assertThat(minted.value()).matches("PCL-\\d{4}-\\d{4}");
        parcels.save(ParcelFixture.aRegisteredParcel(PARCEL_ID));
        assertThat(parcels.awaitingDelivery()).extracting(parcel -> parcel.toSnapshot().parcelId())
                .contains(PARCEL_ID);
    }

    @Test
    void storesTheCarriersDocumentByteForByte() {
        parcels.storeLabel(PARCEL_ID, CarrierFixture.aLabelDocument());

        assertThat(parcels.labelOf(PARCEL_ID)).get()
                .satisfies(label -> {
                    assertThat(label.bytes()).isEqualTo(CarrierFixture.aLabelDocument().bytes());
                    assertThat(label.format()).isEqualTo(CarrierFixture.aLabelDocument().format());
                });
    }

    @Test
    void publishesTheEventsOfOneWriteOnce() {
        ParcelEditor parcel = ParcelFixture.aRegisteredParcel(PARCEL_ID);

        List<DomainEvent> emitted = DocumentParcelRepository.eventsEmittedFrom(parcel);

        assertThat(emitted).singleElement().isInstanceOf(DomainEvent.DeliveryNumberGenerated.class);
        assertThat(parcel.events).isEmpty();
    }

    @Test
    void publishesTheSnapshotOfAChangedSave() {
        ParcelEditor parcel = ParcelFixture.aRegisteredParcel(PARCEL_ID);

        parcels.save(parcel);

        assertThat(emitted.of(Parcel.class)).containsExactly(parcel.toSnapshot());
    }

    @Test
    void publishesTheSnapshotOfAChangeThatRecordedNoEvent() {
        saved(ParcelFixture.aRegisteredParcel(PARCEL_ID));
        ParcelEditor parcel = rehydrated();
        parcel.applyNotification(CarrierFixture.aLegObservation(Leg.L3));
        DocumentParcelRepository.eventsEmittedFrom(parcel);

        saved(parcel);

        assertThat(emitted.of(Parcel.class)).hasSize(2);
        assertThat(emitted.of(Parcel.class).get(1).legState()).isEqualTo(LegState.ASSIGNED_TO_PICKUP);
    }

    @Test
    void publishesNothingForASaveThatChangedNothing() {
        saved(ParcelFixture.aRegisteredParcel(PARCEL_ID));

        saved(rehydrated());

        assertThat(emitted.of(Parcel.class)).hasSize(1);
    }

    private void saved(ParcelEditor parcel) {
        parcels.save(parcel);
        entityManager.flush();
        entityManager.clear();
    }

    private ParcelEditor rehydrated() {
        return parcels.get(PARCEL_ID).orElseThrow();
    }
}
