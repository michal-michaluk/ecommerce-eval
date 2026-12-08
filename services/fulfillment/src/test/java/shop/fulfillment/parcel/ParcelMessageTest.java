package shop.fulfillment.parcel;

import org.junit.jupiter.api.Test;

import shop.fulfillment.kernel.ParcelId;

import static org.assertj.core.api.Assertions.assertThat;

class ParcelMessageTest {

    static final ParcelId PARCEL_ID = new ParcelId("PCL-2026-0001");

    @Test
    void carriesEveryComponentOfTheParcelSnapshot() {
        Parcel snapshot = ParcelFixture.aRegisteredParcel(PARCEL_ID).toSnapshot();

        KafkaIntegration.ParcelMessage message = KafkaIntegration.ParcelMessage.from(snapshot);

        assertThat(message.parcelId()).isEqualTo(snapshot.parcelId());
        assertThat(message.processingId()).isEqualTo(snapshot.processingId());
        assertThat(message.reference()).isEqualTo(snapshot.reference());
        assertThat(message.carrierIdentity()).isEqualTo(snapshot.carrierIdentity());
        assertThat(message.sequence()).isEqualTo(snapshot.sequence());
        assertThat(message.serviceCode()).isEqualTo(snapshot.serviceCode());
        assertThat(message.weightGrams()).isEqualTo(snapshot.weightGrams());
        assertThat(message.legs()).isEqualTo(snapshot.legs());
        assertThat(message.legState()).isEqualTo(snapshot.legState());
        assertThat(message.collectionHandle()).isEqualTo(snapshot.collectionHandle());
        assertThat(message.unmappedPayloads()).isEqualTo(snapshot.unmappedPayloads());
    }
}
