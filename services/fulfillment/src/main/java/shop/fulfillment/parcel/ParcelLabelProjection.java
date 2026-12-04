package shop.fulfillment.parcel;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import shop.fulfillment.kernel.CarrierPort;
import shop.fulfillment.kernel.FulfillmentException;
import shop.fulfillment.kernel.LabelDocument;
import shop.fulfillment.kernel.LabelRequest;
import shop.fulfillment.kernel.ParcelState;

@Component
@Transactional
class ParcelLabelProjection {

    static final String FORMAT = "PDF";
    static final String LAYOUT = "A4";

    private final ParcelRepository parcels;
    private final Optional<CarrierPort> carrier;

    ParcelLabelProjection(ParcelRepository parcels, Optional<CarrierPort> carrier) {
        this.parcels = parcels;
        this.carrier = carrier;
    }

    LabelDocument labelOf(String processingId) {
        ParcelEditor parcel = parcels.findByProcessing(processingId)
                .orElseThrow(() -> new FulfillmentException(
                        FulfillmentException.Error.PROCESSING_NOT_FOUND, processingId));
        return parcels.labelOf(parcel.toParcelState().parcelId()).orElseGet(() -> rendered(parcel));
    }

    private LabelDocument rendered(ParcelEditor parcel) {
        ParcelState parcelState = parcel.toParcelState();
        LabelDocument document = carrier().label(new LabelRequest(parcelState.reference(),
                parcelState.carrierIdentity(), FORMAT, LAYOUT));
        parcels.storeLabel(parcelState.parcelId(), document);
        return document;
    }

    private CarrierPort carrier() {
        return carrier.orElseThrow(() -> new FulfillmentException(
                FulfillmentException.Error.CARRIER_NOT_WIRED, "printing a label"));
    }
}
