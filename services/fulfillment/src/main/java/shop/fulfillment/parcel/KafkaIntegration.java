package shop.fulfillment.parcel;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import shop.fulfillment.kernel.CarrierIdentity;
import shop.fulfillment.kernel.CollectionHandle;
import shop.fulfillment.kernel.LegReached;
import shop.fulfillment.kernel.LegState;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ParcelId;
import shop.fulfillment.kernel.ParcelReference;
import shop.fulfillment.kernel.ParcelSequence;
import shop.fulfillment.tools.Outbox;

@Component("parcelKafkaIntegration")
@Transactional
class KafkaIntegration {

    static final String TOPIC = "parcel";

    private final Outbox outbox;

    KafkaIntegration(Outbox outbox) {
        this.outbox = outbox;
    }

    @EventListener
    public void handle(Parcel snapshot) {
        outbox.append(TOPIC, snapshot.parcelId().value(), ParcelMessage.from(snapshot));
    }

    record ParcelMessage(
            ParcelId parcelId,
            OrderProcessingId processingId,
            ParcelReference reference,
            CarrierIdentity carrierIdentity,
            ParcelSequence sequence,
            String serviceCode,
            int weightGrams,
            List<LegReached> legs,
            LegState legState,
            CollectionHandle collectionHandle,
            List<String> unmappedPayloads) {

        static ParcelMessage from(Parcel snapshot) {
            return new ParcelMessage(snapshot.parcelId(), snapshot.processingId(), snapshot.reference(),
                    snapshot.carrierIdentity(), snapshot.sequence(), snapshot.serviceCode(), snapshot.weightGrams(),
                    snapshot.legs(), snapshot.legState(), snapshot.collectionHandle(), snapshot.unmappedPayloads());
        }
    }
}
